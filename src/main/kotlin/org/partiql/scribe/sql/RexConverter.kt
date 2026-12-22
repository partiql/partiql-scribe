package org.partiql.scribe.sql

import org.partiql.ast.Ast.exprArray
import org.partiql.ast.Ast.exprBag
import org.partiql.ast.Ast.exprCase
import org.partiql.ast.Ast.exprCaseBranch
import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprCoalesce
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprNullIf
import org.partiql.ast.Ast.exprPath
import org.partiql.ast.Ast.exprPathStepElement
import org.partiql.ast.Ast.exprPathStepField
import org.partiql.ast.Ast.exprQuerySet
import org.partiql.ast.Ast.exprStruct
import org.partiql.ast.Ast.exprStructField
import org.partiql.ast.Ast.exprVarRef
import org.partiql.ast.Ast.queryBodySetOp
import org.partiql.ast.Ast.setOp
import org.partiql.ast.DataType
import org.partiql.ast.DatetimeField
import org.partiql.ast.Identifier
import org.partiql.ast.Identifier.Simple.regular
import org.partiql.ast.IntervalQualifier
import org.partiql.ast.Literal
import org.partiql.ast.SetOpType
import org.partiql.ast.SetQuantifier
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprMap
import org.partiql.ast.expr.ExprPath
import org.partiql.plan.Operator
import org.partiql.plan.OperatorVisitor
import org.partiql.plan.rel.Rel
import org.partiql.plan.rel.RelRecursiveUnion
import org.partiql.plan.rex.Rex
import org.partiql.plan.rex.RexArray
import org.partiql.plan.rex.RexBag
import org.partiql.plan.rex.RexCall
import org.partiql.plan.rex.RexCase
import org.partiql.plan.rex.RexCast
import org.partiql.plan.rex.RexCoalesce
import org.partiql.plan.rex.RexDispatch
import org.partiql.plan.rex.RexError
import org.partiql.plan.rex.RexLit
import org.partiql.plan.rex.RexMap
import org.partiql.plan.rex.RexNullIf
import org.partiql.plan.rex.RexPathIndex
import org.partiql.plan.rex.RexPathKey
import org.partiql.plan.rex.RexPathSymbol
import org.partiql.plan.rex.RexPivot
import org.partiql.plan.rex.RexSelect
import org.partiql.plan.rex.RexSpread
import org.partiql.plan.rex.RexStruct
import org.partiql.plan.rex.RexSubquery
import org.partiql.plan.rex.RexSubqueryComp
import org.partiql.plan.rex.RexSubqueryIn
import org.partiql.plan.rex.RexSubqueryTest
import org.partiql.plan.rex.RexTable
import org.partiql.plan.rex.RexVar
import org.partiql.plan.rex.RexWorkingTable
import org.partiql.scribe.HIDDEN_FN_PREFIX
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.problems.ScribeProblemListener
import org.partiql.scribe.sql.utils.isCorrelatedSubqueryWithWindow
import org.partiql.scribe.sql.utils.unsupported
import org.partiql.spi.types.IntervalCode
import org.partiql.spi.types.PType
import org.partiql.spi.types.PTypeField
import org.partiql.spi.value.Datum
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.absoluteValue

public typealias TypeEnv = List<PTypeField>

/**
 * Locals for [RexVar] resolution in Scribe
 *
 * Background:
 * During planning, [RexVar.scope] tracks depth from variable resolution (0=current, 1=parent, etc.).
 * Currently, scopes are stacked when visiting subqueries by [PlanTyper.visitRexOpSubquery] and [PlanTyper.visitRexOpSelect],
 * CTEs by [PlanTyper.visitRelOpWith] and joins by [PlanTyper.visitRelOpJoin].
 *
 * E.g
 * For correlated subqueries: field name from outer query have scope=1.
 * For CTEs: CTE names are currently modeled as an extra Rel and have different scope.
 * For JOIN: JOIN different scopes for left table and right table where right table has deeper scope as left cannot reference right variables.
 *
 * Problem:
 * Previously, Scribe ignores the field [RexVar.scope] during resolution, causing issues for correlated subquery.
 * but not WITH/JOIN (which have field type info in [rel.type.fields] from [RelScan]).
 *
 * After this fix:
 * Scribe respects scope in [RexVar]. [Locals.outer] holds parent field type information, and [Locals.ctes] stores
 * the common expression table names as the parent field name is not correct.
 * Now, we need to create RelConverter which takes [outer], a stack of outer schemas [Locals]. !!!Currently in PartiQL Scribe,
 * we simulate how scopes are stacked in PLK mentioned above. Changes to PLK's scope logic may break this index-based approach.!!!
 */

