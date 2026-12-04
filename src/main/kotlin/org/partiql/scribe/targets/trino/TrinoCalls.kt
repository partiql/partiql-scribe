package org.partiql.scribe.targets.trino

import org.partiql.ast.Ast.exprArray
import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprCase
import org.partiql.ast.Ast.exprCaseBranch
import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprJsonExists
import org.partiql.ast.Ast.exprJsonQuery
import org.partiql.ast.Ast.exprJsonValue
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprOperator
import org.partiql.ast.DataType
import org.partiql.ast.DatetimeField
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprArray
import org.partiql.ast.expr.ExprLit
import org.partiql.ast.expr.JsonWrapper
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
import org.partiql.scribe.sql.utils.JsonSql.INTEGER_TYPES
import org.partiql.scribe.sql.utils.JsonSql.caseWhen
import org.partiql.scribe.sql.utils.JsonSql.eq
import org.partiql.scribe.sql.utils.JsonSql.fn
import org.partiql.scribe.sql.utils.JsonSql.isNotNull
import org.partiql.scribe.sql.utils.JsonSql.tryCast
import org.partiql.scribe.sql.utils.unquotedStringExpr
import org.partiql.spi.types.IntervalCode
import org.partiql.spi.types.PType
import java.math.BigDecimal

public open class TrinoCalls(context: ScribeContext) : SqlCalls(context) {
    private val listener = context.getProblemListener()

    override val rules: Map<String, SqlCallFn> =
        super.rules.toMutableMap().apply {
            this["utcnow"] = ::utcnow
            this.remove("bitwise_and")
            this["cast_row"] = ::castrow
            this["transform"] = ::transform
            this["map_contains_key"] = ::mapContainsKey
            this["map_get"] = ::mapGet
            this["size"] = ::sizeFn
            this["cardinality"] = ::cardinalityFn
            this["exists"] = ::existsFn
        }

