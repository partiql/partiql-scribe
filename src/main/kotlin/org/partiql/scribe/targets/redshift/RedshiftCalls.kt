package org.partiql.scribe.targets.redshift

import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprCase
import org.partiql.ast.Ast.exprCaseBranch
import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprInCollection
import org.partiql.ast.Ast.exprLike
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprNullPredicate
import org.partiql.ast.Ast.exprOperator
import org.partiql.ast.Ast.exprOr
import org.partiql.ast.Ast.exprPath
import org.partiql.ast.Ast.exprPathStepElement
import org.partiql.ast.Ast.exprRowValue
import org.partiql.ast.Ast.exprVarRef
import org.partiql.ast.AstNode
import org.partiql.ast.DataType
import org.partiql.ast.DatetimeField
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprArray
import org.partiql.ast.expr.ExprBag
import org.partiql.ast.expr.ExprCall
import org.partiql.ast.expr.ExprCast
import org.partiql.ast.expr.ExprLit
import org.partiql.ast.expr.ExprPath
import org.partiql.ast.expr.ExprVarRef
import org.partiql.ast.expr.TrimSpec
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.problems.Severity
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
import org.partiql.scribe.sql.utils.JsonSql.bool
import org.partiql.scribe.sql.utils.JsonSql.caseWhen
import org.partiql.scribe.sql.utils.JsonSql.concat
import org.partiql.scribe.sql.utils.JsonSql.fn
import org.partiql.scribe.sql.utils.JsonSql.isNotNull
import org.partiql.scribe.sql.utils.JsonSql.isNull
import org.partiql.scribe.sql.utils.JsonSql.nullLit
import org.partiql.scribe.sql.utils.JsonSql.str
import org.partiql.scribe.sql.utils.JsonSql.textToBoolean
import org.partiql.scribe.sql.utils.JsonSql.tryCast
import org.partiql.scribe.sql.utils.escapeLikePattern
import org.partiql.scribe.sql.utils.unquotedStringExpr
import org.partiql.spi.types.PType
import java.math.BigDecimal
import java.util.IdentityHashMap

public open class RedshiftCalls(context: ScribeContext) : SqlCalls(context) {
    private val listener = context.getProblemListener()

    override val rules: Map<String, SqlCallFn> =
        super.rules.toMutableMap().apply {
            this["utcnow"] = ::utcnow
            // Extensions
            this["OBJECT_TRANSFORM"] = ::objectTransform
            // MAP functions
            this["map_keys"] = ::mapKeys
            this["map_values"] = ::mapValues
            this["map_entries"] = ::mapEntries
            this["map_get"] = ::mapGet
            this["map_contains_key"] = ::mapContainsKey
            this["size"] = ::sizeFn
            this["cardinality"] = ::cardinalityFn
            this["exists"] = ::existsFn
        }

    /**
     * Cast each string-typed argument to VARCHAR when it is navigated out of a SUPER value. Redshift's scalar string
     * builtins have no SUPER overload, so a string read from a SUPER (struct/array) column must be cast before it is
     * passed as an argument. Operators, comparisons, and aggregates coerce SUPER implicitly and are not routed here.
     */
    private fun castSuperStrings(args: SqlArgs): SqlArgs = args.map(::castSuperString)

    /**
     * A navigation into SUPER is a path expression with more than one step, where the first step selects the
     * (struct/array) column from the binding and any further step reads into the resulting SUPER value, or a path on a
     * computed value, such as `SPLIT_TO_ARRAY(c, '|')[0]`, which reads an element of a SUPER array. A single-step path on
     * a variable (or non-path) is a plain column reference of a real VARCHAR and is left untouched, as are non-string
     * arguments.
     */
    private fun isSuperNavigation(expr: Expr): Boolean = expr is ExprPath && (expr.steps.size > 1 || expr.root !is ExprVarRef)

    private fun castSuperString(arg: SqlArg): SqlArg {
        val expr = arg.expr
        val isStringType = arg.type.code() == PType.STRING || arg.type.code() == PType.VARCHAR || arg.type.code() == PType.CHAR
        return if (isStringType && isSuperNavigation(expr)) SqlArg(exprCast(expr, DataType.VARCHAR()), arg.type) else arg
    }

    override fun charLength(args: SqlArgs): Expr = super.charLength(castSuperStrings(args))

    /**
     * `UPPER(<string>)`, unquoted, with a string read from SUPER cast to VARCHAR first, since Redshift's `UPPER` has no
     * SUPER overload. A subclass that overrides this should call `super.upper(args)` to keep the cast.
     *
     * https://docs.aws.amazon.com/redshift/latest/dg/r_UPPER.html
     */
    override fun upper(args: SqlArgs): Expr = exprCall(Identifier.regular("UPPER"), castSuperStrings(args).map { it.expr })