public class Locals(
    public val env: TypeEnv,
    public val aggregations: List<Expr> = emptyList(),
    public val windowFunctions: List<Expr> = emptyList(),
    internal val outer: List<Locals> = emptyList(),
    internal val ctes: List<String> = emptyList(),
) {
    private var windowFuncOffset: Int = -1

    /**
     * True for the scope of the root query (see [PlanToAst.apply]). The converters of subqueries add scopes to it.
     */
    internal var root: Boolean = false

    init {
        windowFuncOffset = env.indexOfFirst { it.name.startsWith("\$window_func_") }
    }

    @JvmOverloads
    public fun getExprOrNull(
        offset: Int,
        scope: Int = 0,
    ): Expr? {
        val targetLocals = getScope(scope) ?: return null

        // Handle aggregation first as RelAggregate creates a new schema with aggregations plus group keys
        if (targetLocals.aggregations.isNotEmpty() && offset < targetLocals.aggregations.size) {
            return targetLocals.aggregations.getOrNull(offset)
        }

        if (targetLocals.ctes.isNotEmpty()) {
            // A scope with CTEs resolves offsets exclusively against its CTE list, mirroring the
            // aggregation branch above: both return from this branch, so env is never consulted
            // once CTEs are present. getOrNull (not a direct index) honors this method's nullable
            // contract, returning null on an out-of-range offset instead of throwing
            // IndexOutOfBoundsException.
            val cte = targetLocals.ctes.getOrNull(offset) ?: return null
            return exprVarRef(
                identifier = binder(cte),
                isQualified = false,
            )
        }

        val binding = targetLocals.env.getOrNull(offset)

        return if (binding != null) {
            if (binding.name.startsWith("\$window_func_")) {
                targetLocals.windowFunctions.getOrNull(offset - windowFuncOffset)
            } else {
                return exprVarRef(
                    identifier = binder(binding.name),
                    isQualified = false,
                )
            }
        } else {
            null
        }
    }

    /**
     * @return true if the scope [depth] scopes out (0 is this scope) binds the common table expressions of a WITH clause.
     */
    internal fun isWithScope(depth: Int): Boolean = getScope(depth)?.ctes?.isNotEmpty() == true

    private fun getScope(depth: Int): Locals? {
        return when (depth) {
            0 -> this
            else -> outer.takeIf { it.isNotEmpty() }?.last()?.getScope(depth - 1)
        }
    }

    private fun binder(symbol: String): Identifier = Identifier.delimited(symbol)

    public companion object {
        public val EMPTY: Locals = Locals(env = emptyList(), aggregations = emptyList(), windowFunctions = emptyList())
    }
}

/** The cast targets [RexConverter.visitCast] prints as the operand itself. */
private val TRANSPARENT_CASTS = setOf(PType.DYNAMIC, PType.BAG)

/** The comparison functions by name, without [HIDDEN_FN_PREFIX], and the operator a user writes for each. */
private val COMPARISON_SYMBOLS =
    mapOf("eq" to "=", "ne" to "<>", "lt" to "<", "lte" to "<=", "gt" to ">", "gte" to ">=", "between" to "BETWEEN")

/**
 * The operator functions by name, without [HIDDEN_FN_PREFIX], and the operator a user writes for each. The names follow
 * the planner's binary and unary operator functions.
 */
private val OPERATOR_SYMBOLS =
    COMPARISON_SYMBOLS +
        mapOf(
            "plus" to "+", "minus" to "-", "times" to "*", "divide" to "/", "concat" to "||", "bitwise_and" to "&",
            "neg" to "-", "pos" to "+",
        )

/** The comparison functions and operators, by name without [HIDDEN_FN_PREFIX]. */
private val COMPARISONS = COMPARISON_SYMBOLS.keys + setOf("in_collection", "sql_in_collection")

private const val UNSPECIFIED_LENGTH = "UNSPECIFIED_LENGTH"
private const val UNSPECIFIED_PRECISION = "UNSPECIFIED_PRECISION"
private const val UNSPECIFIED_SCALE = "UNSPECIFIED_SCALE"
private const val UNSPECIFIED_FRACTIONAL_PRECISION = "UNSPECIFIED_FRACTIONAL_PRECISION"

internal const val MONTHS_PER_YEAR = 12L
internal const val SECONDS_PER_MINUTE = 60L
internal const val MINUTES_PER_HOUR = 60L
internal const val HOURS_PER_DAY = 24L
internal const val SECONDS_PER_HOUR = SECONDS_PER_MINUTE * MINUTES_PER_HOUR
internal const val SECONDS_PER_DAY = SECONDS_PER_HOUR * HOURS_PER_DAY
internal const val NANOS_PER_SECOND = 1_000_000_000L

