package org.partiql.scribe.targets.spark

import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprCase
import org.partiql.ast.Ast.exprCaseBranch
import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprLike
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprOperator
import org.partiql.ast.DataType
import org.partiql.ast.DatetimeField
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprLit
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.sql.JsonCall
import org.partiql.scribe.sql.JsonPath
import org.partiql.scribe.sql.JsonStep
import org.partiql.scribe.sql.SqlArg
import org.partiql.scribe.sql.SqlArgs
import org.partiql.scribe.sql.SqlCallFn
import org.partiql.scribe.sql.SqlCalls
import org.partiql.scribe.sql.existsSubquery
import org.partiql.scribe.sql.inCollectionArrayOperands
import org.partiql.scribe.sql.integerOperands
import org.partiql.scribe.sql.utils.INTEGER_TYPES
import org.partiql.scribe.sql.utils.caseWhen
import org.partiql.scribe.sql.utils.concat
import org.partiql.scribe.sql.utils.escapeLikePattern
import org.partiql.scribe.sql.utils.fn
import org.partiql.scribe.sql.utils.isNotNull
import org.partiql.scribe.sql.utils.isNull
import org.partiql.scribe.sql.utils.nullLit
import org.partiql.scribe.sql.utils.str
import org.partiql.scribe.sql.utils.textToBoolean
import org.partiql.scribe.sql.utils.tryCast
import org.partiql.spi.types.PType
import java.math.BigDecimal

public open class SparkCalls(context: ScribeContext) : SqlCalls(context) {
    private val listener = context.getProblemListener()

    private companion object {
        /**
         * Java regex metacharacters, which must be escaped for a delimiter to match literally. Spark compiles the
         * `split` regex with `java.util.regex.Pattern`.
         */
        private val REGEX_METACHARACTERS = setOf('\\', '.', '[', ']', '{', '}', '(', ')', '*', '+', '-', '?', '^', '$', '|')

        /** The characters that end a member name or start another step in Spark's JSONPath, or need quotes. */
        private val SPARK_PATH_SPECIAL = setOf('.', '[', ']', '\'', '"', '\\', '*', '$')
    }

    /**
     * PartiQL integer division truncates toward zero and returns an integer. Spark's `/` is always floating point
     * (`3 / 2 = 1.5`), so integer operands use `DIV` (`3 DIV 2 = 1`, `-3 DIV 2 = -1`). `DIV` returns BIGINT.
     */
    override fun divFn(args: SqlArgs): Expr = if (integerOperands(args)) binary("DIV", args) else super.divFn(args)

    override val rules: Map<String, SqlCallFn> =
        super.rules.toMutableMap().apply {
            this["utcnow"] = ::utcnow
            this["current_user"] = ::currentUser
            this["transform"] = ::transform
            this["map_get"] = ::mapGet
            this["cardinality"] = ::cardinalityFn
            this["exists"] = ::existsFn
        }

    private fun currentUser(args: List<SqlArg>): Expr {
        val currentUser = Identifier.regular("current_user")
        listener.report(
            ScribeProblem.simpleInfo(
                ScribeProblem.TRANSLATION_INFO,
                "PartiQL CURRENT_USER was replaced by Spark `current_user()`",
            ),
        )
        return exprCall(currentUser, emptyList())
    }

    // convert_timezone('UTC', current_timestamp())
    // the default return of current_timestamp function is session time zone dependent.
    // current_timestamp() : https://spark.apache.org/docs/latest/api/sql/index.html#current_timestamp
    // convert_timezone() : https://spark.apache.org/docs/latest/api/sql/index.html#convert_timezone
    private fun utcnow(args: List<SqlArg>): Expr {
        val convertTimeZone = Identifier.regular("convert_timezone")
        listener.report(
            ScribeProblem.simpleInfo(
                ScribeProblem.TRANSLATION_INFO,
                "PartiQL `utcnow()` was replaced by Spark `convert_timezone('UTC', current_timestamp())`",
            ),
        )
        val currentTimestamp = Identifier.regular("current_timestamp")
        val targetTimezone = exprLit(Literal.string("UTC"))
        return exprCall(convertTimeZone, listOf(targetTimezone, exprCall(currentTimestamp, emptyList())))
    }