    /**
     * Trino does not support the SQL `SUBSTRING(<value> FROM <start> FOR <length>)` special form. Instead it uses the
     * comma-argument function form `substring(<value>, <start>[, <length>])` (1-based).
     *
     * Trino diverges from PartiQL on start/length values. In particular, Trino accepts start values less than 1 with
     * semantics that differ from PartiQL's SQL-standard "start before the beginning" behavior. We reject literal
     * `start < 1` and literal `length < 0` during transpilation. For any non-literal expression, we preserve Trino's
     * native `substring` call and report the potential semantic mismatch instead of rewriting it.
     *
     * https://trino.io/docs/current/functions/string.html#substring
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
                            "PartiQL `SUBSTRING(<value> FROM <start>)` was replaced by Trino " +
                                "`substring(<value>, <start>)` because Trino does not support the FROM ... FOR syntax. " +
                                "Scribe rejects literal starts less than 1 because Trino supports them with " +
                                "semantics that differ from PartiQL. Non-literal start expressions are passed " +
                                "through unchanged, so Trino may still diverge from PartiQL if `<start>` evaluates " +
                                "less than 1 at runtime.",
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
                            "PartiQL `SUBSTRING(<value> FROM <start> FOR <length>)` was replaced by Trino " +
                                "`substring(<value>, <start>, <length>)` because Trino does not support the FROM ... FOR syntax. " +
                                "Scribe rejects literal starts less than 1 because Trino supports them with " +
                                "semantics that differ from PartiQL, and it rejects negative literal lengths. " +
                                "Non-literal start/length expressions are passed through unchanged, so Trino may " +
                                "still diverge from PartiQL if `<start>` evaluates less than 1 or `<length>` " +
                                "evaluates negative at runtime.",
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
                    "Scribe rejects Trino substring with a literal start less than 1 because Trino accepts start " +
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
                    "Trino substring with a negative literal length is unsupported. " +
                        "Scribe does not rewrite target-specific negative substring semantics.",
                ),
            )
        }
    }

    /**
     * Trino does not have `char_length`; use `length` instead.
     *
     * https://trino.io/docs/current/functions/string.html#length
     */
    override fun charLength(args: SqlArgs): Expr {
        val id = Identifier.regular("length")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `char_length` was replaced by Trino `length`",
            ),
        )
        return exprCall(id, listOf(args[0].expr))
    }

    /**
     * Trino rejects an empty string delimiter, while PartiQL returns the original string as a single-element list.
     * Scribe cannot know whether a non-literal delimiter expression evaluates to `''` at runtime, so it always
     * reports this edge case.
     */
    override fun split(args: SqlArgs): Expr {
        val string = args[0].expr
        val delimiter = args[1].expr
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message =
                    "PartiQL `split(<string>, <delimiter>)` was kept as Trino `split(string, delimiter)`. " +
                        "If the delimiter is `''` or evaluates to `''` at runtime, PartiQL returns the original " +
                        "string as a single-element list, but Trino fails with `INVALID_FUNCTION_ARGUMENT`.",
            ),
        )
        return exprCall(Identifier.regular("SPLIT"), listOf(string, delimiter))
    }

    /**
     * https://trino.io/docs/current/functions/datetime.html#date_add
     */
    override fun dateAdd(
        part: DatetimeField,
        args: SqlArgs,
    ): Expr {
        val call = Identifier.regular("date_add")
        listener.report(
            ScribeProblem.simpleInfo(
                ScribeProblem.TRANSLATION_INFO,
                "PartiQL's `date_add` has been modified for translation to Trino. Converted first argument " +
                    "of `date_add` from an unquoted keyword to a string literal (${part.name()} -> " +
                    "'${part.name().lowercase()}').",
            ),
        )
        val arg0 = exprLit(Literal.string(part.name().lowercase()))
        val arg1 = args[0].expr
        val arg2 = args[1].expr
        return exprCall(call, listOf(arg0, arg1, arg2))
    }

    /**
     * https://trino.io/docs/current/functions/datetime.html#date_diff
     */
    override fun dateDiff(
        part: DatetimeField,
        args: SqlArgs,
    ): Expr {
        val call = Identifier.regular("date_diff")
        listener.report(
            ScribeProblem.simpleInfo(
                ScribeProblem.TRANSLATION_INFO,
                "PartiQL's `date_diff` has been modified for translation to Trino. Converted first argument " +
                    "of `date_add` from an unquoted keyword to a string literal (${part.name()} -> " +
                    "'${part.name().lowercase()}').",
            ),
        )
        val arg0 = exprLit(Literal.string(part.name().lowercase()))
        val arg1 = args[0].expr
        val arg2 = args[1].expr
        return exprCall(call, listOf(arg0, arg1, arg2))
    }

    /**
     * https://trino.io/docs/current/functions/datetime.html#current_timestamp
     * https://trino.io/docs/current/functions/datetime.html#at_timezone
     *
     * at_timezone(current_timestamp, 'UTC')
     */
    private fun utcnow(args: SqlArgs): Expr {
        val call = Identifier.regular("at_timezone")
        listener.report(
            ScribeProblem.simpleInfo(
                ScribeProblem.TRANSLATION_INFO,
                "PartiQL `utcnow()` was replaced by Trino `at_timezone(current_timestamp, 'UTC')`",
            ),
        )
        val arg0 = unquotedStringExpr("current_timestamp")
        val arg1 = exprLit(Literal.string("UTC"))
        return exprCall(call, listOf(arg0, arg1))
    }

    // Trino gives names to ROW fields by a call to `CAST`. See docs: https://trino.io/docs/current/language/types.html?highlight=row#row.
    // Here, we model this ROW cast as a custom type cast with the row field names encoded in the custom type string.
    //
    // CAST(ROW(<values list>) AS <custom type with ROW field names>)
    private fun castrow(args: SqlArgs): Expr {
        val castValue = args.first().expr as ExprArray
        val rowCall =
            exprCall(
                Identifier.regular("ROW"),
                castValue.values,
            )
        val asType = ((args.last().expr as ExprLit).lit).stringValue()
        // The type text is printed as-is by [TrinoAstToSql.visitDataType]; its field names are already delimited.
        val customType = DataType.USER_DEFINED(Identifier.regular(MARKER_ROW_TYPE + asType))
        return exprCast(rowCall, customType)
    }

    // transform(<array>, <func>) where func transforms each array element w/ syntax elem -> <result value>
    // docs: https://trino.io/docs/current/functions/array.html#transform
    // This function is used for transpilation of `EXCLUDE` collection wildcards. It is similar to a functional map but
    // uses some special syntax (same as Spark's `transform` function).
    // e.g. SELECT transform(array(1, 2, 3), x -> x + 1) outputs [2, 3, 4]
    // encode as `transform(<arrayExpr>, <elementVar>, <elementExpr>)`
    // which gets translated to `transform(<arrayExpr>, <elementVar> -> <elementExpr>)` in RexConverter
    private fun transform(sqlArgs: List<SqlArg>): Expr {
        val fnName = Identifier.regular("transform")
        val arrayExpr = sqlArgs[0].expr
        val elementVar = sqlArgs[1].expr
        val elementExpr = sqlArgs[2].expr
        return exprCall(fnName, listOf(arrayExpr, elementVar, elementExpr))
    }

    /**
     * Returns true if and only if [type] is a day-time interval that contains any time fields.
     */
    private fun isIntervalTime(type: PType): Boolean {
        if (type.code() != PType.INTERVAL_DT) {
            return false
        }
        return type.intervalCode != IntervalCode.DAY
    }

    override fun plusFn(args: SqlArgs): Expr {
        val lhsType = args[0].type
        val rhsType = args[1].type
        if (lhsType.code() == PType.DATE && isIntervalTime(rhsType)) {
            listener.report(
                ScribeProblem.simpleInfo(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    "Trino does not support arithmetic between dates and intervals with time fields.",
                ),
            )
        } else if (isIntervalTime(lhsType) && rhsType.code() == PType.DATE) {
            listener.report(
                ScribeProblem.simpleInfo(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    "Trino does not support arithmetic between dates and intervals with time fields.",
                ),
            )
        }
        return super.plusFn(args)
    }

    override fun minusFn(args: SqlArgs): Expr {
        val lhsType = args[0].type
        val rhsType = args[1].type
        if (lhsType.code() == PType.DATE && isIntervalTime(rhsType)) {
            listener.report(
                ScribeProblem.simpleInfo(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    "Trino does not support arithmetic between dates and intervals with time fields.",
                ),
            )
        } else if (isIntervalTime(lhsType) && rhsType.code() == PType.DATE) {
            listener.report(
                ScribeProblem.simpleInfo(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    "Trino does not support arithmetic between dates and intervals with time fields.",
                ),
            )
        }
        return super.minusFn(args)
    }

    /**
     * PartiQL `map_contains_key(map, key)` -> Trino `contains(map_keys(map), key)`
     */
    private fun mapContainsKey(args: SqlArgs): Expr {
        val containsId = Identifier.regular("contains")
        val mapKeysId = Identifier.regular("map_keys")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `map_contains_key` was replaced by Trino `contains(map_keys(...), ...)`",
            ),
        )
        val mapExpr = args[0].expr
        val keyExpr = args[1].expr
        val mapKeysCall = exprCall(mapKeysId, listOf(mapExpr))
        return exprCall(containsId, listOf(mapKeysCall, keyExpr))
    }

    /**
     * PartiQL `map_get(map, key)` -> Trino `element_at(map, key)`
     */
    private fun mapGet(args: SqlArgs): Expr {
        val id = Identifier.regular("element_at")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `map_get` was replaced by Trino `element_at`",
            ),
        )
        return exprCall(id, listOf(args[0].expr, args[1].expr))
    }

    /**
     * PartiQL `size(collection)` -> Trino `cardinality(collection)`
     */
    private fun sizeFn(args: SqlArgs): Expr {
        val id = Identifier.regular("cardinality")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `size` was replaced by Trino `cardinality`",
            ),
        )
        return exprCall(id, listOf(args[0].expr))
    }

    /**
     * PartiQL `cardinality(collection)` -> Trino `cardinality(collection)` (native)
     */
    private fun cardinalityFn(args: SqlArgs): Expr {
        val id = Identifier.regular("cardinality")
        return exprCall(id, listOf(args[0].expr))
    }

    /**
     * PartiQL `exists(collection)` -> Trino `cardinality(collection) > 0`
     */
    private fun existsFn(args: SqlArgs): Expr {
        existsSubquery(args)?.let { return it }
        val cardId = Identifier.regular("cardinality")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `exists` was replaced by Trino `cardinality(...) > 0`",
            ),
        )
        val cardCall = exprCall(cardId, listOf(args[0].expr))
        return exprOperator(">", cardCall, exprLit(Literal.intNum(0)))
    }

    override fun overlaps(args: SqlArgs): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.UNSUPPORTED_OPERATION,
                "Trino does not support OVERLAPS predicate",
            ),
        )
    }

    /**
     * PartiQL `<value> IN <array>` (array membership) -> Trino `contains(<array>, <value>)`.
     *
     * Trino's `IN` only accepts a value list or subquery on the right, so membership against a runtime array value
     * (e.g. a column) must use the `contains` array function instead. Literal in-lists and subqueries keep the base
     * `IN` rendering via [super].
     *
     * https://trino.io/docs/current/functions/array.html#contains
     */
    override fun inCollection(args: SqlArgs): Expr {
        val (value, collection) = inCollectionArrayOperands(args) ?: return super.inCollection(args)
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `<value> IN <array>` was replaced by Trino `contains(<array>, <value>)`",
            ),
        )
        // `contains` is already NULL-aware, except that a NULL value against an empty array gives NULL where
        // PartiQL gives false, so check for an empty array first.
        val empty = exprOperator("=", exprCall(Identifier.regular("cardinality"), listOf(collection)), exprLit(Literal.intNum(0L)))
        return exprCase(
            null,
            listOf(exprCaseBranch(empty, exprLit(Literal.bool(false)))),
            exprCall(Identifier.regular("contains"), listOf(collection, value)),
        )
    }

    internal companion object {
        /**
         * Prefix of a user-defined type name whose remaining text is a Trino `ROW(...)` type built by [castrow].
         */
        internal const val MARKER_ROW_TYPE = "${org.partiql.scribe.SCRIBE_MARKER_FN_PREFIX}ROW_TYPE:"

        /** Trino's largest DECIMAL precision. */
        private const val NUMBER_PRECISION = 38

        /** The digits after the point in [NUMBER_TYPE]. */
        private const val NUMBER_SCALE = 19

        /**
         * The type `JSON_VALUE` reads a number as before it is rounded to an integer type: its 19 digits before the point
         * hold every BIGINT.
         */
        private val NUMBER_TYPE = DataType.DECIMAL(NUMBER_PRECISION, NUMBER_SCALE)

        /** Reported for `JSON_VALUE` and `JSON_QUERY`, which read JSON numbers. */
        private const val NUMBER_INFO =
            "Amazon Athena engine 3 reads a JSON number with a fraction or an exponent as a DOUBLE, so one with more " +
                "than 17 significant digits is rounded, and it is written as a DOUBLE (1.10 is 1.1); Trino 484 keeps it exact"

        /** The lambda variable in [jsonInput]. */
        private const val TEXT_VAR = "___json_text___"

        /** The lambda variable in [roundHalfEven]. */
        private const val ROUND_VAR = "___json_number___"

        /** The fraction of a number halfway between two integers. */
        private val HALF = BigDecimal("0.5")
    }

    /**
     * Trino has SQL:2023's `json_value`, `json_query` and `json_exists`, with lax mode, so they are written as PartiQL
     * writes them, with these changes:
     *
     * - `JSON(text)` is `json_parse(text)`, which also rejects text that isn't JSON.
     * - A value of type JSON is a Trino `json`, so `JSON_QUERY` with an input of type JSON, whose result has type JSON,
     *   is `json_parse(json_query(...))`: Trino's `json_query` returns `varchar`.
     * - An input of type JSON is passed as its JSON text, `json_format(input)` ([jsonInput]). Trino 484 accepts a `json`
     *   input, but Athena engine 3 rejects it ("Cannot read input of type json as JSON").
     * - The path is written as Trino's path lexer reads it ([trinoPath]).
     * - `JSON_VALUE ... RETURNING` an integer type rounds half to even, as PartiQL's `CAST` does ([roundHalfEven]).
     * - `JSON_VALUE ... RETURNING CHAR(n)` or `VARCHAR(n)` casts the item's text to the type, which truncates it as
     *   PartiQL does. Trino's own `RETURNING CHAR(n)` gives NULL for a number or a boolean, and its `RETURNING VARCHAR(n)`
     *   gives NULL for a number or a boolean longer than `n`.
     *
     * These results still differ from PartiQL:
     *
     * - `JSON_VALUE ... RETURNING` an integer type reads a string item as Trino's `CAST` to `DECIMAL` does. A string with
     *   spaces around the number, such as `" 12 "`, is NULL where PartiQL gives 12, `".5"` is 0 where PartiQL gives
     *   NULL, and `"0x10"` is NULL where PartiQL gives 16.
     * - `JSON_VALUE ... RETURNING` an integer type rounds a number to [NUMBER_SCALE] digits after the point first, so a
     *   number with more digits that is within 5E-20 of a tie can round the other way.
     * - `JSON_VALUE ... RETURNING REAL` of a number past REAL's range is Infinity where PartiQL gives NULL.
     * - A number written with an exponent, such as `1e3`, gives other text: `JSON_VALUE` gives `1.0E3` where PartiQL
     *   gives `1000.0`, and `JSON_QUERY` gives `1000.0` where PartiQL gives `1.0E3`.
     * - `FROM` over a value of type JSON that isn't an array fails the query (`Cannot cast to array(json)`), as PartiQL
     *   does in strict mode. In permissive mode PartiQL gives one row with the value.
     * - Amazon Athena engine 3 reads a JSON number with a fraction or an exponent as a DOUBLE ([NUMBER_INFO]), so
     *   `JSON_VALUE` gives `1.1` for `1.10`, and a number with more than 17 significant digits is rounded, also for
     *   `RETURNING DECIMAL(p, s)` and in `JSON_QUERY`. Trino 484 keeps the number exact.
     * - A member step on a key that an object repeats finds no item on Trino 484, so `JSON_VALUE` and `JSON_QUERY` give
     *   NULL, where PartiQL reads the first member. Amazon Athena engine 3 keeps only the last member with a repeated
     *   key when it parses JSON, so it reads the last, and `JSON(text)` drops the others.
     * - On Amazon Athena engine 3, `JSON_VALUE ... RETURNING` an integer type on an element of `FROM` over a value of
     *   type JSON fails with an internal error: Athena can't apply `round` to a `DECIMAL` `json_value` result read from
     *   `UNNEST` (https://github.com/partiql/partiql-scribe/issues/273).
     */
    @Suppress("DEPRECATION")
    internal override fun json(call: JsonCall): Expr =
        when (call) {
            is JsonCall.Parse -> fn("json_parse", call.text.expr)
            is JsonCall.Value -> {
                if (call.returning.code() != PType.BOOL) reportNumberInfo("JSON_VALUE")
                jsonValue(call)
            }
            is JsonCall.Query -> {
                reportNumberInfo("JSON_QUERY")
                val query =
                    exprJsonQuery(
                        jsonInput(call.input),
                        trinoPath(call.path),
                        wrapper = if (call.wrapper) JsonWrapper.UNCONDITIONAL() else null,
                    )
                if (call.returnsJson) fn("json_parse", query) else query
            }
            is JsonCall.Exists -> jsonExists(call)
        }

    private fun reportNumberInfo(operator: String) =
        listener.report(ScribeProblem.simpleInfo(ScribeProblem.TRANSLATION_INFO, "$operator: $NUMBER_INFO"))

    /**
     * `JSON_EXISTS` is false for a string that isn't one JSON value (`FALSE ON ERROR`) and NULL for a NULL input, so
     * the string is checked in the lambda rather than through [jsonInput], which would make it NULL.
     */
    private fun jsonExists(call: JsonCall.Exists): Expr {
        val path = trinoPath(call.path)
        if (call.input.type.code() == PType.JSON) return exprJsonExists(fn("json_format", call.input.expr), path)
        val text = unquotedStringExpr(TEXT_VAR)
        val exists =
            exprCase(
                null,
                listOf(
                    exprCaseBranch(isNotNull(fn("TRY", fn("json_parse", text))), exprJsonExists(text, path)),
                    exprCaseBranch(isNotNull(text), exprLit(Literal.bool(false))),
                ),
                null,
            )
        return fn("element_at", fn("transform", exprArray(listOf(call.input.expr)), text, exists), exprLit(Literal.intNum(1)))
    }

    /**
     * [input] as the operators read it: a value of type JSON as its JSON text, and a string only when it is one JSON
     * value, `element_at(transform(ARRAY[s], t -> CASE WHEN TRY(json_parse(t)) IS NOT NULL THEN t END), 1)`.
     * Amazon Athena engine 3's operators read the first JSON value of text such as `{"a":1}, 5` and ignore the rest,
     * where PartiQL's input isn't JSON text; its `json_parse` rejects such text. The lambda writes the string once.
     */
    private fun jsonInput(input: SqlArg): Expr {
        if (input.type.code() == PType.JSON) return fn("json_format", input.expr)
        val text = unquotedStringExpr(TEXT_VAR)
        val checked = caseWhen(isNotNull(fn("TRY", fn("json_parse", text))), text)
        return fn("element_at", fn("transform", exprArray(listOf(input.expr)), text, checked), exprLit(Literal.intNum(1)))
    }

    @Suppress("DEPRECATION")
    private fun jsonValue(call: JsonCall.Value): Expr {
        val path = trinoPath(call.path)
        val input = jsonInput(call.input)
        return when (call.returning.code()) {
            // STRING is the default RETURNING type
            PType.STRING -> exprJsonValue(input, path)
            PType.CHAR, PType.VARCHAR -> exprCast(exprJsonValue(input, path), call.returningType)
            in INTEGER_TYPES -> tryCast(roundHalfEven(exprJsonValue(input, path, returning = NUMBER_TYPE)), call.returningType)
            else -> exprJsonValue(input, path, returning = call.returningType)
        }
    }

    /**
     * [number] rounded half to even: `element_at(transform(ARRAY[number], n -> CASE WHEN abs(n % 1) = 0.5 THEN
     * 2 * round(n / 2) ELSE round(n) END), 1)`, where `n` is [ROUND_VAR]. Trino's `round` rounds half away from zero.
     * The lambda lets the SQL write [number] once.
     */
    private fun roundHalfEven(number: Expr): Expr {
        val n = unquotedStringExpr(ROUND_VAR)
        val two = exprLit(Literal.intNum(2))
        val tie = eq(fn("abs", exprOperator("%", n, exprLit(Literal.intNum(1)))), exprLit(Literal.exactNum(HALF)))
        val even = exprOperator("*", two, fn("round", exprOperator("/", n, two)))
        val rounded = caseWhen(tie, even, fn("round", n))
        return fn("element_at", fn("transform", exprArray(listOf(number)), n, rounded), exprLit(Literal.intNum(1)))
    }

    /**
     * [path] in the syntax Trino's path lexer reads: a quoted member name has no escapes except `""` for one `"`, so a
     * backslash is written as itself.
     */
    private fun trinoPath(path: JsonPath): String =
        "lax $" +
            path.steps.joinToString("") {
                when (it) {
                    is JsonStep.Member ->
                        if (JsonPath.SIMPLE_NAME.matches(it.name)) ".${it.name}" else ".\"${it.name.replace("\"", "\"\"")}\""
                    is JsonStep.Index -> "[${it.index}]"
                }
            }
}