    /**
     * `LOWER(<string>)`, unquoted, with a string read from SUPER cast to VARCHAR first, since Redshift's `LOWER` has no
     * SUPER overload. A subclass that overrides this should call `super.lower(args)` to keep the cast.
     *
     * https://docs.aws.amazon.com/redshift/latest/dg/r_LOWER.html
     */
    override fun lower(args: SqlArgs): Expr = exprCall(Identifier.regular("LOWER"), castSuperStrings(args).map { it.expr })

    override fun position(args: SqlArgs): Expr = super.position(castSuperStrings(args))

    override fun replace(args: SqlArgs): Expr = super.replace(castSuperStrings(args))

    /**
     * Redshift uses `\` as the default LIKE escape character; PartiQL has none. Without an `ESCAPE` clause, backslashes in
     * the pattern are escaped so they match literally.
     *
     * Redshift's `LIKE` and `REPLACE` have no SUPER overload, so the pattern is cast when it is read from SUPER (a path
     * with more than one step), with or without `ESCAPE`:
     *  - a string pattern is cast to VARCHAR, as in [castSuperString];
     *  - a dynamic pattern becomes `CASE WHEN IS_VARCHAR(p) THEN CAST(p AS VARCHAR) END`, so a SUPER number or boolean
     *    gives NULL (no match) instead of being cast to text, matching PartiQL, where `LIKE` on a non-string is MISSING.
     *
     * Not cast: a top-level column (a single-step path), which is a real VARCHAR column, and a dynamic value, since
     * `<super> LIKE <varchar>` already works on Redshift. Measured on Redshift: `LIKE <non-literal pattern> ESCAPE ...`
     * against a table fails ("not supported on Redshift tables"), cast or not.
     */
    override fun like(
        args: SqlArgs,
        escape: Boolean,
    ): Expr {
        val cast = castSuperStrings(args)
        val pattern = likePattern(args[1], cast[1].expr)
        return if (escape) {
            exprLike(cast[0].expr, pattern, cast[2].expr, false)
        } else {
            exprLike(cast[0].expr, escapeLikePattern(pattern), null, false)
        }
    }

    /**
     * Returns the `LIKE` pattern, guarding a dynamic SUPER navigation with `IS_VARCHAR`; [castPattern] is the pattern after
     * [castSuperString].
     */
    private fun likePattern(
        pattern: SqlArg,
        castPattern: Expr,
    ): Expr {
        val expr = pattern.expr
        val isDynamicSuperNavigation = pattern.type.code() == PType.DYNAMIC && isSuperNavigation(expr)
        if (!isDynamicSuperNavigation) {
            return castPattern
        }
        val isVarchar = exprCall(Identifier.regular("IS_VARCHAR"), listOf(expr))
        return exprCase(null, listOf(exprCaseBranch(isVarchar, exprCast(expr, DataType.VARCHAR()))), null)
    }

    override fun trim(
        args: SqlArgs,
        spec: TrimSpec,
    ): Expr = super.trim(castSuperStrings(args), spec)

