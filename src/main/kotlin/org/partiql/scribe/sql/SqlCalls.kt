package org.partiql.scribe.sql

import org.partiql.ast.Ast.exprBetween
import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprExtract
import org.partiql.ast.Ast.exprInCollection
import org.partiql.ast.Ast.exprIsType
import org.partiql.ast.Ast.exprJsonExists
import org.partiql.ast.Ast.exprJsonParse
import org.partiql.ast.Ast.exprJsonQuery
import org.partiql.ast.Ast.exprJsonValue
import org.partiql.ast.Ast.exprLike
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprMissingPredicate
import org.partiql.ast.Ast.exprNot
import org.partiql.ast.Ast.exprNullPredicate
import org.partiql.ast.Ast.exprOperator
import org.partiql.ast.Ast.exprOverlaps
import org.partiql.ast.Ast.exprPosition
import org.partiql.ast.Ast.exprRowValue
import org.partiql.ast.Ast.exprSessionAttribute
import org.partiql.ast.Ast.exprSubstring
import org.partiql.ast.Ast.exprTrim
import org.partiql.ast.DataType
import org.partiql.ast.DatetimeField
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprArray
import org.partiql.ast.expr.ExprBag
import org.partiql.ast.expr.ExprBetween
import org.partiql.ast.expr.ExprInCollection
import org.partiql.ast.expr.ExprIsType
import org.partiql.ast.expr.ExprLike
import org.partiql.ast.expr.ExprMissingPredicate
import org.partiql.ast.expr.ExprNullPredicate
import org.partiql.ast.expr.ExprOperator
import org.partiql.ast.expr.ExprQuerySet
import org.partiql.ast.expr.JsonWrapper
import org.partiql.ast.expr.SessionAttribute
import org.partiql.ast.expr.TrimSpec
import org.partiql.plan.RoutineRef
import org.partiql.scribe.HIDDEN_FN_PREFIX
import org.partiql.scribe.MARKER_EXISTS
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.spi.types.PType

/**
 * Transform the call args to the special form.
 */
public typealias SqlCallFn = (SqlArgs) -> Expr

/**
 * Transform the call args to the special form, given the call's resolved return type from the plan.
 */
public typealias SqlTypedCallFn = (SqlArgs, PType) -> Expr

/**
 * List of arguments.
 */
public typealias SqlArgs = List<SqlArg>

/**
 * Pair an [Expr] with its resolved type.
 */
public class SqlArg(
    public val expr: Expr,
    public val type: PType,
)

/**
 * Maps a function name to basic rewrite logic.
 *
 * For target implementors, extend this and leverage the type-annotated function arguments to perform desired rewrite.
 */
public abstract class SqlCalls(context: ScribeContext) {
    private val listener = context.getProblemListener()

    public companion object {
        public fun standard(context: ScribeContext): SqlCalls = object : SqlCalls(context) {}
    }

    /**
     * Scalar rewrite rules keyed by exact resolved routine identity.
     */
    public open val routineRules: Map<RoutineRef, SqlCallFn> = emptyMap()

    /**
     * Scalar rewrite rules keyed by exact resolved routine identity that also receive the call's resolved return type.
     * A rule here takes precedence over a [routineRules] entry for the same routine.
     */
    public open val typedRoutineRules: Map<RoutineRef, SqlTypedCallFn> = emptyMap()

    /**
     * Scalar rewrite rules keyed by name, like [rules], that also receive the call's resolved return type. A rule here
     * takes precedence over a [rules] entry with the same name, but not over [typedRoutineRules] or [routineRules].
     * For a dynamic dispatch the return type may be [PType.DYNAMIC].
     */
    public open val typedRules: Map<String, SqlTypedCallFn> = emptyMap()

    /**
     * Aggregate rewrite rules keyed by exact resolved routine identity. A rule also applies to the aggregate used as a
     * window function, where it must return a function call ([org.partiql.ast.expr.ExprCall]).
     */
    public open val aggregateRules: Map<RoutineRef, (SqlArgs, Boolean) -> Expr> = emptyMap()

    internal fun retarget(
        routineRef: RoutineRef,
        args: SqlArgs,
    ): Expr? = routineRules[routineRef]?.invoke(args)

    internal fun retarget(
        routineRef: RoutineRef,
        args: SqlArgs,
        returnType: PType,
    ): Expr? = typedRoutineRules[routineRef]?.invoke(args, returnType) ?: retarget(routineRef, args)