    // transform(<array>, <func>) where func transforms each array element w/ syntax elem -> <result value>
    // docs: https://spark.apache.org/docs/latest/api/sql/index.html#transform
    // This function is used for transpilation of `EXCLUDE` collection wildcards. It is similar to a functional map but
    // uses some special syntax (same as Trino's `transform` function).
    // e.g. SELECT transform(array(1, 2, 3), x -> x + 1) outputs [2, 3, 4]
    // encode as `transform(<arrayExpr>, <elementVar>, <elementExpr>)`
    // which gets translated to `transform(<arrayExpr>, <elementVar> -> <elementExpr>)` in RexConverter
    private fun transform(args: List<SqlArg>): Expr {
        val fnName = Identifier.regular("transform")
        val arrayExpr = args[0].expr
        val elementVar = args[1].expr
        val elementExpr = args[2].expr
        return exprCall(fnName, listOf(arrayExpr, elementVar, elementExpr))
    }

    /**
     * PartiQL: date_add(part: datetime_part, quantity: int, date: date|timestamp) -> date|timestamp`
     * Spark:   date + interval
     *
     * We perform the conversion by converting the datetime part and quantity into an interval value, which we add to
     * the date value.
     *
     * Notes:
     *  > https://spark.apache.org/docs/2.3.0/api/sql/index.html#date_add
     *  > https://spark.apache.org/docs/latest/api/java/org/apache/spark/sql/functions.html#date_add(org.apache.spark.sql.Column,int)
     *  > https://spark.apache.org/docs/latest/api/java/org/apache/spark/sql/functions.html#add_months(org.apache.spark.sql.Column,int)
     *  > The number of days to can be negative to subtract days
     */
    override fun dateAdd(
        part: DatetimeField,
        args: SqlArgs,
    ): Expr {
        val quantity = args[0].expr
        val date = args[1].expr
        val parts = arrayOfNulls<Expr>(7)
        when (part.code()) {
            DatetimeField.YEAR -> parts[0] = quantity
            DatetimeField.MONTH -> parts[1] = quantity
            // skip weeks
            DatetimeField.DAY -> parts[3] = quantity
            DatetimeField.HOUR -> parts[4] = quantity
            DatetimeField.MINUTE -> parts[5] = quantity
            DatetimeField.SECOND -> parts[6] = quantity
            else ->
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        ScribeProblem.INVALID_PLAN,
                        "Unexpected datetime part `$part`",
                    ),
                )
        }
        val interval = exprCall(Identifier.regular("make_interval"), parts.map { it ?: exprLit(Literal.intNum(0)) })

        // Add detailed warning about this translation.
        val intervalString =
            parts.joinToString(
                prefix = "make_interval(",
                postfix = ")",
                separator = ", ",
            ) {
                if (it != null) "<quantity>" else "0"
            }
        listener.report(
            ScribeProblem.simpleInfo(
                ScribeProblem.TRANSLATION_INFO,
                "PartiQL `date_add($part, <quantity>, <date>)` was replaced by Spark `<date> + $intervalString`.",
            ),
        )
        return exprOperator(
            symbol = "+",
            lhs = date,
            rhs = interval,
        )
    }

    /**
     * PartiQL's date_diff accepts a part whereas Spark's date_diff returns the difference in days between two dates.
     *
     * For date parts, we use the builtins (or calculate years)
     * For time parts, we convert to unix seconds and convert using 60 seconds per minute and 60 minutes per hour.
     *
     * Notes:
     *  > https://github.com/partiql/partiql-lang-kotlin/wiki/Functions#date_diff----since-v010
     *  > https://spark.apache.org/docs/latest/api/java/org/apache/spark/sql/functions.html#datediff(org.apache.spark.sql.Column,org.apache.spark.sql.Column)
     *  > https://spark.apache.org/docs/2.3.0/api/sql/index.html#datediff
     */
    override fun dateDiff(
        part: DatetimeField,
        args: SqlArgs,
    ): Expr =
        when (part.code()) {
            DatetimeField.YEAR -> {
                val d1 = args[0].expr
                val d2 = args[1].expr
                val call =
                    exprCall(
                        function = Identifier.regular("months_between"),
                        args = listOf(d2, d1),
                    )
                listener.report(
                    ScribeProblem.simpleInfo(
                        ScribeProblem.TRANSLATION_INFO,
                        "PartiQL `date_diff(year, <date_1>, <date_2>)` was replaced by " +
                            "Spark `CAST(months_between(<date_2>, <date_1>) / 12 AS BIGINT)`.",
                    ),
                )
                truncate(div(call, 12))
            }
            DatetimeField.MONTH -> {
                val d1 = args[0].expr
                val d2 = args[1].expr
                val call =
                    exprCall(
                        function = Identifier.regular("months_between"),
                        args = listOf(d2, d1),
                    )
                listener.report(
                    ScribeProblem.simpleInfo(
                        ScribeProblem.TRANSLATION_INFO,
                        "PartiQL `date_diff(month, <date_1>, <date_2>)` was replaced by " +
                            "Spark `CAST(months_between(<date_2>, <date_1>) AS BIGINT)`.",
                    ),
                )
                truncate(call)
            }
            DatetimeField.DAY -> {
                val d1 = args[0].expr
                val d2 = args[1].expr
                listener.report(
                    ScribeProblem.simpleInfo(
                        ScribeProblem.TRANSLATION_INFO,
                        "PartiQL `date_diff(day, <date_1>, <date_2>)` was replaced by Spark `date_diff(<date_2>, <date_1>)`.",
                    ),
                )
                exprCall(
                    function = Identifier.regular("date_diff"),
                    args = listOf(d2, d1),
                )
            }
            DatetimeField.HOUR -> {
                val d1 = unixTimestamp(args[0].expr)
                val d2 = unixTimestamp(args[1].expr)
                val d = diff(d2, d1)
                listener.report(
                    ScribeProblem.simpleInfo(
                        ScribeProblem.TRANSLATION_INFO,
                        "PartiQL `date_diff(hour, <date_1>, <date_2>)` was replaced by " +
                            "Spark `CAST((unix_timestamp(<date_2>) - unix_timestamp(<date_1>)) / 3600 AS BIGINT)`.",
                    ),
                )
                truncate(div(d, 3600))
            }
            DatetimeField.MINUTE -> {
                val d1 = unixTimestamp(args[0].expr)
                val d2 = unixTimestamp(args[1].expr)
                val d = diff(d2, d1)
                listener.report(
                    ScribeProblem.simpleInfo(
                        ScribeProblem.TRANSLATION_INFO,
                        "PartiQL `date_diff(minute, <date_1>, <date_2>)` was replaced by " +
                            "Spark `CAST((unix_timestamp(<date_2>) - unix_timestamp(<date_1>)) / 60 AS BIGINT)`.",
                    ),
                )
                truncate(div(d, 60))
            }
            DatetimeField.SECOND -> {
                val d1 = unixTimestamp(args[0].expr)
                val d2 = unixTimestamp(args[1].expr)
                listener.report(
                    ScribeProblem.simpleInfo(
                        ScribeProblem.TRANSLATION_INFO,
                        "PartiQL `date_diff(second, <date_1>, <date_2>)` was replaced by " +
                            "Spark `unix_timestamp(<date_2>) - unix_timestamp(<date_1>)`.",
                    ),
                )
                diff(d2, d1)
            }
            else ->
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        ScribeProblem.INVALID_PLAN,
                        "Unexpected datetime part `$part`",
                    ),
                )
        }

    /**
     * Spark accepts both the SQL `SUBSTRING(<value> FROM <start> FOR <length>)` special form and the comma-argument
     * function form `SUBSTRING(<value>, <start>[, <length>])` (1-based). We emit the function form for consistency
     * across targets.
     *
     * Spark's start/length behavior diverges from PartiQL. In particular, Spark accepts start values less than 1 with
     * semantics that differ from PartiQL's SQL-standard "start before the beginning" behavior.
     *
     * We reject literal `start < 1` and literal `length < 0` during transpilation. For any non-literal expression, we
     * preserve Spark's native `SUBSTRING` and report the potential semantic mismatch instead of rewriting it.
     *
     * https://spark.apache.org/docs/latest/api/sql/index.html#substring
     */
    override fun substring(args: SqlArgs): Expr {
        val value = args[0].expr
        val start = args[1].expr
        val length = args.getOrNull(2)?.expr
        val id = Identifier.regular("SUBSTRING")

        checkSubStringArgStart(start)
        length?.let { lengthArg ->
            checkSubStringArglength(lengthArg)
        }

        return when (args.size) {
            2 -> {
                listener.report(
                    ScribeProblem.simpleInfo(
                        code = ScribeProblem.TRANSLATION_INFO,
                        message =
                            "PartiQL `SUBSTRING(<value> FROM <start>)` was replaced by Spark " +
                                "`SUBSTRING(<value>, <start>)`. Scribe rejects " +
                                "literal starts less than 1 because Spark supports them with semantics that differ " +
                                "from PartiQL. Non-literal start expressions are passed through unchanged, so Spark " +
                                "may still diverge from PartiQL if `<start>` evaluates less than 1 at runtime.",
                    ),
                )
                exprCall(id, listOf(value, start))
            }
            else -> {
                val lengthArg = checkNotNull(length)
                listener.report(
                    ScribeProblem.simpleInfo(
                        code = ScribeProblem.TRANSLATION_INFO,
                        message =
                            "PartiQL `SUBSTRING(<value> FROM <start> FOR <length>)` was replaced by Spark " +
                                "`SUBSTRING(<value>, <start>, <length>)`. " +
                                "Scribe rejects literal starts less than 1 because Spark supports them with semantics " +
                                "that differ from PartiQL, and it rejects negative literal lengths. " +
                                "Non-literal start/length " +
                                "expressions are passed through unchanged, so Spark may still diverge from PartiQL if " +
                                "`<start>` evaluates less than 1 or `<length>` evaluates negative at runtime.",
                    ),
                )
                exprCall(id, listOf(value, start, lengthArg))
            }
        }
    }

    private fun checkSubStringArgStart(start: Expr) {
        if (start is ExprLit && start.lit.code() == Literal.INT_NUM && start.lit.bigDecimalValue() < BigDecimal.ONE) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    "Scribe rejects Spark substring with a literal start less than 1 because Spark accepts start " +
                        "values less than 1 with different semantics. Non-literal start/length expressions are " +
                        "passed through unchanged.",
                ),
            )
        }
    }

    private fun checkSubStringArglength(length: Expr) {
        if (length is ExprLit && length.lit.code() == Literal.INT_NUM && length.lit.bigDecimalValue() < BigDecimal.ZERO) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    "Spark substring with a negative literal length is unsupported. " +
                        "Scribe does not rewrite target-specific negative substring semantics.",
                ),
            )
        }
    }

    /**
     * Spark uses `\` as the default LIKE escape character; PartiQL has none. Without an `ESCAPE` clause, backslashes in
     * the pattern are escaped so they match literally.
     */
    override fun like(
        args: SqlArgs,
        escape: Boolean,
    ): Expr = if (escape) super.like(args, escape) else exprLike(args[0].expr, escapeLikePattern(args[1].expr), null, false)

    /**
     * PartiQL `split(<string>, <delimiter>) -> list<string>` matches the delimiter **literally**, but Spark's
     * `split(str, regex)` interprets its second argument as a Java regular expression. Passing the delimiter through
     * unchanged silently mis-splits whenever it holds a regex metacharacter, e.g. PartiQL `split(v, '.')` splits on a
     * literal dot while Spark `split(v, '.')` splits on *every* character.
     *
     * We restore literal semantics by quoting the delimiter:
     *  - String literals are escaped at transpile time, which keeps the emitted SQL readable, e.g. `split(v, '\\.')`.
     *  - A known empty string literal is rejected during transpilation, because Spark `split(str, '')` splits between
     *    characters while PartiQL returns the original string as a single-element list.
     *  - Any other expression (a column, a call, ...) is unknown until runtime, so we wrap it with Spark `concat` into
     *    a `\Q...\E` quoted region, mirroring Java's `Pattern.quote`.
     *  - Spark still diverges on the empty-delimiter edge case: PartiQL `split(<string>, '')` returns the original
     *    string as a single-element list, while Spark `split(str, '')` splits between characters. For non-literal
     *    delimiters we only report this mismatch; we do not rewrite it.
     *
     * Notes:
     *  > https://spark.apache.org/docs/latest/api/sql/index.html#split
     *  > https://docs.oracle.com/javase/8/docs/api/java/util/regex/Pattern.html#quote-java.lang.String-
     */
    override fun split(args: SqlArgs): Expr {
        val string = args[0].expr
        val delimiter = args[1].expr
        val id = Identifier.regular("SPLIT")
        return when {
            delimiter is ExprLit && delimiter.lit.code() == Literal.STRING -> {
                val delimiterValue = delimiter.lit.stringValue()
                if (delimiterValue.isEmpty()) {
                    listener.reportAndThrow(
                        ScribeProblem.simpleError(
                            ScribeProblem.UNSUPPORTED_OPERATION,
                            "Spark split with an empty string delimiter is unsupported because Spark splits " +
                                "between characters while PartiQL returns the original string as a single-element list.",
                        ),
                    )
                }
                listener.report(
                    ScribeProblem.simpleInfo(
                        code = ScribeProblem.TRANSLATION_INFO,
                        message =
                            "PartiQL `split(<string>, <delimiter>)` matches the delimiter literally whereas Spark " +
                                "`split(str, regex)` takes a regex; the non-empty delimiter literal was " +
                                "regex-escaped.",
                    ),
                )
                exprCall(id, listOf(string, exprLit(Literal.string(escapeRegex(delimiterValue)))))
            }
            else -> {
                listener.report(
                    ScribeProblem.simpleInfo(
                        code = ScribeProblem.TRANSLATION_INFO,
                        message =
                            "PartiQL `split(<string>, <delimiter>)` matches the delimiter literally whereas Spark " +
                                "`split(str, regex)` takes a regex; the non-literal delimiter was wrapped in a " +
                                "`\\Q...\\E` quoted region. If the delimiter evaluates to `''` at runtime, PartiQL " +
                                "returns the original string as a single-element list while Spark splits between " +
                                "characters.",
                    ),
                )
                exprCall(id, listOf(string, patternQuote(delimiter)))
            }
        }
    }

    /**
     * Escape the Java regex metacharacters in [delimiter] so that it matches literally.
     *
     * Each metacharacter is prefixed with a backslash, so `.` becomes `\.`. [SparkAstToSql] then doubles every
     * backslash when it prints the string literal, which yields the standard Spark idiom `split(v, '\\.')`.
     */
    private fun escapeRegex(delimiter: String): String =
        delimiter.flatMap { char ->
            when (char) {
                in REGEX_METACHARACTERS -> listOf('\\', char)
                else -> listOf(char)
            }
        }.joinToString("")

    /**
     * Wrap [delimiter] in a `\Q...\E` quoted region, equivalent to Java's `Pattern.quote`.
     *
     * Any `\E` already inside the delimiter would terminate the region early and expose the remainder to the regex
     * engine, so occurrences are closed and reopened (`\E\\E\Q`) exactly as `Pattern.quote` does. The
     * [replace][exprCall] runs in Spark, since the delimiter's value is not known at transpile time.
     */
    private fun patternQuote(delimiter: Expr): Expr {
        val sanitized =
            exprCall(
                function = Identifier.regular("REPLACE"),
                args =
                    listOf(
                        delimiter,
                        exprLit(Literal.string("\\E")),
                        exprLit(Literal.string("\\E\\\\E\\Q")),
                    ),
            )
        return exprCall(
            function = Identifier.regular("CONCAT"),
            args =
                listOf(
                    exprLit(Literal.string("\\Q")),
                    sanitized,
                    exprLit(Literal.string("\\E")),
                ),
        )
    }

    /**
     * PartiQL `map_get(map, key)` -> Spark `element_at(map, key)`
     */
    private fun mapGet(args: SqlArgs): Expr {
        val id = Identifier.regular("element_at")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `map_get` was replaced by Spark `element_at`",
            ),
        )
        return exprCall(id, listOf(args[0].expr, args[1].expr))
    }

    /**
     * PartiQL `cardinality(collection)` -> Spark `size(collection)`
     */
    private fun cardinalityFn(args: SqlArgs): Expr {
        val id = Identifier.regular("size")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `cardinality` was replaced by Spark `size`",
            ),
        )
        return exprCall(id, listOf(args[0].expr))
    }

    /**
     * PartiQL `exists(collection)` -> Spark `size(collection) > 0`
     */
    private fun existsFn(args: SqlArgs): Expr {
        existsSubquery(args)?.let { return it }
        val sizeId = Identifier.regular("size")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `exists` was replaced by Spark `size(...) > 0`",
            ),
        )
        val sizeCall = exprCall(sizeId, listOf(args[0].expr))
        return exprOperator(">", sizeCall, exprLit(Literal.intNum(0)))
    }

    override fun overlaps(args: SqlArgs): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.UNSUPPORTED_OPERATION,
                "Spark does not support OVERLAPS predicate.",
            ),
        )
    }

    private fun truncate(arg: Expr): Expr =
        exprCast(
            value = arg,
            asType = DataType.BIGINT(),
        )

    private fun diff(
        lhs: Expr,
        rhs: Expr,
    ) = exprOperator(
        symbol = "-",
        lhs = lhs,
        rhs = rhs,
    )

    private fun div(
        arg: Expr,
        divisor: Int,
    ) = exprOperator(
        symbol = "/",
        lhs = arg,
        rhs = exprLit(Literal.intNum(divisor)),
    )

    private fun unixTimestamp(arg: Expr) =
        exprCall(
            function = Identifier.regular("unix_timestamp"),
            args = listOf(arg),
        )

    /**
     * PartiQL `<value> IN <array>` (array membership) -> Spark `array_contains(<array>, <value>)`.
     *
     * Spark's `IN` only accepts a value list or subquery on the right, so membership against a runtime array value
     * (e.g. a column) must use the `array_contains` function instead. Literal in-lists and subqueries keep the base
     * `IN` rendering via [super].
     *
     * https://spark.apache.org/docs/latest/api/sql/index.html#array_contains
     */
    override fun inCollection(args: SqlArgs): Expr {
        val (value, collection) = inCollectionArrayOperands(args) ?: return super.inCollection(args)
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `<value> IN <array>` was replaced by Spark `array_contains(<array>, <value>)`",
            ),
        )
        // `array_contains` is already NULL-aware, except that a NULL value against an empty array gives NULL where
        // PartiQL gives false, so check for an empty array first.
        val empty = exprOperator("=", exprCall(Identifier.regular("size"), listOf(collection)), exprLit(Literal.intNum(0L)))
        return exprCase(
            null,
            listOf(exprCaseBranch(empty, exprLit(Literal.bool(false)))),
            exprCall(Identifier.regular("array_contains"), listOf(collection, value)),
        )
    }

    /**
     * Spark 3.5's JSON string functions, which Spark 4.0 also has. Spark has no JSON
     * type, so a value of type JSON is its JSON text, and `JSON(text)` is the text itself (it isn't checked). The path
     * is in Spark's JSONPath syntax (`$.a['b c'][0]`). `get_json_object` gives NULL for text that isn't JSON, as
     * PartiQL does. Known differences from PartiQL, which Spark's string functions can't tell apart:
     * - `JSON_VALUE` of an object or an array gives its JSON text, not NULL.
     * - `JSON_QUERY` of a string gives the string without its quotes, and of an SQL/JSON null gives NULL.
     * - `JSON_VALUE` reads a string that looks like a number or a boolean, such as `"1"`, as one; a boolean to a number
     *   is NULL.
     * - `JSON_EXISTS` of a member that holds an SQL/JSON null is false.
     * - Spark doesn't unwrap arrays in a path, which PartiQL's lax mode does.
     */
    internal override fun json(call: JsonCall): Expr =
        when (call) {
            is JsonCall.Parse -> call.text.expr
            is JsonCall.Value -> {
                val text = fn("get_json_object", call.input.expr, str(sparkPath(call.path)))
                when (call.returning.code()) {
                    PType.STRING -> text
                    // PartiQL's CAST to an integer rounds half to even, as bround does
                    in INTEGER_TYPES ->
                        tryCast(
                            fn("bround", tryCast(text, DataType.DECIMAL(38, 9)), exprLit(Literal.intNum(0))),
                            call.returningType,
                        )
                    PType.BOOL -> textToBoolean(text, "lower", DataType.DOUBLE_PRECISION())
                    else -> tryCast(text, call.returningType)
                }
            }
            is JsonCall.Query -> {
                val item = fn("get_json_object", call.input.expr, str(sparkPath(call.path)))
                if (call.wrapper) caseWhen(isNull(item), nullLit(), concat(str("["), item, str("]"))) else item
            }
            is JsonCall.Exists -> {
                val item = fn("get_json_object", call.input.expr, str(sparkPath(call.path)))
                caseWhen(isNull(call.input.expr), nullLit(), isNotNull(item))
            }
        }

    /**
     * The path in Spark's JSONPath syntax. A member name with a space or another character JSONPath doesn't need
     * quoted is written after the dot (`$.a b`), as Spark reads it; a quoted name (`['a']`) would need a `'` in the
     * string literal, which Spark's SQL reads differently from PartiQL.
     */
    private fun sparkPath(path: JsonPath): String =
        "$" +
            path.steps.joinToString("") {
                when (it) {
                    is JsonStep.Member ->
                        when {
                            it.name.isNotEmpty() && it.name.none { c -> c in SPARK_PATH_SPECIAL } -> ".${it.name}"
                            else ->
                                listener.reportAndThrow(
                                    ScribeProblem.simpleError(
                                        ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                                        "A JSON path member name that is empty or has one of " +
                                            "${SPARK_PATH_SPECIAL.joinToString(" ")} is not supported for Spark",
                                    ),
                                )
                        }
                    is JsonStep.Index -> "[${it.index}]"
                }
            }
}
