package org.partiql.scribe.targets.redshift

import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprCase
import org.partiql.ast.Ast.exprCaseBranch
import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprCoalesce
import org.partiql.ast.Ast.exprInCollection
import org.partiql.ast.Ast.exprLike
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprNullPredicate
import org.partiql.ast.Ast.exprOperator
import org.partiql.ast.Ast.exprOr
import org.partiql.ast.Ast.exprPath
import org.partiql.ast.Ast.exprPathStepElement
import org.partiql.ast.Ast.exprQuerySet
import org.partiql.ast.Ast.exprRowValue
import org.partiql.ast.Ast.exprVarRef
import org.partiql.ast.Ast.from
import org.partiql.ast.Ast.fromExpr
import org.partiql.ast.Ast.queryBodySFW
import org.partiql.ast.Ast.selectItemExpr
import org.partiql.ast.Ast.selectList
import org.partiql.ast.DataType
import org.partiql.ast.DatetimeField
import org.partiql.ast.FromType
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprArray
import org.partiql.ast.expr.ExprBag
import org.partiql.ast.expr.ExprCast
import org.partiql.ast.expr.ExprLit
import org.partiql.ast.expr.ExprPath
import org.partiql.ast.expr.TrimSpec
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
import org.partiql.scribe.sql.utils.INTEGER_TYPES
import org.partiql.scribe.sql.utils.bool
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
import org.partiql.scribe.sql.utils.unquotedStringExpr
import org.partiql.spi.types.PType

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
     * A navigation into SUPER is a path expression with more than one step: the first step selects the (struct/array)
     * column from the binding, and any further step reads into the resulting SUPER value. A single-step path (or
     * non-path) is a plain column reference of a real VARCHAR and is left untouched, as are non-string arguments.
     */
    private fun castSuperString(arg: SqlArg): SqlArg {
        val expr = arg.expr
        val isStringType = arg.type.code() == PType.STRING || arg.type.code() == PType.VARCHAR || arg.type.code() == PType.CHAR
        val isSuperNavigation = expr is ExprPath && expr.steps.size > 1
        return if (isStringType && isSuperNavigation) SqlArg(exprCast(expr, DataType.VARCHAR()), arg.type) else arg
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
        val isDynamicSuperNavigation = pattern.type.code() == PType.DYNAMIC && expr is ExprPath && expr.steps.size > 1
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
     * PartiQL `<value> IN <array>` (array membership) -> Redshift `array_contains(<array>, <value>)`.
     *
     * Redshift's `IN` only accepts a value list or subquery on the right, so membership against a runtime array
     * value (e.g. a SUPER array column) must use the `array_contains` function instead. Literal in-lists and
     * subqueries keep the base `IN` rendering via [super].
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
        val contains = exprCall(Identifier.regular("array_contains"), listOf(collection, value))
        // Redshift only unnests a SUPER array navigated from a table alias, so other array expressions can't be
        // checked for NULL elements and keep the plain `array_contains`.
        if (collection !is ExprPath) {
            return contains
        }
        val element = exprVarRef(Identifier.regular("___partiql_scribe_in_element___"), false)
        val nullElements =
            exprQuerySet(
                queryBodySFW(
                    select = selectList(listOf(selectItemExpr(exprCall(Identifier.regular("COUNT"), listOf(exprLit(Literal.intNum(1L))))))),
                    from = from(listOf(fromExpr(collection, FromType.SCAN(), element.identifier.identifier))),
                    where = exprNullPredicate(element, false),
                ),
            )
        // Same order as PartiQL's `FnInCollection`: an empty array is false even for a NULL value; a NULL value or
        // array is NULL; then a match is true. The NULL check must come before `array_contains`, which matches a NULL
        // value against a JSON-null element (`array_contains([1, null], NULL)` is true on Redshift).
        val empty =
            exprOperator("=", exprCall(Identifier.regular("get_array_length"), listOf(collection)), exprLit(Literal.intNum(0L)))
        val nullOperand = exprOr(exprNullPredicate(value, false), exprNullPredicate(collection, false))
        val hasNullElement = exprOperator(">", nullElements, exprLit(Literal.intNum(0L)))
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
     * Redshift: a value of type JSON is `SUPER`, and `JSON(text)` is `JSON_PARSE(text)`, which rejects text that isn't
     * JSON. The operators read the JSON text with `JSON_EXTRACT_PATH_TEXT(text, key, ..., true)`, one key per step
     * (an index as its digits), which gives NULL for text that isn't JSON, as PartiQL does; a `SUPER` input is
     * `JSON_SERIALIZE`d first. Known differences from PartiQL:
     * - `JSON_VALUE` treats a string whose text is a JSON object or array as one (NULL).
     * - `JSON_QUERY` can't tell a string from a number or a boolean with the same text (`"1"` and `1`), and gives NULL
     *   for an SQL/JSON null.
     * - `JSON_EXISTS` of a member that holds an SQL/JSON null is false.
     * - `JSON_VALUE` reads a string that looks like a number or a boolean, such as `"1"`, as one; a boolean to a number
     *   is NULL; a number to an integer type rounds half away from zero, not half to even; a number to `DECIMAL` keeps
     *   only about 15 significant digits (Redshift's `TRY_CAST` of text to `DECIMAL` fails the query on text that isn't
     *   a number, so the text goes through `DOUBLE PRECISION`).
     * - Redshift doesn't unwrap arrays in a path, which PartiQL's lax mode does.
     */
    internal override fun json(call: JsonCall): Expr =
        when (call) {
            is JsonCall.Parse -> fn("JSON_PARSE", call.text.expr)
            is JsonCall.Value -> {
                val text = extract(call.input, call.path)
                val isContainer = exprOr(fn("IS_VALID_JSON", text), fn("IS_VALID_JSON_ARRAY", text))
                val value =
                    when (call.returning.code()) {
                        PType.STRING -> text
                        // Redshift casts text to an integer only when it has no fraction, so a number with one goes
                        // through DOUBLE PRECISION. TRY_CAST of text to DECIMAL fails the query ("function returned
                        // NULL") when the text isn't a number, so DECIMAL isn't used to check it.
                        in INTEGER_TYPES ->
                            exprCoalesce(
                                listOf(
                                    tryCast(text, call.returningType),
                                    tryCast(tryCast(text, DataType.DOUBLE_PRECISION()), call.returningType),
                                ),
                            )
                        // A DOUBLE PRECISION keeps about 15 significant digits, so a longer number loses some here.
                        PType.DECIMAL -> tryCast(tryCast(text, DataType.DOUBLE_PRECISION()), call.returningType)
                        // Redshift has no cast from text to BOOLEAN
                        PType.BOOL -> textToBoolean(text, "LOWER", DataType.DOUBLE_PRECISION())
                        else -> tryCast(text, call.returningType)
                    }
                caseWhen(isContainer, nullLit(), value)
            }
            is JsonCall.Query -> {
                val text = extract(call.input, call.path)
                // JSON_EXTRACT_PATH_TEXT drops a string's quotes, so text that doesn't parse is a string to quote again.
                val escaped = fn("REPLACE", fn("REPLACE", text, str("\\"), str("\\\\")), str("\""), str("\\\""))
                val item = caseWhen(fn("CAN_JSON_PARSE", text), text, concat(str("\""), escaped, str("\"")))
                val wrapped = if (call.wrapper) caseWhen(isNull(text), nullLit(), concat(str("["), item, str("]"))) else item
                if (call.returnsJson) fn("JSON_PARSE", wrapped) else wrapped
            }
            is JsonCall.Exists -> caseWhen(isNull(call.input.expr), nullLit(), isNotNull(extract(call.input, call.path)))
        }

    /** `JSON_EXTRACT_PATH_TEXT` of [input] along [path], NULL for text that isn't JSON. */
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
        val text = if (input.type.code() == PType.JSON) fn("JSON_SERIALIZE", input.expr) else input.expr
        // JSON_EXTRACT_PATH_TEXT reads a top-level object, so leading indexes take an array element first.
        val leading = path.steps.takeWhile { it is JsonStep.Index }.map { it as JsonStep.Index }
        val element =
            leading.fold(
                text,
            ) { e, step -> fn("JSON_EXTRACT_ARRAY_ELEMENT_TEXT", e, exprLit(Literal.intNum(step.index)), bool(true)) }
        val keys =
            path.steps.drop(leading.size).map {
                when (it) {
                    is JsonStep.Member -> str(it.name)
                    is JsonStep.Index -> str(it.index.toString())
                }
            }
        return if (keys.isEmpty()) element else fn("JSON_EXTRACT_PATH_TEXT", element, *keys.toTypedArray(), bool(true))
    }
}