    internal fun typedRule(name: String): SqlTypedCallFn? = typedRules[removeSystemPrefix(name)]

    internal fun retargetAggregate(
        routineRef: RoutineRef,
        args: SqlArgs,
        distinct: Boolean,
    ): Expr? = aggregateRules[routineRef]?.invoke(args, distinct)

    /**
     * List of special form rules. See [org.partiql.planner.Header] for the derivations.
     */
    public open val rules: Map<String, SqlCallFn> =
        mapOf(
            "not" to ::notFn,
            "exists" to { args -> existsSubquery(args) ?: default("exists", args) },
            "pos" to ::posFn,
            "neg" to ::negFn,
            "eq" to ::eqFn,
            "ne" to ::neFn,
            "and" to ::andFn,
            "or" to ::orFn,
            "lt" to ::ltFn,
            "lte" to ::lteFn,
            "gt" to ::gtFn,
            "gte" to ::gteFn,
            "plus" to ::plusFn,
            "minus" to ::minusFn,
            "times" to ::timesFn,
            "divide" to ::divFn,
            "mod" to ::modFn,
            "modulo" to ::modFn,
            "concat" to ::concatFn,
            "bitwise_and" to ::bitwiseAnd,
            // DATE_ADD
            "date_add_year" to { args -> dateAdd(DatetimeField.YEAR(), args) },
            "date_add_month" to { args -> dateAdd(DatetimeField.MONTH(), args) },
            "date_add_day" to { args -> dateAdd(DatetimeField.DAY(), args) },
            "date_add_hour" to { args -> dateAdd(DatetimeField.HOUR(), args) },
            "date_add_minute" to { args -> dateAdd(DatetimeField.MINUTE(), args) },
            "date_add_second" to { args -> dateAdd(DatetimeField.SECOND(), args) },
            // DATE_DIFF
            "date_diff_year" to { args -> dateDiff(DatetimeField.YEAR(), args) },
            "date_diff_month" to { args -> dateDiff(DatetimeField.MONTH(), args) },
            "date_diff_day" to { args -> dateDiff(DatetimeField.DAY(), args) },
            "date_diff_hour" to { args -> dateDiff(DatetimeField.HOUR(), args) },
            "date_diff_minute" to { args -> dateDiff(DatetimeField.MINUTE(), args) },
            "date_diff_second" to { args -> dateDiff(DatetimeField.SECOND(), args) },
            // LIKE
            "like" to { args -> like(args, escape = false) },
            "like_escape" to { args -> like(args, escape = true) },
            // IS NULL/MISSING
            "is_null" to { args -> exprNullPredicate(args[0].expr, not = false) },
            "is_missing" to { args -> exprMissingPredicate(args[0].expr, not = false) },
            // TODO look at types supported here. we may need to add more or modify
            // IS <type>
            "is_bool" to { args -> exprIsType(args[0].expr, DataType.BOOL(), not = false) },
            "is_int8" to { args -> exprIsType(args[0].expr, DataType.TINYINT(), not = false) },
            "is_int16" to { args -> exprIsType(args[0].expr, DataType.SMALLINT(), not = false) },
            "is_int32" to { args -> exprIsType(args[0].expr, DataType.INT(), not = false) },
            "is_int64" to { args -> exprIsType(args[0].expr, DataType.BIGINT(), not = false) },
            "is_int" to { args -> exprIsType(args[0].expr, DataType.INT(), not = false) },
            "is_decimal" to { args -> exprIsType(args[0].expr, DataType.DECIMAL(), not = false) },
            "is_float32" to { args -> exprIsType(args[0].expr, DataType.FLOAT(), not = false) },
            "is_float64" to { args -> exprIsType(args[0].expr, DataType.DOUBLE_PRECISION(), not = false) },
            "is_char" to { args -> exprIsType(args[0].expr, DataType.CHAR(), not = false) },
            "is_string" to { args -> exprIsType(args[0].expr, DataType.STRING(), not = false) },
            "is_blob" to { args -> exprIsType(args[0].expr, DataType.BLOB(), not = false) },
            "is_clob" to { args -> exprIsType(args[0].expr, DataType.CLOB(), not = false) },
            "is_date" to { args -> exprIsType(args[0].expr, DataType.DATE(), not = false) },
            "is_time" to { args -> exprIsType(args[0].expr, DataType.TIME(), not = false) },
            "is_timeWithTz" to { args -> exprIsType(args[0].expr, DataType.TIME_WITH_TIME_ZONE(), not = false) },
            "is_timestamp" to { args -> exprIsType(args[0].expr, DataType.TIMESTAMP(), not = false) },
            "is_timestampWithTz" to { args -> exprIsType(args[0].expr, DataType.TIMESTAMP_WITH_TIME_ZONE(), not = false) },
            "is_interval" to { args -> exprIsType(args[0].expr, DataType.INTERVAL(), not = false) },
            "is_bag" to { args -> exprIsType(args[0].expr, DataType.BAG(), not = false) },
            "is_list" to { args -> exprIsType(args[0].expr, DataType.LIST(), not = false) },
            "is_struct" to { args -> exprIsType(args[0].expr, DataType.STRUCT(), not = false) },
            // Trim
            "trim" to { args -> trim(args, TrimSpec.BOTH()) },
            "trim_chars" to { args -> trim(args, TrimSpec.BOTH()) },
            "trim_leading" to { args -> trim(args, TrimSpec.LEADING()) },
            "trim_leading_chars" to { args -> trim(args, TrimSpec.LEADING()) },
            "trim_trailing" to { args -> trim(args, TrimSpec.TRAILING()) },
            "trim_trailing_chars" to { args -> trim(args, TrimSpec.TRAILING()) },
            // Session Attributes
            "current_user" to sessionAttribute(SessionAttribute.CURRENT_USER()),
            "current_date" to sessionAttribute(SessionAttribute.CURRENT_DATE()),
            // in collection
            "in_collection" to { args -> inCollection(args) },
            "sql_in_collection" to { args -> inCollection(args) },
            // between
            "between" to { args -> between(args) },
            // ABS for intervals and numbers
            "abs" to { args -> abs(args) },
            // EXTRACT
            "extract_year" to { args -> extract(DatetimeField.YEAR(), args) },
            "extract_month" to { args -> extract(DatetimeField.MONTH(), args) },
            "extract_day" to { args -> extract(DatetimeField.DAY(), args) },
            "extract_hour" to { args -> extract(DatetimeField.HOUR(), args) },
            "extract_minute" to { args -> extract(DatetimeField.MINUTE(), args) },
            "extract_second" to { args -> extract(DatetimeField.SECOND(), args) },
            // OVERLAPS
            "overlaps" to { args -> overlaps(args) },
            // String value functions
            "substring" to { args -> substring(args) },
            "position" to { args -> position(args) },
            "char_length" to { args -> charLength(args) },
            "replace" to { args -> replace(args) },
            "split" to { args -> split(args) },
            "upper" to { args -> upper(args) },
            "lower" to { args -> lower(args) },
        )