    /**
     * https://docs.aws.amazon.com/redshift/latest/dg/r_SYSDATE.html
     */
    private fun utcnow(args: SqlArgs): Expr {
        val id = Identifier.regular("sysdate")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `utcnow()` was replaced by Redshift `SYSDATE`",
            ),
        )
        return exprVarRef(id, isQualified = false)
    }

    /**
     * https://docs.aws.amazon.com/redshift/latest/dg/split_to_array.html
     */
    override fun split(args: SqlArgs): Expr {
        val id = Identifier.regular("SPLIT_TO_ARRAY")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message =
                    "PartiQL `split(<string>, <string>) -> list<string>` was replaced by Redshift " +
                        "`split_to_array(<string>, <string>) -> SUPER`",
            ),
        )
        val castArgs = castSuperStrings(args)
        val arg0 = castArgs[0].expr
        val arg1 = castArgs[1].expr
        return exprCall(id, listOf(arg0, arg1))
    }

    /**
     * Redshift accepts both the SQL `SUBSTRING(<value> FROM <start> FOR <length>)` special form and the comma-argument
     * function form `SUBSTRING(<value>, <start>[, <length>])` (1-based). We emit the function form for consistency
     * across targets.
     *
     * Redshift's start/length semantics match PartiQL's SQL-standard behavior, so no argument rewriting or rejection is
     * needed: a start less than 1 is clamped to the beginning of the string with the length reduced accordingly, and a
     * negative length is an error in both engines.
     *
     * https://docs.aws.amazon.com/redshift/latest/dg/r_SUBSTRING.html
     */
    override fun substring(args: SqlArgs): Expr {
        val id = Identifier.regular("SUBSTRING")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message =
                    "PartiQL `SUBSTRING(<value> FROM <start> [FOR <length>])` was replaced by Redshift " +
                        "`SUBSTRING(<value>, <start>[, <length>])`",
            ),
        )
        return exprCall(id, castSuperStrings(args).map { it.expr })
    }

    private fun objectTransform(args: List<SqlArg>): Expr {
        // https://docs.aws.amazon.com/redshift/latest/dg/r_object_transform_function.html
        // Currently by default, function names get marked as case-sensitive identifiers in SqlCalls
        // (so will be double-quoted).
        // OBJECT_TRANSFORM in Redshift has to be unquoted so changing the identifier to be regular.
        val id = Identifier.regular("OBJECT_TRANSFORM")
        val input = args[0].expr
        val keepPaths = args[1].expr
        val setPaths = args[2].expr
        return exprCall(id, listOf(input, keepPaths, setPaths))
    }

    override fun dateAdd(
        part: DatetimeField,
        args: SqlArgs,
    ): Expr {
        val id = Identifier.regular("DATEADD")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `date_add` was replaced by Redshift `dateadd`",
            ),
        )
        val arg0 = unquotedStringExpr(part.name().uppercase())
        val arg1 = args[0].expr
        val arg2 = args[1].expr
        return exprCall(id, listOf(arg0, arg1, arg2))
    }

    /**
     * https://docs.aws.amazon.com/redshift/latest/dg/r_DATEDIFF_function.html
     */
    override fun dateDiff(
        part: DatetimeField,
        args: SqlArgs,
    ): Expr {
        val id = Identifier.regular("DATEDIFF")
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `date_diff` was replaced by Redshift `datediff`",
            ),
        )

        if (args.any { arg -> arg.type.code() == PType.TIMESTAMPZ }) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    // https://docs.aws.amazon.com/redshift/latest/dg/r_DATEDIFF_function.html#r_DATEDIFF_function-synopsis
                    "Redshift DATEDIFF function does not support TIMESTAMPZ type.",
                ),
            )
        }

        val arg0 = unquotedStringExpr(part.name().uppercase())
        val arg1 = args[0].expr
        val arg2 = args[1].expr
        return exprCall(id, listOf(arg0, arg1, arg2))
    }

    private fun mapKeys(args: SqlArgs): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.UNSUPPORTED_OPERATION,
                "Redshift does not support `map_keys` on SUPER type. No equivalent function available.",
            ),
        )
    }

    private fun mapValues(args: SqlArgs): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.UNSUPPORTED_OPERATION,
                "Redshift does not support `map_values` on SUPER type. No equivalent function available.",
            ),
        )
    }

    private fun mapEntries(args: SqlArgs): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.UNSUPPORTED_OPERATION,
                "Redshift does not support `map_entries` on SUPER type. No equivalent function available.",
            ),
        )
    }

    /**
     * PartiQL `map_get(map, key)` -> Redshift dot notation `map.key`
     * Only supports string literal keys since Redshift SUPER uses dot notation.
     */
    private fun mapGet(args: SqlArgs): Expr {
        val mapExpr = args[0].expr
        val keyExpr = args[1].expr
        if (keyExpr !is ExprLit || keyExpr.lit.code() != Literal.STRING) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    "Redshift `map_get` only supports string literal keys. Use dot notation (e.g. map.key) for static key access.",
                ),
            )
        }
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `map_get` was replaced by Redshift dot notation access on SUPER type",
            ),
        )
        val step = exprPathStepElement(keyExpr)
        return if (mapExpr is ExprPath) {
            exprPath(mapExpr.root, mapExpr.steps + step)
        } else {
            exprPath(mapExpr, listOf(step))
        }
    }

    private fun mapContainsKey(args: SqlArgs): Expr {
        val mapExpr = args[0].expr
        val keyExpr = args[1].expr
        if (keyExpr !is ExprLit || keyExpr.lit.code() != Literal.STRING) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    "Redshift `map_contains_key` only supports string literal keys.",
                ),
            )
        }
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `map_contains_key` was replaced by Redshift `map.\"key\" IS NOT NULL`",
            ),
        )
        val step = exprPathStepElement(keyExpr)
        val pathExpr =
            if (mapExpr is ExprPath) {
                exprPath(mapExpr.root, mapExpr.steps + step)
            } else {
                exprPath(mapExpr, listOf(step))
            }
        return exprNullPredicate(pathExpr, not = true)
    }

    private fun sizeFn(args: SqlArgs): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.UNSUPPORTED_OPERATION,
                "Redshift does not support `size` on SUPER map type. No equivalent function available.",
            ),
        )
    }

    private fun cardinalityFn(args: SqlArgs): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.UNSUPPORTED_OPERATION,
                "Redshift does not support `cardinality` on SUPER map type. No equivalent function available.",
            ),
        )
    }

    private fun existsFn(args: SqlArgs): Expr {
        existsSubquery(args)?.let { return it }
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.UNSUPPORTED_OPERATION,
                "Redshift does not support `exists` on SUPER map type. No equivalent function available.",
            ),
        )
    }

    override fun overlaps(args: SqlArgs): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.UNSUPPORTED_OPERATION,
                "Redshift does not support OVERLAPS predicate.",
            ),
        )
    }

    /**
     * PartiQL `<value> IN <array>` (array membership) -> a `CASE` over Redshift `array_contains`.
     *
     * Redshift's `IN` only accepts a value list or subquery on the right, so membership against a runtime array
     * value (e.g. a SUPER array column) must use the `array_contains` function instead. Literal in-lists and
     * subqueries keep the base `IN` rendering via [super]. The result is a `CASE` that gives PartiQL's three-valued
     * result with no subquery, so it is valid in any clause, including the SELECT list of a Glue Data Catalog view.
     *
     * https://docs.aws.amazon.com/redshift/latest/dg/r_array_contains.html
     */
    override fun inCollection(args: SqlArgs): Expr {
        val rhs = args[1].expr
        val items =
            when (rhs) {
                is ExprArray -> rhs.values
                is ExprBag -> rhs.values
                else -> null
            }
        if (items != null && args[0].expr !is ExprArray && items.any { it.isNullLiteral() }) {
            return inListWithNull(args[0].expr, items.filterNot { it.isNullLiteral() })
        }
        val (value, collection) = inCollectionArrayOperands(args) ?: return super.inCollection(args)
        listener.report(
            ScribeProblem.simpleInfo(
                code = ScribeProblem.TRANSLATION_INFO,
                message = "PartiQL `<value> IN <array>` was replaced by Redshift `array_contains(<array>, <value>)`",
            ),
        )
        val contains = arrayContains(collection, value)
        // The CASE below repeats the array expression four times. If that expression holds another membership check,
        // each level of nesting would multiply the output by four, so such an array keeps one `array_contains` and
        // loses only the NULL result for a null element.
        if (holdsArrayContains(collection)) {
            listener.report(
                ScribeProblem(
                    ScribeProblem.TRANSLATION_INFO,
                    Severity.warning(),
                    mapOf(
                        "MESSAGE" to
                            "`<value> IN <array>` over an array expression that holds another membership check is " +
                            "plain `array_contains`, which is false, not NULL, when the array holds a null element",
                    ),
                ),
            )
            return contains
        }
        // `array_contains(<array>, NULL)` is true when the array holds a null element. It replaces a subquery over the
        // array's elements, which Redshift rejects in the SELECT list of a Glue Data Catalog view (#281).
        val hasNullElement = arrayContains(collection, exprLit(Literal.nul()))
        // Same order as PartiQL's `FnInCollection`: an empty array is false even for a NULL value; a NULL value or
        // array is NULL; then a match is true. The NULL check must come before `array_contains`, which matches a NULL
        // value against a JSON-null element (`array_contains([1, null], NULL)` is true on Redshift).
        val empty =
            exprOperator("=", exprCall(Identifier.regular("get_array_length"), listOf(collection)), exprLit(Literal.intNum(0L)))
        val nullOperand = exprOr(exprNullPredicate(value, false), exprNullPredicate(collection, false))
        return exprCase(
            null,
            listOf(
                exprCaseBranch(empty, exprLit(Literal.bool(false))),
                exprCaseBranch(nullOperand, exprLit(Literal.nul())),
                exprCaseBranch(contains, exprLit(Literal.bool(true))),
                exprCaseBranch(hasNullElement, exprLit(Literal.nul())),
            ),
            exprLit(Literal.bool(false)),
        )
    }

    private fun arrayContains(
        array: Expr,
        value: Expr,
    ): Expr = exprCall(Identifier.regular("array_contains"), listOf(array, value))

    /**
     * True if [node] holds an `array_contains` call, which is how a translated membership check shows up.
     */
    private fun holdsArrayContains(node: AstNode): Boolean =
        (node is ExprCall && !node.function.hasQualifier() && node.function.identifier.text == "array_contains") ||
            node.children.any { holdsArrayContains(it) }

    /**
     * Redshift evaluates `col IN (1, NULL)` as false (not NULL) when there's no match, and `col NOT IN (1, NULL)` as
     * NULL (not false) when there is one (#207). A list containing NULL can never be false, so drop the NULL items and
     * emit `CASE WHEN <value> IN (<items>) THEN true END`, which is NULL without a match; `NOT IN` then becomes
     * `NOT (CASE ... END)`, false or NULL.
     */
    private fun inListWithNull(
        value: Expr,
        items: List<Expr>,
    ): Expr {
        val nullBool = exprCast(exprLit(Literal.nul()), DataType.BOOLEAN())
        if (items.isEmpty()) {
            return nullBool
        }
        val match = exprInCollection(value, exprRowValue(items), false)
        return exprCase(null, listOf(exprCaseBranch(match, exprLit(Literal.bool(true)))), nullBool)
    }

    private fun Expr.isNullLiteral(): Boolean =
        (this is ExprLit && lit.code() == Literal.NULL) ||
            (this is ExprCast && value.isNullLiteral())

    /**
     * The text each `JSON_QUERY` result was made from, by the expression written for that result. An operator whose
     * input is such a result reads that text, not the result, so the input is written once and nested operators grow
     * the SQL linearly. The result's `CASE` writes the text three times, so reading the result itself would triple the
     * SQL at each level.
     */
    private val queryResults = IdentityHashMap<Expr, QueryResult>()

    /**
     * A `JSON_QUERY` result made from [text], the item's text as `JSON_EXTRACT_PATH_TEXT` gives it; [wrapped] is true
     * for `WITH ARRAY WRAPPER`, whose result is the array `[item]`.
     */
    private class QueryResult(val text: Expr, val wrapped: Boolean)

    /**
     * Redshift: a value of type JSON is `SUPER`, and `JSON(text)` is `JSON_PARSE(text)`, which rejects text that isn't
     * JSON. The operators read JSON text with `JSON_EXTRACT_PATH_TEXT(text, key, ..., true)` for each run of up to
     * [MAX_PATH_KEYS] member steps and `JSON_EXTRACT_ARRAY_ELEMENT_TEXT(text, index, true)` for each index step, which
     * give NULL for text that isn't JSON, as PartiQL does. A `SUPER` input is `JSON_SERIALIZE`d first, a string read from
     * a `SUPER` value is cast to `VARCHAR`, and an input that is a `JSON_QUERY` result is read from its text
     * ([queryResults]). These functions give a scalar's text without its type, a string's JSON text without the
     * quotes and with its escapes, and a number's text as a `DOUBLE PRECISION`, so the results differ from PartiQL's
     * here:
     * - `JSON_VALUE` reads a string whose text is a JSON object or array as one (NULL), and a string that reads as a
     *   number or a boolean, such as `"1"`, as one; a boolean to a number is NULL; a string keeps the `\u` escape of a
     *   control character other than backspace, form feed, newline, carriage return and tab; a string such as `"NaN"`
     *   or `"0x10"` reads as a number only on Redshift or only in PartiQL.
     * - A JSON number keeps about 17 significant digits (a number in a JSON string keeps all of them), and a number
     *   with an exponent that `JSON_EXTRACT_PATH_TEXT` writes without one, such as `2.7e0`, rounds half to even to an
     *   integer type instead of truncating. `JSON_QUERY` writes a number as Redshift does, such as `200.0` for `2e2`.
     * - `JSON_VALUE ... RETURNING DECIMAL(p, s)` is NULL for a number less than one `DOUBLE PRECISION` step below the
     *   largest value that fits, and, for `DECIMAL(38, s)`, for a number with 38 - s integer digits.
     * - `JSON_QUERY` can't tell a string from a number, a boolean, an object or an array with the same text (`"1"` and
     *   `1`), and gives NULL for an SQL/JSON null.
     * - `JSON_EXISTS` of a member that holds an SQL/JSON null is false.
     * - `JSON(text)` fails on text with a duplicate key, as `JSON_PARSE` rejects it, where PartiQL keeps every member.
     *   An operator over a string reads the first member with a repeated key, as PartiQL does.
     * - A path doesn't unwrap an array for a member step or wrap a non-array for an index step, as lax mode does,
     *   except that a member step on a `JSON_QUERY ... WITH ARRAY WRAPPER` result reads the wrapped item.
     *
     * Each operator reports a TRANSLATION_INFO for these differences. Otherwise `JSON_VALUE` converts a number's text
     * as PartiQL does: to an integer type it rounds a number without an exponent half to even, and truncates one with
     * an exponent (a `DOUBLE PRECISION` in PartiQL) toward zero; to `DECIMAL(p, s)` it rounds half up; and a value out
     * of range is NULL. `RETURNING TINYINT` is an error, as Redshift has no `TINYINT`.
     */
    internal override fun json(call: JsonCall): Expr =
        when (call) {
            is JsonCall.Parse -> fn(JSON_PARSE, castSuperString(call.text).expr)
            is JsonCall.Value -> {
                info(VALUE_INFO)
                value(extract(call.input, call.path), call)
            }
            is JsonCall.Query -> {
                info(QUERY_INFO)
                val text = extract(call.input, call.path)
                // JSON_EXTRACT_PATH_TEXT drops a string's quotes and keeps its escapes, so text that isn't JSON is a
                // string to quote again. CAN_JSON_PARSE is false for an object with a duplicate key, which
                // IS_VALID_JSON accepts, so objects and arrays are checked first.
                val isJson = exprOr(exprOr(fn(IS_VALID_JSON, text), fn(IS_VALID_JSON_ARRAY, text)), fn(CAN_JSON_PARSE, text))
                val item = caseWhen(isJson, text, concat(str(QUOTE), text, str(QUOTE)))
                // A NULL item makes the concatenation NULL, so the wrapper needs no NULL check.
                val result = if (call.wrapper) concat(str(ARRAY_START), item, str(ARRAY_END)) else item
                val query = if (call.returnsJson) fn(JSON_PARSE, result) else result
                queryResults[query] = QueryResult(text, call.wrapper)
                query
            }
            is JsonCall.Exists -> {
                info(EXISTS_INFO)
                val input = queryResults[call.input.expr]?.text ?: text(call.input)
                caseWhen(isNull(input), nullLit(), isNotNull(extract(call.input, call.path)))
            }
        }

    private fun info(message: String) = listener.report(ScribeProblem.simpleInfo(ScribeProblem.TRANSLATION_INFO, message))

    /** The JSON text of [input]: a `SUPER` value serialized, or a string, cast to `VARCHAR` if it is read from `SUPER`. */
    private fun text(input: SqlArg): Expr =
        if (input.type.code() == PType.JSON) fn(JSON_SERIALIZE, input.expr) else castSuperString(input).expr

    /**
     * The text of the item [path] selects in [input], or NULL. A `JSON_QUERY` result is read from its text: the whole
     * path for an item without a wrapper, and after a wrapper, the path without a leading `[0]`, or the whole path when
     * it starts with a member step, which unwraps the array in lax mode.
     */
    private fun extract(
        input: SqlArg,
        path: JsonPath,
    ): Expr {
        if (path.steps.isEmpty()) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                    "A JSON path with no steps ('lax $') is not supported for Redshift",
                ),
            )
        }
        val result = queryResults[input.expr]
        val first = path.steps.first()
        return when {
            result == null -> extract(text(input), path.steps)
            !result.wrapped || first is JsonStep.Member -> extract(result.text, path.steps)
            first == JsonStep.Index(0) -> extract(result.text, path.steps.drop(1))
            else -> extract(text(input), path.steps)
        }
    }

    /**
     * The text of the item [steps] selects in the JSON [text]: `JSON_EXTRACT_PATH_TEXT` for each run of up to
     * [MAX_PATH_KEYS] member steps, and `JSON_EXTRACT_ARRAY_ELEMENT_TEXT` for each index step, so the index `[0]` and
     * the member `."0"` stay apart. A member whose name [INDEX_LIKE_NAME] matches is the first key of its call, the
     * only key `JSON_EXTRACT_PATH_TEXT` doesn't read as an index on an array.
     */
    private fun extract(
        text: Expr,
        steps: List<JsonStep>,
    ): Expr {
        var item = text
        val keys = mutableListOf<Expr>()

        fun extractKeys() {
            if (keys.isEmpty()) return
            item = fn(JSON_EXTRACT_PATH_TEXT, item, *keys.toTypedArray(), bool(true))
            keys.clear()
        }
        for (step in steps) {
            when (step) {
                is JsonStep.Member -> {
                    // Past the first key, JSON_EXTRACT_PATH_TEXT reads a key such as '1' or ' +01' on an array as an
                    // index, so a member step with such a name starts a new call.
                    if (INDEX_LIKE_NAME.matches(step.name)) extractKeys()
                    keys += str(step.name)
                    if (keys.size == MAX_PATH_KEYS) extractKeys()
                }
                is JsonStep.Index -> {
                    extractKeys()
                    item = fn(JSON_EXTRACT_ARRAY_ELEMENT_TEXT, item, exprLit(Literal.intNum(step.index)), bool(true))
                }
            }
        }
        extractKeys()
        return item
    }

    /** `JSON_VALUE`'s result from [text], the item's text; an object or an array is NULL. */
    private fun value(
        text: Expr,
        call: JsonCall.Value,
    ): Expr =
        when (val code = call.returning.code()) {
            PType.STRING, PType.VARCHAR, PType.CHAR -> {
                val string = if (code == PType.STRING) unescape(text) else tryCast(unescape(text), call.returningType)
                caseWhen(exprOr(fn(IS_VALID_JSON, text), fn(IS_VALID_JSON_ARRAY, text)), nullLit(), string)
            }
            PType.TINYINT ->
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                        "JSON_VALUE RETURNING TINYINT is not supported for Redshift, which has no TINYINT type",
                    ),
                )
            // The text of an object or an array isn't a number or a boolean, so these need no check for one.
            in INTEGER_TYPES -> integer(text, call.returningType)
            PType.DECIMAL -> decimal(text, call.returning, call.returningType)
            // Redshift has no cast from text to BOOLEAN
            PType.BOOL -> textToBoolean(text, LOWER, DataType.DOUBLE_PRECISION())
            else -> tryCast(text, call.returningType)
        }

    /**
     * A string from its JSON text with the escapes `JSON_EXTRACT_PATH_TEXT` keeps: `\\` first becomes
     * [BACKSLASH_PLACEHOLDER], which the text can't hold (a control character is always escaped), so that the `\n` in
     * `\\n` stays.
     */
    private fun unescape(text: Expr): Expr {
        val placeheld = fn(REPLACE, text, str(ESCAPED_BACKSLASH), chr(BACKSLASH_PLACEHOLDER))
        val escapes = UNESCAPES.fold(placeheld) { e, (escape, c) -> fn(REPLACE, e, str(escape), chr(c.code)) }
        return fn(REPLACE, escapes, chr(BACKSLASH_PLACEHOLDER), str(BACKSLASH))
    }

    /**
     * An integer of [type] from number text, as PartiQL's `CAST` gives it. A number without an exponent is exact, and
     * rounds half to even: a tie with an even integer part drops its fraction, any other number keeps one fraction
     * digit (enough to round it, and few enough for `DECIMAL(38, 1)`), and `ROUND`, which rounds half away from zero,
     * rounds the rest. A number with an exponent is a `DOUBLE PRECISION`, truncated toward zero. Out of range is NULL.
     */
    private fun integer(
        text: Expr,
        type: DataType,
    ): Expr {
        val evenTieDropped = fn(REGEXP_REPLACE, text, str(EVEN_TIE), str(FIRST_GROUP))
        val oneFractionDigit = fn(REGEXP_REPLACE, evenTieDropped, str(fractionDigits(ROUNDING_DIGITS)), str(FIRST_GROUP))
        val exact = fn(ROUND, exprCast(oneFractionDigit, DataType.DECIMAL(MAX_PRECISION, ROUNDING_DIGITS)))
        val approximate = fn(TRUNC, tryCast(text, DataType.DOUBLE_PRECISION()))
        return exprCase(
            null,
            listOf(
                exprCaseBranch(matches(text, EXACT_INTEGER_NUMBER), tryCast(exact, type)),
                exprCaseBranch(matches(text, APPROXIMATE_NUMBER), tryCast(approximate, type)),
            ),
            null,
        )
    }

    /**
     * `DECIMAL(p, s)` from number text, rounded half up as PartiQL's `CAST` does. Redshift's `TRY_CAST` of text to
     * `DECIMAL` fails the query on text that isn't a number, and `CAST` fails on a number out of range or with more
     * than 38 digits, so:
     * - the number, as a `DOUBLE PRECISION`, must be less than the limit that rounds into range;
     * - a number that rounds to zero is zero, as `CAST` writes a tiny `DOUBLE PRECISION` with an exponent;
     * - a number without an exponent is cast from its text, cut to `s + 1` fraction digits, which round the same;
     * - a number with an exponent is a `DOUBLE PRECISION` in PartiQL too, and is cast from that.
     *
     * The casts of a number are `TRY_CAST`s even under the range check: a query Redshift runs on the leader node alone,
     * such as one over literals, folds them before the check, and `TRY_CAST` of number text gives NULL on overflow.
     */
    private fun decimal(
        text: Expr,
        returning: PType,
        type: DataType,
    ): Expr {
        val scale = returning.scale
        // DECIMAL(38, s) keeps one integer digit less, so the text cut to s + 1 fraction digits has at most 38 digits.
        val integerDigits = minOf(returning.precision, MAX_PRECISION - ROUNDING_DIGITS) - scale
        val halfUnit = BigDecimal.ONE.scaleByPowerOfTen(-scale).divide(TWO)
        val limit = BigDecimal.TEN.pow(integerDigits).subtract(halfUnit)
        val double = tryCast(text, DataType.DOUBLE_PRECISION())
        val magnitude = fn(ABS, double)

        fun lessThan(bound: BigDecimal) =
            exprOperator(LESS_THAN, magnitude, exprCast(exprLit(Literal.exactNum(bound)), DataType.DOUBLE_PRECISION()))
        val exact = tryCast(fn(REGEXP_REPLACE, text, str(fractionDigits(scale + ROUNDING_DIGITS)), str(FIRST_GROUP)), type)
        val inRange =
            exprCase(
                null,
                listOf(
                    exprCaseBranch(lessThan(halfUnit), exprCast(exprLit(Literal.intNum(0)), type)),
                    exprCaseBranch(matches(text, EXACT_NUMBER), exact),
                ),
                tryCast(double, type),
            )
        return caseWhen(lessThan(limit), inRange)
    }

    private fun matches(
        text: Expr,
        pattern: String,
    ): Expr = exprOperator(REGEX_MATCH, text, str(pattern))

    private fun chr(code: Int): Expr = fn(CHR, exprLit(Literal.intNum(code)))

    private companion object {
        /** The most keys `JSON_EXTRACT_PATH_TEXT` takes. */
        private const val MAX_PATH_KEYS = 5

        /** A member name `JSON_EXTRACT_PATH_TEXT` may read as an array index, such as `0`, `01`, ` 1` or `+1`. */
        private val INDEX_LIKE_NAME = Regex("[\\s+\\-0-9]*[0-9][\\s+\\-0-9]*")

        /** The fraction digits past the last one kept that rounding reads: one is enough to round half up. */
        private const val ROUNDING_DIGITS = 1

        /** Redshift's largest `DECIMAL` precision. */
        private const val MAX_PRECISION = 38

        private val TWO: BigDecimal = BigDecimal.valueOf(2)

        private const val JSON_PARSE = "JSON_PARSE"
        private const val JSON_SERIALIZE = "JSON_SERIALIZE"
        private const val JSON_EXTRACT_PATH_TEXT = "JSON_EXTRACT_PATH_TEXT"
        private const val JSON_EXTRACT_ARRAY_ELEMENT_TEXT = "JSON_EXTRACT_ARRAY_ELEMENT_TEXT"
        private const val CAN_JSON_PARSE = "CAN_JSON_PARSE"
        private const val IS_VALID_JSON = "IS_VALID_JSON"
        private const val IS_VALID_JSON_ARRAY = "IS_VALID_JSON_ARRAY"
        private const val REGEXP_REPLACE = "REGEXP_REPLACE"
        private const val REPLACE = "REPLACE"
        private const val ROUND = "ROUND"
        private const val TRUNC = "TRUNC"
        private const val ABS = "ABS"
        private const val CHR = "CHR"
        private const val LOWER = "LOWER"
        private const val REGEX_MATCH = "~"
        private const val LESS_THAN = "<"

        private const val QUOTE = "\""
        private const val BACKSLASH = "\\"
        private const val ESCAPED_BACKSLASH = "\\\\"
        private const val ARRAY_START = "["
        private const val ARRAY_END = "]"

        /** Stands for `\\` while [unescape] replaces the other escapes; JSON text has no raw control character. */
        private const val BACKSLASH_PLACEHOLDER = '\u0001'.code

        /** The escapes [unescape] replaces after `\\`, each with its character. */
        private val UNESCAPES =
            listOf("\\\"" to '"', "\\b" to '\b', "\\f" to '\u000C', "\\n" to '\n', "\\r" to '\r', "\\t" to '\t')

        /** A number without an exponent. */
        private const val EXACT_NUMBER = "^-?[0-9]+(\\.[0-9]+)?$"

        /** A number without an exponent and with at most 37 significant integer digits, which fits `DECIMAL(38, 1)`. */
        private const val EXACT_INTEGER_NUMBER = "^-?0*[0-9]{1,${MAX_PRECISION - ROUNDING_DIGITS}}(\\.[0-9]+)?$"

        /** A number with an exponent. */
        private const val APPROXIMATE_NUMBER = "^-?[0-9]+(\\.[0-9]+)?[eE][-+]?[0-9]+$"

        /** A number halfway between two integers, the lower of which (toward zero) is even; group 1 is that integer. */
        private const val EVEN_TIE = "^(-?[0-9]*[02468])\\.50*$"

        private const val FIRST_GROUP = "\\1"

        /** A number with more than [digits] fraction digits; group 1 is the number cut to [digits]. */
        private fun fractionDigits(digits: Int): String = "^(-?[0-9]+\\.[0-9]{$digits})[0-9]+$"

        private const val VALUE_INFO =
            "PartiQL `JSON_VALUE` was replaced by Redshift `JSON_EXTRACT_PATH_TEXT`, which reads the item as text: a " +
                "string that reads as a number, a boolean, an object or an array is read as one, a JSON number keeps " +
                "about 17 significant digits, and a path doesn't unwrap or wrap arrays as lax mode does"
        private const val QUERY_INFO =
            "PartiQL `JSON_QUERY` was replaced by Redshift `JSON_EXTRACT_PATH_TEXT`, which reads the item as text: a " +
                "string that reads as JSON is returned as that JSON, an SQL/JSON null is NULL, and a path doesn't " +
                "unwrap or wrap arrays as lax mode does"
        private const val EXISTS_INFO =
            "PartiQL `JSON_EXISTS` was replaced by Redshift `JSON_EXTRACT_PATH_TEXT(...) IS NOT NULL`: a member that " +
                "holds an SQL/JSON null doesn't exist, and a path doesn't unwrap or wrap arrays as lax mode does"
    }
}