public open class RexConverter(
    private val transform: PlanToAst,
    private val locals: Locals,
    private val context: ScribeContext,
) : OperatorVisitor<Expr, Unit> {
    internal val listener: ScribeProblemListener = context.getProblemListener()

    /**
     * Convert a [Rex] to an [Expr].
     */
    public fun apply(rex: Rex): Expr = rex.accept(this, Unit)

    override fun defaultReturn(
        operator: Operator,
        ctx: Unit,
    ): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "$operator is not yet supported",
            ),
        )
    }

    override fun defaultVisit(
        operator: Operator,
        ctx: Unit,
    ): Expr {
        return defaultReturn(operator, ctx)
    }

    public open fun visitRex(
        rex: Rex,
        ctx: Unit,
    ): Expr {
        return visit(rex, ctx)
    }

    override fun visitArray(
        rex: RexArray,
        ctx: Unit,
    ): Expr {
        rejectCollectionSubquery("an element of an array", rex.values)
        val values = rex.values.map { visitRex(it, ctx) }
        return exprArray(values)
    }

    override fun visitBag(
        rex: RexBag,
        ctx: Unit,
    ): Expr {
        rejectCollectionSubquery("an element of a bag", rex.values)
        val values = rex.values.map { visitRex(it, ctx) }
        return exprBag(values)
    }

    override fun visitCall(
        rex: RexCall,
        ctx: Unit,
    ): Expr {
        hiddenJsonCall(rex)?.let { return it }
        rejectJsonComparison(rex)
        val fn = rex.function
        rejectCollectionSubqueryArgument(fn.signature.name, rex.args)
        val args = rex.args.map { SqlArg(visitRex(it, ctx), it.type.pType) }
        return transform.getFunction(rex.routineRef, fn.signature.name, args, rex.type.pType)
    }

    /**
     * PLK lowers the SQL/JSON operators to hidden functions, which a target translates from a [JsonCall]; it also wraps
     * the root of some path wildcards in a hidden check, which no target translates. Returns null for any other call.
     */
    internal fun hiddenJsonCall(rex: RexCall): Expr? {
        val name = rex.function.signature.name
        if (name == JsonCalls.PATH_WILDCARD_CHECK) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                    message = "A [*] or .* path step on a value whose type isn't known when the query is compiled is not supported yet",
                ),
            )
        }
        if (!JsonCalls.isJsonOperator(name)) return null
        if (jsonNesting == JsonCalls.MAX_NESTING) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                    message = "More than ${JsonCalls.MAX_NESTING} SQL/JSON operators nested in one another is not supported",
                ),
            )
        }
        jsonNesting++
        try {
            val call = JsonCalls.read(rex, listener, { SqlArg(visitRex(it, Unit), it.type.pType) }, { it.toDataType() })
            return transform.getJson(call)
        } finally {
            jsonNesting--
        }
    }

    /**
     * Whether the target reads a parenthesized subquery argument, `f((SELECT ...))`, as a collection. SQL reads it as a
     * scalar subquery (one row, one column), so the default is false. A target whose language keeps it a collection,
     * like PartiQL, sets this to true; an external target can opt in the same way.
     */
    protected open val collectionSubqueryArguments: Boolean = false

    /**
     * A subquery that returns a collection (a [RexSelect], such as the argument of `SIZE` or a `COLL_*` aggregate) as
     * the argument of a call prints as `f((SELECT ...))`. SQL reads that as a scalar subquery, which would change what
     * the call computes, so it's an error unless [collectionSubqueryArguments] is set. The right side of `IN` and the
     * argument of `EXISTS` are the exceptions, which SQL reads as a set; the left side of `IN` is a scalar position.
     * Every call, dispatch and aggregate conversion runs this check. The planner rejects a subquery in a window
     * function argument, so aggregate window functions don't need it.
     */
    internal fun rejectCollectionSubqueryArgument(
        function: String,
        args: List<Rex>,
    ) {
        val name = function.removePrefix(HIDDEN_FN_PREFIX)
        when (name) {
            "in_collection", "sql_in_collection" -> rejectCollectionSubquery("the left operand of IN", args.take(1))
            "exists" -> {}
            else -> {
                val position = OPERATOR_SYMBOLS[name]?.let { "an operand of $it" } ?: "an argument of ${name.uppercase()}"
                rejectCollectionSubquery(position, args)
            }
        }
    }

    /**
     * The planner makes a subquery in a scalar position (an operator operand, a bag or array element, a `CASE`,
     * `CAST`, `COALESCE` or `NULLIF` operand, a struct or map value, or a path root) a scalar subquery only for a SQL
     * `SELECT`; a `SELECT VALUE` or set operation stays a collection ([RexSelect]). It prints as `(SELECT ...)`, which
     * a SQL target reads as a scalar subquery, so it's an error there unless [collectionSubqueryArguments] is set.
     * [where] names the position in the message.
     */
    internal fun rejectCollectionSubquery(
        where: String,
        values: Collection<Rex>,
    ) {
        if (collectionSubqueryArguments || values.none(::isCollectionSubquery)) return
        unsupported("A subquery that returns a collection as $where is not supported")
    }

    /**
     * A subquery that returns a collection, other than a reference to a recursive WITH list element. A cast to DYNAMIC
     * or BAG, such as the one the planner puts around a comparison operand, prints as its operand, so it's looked
     * through.
     */
    private fun isCollectionSubquery(rex: Rex): Boolean =
        when (rex) {
            is RexSelect -> rex.input !is RelRecursiveUnion
            is RexCast -> rex.target.code() in TRANSPARENT_CASTS && isCollectionSubquery(rex.operand)
            else -> false
        }

    /** How many SQL/JSON operators enclose the one being converted. */
    private var jsonNesting = 0

    /**
     * Comparing, grouping or ordering a value of type JSON isn't specified by the JSON type RFC (partiql/partiql-lang#107)
     * yet, and PLK raises FEATURE_NOT_SUPPORTED for it, so a comparison with an operand of type JSON is an error rather
     * than each engine's own comparison.
     */
    internal fun rejectJsonComparison(rex: RexCall) {
        val name = rex.function.signature.name.removePrefix(HIDDEN_FN_PREFIX)
        // The planner casts a comparison's operands to DYNAMIC, so the operand of type JSON is under that cast.
        val isJson = { arg: Rex -> arg.type.pType.code() == PType.JSON || (arg as? RexCast)?.operand?.type?.pType?.code() == PType.JSON }
        if (name in COMPARISONS && rex.args.any(isJson)) rejectComparingJson()
    }

    /** `NULLIF` compares its operands, like `=`, so an operand of type JSON is an error (see [rejectJsonComparison]). */
    internal fun rejectJsonNullIf(rex: RexNullIf) {
        if (rex.v1.type.pType.code() == PType.JSON || rex.v2.type.pType.code() == PType.JSON) rejectComparingJson()
    }

    private fun rejectComparingJson(): Nothing =
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "Comparing a value of type JSON is not supported",
            ),
        )

    override fun visitCase(
        rex: RexCase,
        ctx: Unit,
    ): Expr {
        rejectCaseCollectionSubquery(rex)
        val matchExpr = rex.match?.let { visitRex(it, ctx) }
        val default = rex.default?.let { visitRex(it, ctx) }
        val branches =
            rex.branches.map {
                val condition = visitRex(it.condition, ctx)
                val result = visitRex(it.result, ctx)
                exprCaseBranch(condition, result)
            }
        return exprCase(matchExpr, branches, default)
    }

    internal fun rejectCaseCollectionSubquery(rex: RexCase) {
        val operands = listOfNotNull(rex.match, rex.default) + rex.branches.flatMap { listOf(it.condition, it.result) }
        rejectCollectionSubquery("a CASE operand", operands)
    }

    internal fun PType.unspecifiedLength(): Boolean = metas[UNSPECIFIED_LENGTH] == true

    internal fun PType.unspecifiedPrecision(): Boolean = metas[UNSPECIFIED_PRECISION] == true

    internal fun PType.unspecifiedScale(): Boolean = metas[UNSPECIFIED_SCALE] == true

    internal fun PType.unspecifiedFractionalPrecision(): Boolean = metas[UNSPECIFIED_FRACTIONAL_PRECISION] == true

    internal fun PType.toDataType(): DataType? {
        val pType = this
        return when (pType.code()) {
            // BOOL type
            PType.BOOL -> DataType.BOOL()
            // INTEGER types
            PType.TINYINT -> DataType.TINYINT()
            PType.SMALLINT -> DataType.SMALLINT()
            PType.INTEGER -> DataType.INT()
            PType.BIGINT -> DataType.BIGINT()
            // DECIMAL types
            PType.NUMERIC -> {
                val noPrecision = pType.unspecifiedPrecision()
                val noScale = pType.unspecifiedScale()
                when {
                    noPrecision && noScale -> DataType.NUMERIC()
                    noScale -> DataType.NUMERIC(pType.precision)
                    noPrecision -> error("Invalid PType in plan $pType has a scale but no precision specified")
                    else -> DataType.NUMERIC(pType.precision, pType.scale)
                }
            }
            PType.DECIMAL -> {
                val noPrecision = pType.unspecifiedPrecision()
                val noScale = pType.unspecifiedScale()
                when {
                    noPrecision && noScale -> DataType.DECIMAL()
                    noScale -> DataType.DECIMAL(pType.precision)
                    noPrecision -> error("Invalid PType in plan $pType has a scale but no precision specified")
                    else -> DataType.DECIMAL(pType.precision, pType.scale)
                }
            }
            // Approximate numeric types
            PType.REAL -> DataType.REAL()
            PType.DOUBLE -> DataType.DOUBLE_PRECISION()
            // String types
            PType.CHAR ->
                when (pType.unspecifiedLength()) {
                    true -> DataType.CHAR()
                    false -> DataType.CHAR(pType.length)
                }
            PType.VARCHAR ->
                when (pType.unspecifiedLength()) {
                    true -> DataType.VARCHAR()
                    false -> DataType.VARCHAR(pType.length)
                }
            PType.STRING -> DataType.STRING()
            // Datetime types
            PType.DATE -> DataType.DATE()
            PType.TIME ->
                when (pType.unspecifiedPrecision()) {
                    true -> DataType.TIME()
                    false -> DataType.TIME(pType.precision)
                }
            PType.TIMEZ ->
                when (pType.unspecifiedPrecision()) {
                    true -> DataType.TIME_WITH_TIME_ZONE()
                    false -> DataType.TIME_WITH_TIME_ZONE(pType.precision)
                }
            PType.TIMESTAMP ->
                when (pType.unspecifiedPrecision()) {
                    true -> DataType.TIMESTAMP()
                    false -> DataType.TIMESTAMP(pType.precision)
                }
            PType.TIMESTAMPZ ->
                when (pType.unspecifiedPrecision()) {
                    true -> DataType.TIMESTAMP_WITH_TIME_ZONE()
                    false -> DataType.TIMESTAMP_WITH_TIME_ZONE(pType.precision)
                }
            PType.INTERVAL_YM -> {
                when (pType.intervalCode) {
                    IntervalCode.YEAR -> {
                        DataType.INTERVAL(
                            IntervalQualifier.Single(
                                DatetimeField.YEAR(),
                                pType.retrievePrecision(),
                                null,
                            ),
                        )
                    }
                    IntervalCode.MONTH -> {
                        DataType.INTERVAL(
                            IntervalQualifier.Single(
                                DatetimeField.MONTH(),
                                pType.retrievePrecision(),
                                null,
                            ),
                        )
                    }
                    IntervalCode.YEAR_MONTH -> {
                        DataType.INTERVAL(
                            IntervalQualifier.Range(
                                DatetimeField.YEAR(),
                                pType.retrievePrecision(),
                                DatetimeField.MONTH(),
                                null,
                            ),
                        )
                    }
                    else ->
                        listener.reportAndThrow(
                            ScribeProblem.simpleError(
                                code = ScribeProblem.INVALID_PLAN,
                                message = "Invalid IntervalCode for INTERVAL_YM value: ${pType.intervalCode}",
                            ),
                        )
                }
            }
            PType.INTERVAL_DT -> {
                when (pType.intervalCode) {
                    IntervalCode.DAY -> {
                        DataType.INTERVAL(
                            IntervalQualifier.Single(
                                DatetimeField.DAY(),
                                pType.retrievePrecision(),
                                null,
                            ),
                        )
                    }
                    IntervalCode.HOUR -> {
                        DataType.INTERVAL(
                            IntervalQualifier.Single(
                                DatetimeField.HOUR(),
                                pType.retrievePrecision(),
                                null,
                            ),
                        )
                    }
                    IntervalCode.MINUTE -> {
                        DataType.INTERVAL(
                            IntervalQualifier.Single(
                                DatetimeField.MINUTE(),
                                pType.retrievePrecision(),
                                null,
                            ),
                        )
                    }
                    IntervalCode.SECOND -> {
                        val fracPrecision =
                            if (pType.unspecifiedFractionalPrecision()) {
                                null
                            } else {
                                pType.fractionalPrecision
                            }
                        DataType.INTERVAL(
                            IntervalQualifier.Single(
                                DatetimeField.SECOND(),
                                pType.retrievePrecision(),
                                fracPrecision,
                            ),
                        )
                    }
                    IntervalCode.DAY_HOUR -> {
                        DataType.INTERVAL(
                            IntervalQualifier.Range(
                                DatetimeField.DAY(),
                                pType.retrievePrecision(),
                                DatetimeField.HOUR(),
                                null,
                            ),
                        )
                    }
                    IntervalCode.DAY_MINUTE -> {
                        DataType.INTERVAL(
                            IntervalQualifier.Range(
                                DatetimeField.DAY(),
                                pType.retrievePrecision(),
                                DatetimeField.MINUTE(),
                                null,
                            ),
                        )
                    }
                    IntervalCode.DAY_SECOND -> {
                        val fracPrecision =
                            if (pType.unspecifiedFractionalPrecision()) {
                                null
                            } else {
                                pType.fractionalPrecision
                            }
                        DataType.INTERVAL(
                            IntervalQualifier.Range(
                                DatetimeField.DAY(),
                                pType.retrievePrecision(),
                                DatetimeField.SECOND(),
                                fracPrecision,
                            ),
                        )
                    }
                    IntervalCode.HOUR_MINUTE -> {
                        DataType.INTERVAL(
                            IntervalQualifier.Range(
                                DatetimeField.HOUR(),
                                pType.retrievePrecision(),
                                DatetimeField.MINUTE(),
                                null,
                            ),
                        )
                    }
                    IntervalCode.HOUR_SECOND -> {
                        val fracPrecision =
                            if (pType.unspecifiedFractionalPrecision()) {
                                null
                            } else {
                                pType.fractionalPrecision
                            }
                        DataType.INTERVAL(
                            IntervalQualifier.Range(
                                DatetimeField.HOUR(),
                                pType.retrievePrecision(),
                                DatetimeField.SECOND(),
                                fracPrecision,
                            ),
                        )
                    }
                    IntervalCode.MINUTE_SECOND -> {
                        val fracPrecision =
                            if (pType.unspecifiedFractionalPrecision()) {
                                null
                            } else {
                                pType.fractionalPrecision
                            }
                        DataType.INTERVAL(
                            IntervalQualifier.Range(
                                DatetimeField.MINUTE(),
                                pType.retrievePrecision(),
                                DatetimeField.SECOND(),
                                fracPrecision,
                            ),
                        )
                    }
                    else ->
                        listener.reportAndThrow(
                            ScribeProblem.simpleError(
                                code = ScribeProblem.INVALID_PLAN,
                                message = "Invalid IntervalCode for INTERVAL_DT value: ${pType.intervalCode}",
                            ),
                        )
                }
            }
            PType.MAP -> {
                val keyType = pType.keyType.toDataType()
                val valueType = pType.valueType.toDataType()
                if (keyType == null || valueType == null) {
                    null
                } else {
                    DataType.MAP(keyType, valueType)
                }
            }
            else -> null
        }
    }

    override fun visitCast(
        rex: RexCast,
        ctx: Unit,
    ): Expr {
        val value = visitRex(rex.operand, ctx)
        val targetType = rex.target.toDataType()
        if (targetType == null) {
            when (rex.target.code()) {
                in TRANSPARENT_CASTS -> return value
                else ->
                    listener.reportAndThrow(
                        ScribeProblem.simpleError(
                            code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                            message = "CAST with type ${rex.target.code()} is not yet supported",
                        ),
                    )
            }
        }
        // A cast to DYNAMIC or BAG returns its operand above, so only a printed CAST is a scalar position.
        rejectCollectionSubquery("a CAST operand", listOf(rex.operand))
        return exprCast(
            value = value,
            asType = targetType,
        )
    }

    override fun visitCoalesce(
        rex: RexCoalesce,
        ctx: Unit,
    ): Expr {
        rejectCollectionSubquery("an argument of COALESCE", rex.args)
        val args = rex.args.map { visitRex(it, ctx) }
        return exprCoalesce(args)
    }

    override fun visitDispatch(
        rex: RexDispatch,
        ctx: Unit,
    ): Expr {
        val fn = rex.functions.first()
        rejectCollectionSubqueryArgument(fn.signature.name, rex.args)
        val args = rex.args.map { SqlArg(visitRex(it, ctx), it.type.pType) }
        return transform.getFunction(rex.routineRef, fn.signature.name, args, rex.type.pType)
    }

    override fun visitError(
        rex: RexError,
        ctx: Unit,
    ): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message =
                    "ERROR Rex node indicates there was an error in the plan. " +
                        "Check the PErrorListener used during planning for more error details.",
            ),
        )
    }

    override fun visitLit(
        rex: RexLit,
        ctx: Unit,
    ): Expr {
        // convert plan literal Rex to ast literal Expr
        val datum = rex.datum
        return exprLit(datum.toLiteral())
    }

    private fun PType.retrievePrecision() =
        if (this.unspecifiedPrecision()) {
            null
        } else {
            this.precision
        }

    private fun Datum.toLiteral(): Literal {
        if (this.isNull) {
            return Literal.nul()
        }
        if (this.isMissing) {
            return Literal.missing()
        }
        return when (this.type.code()) {
            // BOOL literal
            PType.BOOL -> Literal.bool(this.boolean)
            // INTEGER literals
            PType.TINYINT -> Literal.intNum(this.byte.toInt()) // TODO define byte fn version in PLK Literal?
            PType.SMALLINT -> Literal.intNum(this.short.toInt()) // TODO define short fn version in PLK Literal?
            PType.INTEGER -> Literal.intNum(this.int)
            PType.BIGINT -> Literal.intNum(this.long)
            // DECIMAL literals
            PType.NUMERIC, PType.DECIMAL -> {
                when (this.type.scale) {
                    0 -> Literal.intNum(this.bigDecimal.unscaledValue())
                    else -> Literal.exactNum(this.bigDecimal)
                }
            }
            // Approximate numeric literals
            PType.REAL -> Literal.approxNum(this.float.toString()) // TODO some possible data loss here?
            PType.DOUBLE -> Literal.approxNum(this.double.toString()) // TODO some possible data loss here?
            // String literals
            PType.CHAR, PType.VARCHAR, PType.STRING -> Literal.string(this.string)
            // Date literal
            PType.DATE -> Literal.typedString(DataType.DATE(), this.localDate.toString())
            PType.TIME ->
                // TODO precision https://github.com/partiql/partiql-scribe/issues/145
                Literal.typedString(DataType.TIME(), this.localTime.format(DateTimeFormatter.ISO_LOCAL_TIME))
            PType.TIMESTAMP ->
                // TODO precision https://github.com/partiql/partiql-scribe/issues/145
                Literal.typedString(
                    DataType.TIMESTAMP(),
                    "${this.localDate} ${this.localTime.format(DateTimeFormatter.ISO_LOCAL_TIME)}",
                )
            PType.TIMEZ -> {
                // TODO precision https://github.com/partiql/partiql-scribe/issues/145
                val offsetString =
                    when (val offset = this.offsetTime.offset) {
                        ZoneOffset.UTC -> "+00:00"
                        else -> offset.toString()
                    }
                Literal.typedString(
                    DataType.TIME_WITH_TIME_ZONE(),
                    "${this.localTime.format(DateTimeFormatter.ISO_LOCAL_TIME)}$offsetString",
                )
            }
            PType.TIMESTAMPZ -> {
                // TODO precision https://github.com/partiql/partiql-scribe/issues/145
                val offsetString =
                    when (val offset = this.offsetTime.offset) {
                        ZoneOffset.UTC -> "+00:00"
                        else -> offset.toString()
                    }
                Literal.typedString(
                    DataType.TIMESTAMP_WITH_TIME_ZONE(),
                    "${this.localDate} ${this.localTime.format(DateTimeFormatter.ISO_LOCAL_TIME)}$offsetString",
                )
            }
            PType.INTERVAL_YM -> {
                val dataType =
                    type.toDataType() ?: listener.reportAndThrow(
                        ScribeProblem.simpleError(
                            code = ScribeProblem.INVALID_PLAN,
                            message = "Cannot convert $type to a DataType",
                        ),
                    )
                when (type.intervalCode) {
                    IntervalCode.YEAR -> {
                        Literal.typedString(
                            dataType,
                            "$years",
                        )
                    }
                    IntervalCode.MONTH -> {
                        Literal.typedString(
                            dataType,
                            "$totalMonths",
                        )
                    }
                    IntervalCode.YEAR_MONTH -> {
                        Literal.typedString(
                            dataType,
                            "$years-${months.absoluteValue}",
                        )
                    }
                    else ->
                        listener.reportAndThrow(
                            ScribeProblem.simpleError(
                                code = ScribeProblem.INVALID_PLAN,
                                message = "Invalid IntervalCode for INTERVAL_YM value: ${type.intervalCode}",
                            ),
                        )
                }
            }
            PType.INTERVAL_DT -> {
                val dataType =
                    type.toDataType() ?: listener.reportAndThrow(
                        ScribeProblem.simpleError(
                            code = ScribeProblem.INVALID_PLAN,
                            message = "Cannot convert $type to a DataType",
                        ),
                    )
                when (type.intervalCode) {
                    IntervalCode.DAY -> {
                        Literal.typedString(
                            dataType,
                            "$days",
                        )
                    }
                    IntervalCode.HOUR -> {
                        Literal.typedString(
                            dataType,
                            "${totalSeconds / SECONDS_PER_HOUR}",
                        )
                    }
                    IntervalCode.MINUTE -> {
                        Literal.typedString(
                            dataType,
                            "${totalSeconds / SECONDS_PER_MINUTE}",
                        )
                    }
                    IntervalCode.SECOND -> {
                        val intervalValue = "$totalSeconds${getNanosPart(type, nanos)}"
                        Literal.typedString(
                            dataType,
                            intervalValue,
                        )
                    }
                    IntervalCode.DAY_HOUR -> {
                        Literal.typedString(
                            dataType,
                            "$days ${hours.absoluteValue}",
                        )
                    }
                    IntervalCode.DAY_MINUTE -> {
                        Literal.typedString(
                            dataType,
                            "$days ${hours.absoluteValue}:${minutes.absoluteValue}",
                        )
                    }
                    IntervalCode.DAY_SECOND -> {
                        val intervalValue =
                            "$days ${hours.absoluteValue}:${minutes.absoluteValue}:" +
                                "${seconds.absoluteValue}${getNanosPart(type, nanos)}"
                        Literal.typedString(
                            dataType,
                            intervalValue,
                        )
                    }
                    IntervalCode.HOUR_MINUTE -> {
                        Literal.typedString(
                            dataType,
                            "${totalSeconds / SECONDS_PER_HOUR}:${minutes.absoluteValue}",
                        )
                    }
                    IntervalCode.HOUR_SECOND -> {
                        val intervalValue =
                            "${totalSeconds / SECONDS_PER_HOUR}:${minutes.absoluteValue}:" +
                                "${seconds.absoluteValue}${getNanosPart(type, nanos)}"
                        Literal.typedString(
                            dataType,
                            intervalValue,
                        )
                    }
                    IntervalCode.MINUTE_SECOND -> {
                        val intervalValue =
                            "${totalSeconds / SECONDS_PER_MINUTE}:" +
                                "${seconds.absoluteValue}${getNanosPart(type, nanos)}"
                        Literal.typedString(
                            dataType,
                            intervalValue,
                        )
                    }
                    else ->
                        listener.reportAndThrow(
                            ScribeProblem.simpleError(
                                code = ScribeProblem.INVALID_PLAN,
                                message = "Invalid IntervalCode for INTERVAL_DT value: ${type.intervalCode}",
                            ),
                        )
                }
            }
            else ->
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                        message = "LITERAL with type ${this.type.code()} is not yet supported",
                    ),
                )
        }
    }

    override fun visitNullIf(
        rex: RexNullIf,
        ctx: Unit,
    ): Expr {
        rejectJsonNullIf(rex)
        rejectCollectionSubquery("an argument of NULLIF", listOf(rex.v1, rex.v2))
        val v1 = visitRex(rex.v1, ctx)
        val v2 = visitRex(rex.v2, ctx)
        return exprNullIf(v1, v2)
    }

    /**
     * Converts the root of a path. SQL reads a parenthesized subquery there as a scalar subquery, so a root that is a
     * collection subquery is rejected like any other scalar position.
     */
    internal fun visitPathRoot(
        operand: Rex,
        ctx: Unit,
    ): Expr {
        rejectCollectionSubquery("the root of a path", listOf(operand))
        return visitRex(operand, ctx)
    }

    override fun visitPathIndex(
        rex: RexPathIndex,
        ctx: Unit,
    ): Expr {
        val prev = visitPathRoot(rex.operand, ctx)
        val step = exprPathStepElement(visitRex(rex.index, ctx))
        return if (prev is ExprPath) {
            exprPath(prev.root, prev.steps + step)
        } else {
            exprPath(prev, listOf(step))
        }
    }

    override fun visitPathKey(
        rex: RexPathKey,
        ctx: Unit,
    ): Expr {
        val prev = visitPathRoot(rex.operand, ctx)
        val step = exprPathStepElement(visitRex(rex.key, ctx))
        return if (prev is ExprPath) {
            exprPath(prev.root, prev.steps + step)
        } else {
            exprPath(prev, listOf(step))
        }
    }

    override fun visitPathSymbol(
        rex: RexPathSymbol,
        ctx: Unit,
    ): Expr {
        val prev = visitPathRoot(rex.operand, ctx)
        val step = exprPathStepField(regular(rex.symbol))
        return if (prev is ExprPath) {
            exprPath(prev.root, prev.steps + step)
        } else {
            exprPath(prev, listOf(step))
        }
    }

    override fun visitPivot(
        rex: RexPivot,
        ctx: Unit,
    ): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "PIVOT is not yet supported",
            ),
        )
    }

    private fun relSetOpToBagOp(
        left: Rel,
        right: Rel,
        isAll: Boolean,
        setOpType: SetOpType,
        ctx: Unit,
    ): Expr {
        val leftRex =
            RexSelect.create(
                left,
                RexVar.create(0, 0, left.type.fields.first().type),
            )
        val rightRex =
            RexSelect.create(
                right,
                RexVar.create(0, 0, right.type.fields.first().type),
            )
        val lhsExpr = visitRex(leftRex, ctx)
        val rhsExpr = visitRex(rightRex, ctx)
        return exprQuerySet(
            body =
                queryBodySetOp(
                    type =
                        setOp(
                            setOpType = setOpType,
                            setq =
                                when (isAll) {
                                    true -> SetQuantifier.ALL()
                                    false -> SetQuantifier.DISTINCT()
                                },
                        ),
                    lhs = lhsExpr,
                    rhs = rhsExpr,
                    isOuter = false,
                ),
        )
    }

    /**
     * If set, the error for a subquery (scalar, `IN`, `EXISTS`, a derived table, or the right side of a lateral join) that
     * contains a window function and a correlation reference, which this target does not support.
     */
    internal open val correlatedSubqueryWithWindowError: String? = null

    private fun checkSubquery(rel: Rel) {
        val error = correlatedSubqueryWithWindowError ?: return
        if (isCorrelatedSubqueryWithWindow(rel) { locals.isWithScope(it) }) unsupported(error)
    }

    /**
     * Reports and throws a [ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION] with [message].
     */
    internal fun unsupported(message: String): Nothing = listener.unsupported(message)

    override fun visitSelect(
        rex: RexSelect,
        ctx: Unit,
    ): Expr {
        val inputRel = rex.input
        // A reference to a recursive WITH list element, which the planner replaces with the definition of the element
        // when it inlines the WITH clause (the default; see `PartiQLPlannerBuilder.forceInlineWithClause`). It is
        // emitted as a reference to the element, whose definition is emitted in the WITH clause (see
        // [recursiveDefinition]); the definition only holds as the body of the element, as it references the element
        // (e.g. `SELECT r.n + 1 FROM r`), and its columns are named by the column list of the element.
        if (inputRel is RelRecursiveUnion) {
            // The planner keeps the WITH clause, with every element, when it inlines it; a reference to an element
            // that no enclosing WITH clause emits would read another table of that name.
            if (inputRel.name !in locals.cteNames()) {
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        code = ScribeProblem.INVALID_PLAN,
                        message =
                            "Malformed plan, the recursive WITH list element ${inputRel.name} is referenced outside of " +
                                "its WITH clause",
                    ),
                )
            }
            return exprVarRef(identifier = Identifier.delimited(inputRel.name), isQualified = false)
        }
        return convertSelect(rex, ctx)
    }

    /** The names of the WITH list elements of this scope and of its enclosing scopes. */
    private fun Locals.cteNames(): Set<String> = ctes.toSet() + outer.flatMap { it.cteNames() }

    /**
     * Converts [rex], the representation of a recursive WITH list element (a `SELECT VALUE` over a recursive union), to
     * the query of the element; see [RelConverter.visitRecursiveUnion].
     */
    internal fun recursiveDefinition(rex: RexSelect): Expr = convertSelect(rex, Unit)

    private fun convertSelect(
        rex: RexSelect,
        ctx: Unit,
    ): Expr {
        val inputRel = rex.input
        checkSubquery(inputRel)
        val relConverter = transform.getRelConverter(locals.outer + listOf(locals))
        return relConverter.apply(inputRel, ctx).toExprQuerySet()
    }

    override fun visitStruct(
        rex: RexStruct,
        ctx: Unit,
    ): Expr {
        rejectCollectionSubquery("a struct field value", rex.fields.map { it.value })
        val fields =
            rex.fields.map {
                exprStructField(
                    name = visitRex(it.key, ctx),
                    value = visitRex(it.value, ctx),
                )
            }
        return exprStruct(fields)
    }

    @Suppress("DEPRECATION")
    override fun visitMap(
        rex: RexMap,
        ctx: Unit,
    ): Expr {
        rejectCollectionSubquery("a map value", rex.entries.map { it.value })
        val entries =
            rex.entries.map {
                ExprMap.Entry(
                    visitRex(it.key, ctx),
                    visitRex(it.value, ctx),
                )
            }
        return ExprMap(entries)
    }

    override fun visitSubquery(
        rex: RexSubquery,
        ctx: Unit,
    ): Expr {
        // The planner does not support SubqueryComp, SubqueryIn, SubqueryTest planner node yet. Thus
        // corresponding subquery function are not getting triggered.
        // For `IN` and `EXISTS`, it was planned as RexSelect Node and get handled by visitSelect
        // For comparison operators, it was planned as RexSubquery and get handled by visitSubquery
        val transform = transform
        checkSubquery(rex.input)
        val relConverter = transform.getRelConverter(locals.outer + listOf(locals))
        return relConverter.apply(rex.input, ctx).toExprQuerySet()
    }

    override fun visitSubqueryComp(
        rex: RexSubqueryComp,
        ctx: Unit,
    ): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "SUBQUERYCOMP is not yet supported",
            ),
        )
    }

    override fun visitSubqueryIn(
        rex: RexSubqueryIn,
        ctx: Unit,
    ): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "SUBQUERYIN is not yet supported",
            ),
        )
    }

    override fun visitSubqueryTest(
        rex: RexSubqueryTest,
        ctx: Unit,
    ): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "SUBQUERYTEST is not yet supported",
            ),
        )
    }

    override fun visitSpread(
        rex: RexSpread,
        ctx: Unit,
    ): Expr {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "SPREAD is not yet supported",
            ),
        )
    }

    override fun visitTable(
        rex: RexTable,
        ctx: Unit,
    ): Expr {
        val tableName = rex.table.getName()
        val parts = tableName.getNamespace().getLevels() + tableName.getName()
        val global =
            transform.getGlobal(org.partiql.spi.catalog.Identifier.delimited(parts.toList()))
                ?: listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        ScribeProblem.INVALID_PLAN,
                        "Malformed plan, resolved global (\$global ${rex.table.getName()}) does not exist",
                    ),
                )
        return exprVarRef(global, isQualified = false)
    }

    /**
     * The recursive self-reference of a recursive WITH list element; see [RelConverter.visitRecursiveUnion].
     */
    override fun visitWorkingTable(
        rex: RexWorkingTable,
        ctx: Unit,
    ): Expr = exprVarRef(identifier = Identifier.delimited(rex.name), isQualified = false)

    override fun visitVar(
        rex: RexVar,
        ctx: Unit,
    ): Expr {
        val scope = rex.scope
        val offset = rex.offset

        return locals.getExprOrNull(offset, scope) ?: listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.INVALID_PLAN, "Malformed plan, resolved local (\$var scope=$scope offset=$offset) not in ${locals.dump()}",
            ),
        )
    }

    internal fun getNanosPart(
        type: PType,
        nanos: Int,
    ): String {
        val fracPrecision =
            if (type.unspecifiedFractionalPrecision()) {
                null
            } else {
                type.fractionalPrecision
            }
        var nanosStr = ""
        if (fracPrecision != null && fracPrecision > 0) {
            nanosStr = String.format("%09d", nanos.absoluteValue)
            nanosStr = "." + nanosStr.substring(0, fracPrecision)
        }

        return nanosStr
    }

    // Private helpers
    private fun Locals.dump(): String {
        val pairs = this.env.joinToString { "${it.name}: ${it.type}" }
        val aggCount = this.aggregations.size
        val winCount = this.windowFunctions.size
        return "< $pairs > (agg: $aggCount, win: $winCount)"
    }
}