    private fun removeSystemPrefix(name: String): String {
        return name.removePrefix(HIDDEN_FN_PREFIX)
    }

    public fun retarget(
        name: String,
        args: SqlArgs,
    ): Expr {
        val normalizedName = removeSystemPrefix(name)
        val rule = rules[normalizedName]
        return if (rule == null) {
            // use default translations
            default(normalizedName, args)
        } else {
            // use special rule
            rule(args)
        }
    }

    /**
     * Translates a call with a [typedRules] entry for [name], else falls back to [retarget] without the return type.
     */
    public fun retarget(
        name: String,
        args: SqlArgs,
        returnType: PType,
    ): Expr = typedRule(name)?.invoke(args, returnType) ?: retarget(name, args)

    /**
     * Translates a SQL/JSON operator. By default it is written in SQL:2023's syntax, as PartiQL reads it; each engine
     * target overrides this with its own functions. It is `internal` while the operators are experimental
     * (https://github.com/partiql/partiql-scribe/issues/269).
     */
    @Suppress("DEPRECATION")
    internal open fun json(call: JsonCall): Expr =
        when (call) {
            is JsonCall.Parse -> exprJsonParse(call.text.expr)
            is JsonCall.Value ->
                exprJsonValue(
                    call.input.expr,
                    call.path.toSqlJson(),
                    // STRING is the default RETURNING type
                    returning = call.returningType.takeIf { call.returning.code() != PType.STRING },
                )
            is JsonCall.Query ->
                exprJsonQuery(
                    call.input.expr,
                    call.path.toSqlJson(),
                    wrapper = if (call.wrapper) JsonWrapper.UNCONDITIONAL() else null,
                )
            is JsonCall.Exists -> exprJsonExists(call.input.expr, call.path.toSqlJson())
        }

