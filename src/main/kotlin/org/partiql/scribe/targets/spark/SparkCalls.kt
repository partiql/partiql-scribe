package org.partiql.scribe.targets.spark

import org.partiql.ast.Ast.exprAnd
import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprCase
import org.partiql.ast.Ast.exprCaseBranch
import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprCoalesce
import org.partiql.ast.Ast.exprInCollection
import org.partiql.ast.Ast.exprLike
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprOperator
import org.partiql.ast.Ast.exprOr
import org.partiql.ast.Ast.exprRowValue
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
import org.partiql.scribe.sql.utils.JsonSql.INTEGER_TYPES
import org.partiql.scribe.sql.utils.JsonSql.bool
import org.partiql.scribe.sql.utils.JsonSql.caseWhen
import org.partiql.scribe.sql.utils.JsonSql.concat
import org.partiql.scribe.sql.utils.JsonSql.eq
import org.partiql.scribe.sql.utils.JsonSql.fn
import org.partiql.scribe.sql.utils.JsonSql.isNotNull
import org.partiql.scribe.sql.utils.JsonSql.isNull
import org.partiql.scribe.sql.utils.JsonSql.ne
import org.partiql.scribe.sql.utils.JsonSql.str
import org.partiql.scribe.sql.utils.JsonSql.tryCast
import org.partiql.scribe.sql.utils.escapeLikePattern
import org.partiql.scribe.targets.spark.SparkJson.bind
import org.partiql.scribe.targets.spark.SparkJson.item
import org.partiql.scribe.targets.spark.SparkJson.wrap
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

        /** The raise_error message of `JSON(text)` for text that isn't JSON. */
        private const val INVALID_JSON_TEXT = "The text of JSON(...) is not JSON text"

        /** The JSON text of an SQL/JSON null. */
        private const val JSON_NULL = "null"

        /** The first characters of an item's JSON text that `JSON_VALUE` gives NULL for: an object, an array, `null`. */
        private val NOT_SCALAR_STARTS = listOf("{", "[", "n")

        /** The largest precision of a Spark DECIMAL. */
        private const val DECIMAL_MAX_PRECISION = 38

        /**
         * The scale `JSON_VALUE ... RETURNING` an integer reads a number at before it rounds. It is the largest scale
         * at which DECIMAL(38, scale) still holds every BIGINT (19 digits), and more than the 17 significant digits of
         * the DOUBLE Spark reads a JSON number with a fraction as, so only a string with more fractional digits rounds
         * twice.
         */
        private const val INTEGER_ROUNDING_SCALE = 19

        private const val LENIENT_PARSE_INFO =
            "JSON(...) was translated to a check with Spark's json_array_length, which also accepts single-quoted " +
                "strings and unescaped control characters"

        private const val NUMBER_INFO =
            "Spark reads a JSON number with a fraction or an exponent as a DOUBLE, so one with more than 17 " +
                "significant digits is rounded, and it is written as Spark writes a DOUBLE"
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
     * Spark's JSON string functions, checked on Spark 3.5; [SparkJson] has the builders. Spark has no JSON
     * type, so a value of type JSON is its JSON text. Each operator reads the item at its path with [SparkJson.item],
     * which keeps a string's quotes, so the item's type is known from its first character, and writes its input once
     * with [SparkJson.bind]. `JSON(text)` checks the text and raises an error for text that isn't JSON. Known
     * differences from PartiQL:
     * - Lax mode isn't applied: a member step on an array, or an index step on a value that isn't an array, finds no
     *   item.
     * - A JSON number with a fraction or an exponent is a DOUBLE: one with more than 17 significant digits is rounded,
     *   and its text is Spark's (`1.10` is `1.1`, `1e3` is `1000.0`).
     * - Spark's parser accepts single-quoted strings and unescaped control characters.
     * - `JSON_VALUE ... RETURNING` a number reads a string with Spark's `CAST`, which doesn't read every form PartiQL
     *   does, such as `"0x10"`.
     * - `JSON_VALUE ... RETURNING` an integer rounds half to even from the number at [INTEGER_ROUNDING_SCALE]
     *   fractional digits, so a string with more digits than that can round differently.
     */
    internal override fun json(call: JsonCall): Expr =
        when (call) {
            is JsonCall.Parse -> {
                listener.report(ScribeProblem.simpleInfo(ScribeProblem.TRANSLATION_INFO, LENIENT_PARSE_INFO))
                bind(call.text.expr) { text ->
                    exprCase(
                        null,
                        listOf(
                            exprCaseBranch(exprOr(isNull(text), isJsonText(text)), text),
                        ),
                        fn("raise_error", str(INVALID_JSON_TEXT)),
                    )
                }
            }
            is JsonCall.Value -> {
                reportJsonInfo("JSON_VALUE", call.path, numbers = call.returning.code() != PType.BOOL)
                bind(item(jsonInput(call.input), sparkPath(call.path.steps))) { item -> jsonValue(item, call) }
            }
            is JsonCall.Query -> {
                reportJsonInfo("JSON_QUERY", call.path, numbers = true)
                val query = jsonQuery(jsonInput(call.input), call.path.steps)
                if (call.wrapper) concat(str("["), query, str("]")) else query
            }
            is JsonCall.Exists -> {
                reportJsonInfo("JSON_EXISTS", call.path, numbers = false)
                // false for a string that isn't one JSON value (FALSE ON ERROR), NULL for a NULL input
                bind(call.input.expr) { input ->
                    val exists = caseWhen(isNotNull(input), jsonExists(input, call.path.steps))
                    if (call.input.type.code() == PType.JSON) {
                        exists
                    } else {
                        caseWhen(
                            isJsonText(input),
                            exists,
                            caseWhen(isNotNull(input), bool(false)),
                        )
                    }
                }
            }
        }

    /**
     * [input] as the operators read it: a value of type JSON as it is, since `JSON(...)` checked it, and a string only
     * when it is one JSON value ([isJsonText]). Wrapping text such as `{"b":1}, {"a":2}` or `{"a":1}]x` in `[...]`
     * would otherwise read it as an array of values, where PartiQL's input isn't JSON text.
     */
    private fun jsonInput(input: SqlArg): Expr =
        if (input.type.code() == PType.JSON) input.expr else bind(input.expr) { text -> caseWhen(isJsonText(text), text) }

    /**
     * True when [text] is one JSON value: `'[' || text || ']'` is an array of one element and `'[' || text || ',0]'`
     * one of two. Text that closes the array early, such as `1] x`, gives both arrays the same length.
     */
    private fun isJsonText(text: Expr): Expr =
        exprAnd(
            eq(fn("json_array_length", wrap(text)), exprLit(Literal.intNum(1))),
            eq(fn("json_array_length", concat(str("["), text, str(",0]"))), exprLit(Literal.intNum(2))),
        )

    /**
     * `JSON_VALUE` of [item], the item's JSON text. The text of a scalar is `get_json_object(item, '$')`: a string
     * without its quotes and escapes, and a number or a boolean as it is. An object, an array and `null` give NULL.
     */
    private fun jsonValue(
        item: Expr,
        call: JsonCall.Value,
    ): Expr {
        val text = fn("get_json_object", item, str("$"))
        // PartiQL's CAST of a boolean to a number gives 1 or 0. An object, an array or null doesn't cast to a number.
        val number =
            exprCase(
                item,
                listOf(exprCaseBranch(str("true"), str("1")), exprCaseBranch(str("false"), str("0"))),
                text,
            )
        val type = call.returningType
        return when (call.returning.code()) {
            PType.STRING, PType.VARCHAR, PType.CHAR -> {
                val first = fn("left", item, exprLit(Literal.intNum(1)))
                val scalar = caseWhen(exprInCollection(first, exprRowValue(NOT_SCALAR_STARTS.map(::str)), not = true), text)
                // PartiQL's CAST to VARCHAR(n) cuts the string to n characters and to CHAR(n) also pads it with spaces;
                // Spark's CAST to either is a plain STRING.
                val length = type.length
                when {
                    length == null -> scalar
                    call.returning.code() == PType.CHAR -> fn("rpad", scalar, exprLit(Literal.intNum(length)), str(" "))
                    else -> fn("left", scalar, exprLit(Literal.intNum(length)))
                }
            }
            // A string is true or false in any case and with spaces around it; a number is true unless it is 0. The
            // ELSE branch casts the quoted item, so a string that reads as a number, such as "1", is NULL.
            PType.BOOL ->
                exprCase(
                    fn("lower", fn("trim", text)),
                    listOf(exprCaseBranch(str("true"), bool(true)), exprCaseBranch(str("false"), bool(false))),
                    ne(tryCast(item, DataType.DOUBLE_PRECISION()), exprLit(Literal.intNum(0))),
                )
            // PartiQL's CAST to an integer rounds half to even, as bround does.
            in INTEGER_TYPES ->
                tryCast(
                    fn(
                        "bround",
                        tryCast(number, DataType.DECIMAL(DECIMAL_MAX_PRECISION, INTEGER_ROUNDING_SCALE)),
                        exprLit(Literal.intNum(0)),
                    ),
                    type,
                )
            else -> tryCast(number, type)
        }
    }

    /**
     * `JSON_QUERY` of [input] at [steps]: the item's JSON text. [SparkJson.item] gives NULL for a member that holds
     * an SQL/JSON null, so a path that ends in a member step checks the parent's keys:
     * `CASE WHEN array_contains(json_object_keys(parent), 'name') THEN coalesce(member, 'null') END`.
     */
    private fun jsonQuery(
        input: Expr,
        steps: List<JsonStep>,
    ): Expr {
        val last = steps.lastOrNull() as? JsonStep.Member ?: return item(input, sparkPath(steps))
        return bind(item(input, sparkPath(steps.dropLast(1)))) { parent ->
            caseWhen(
                hasMember(parent, last.name),
                exprCoalesce(listOf(item(parent, sparkPath(listOf(last))), str(JSON_NULL))),
            )
        }
    }

    /**
     * `JSON_EXISTS` of [input], which isn't NULL, at [steps]. A path that ends in a member step checks the parent's
     * keys, because [SparkJson.item] gives NULL for a member that holds an SQL/JSON null.
     */
    private fun jsonExists(
        input: Expr,
        steps: List<JsonStep>,
    ): Expr {
        val last = steps.lastOrNull() as? JsonStep.Member ?: return isNotNull(item(input, sparkPath(steps)))
        return exprCoalesce(listOf(hasMember(item(input, sparkPath(steps.dropLast(1))), last.name), bool(false)))
    }

    /** `array_contains(json_object_keys(json), name)`: NULL when [json] isn't an object. */
    private fun hasMember(
        json: Expr,
        name: String,
    ): Expr = fn("array_contains", fn("json_object_keys", json), str(name))

    /** Reports where [operator] can give a different result than PartiQL when the query runs. */
    private fun reportJsonInfo(
        operator: String,
        path: JsonPath,
        numbers: Boolean,
    ) {
        if (path.steps.isNotEmpty()) {
            listener.report(
                ScribeProblem.simpleInfo(
                    ScribeProblem.TRANSLATION_INFO,
                    "$operator path '${path.toSqlJson()}' was translated to Spark's get_json_object, which doesn't apply " +
                        "lax mode: a member step on an array, or an index step on a value that isn't an array, finds no item",
                ),
            )
        }
        if (numbers) listener.report(ScribeProblem.simpleInfo(ScribeProblem.TRANSLATION_INFO, "$operator: $NUMBER_INFO"))
    }

    /**
     * The path in Spark's JSONPath syntax, after the `$`. Spark reads `.name` up to the next `.` or `[`, and
     * `['name']` up to the next `'`, with no escapes, and skips whitespace before a name. So a member name is written
     * `.name` when it can be, `['name']` when it has a `.` or a `[` or starts with `*`, and is an error when it is
     * empty, starts with whitespace, is `*`, or needs `['name']` but has a `'`.
     */
    private fun sparkPath(steps: List<JsonStep>): String =
        steps.joinToString("") {
            when (it) {
                is JsonStep.Member -> {
                    val name = it.name
                    when {
                        name.isEmpty() || name[0].isWhitespace() || name == "*" -> unsupportedMemberName()
                        name.none { c -> c == '.' || c == '[' } && name[0] != '*' -> ".$name"
                        '\'' !in name -> "['$name']"
                        else -> unsupportedMemberName()
                    }
                }
                is JsonStep.Index -> "[${it.index}]"
            }
        }

    private fun unsupportedMemberName(): Nothing =
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                "A JSON path member name that is empty, starts with whitespace, is a star, or has a quote together " +
                    "with a dot or a bracket is not supported for Spark",
            ),
        )
}