    public open fun default(
        name: String,
        args: SqlArgs,
    ): Expr {
        return exprCall(
            function = Identifier.delimited(name),
            args = args.map { it.expr },
        )
    }

    private fun sessionAttribute(attribute: SessionAttribute): SqlCallFn {
        return { _ -> exprSessionAttribute(attribute) }
    }

    public open fun unary(
        op: String,
        args: SqlArgs,
    ): Expr {
        if (args.size != 1) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(ScribeProblem.INVALID_PLAN, "Unary operator '$op' requires exactly 1 argument"),
            )
        }
        return exprOperator(symbol = op, lhs = null, rhs = args[0].expr)
    }

    public open fun binary(
        op: String,
        args: SqlArgs,
    ): Expr {
        if (args.size != 2) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(ScribeProblem.INVALID_PLAN, "Binary operator '$op' requires exactly 2 arguments"),
            )
        }
        return exprOperator(symbol = op, args[0].expr, args[1].expr)
    }

    private fun Boolean?.flip(): Boolean =
        when (this) {
            null -> true
            else -> !this
        }

    /**
     * Push the negation down if possible.
     * For example : NOT 1 is NULL -> 1 is NOT NULL.
     *
     * TODO: could consider removing redundant boolean expressions here. E.g.
     *  - NOT NOT <expr> -> <expr>
     *  - NOT false -> true
     *  - NOT true -> false
     * (this constant-folding step really should have been done at an earlier stage)
     */
    public open fun notFn(args: SqlArgs): Expr {
        // Check to replace NOT (x = y) with x <> y
        val arg = args[0].expr
        return when (arg) {
            is ExprOperator -> {
                if (arg.symbol == "=" && arg.lhs != null) {
                    exprOperator("<>", arg.lhs, arg.rhs)
                } else {
                    unary("NOT", args)
                }
            }
            is ExprBetween -> exprBetween(arg.value, arg.from, arg.to, arg.isNot.flip())
            is ExprInCollection -> {
                val lhs =
                    when (val l = arg.lhs) {
                        is ExprArray -> exprRowValue(l.values)
                        else -> l
                    }
                val rhs =
                    when (val coll = arg.rhs) {
                        is ExprArray -> exprRowValue(coll.values.map { arrayToRowValue(it) })
                        else -> coll
                    }
                exprInCollection(lhs, rhs, arg.isNot.flip())
            }
            is ExprIsType -> exprIsType(arg.value, arg.type, arg.isNot.flip())
            is ExprLike -> exprLike(arg.value, arg.pattern, arg.escape, arg.isNot.flip())
            is ExprNullPredicate -> exprNullPredicate(arg.value, arg.isNot.flip())
            is ExprMissingPredicate -> exprMissingPredicate(arg.value, arg.isNot.flip())
            else -> exprNot(args[0].expr)
        }
    }

    public open fun posFn(args: SqlArgs): Expr = unary("+", args)

    public open fun negFn(args: SqlArgs): Expr = unary("-", args)

    public open fun eqFn(args: SqlArgs): Expr = binary("=", args)

    public open fun neFn(args: SqlArgs): Expr = binary("!=", args)

    public open fun andFn(args: SqlArgs): Expr = binary("AND", args)

    public open fun orFn(args: SqlArgs): Expr = binary("OR", args)

    public open fun ltFn(args: SqlArgs): Expr = binary("<", args)

    public open fun lteFn(args: SqlArgs): Expr = binary("<=", args)

    public open fun gtFn(args: SqlArgs): Expr = binary(">", args)

    public open fun gteFn(args: SqlArgs): Expr = binary(">=", args)

    public open fun plusFn(args: SqlArgs): Expr = binary("+", args)

    public open fun minusFn(args: SqlArgs): Expr = binary("-", args)

    public open fun timesFn(args: SqlArgs): Expr = binary("*", args)

    public open fun divFn(args: SqlArgs): Expr = binary("/", args)

    public open fun modFn(args: SqlArgs): Expr = binary("%", args)

    public open fun concatFn(args: SqlArgs): Expr = binary("||", args)

    public open fun bitwiseAnd(args: SqlArgs): Expr = binary("&", args)

    public open fun dateAdd(
        part: DatetimeField,
        args: SqlArgs,
    ): Expr {
        val call = Identifier.regular("DATE_ADD")
        val arg0 = exprLit(Literal.string(part.name().uppercase()))
        val arg1 = args[0].expr
        val arg2 = args[1].expr
        return exprCall(call, listOf(arg0, arg1, arg2))
    }

    public open fun dateDiff(
        part: DatetimeField,
        args: SqlArgs,
    ): Expr {
        val call = Identifier.regular("DATE_DIFF")
        val arg0 = exprLit(Literal.string(part.name().uppercase()))
        val arg1 = args[0].expr
        val arg2 = args[1].expr
        return exprCall(call, listOf(arg0, arg1, arg2))
    }

    // functions to operator
    public open fun inCollection(args: SqlArgs): Expr {
        // PartiQL: `x IN <empty>` is false even when x is NULL (`NOT IN` is true). SQL has no empty IN list.
        when (val rhs = args[1].expr) {
            is ExprArray, is ExprBag -> if (rhs.children.isEmpty()) return exprLit(Literal.bool(false))
            else -> {}
        }
        val lhs =
            when (val arg0 = args[0].expr) {
                is ExprArray -> exprRowValue(arg0.values)
                else -> arg0
            }
        val rhs =
            when (val arg1 = args[1].expr) {
                is ExprArray -> exprRowValue(arg1.values.map { arrayToRowValue(it) })
                else -> arg1
            }
        return exprInCollection(lhs, rhs, false)
    }

    private fun arrayToRowValue(expr: Expr): Expr =
        when (expr) {
            is ExprArray -> exprRowValue(expr.values)
            else -> expr
        }

    public open fun between(args: SqlArgs): Expr = exprBetween(args[0].expr, args[1].expr, args[2].expr, false)

    public open fun like(
        args: SqlArgs,
        escape: Boolean,
    ): Expr {
        val arg0 = args[0].expr
        val arg1 = args[1].expr
        val arg2 = if (escape) args[2].expr else null
        return exprLike(arg0, arg1, arg2, false)
    }

    /**
     * SQL TRIM — TRIM( [ BOTH | LEADING | TRAILING ] [<chars> FROM ] <value> )
     */
    public open fun trim(
        args: SqlArgs,
        spec: TrimSpec,
    ): Expr {
        return when (args.size) {
            1 -> {
                val value = args[0].expr
                exprTrim(value, null, spec)
            }
            2 -> {
                val value = args[0].expr
                val chars = args[1].expr
                exprTrim(value, chars, spec)
            }
            else ->
                listener.reportAndThrow(
                    ScribeProblem.simpleError(ScribeProblem.INVALID_PLAN, "Unsupported trim(...) with arity ${args.size}"),
                )
        }
    }

    /**
     * SQL ABS — ABS( <value> )
     */
    public open fun abs(args: SqlArgs): Expr {
        val call = Identifier.regular("ABS")
        return exprCall(call, listOf(args[0].expr))
    }

    /**
     * SQL EXTRACT — EXTRACT( <field> FROM <source> )
     */
    public open fun extract(
        field: DatetimeField,
        args: SqlArgs,
    ): Expr {
        return exprExtract(field, args[0].expr)
    }

    /**
     * SQL OVERLAPS — (<start1>, <end1>) OVERLAPS (<start2>, <end2>)
     */
    public open fun overlaps(args: SqlArgs): Expr {
        return exprOverlaps(args[0].expr, args[1].expr)
    }

    /**
     * SQL SUBSTRING — SUBSTRING( <value> FROM <start> [ FOR <length> ] )
     *
     * PartiQL follows the SQL-92 substring semantics implemented by PLK: the planner lowers `SUBSTRING` to the
     * `substring` function with a start position that defaults to 1 when omitted, so [args] always has at least the
     * value and start. Starts less than 1 are clamped to the beginning using the SQL-standard length arithmetic, and a
     * negative length raises a substring error.
     */
    public open fun substring(args: SqlArgs): Expr {
        val value = args[0].expr
        val start = args.getOrNull(1)?.expr
        val length = args.getOrNull(2)?.expr
        return exprSubstring(value, start, length)
    }

    /**
     * SQL POSITION — POSITION( <substring> IN <string> )
     *
     * Returns the 1-based starting position of the first occurrence of <substring> within <string>, or 0 when
     * <substring> is not found. [args] is `[<substring>, <string>]`.
     */
    public open fun position(args: SqlArgs): Expr {
        return exprPosition(args[0].expr, args[1].expr)
    }

    /**
     * SQL CHAR_LENGTH — CHAR_LENGTH( <value> )
     *
     * Returns the length of <value> in characters (code points), not bytes.
     */
    public open fun charLength(args: SqlArgs): Expr {
        val call = Identifier.regular("CHAR_LENGTH")
        return exprCall(call, listOf(args[0].expr))
    }

    /**
     * REPLACE( <value>, <from>, <to> )
     *
     * Registered so the function name is emitted as an unquoted, uppercase regular identifier rather than falling
     * through to [default], which delimits (quotes) the name.
     */
    public open fun replace(args: SqlArgs): Expr {
        val call = Identifier.regular("REPLACE")
        return exprCall(call, args.map { it.expr })
    }

    /**
     * UPPER( <string> )
     *
     * Registered so targets can override it (e.g. Redshift casts a string read from SUPER first). The default is the
     * same as falling through to [default], so the output of a target that doesn't override it is unchanged. This is a
     * name rule, so it also handles any routine named `upper` that has no [routineRules] entry (e.g. from an extension
     * catalog); use [routineRules] to translate one specific routine.
     */
    public open fun upper(args: SqlArgs): Expr = default("upper", args)

    /**
     * LOWER( <string> )
     *
     * Registered so targets can override it (e.g. Redshift casts a string read from SUPER first). The default is the
     * same as falling through to [default], so the output of a target that doesn't override it is unchanged. This is a
     * name rule, so it also handles any routine named `lower` that has no [routineRules] entry (e.g. from an extension
     * catalog); use [routineRules] to translate one specific routine.
     */
    public open fun lower(args: SqlArgs): Expr = default("lower", args)

    /**
     * SPLIT( <string>, <delimiter> )
     *
     * Registered so the function name is emitted as an unquoted, uppercase regular identifier rather than falling
     * through to [default], which delimits (quotes) the name. Targets whose `split` semantics differ from PartiQL's
     * literal-delimiter match override this (e.g. Spark's takes a regex).
     */
    public open fun split(args: SqlArgs): Expr {
        val call = Identifier.regular("SPLIT")
        return exprCall(call, args.map { it.expr })
    }
}

/**
 * Classifies the `in_collection` arguments `[<value>, <rhs>]` for a target that cannot apply SQL `IN` to an array
 * value. Returns `(value, collection)` when `<rhs>` is a runtime array value (a column, function result, path, ...)
 * — i.e. array membership `<value> IN <array>` — and `null` when `<rhs>` is a literal in-list or a subquery, which
 * every engine expresses with the native `IN` operator.
 *
 * SQL targets whose `IN` only accepts a value list or subquery on the right (Trino, Spark, Redshift) call this from
 * their [SqlCalls.inCollection] override to emit an array-membership function instead. It is `internal` so it stays
 * out of the public API surface.
 */
internal fun inCollectionArrayOperands(args: SqlArgs): Pair<Expr, Expr>? {
    val rhs = args[1].expr
    // Literal in-list (the planner normalizes `(...)`, `[...]`, `<< ... >>` to an array/bag) or a subquery: native IN.
    if (rhs is ExprArray || rhs is ExprBag || rhs is ExprQuerySet) {
        return null
    }
    // Otherwise this is array membership only when the right side is actually a collection type.
    return when (args[1].type.code()) {
        PType.ARRAY, PType.BAG -> args[0].expr to rhs
        else -> null
    }
}

/**
 * True when both operands are exact integers (TINYINT, SMALLINT, INTEGER, BIGINT). PartiQL integer division then
 * truncates toward zero and returns an integer.
 */
internal fun integerOperands(args: SqlArgs): Boolean = args.size == 2 && args.all { it.type.code() in INTEGER_TYPE_CODES }

private val INTEGER_TYPE_CODES = setOf(PType.TINYINT, PType.SMALLINT, PType.INTEGER, PType.BIGINT)

/**
 * `EXISTS (<subquery>)`: the planner lowers it to `exists(<subquery>)`, which targets otherwise rewrite to a
 * collection-size check (`cardinality(...) > 0`), invalid for a subquery (#179). Returns the [MARKER_EXISTS] call for a
 * subquery argument, and `null` for a collection argument.
 */
internal fun existsSubquery(args: SqlArgs): Expr? =
    (args.firstOrNull()?.expr as? ExprQuerySet)?.let { exprCall(Identifier.regular(MARKER_EXISTS), listOf(it)) }
