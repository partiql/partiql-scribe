package org.partiql.scribe.sql

import org.partiql.ast.Ast
import org.partiql.ast.Ast.exclude
import org.partiql.ast.Ast.excludePath
import org.partiql.ast.Ast.excludeStepCollIndex
import org.partiql.ast.Ast.excludeStepCollWildcard
import org.partiql.ast.Ast.excludeStepStructField
import org.partiql.ast.Ast.excludeStepStructWildcard
import org.partiql.ast.Ast.exprWindowFunction
import org.partiql.ast.Ast.from
import org.partiql.ast.Ast.fromExpr
import org.partiql.ast.Ast.fromJoin
import org.partiql.ast.Ast.groupBy
import org.partiql.ast.Ast.groupByKey
import org.partiql.ast.Ast.orderBy
import org.partiql.ast.Ast.selectItemExpr
import org.partiql.ast.Ast.selectList
import org.partiql.ast.Ast.selectStar
import org.partiql.ast.Ast.selectValue
import org.partiql.ast.Ast.sort
import org.partiql.ast.Ast.windowClause
import org.partiql.ast.Ast.windowClauseDefinition
import org.partiql.ast.Ast.windowPartition
import org.partiql.ast.Ast.windowSpecification
import org.partiql.ast.Ast.withListElement
import org.partiql.ast.Exclude
import org.partiql.ast.ExcludePath
import org.partiql.ast.ExcludeStep
import org.partiql.ast.From
import org.partiql.ast.FromTableRef
import org.partiql.ast.FromType
import org.partiql.ast.GroupBy
import org.partiql.ast.GroupByStrategy
import org.partiql.ast.Identifier
import org.partiql.ast.Let
import org.partiql.ast.Literal
import org.partiql.ast.Nulls
import org.partiql.ast.Order
import org.partiql.ast.OrderBy
import org.partiql.ast.QueryBody
import org.partiql.ast.Select
import org.partiql.ast.SelectList
import org.partiql.ast.SelectStar
import org.partiql.ast.SelectValue
import org.partiql.ast.SetOp
import org.partiql.ast.SetOpType
import org.partiql.ast.SetQuantifier
import org.partiql.ast.WindowClause
import org.partiql.ast.WindowFunctionNullTreatment
import org.partiql.ast.WindowFunctionType
import org.partiql.ast.WindowSpecification
import org.partiql.ast.With
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprCall
import org.partiql.ast.expr.ExprLit
import org.partiql.ast.expr.ExprQuerySet
import org.partiql.ast.expr.ExprStruct
import org.partiql.ast.expr.ExprVarRef
import org.partiql.plan.Collation
import org.partiql.plan.Exclusion
import org.partiql.plan.JoinType
import org.partiql.plan.Operator
import org.partiql.plan.OperatorVisitor
import org.partiql.plan.Operators
import org.partiql.plan.WindowFunctionNode
import org.partiql.plan.WithListElement
import org.partiql.plan.rel.Rel
import org.partiql.plan.rel.RelAggregate
import org.partiql.plan.rel.RelCorrelate
import org.partiql.plan.rel.RelDistinct
import org.partiql.plan.rel.RelExcept
import org.partiql.plan.rel.RelExclude
import org.partiql.plan.rel.RelFilter
import org.partiql.plan.rel.RelIntersect
import org.partiql.plan.rel.RelIterate
import org.partiql.plan.rel.RelJoin
import org.partiql.plan.rel.RelLimit
import org.partiql.plan.rel.RelOffset
import org.partiql.plan.rel.RelProject
import org.partiql.plan.rel.RelRecursiveUnion
import org.partiql.plan.rel.RelScan
import org.partiql.plan.rel.RelSort
import org.partiql.plan.rel.RelType
import org.partiql.plan.rel.RelUnion
import org.partiql.plan.rel.RelUnpivot
import org.partiql.plan.rel.RelWindow
import org.partiql.plan.rel.RelWith
import org.partiql.plan.rex.Rex
import org.partiql.plan.rex.RexCast
import org.partiql.plan.rex.RexLit
import org.partiql.plan.rex.RexPathKey
import org.partiql.plan.rex.RexSelect
import org.partiql.plan.rex.RexStruct
import org.partiql.plan.rex.RexVar
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.sql.utils.isUnknown
import org.partiql.scribe.sql.utils.toIdentifier
import org.partiql.scribe.sql.utils.unsupported
import org.partiql.spi.function.Agg
import org.partiql.spi.types.PType

/**
 * Data class to hold the state to create an [ExprQuerySet].
 */
public data class ExprQuerySetFactory(
    public var queryBody: QueryBodyFactory,
    public var limit: Expr? = null,
    public var offset: Expr? = null,
    public var orderBy: OrderBy? = null,
    public var with: With? = null,
) {
    /**
     * Converts the [ExprQuerySetFactory] to an [ExprQuerySet].
     */
    public fun toExprQuerySet(): ExprQuerySet {
        return ExprQuerySet.builder()
            .body(queryBody.toQueryBody())
            .limit(limit)
            .offset(offset)
            .orderBy(orderBy)
            .with(with)
            .build()
    }
}

/**
 * Holds the state to create a [QueryBody].
 */
public interface QueryBodyFactory {
    /**
     * Converts the [QueryBodyFactory] to a [QueryBody].
     */
    public fun toQueryBody(): QueryBody
}

/**
 * Holds the state to create a [QueryBody.SFW].
 */
internal data class QueryBodySFWFactory(
    var select: Select? = null,
    var exclude: Exclude? = null,
    var from: From? = null,
    var let: Let? = null,
    var where: Expr? = null,
    var groupBy: GroupBy? = null,
    var having: Expr? = null,
    var aggregations: List<Expr>? = null,
    var windowFunctions: MutableList<Expr>? = null,
    var windowDefinitions: MutableList<WindowClause.Definition>? = null,
) : QueryBodyFactory {
    override fun toQueryBody(): QueryBody {
        val window = windowDefinitions?.let { windowClause(windowDefinitions!!) }
        return QueryBody.SFW.builder()
            .select(select!!)
            .exclude(exclude)
            .from(from!!)
            .let(let)
            .where(where)
            .groupBy(groupBy)
            .having(having)
            .windowClause(window)
            .build()
    }
}

/**
 * Holds the state to create a [QueryBody.SetOp].
 */
internal class QueryBodySetOpFactory(
    var lhs: ExprQuerySet,
    var rhs: ExprQuerySet,
    var setOp: SetOp,
) : QueryBodyFactory {
    override fun toQueryBody(): QueryBody {
        return QueryBody.SetOp.builder()
            .lhs(lhs)
            .rhs(rhs)
            .type(setOp)
            .build()
    }
}

/**
 * Converts a [Rel] to an [ExprQuerySetFactory]. Use this class to handle any [Rel]s that need to be converted in the
 * plan to AST transformation.
 */
public open class RelConverter(
    internal val transform: PlanToAst,
    internal val context: ScribeContext,
    internal val outer: List<Locals> = emptyList(),
) : OperatorVisitor<ExprQuerySetFactory, Unit> {
    internal val listener = context.getProblemListener()

    /**
     * True if this converts the root query, rather than a subquery (see [Locals.root]).
     */
    internal val isRoot: Boolean
        get() = outer.singleOrNull()?.root == true

    /** True for JSON, and for a row, a struct, an array or a bag that holds a value of type JSON. */
    private fun PType.containsJson(): Boolean =
        when (code()) {
            PType.JSON -> true
            PType.ROW -> fields.any { it.type.containsJson() }
            PType.ARRAY, PType.BAG -> typeParameter.containsJson()
            else -> false
        }

    /**
     * Grouping, ordering or deduplicating a value of type JSON compares it, which the JSON type RFC
     * (partiql/partiql-lang#107) doesn't specify yet, and PLK raises FEATURE_NOT_SUPPORTED for it. So it is an error
     * rather than each engine's own comparison.
     */
    private fun rejectJson(
        types: List<PType>,
        operation: String,
    ) {
        if (types.none { it.containsJson() }) return
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "$operation a value of type JSON is not supported",
            ),
        )
    }

    /**
     * `MIN` and `MAX` order their argument, and a `DISTINCT` aggregate deduplicates it, so either compares a value of
     * type JSON, which PLK rejects (see [rejectJson]). Other aggregates, such as `COUNT(x)`, don't compare.
     */
    private fun rejectJsonAggregate(
        name: String,
        distinct: Boolean,
        args: List<PType>,
    ) {
        if (distinct) rejectJson(args, "A DISTINCT aggregate over")
        if (name.lowercase() in ORDERING_AGGREGATES) rejectJson(args, "${name.uppercase()} of")
    }

    /**
     * Each side of a join or a correlated FROM item is one table reference when it is converted. A side with more,
     * such as `FROM o, JSON(o.c) AS i, t AS x` whose right side holds the unnested `i` and `x`, would keep only the
     * first, silently dropping the rest, so it is an error.
     */
    private fun singleTableRef(
        from: From,
        side: String,
    ): FromTableRef {
        if (from.tableRefs.size != 1) {
            unsupported("A $side with more than one FROM item, such as a FROM item after an unnested collection, is not supported yet")
        }
        return from.tableRefs.first()
    }

    /**
     * Whether the target can emit `SELECT VALUE`. Only PartiQL can; SQL targets reject a `SELECT VALUE` that can't be
     * rewritten to a SELECT list instead of emitting it (#203).
     */
    internal open val selectValueSupported: Boolean = true

    /**
     * Converts a [Rel] to an [ExprQuerySetFactory].
     */
    public fun apply(
        rel: Rel,
        ctx: Unit,
    ): ExprQuerySetFactory {
        return visit(rel, ctx)
    }

    override fun defaultReturn(
        operator: Operator,
        ctx: Unit,
    ): ExprQuerySetFactory {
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
    ): ExprQuerySetFactory {
        return defaultReturn(operator, ctx)
    }

    internal fun visitRelSFW(
        node: Rel,
        ctx: Unit,
    ): QueryBodySFWFactory {
        val exprQuerySetBuilder = visit(node, ctx)
        return exprQuerySetBuilder.queryBody as QueryBodySFWFactory
    }

    // --[Rel]-----------------------------------------------------------------------------------------------------------
    override fun visitAggregate(
        rel: RelAggregate,
        ctx: Unit,
    ): ExprQuerySetFactory {
        rejectJson(rel.groups.map { it.type.pType }, "Grouping by")
        val sfw = visitRelSFW(rel.input, ctx)
        val rexToSql = transform.getRexConverter(Locals(rel.input.type.fields.toList(), outer = outer))
        if (rel.groups.isNotEmpty()) {
            sfw.groupBy =
                groupBy(
                    strategy = GroupByStrategy.FULL(),
                    keys =
                        rel.groups.mapIndexed { i, rex ->
                            groupByKey(
                                expr = rexToSql.apply(rex),
                            )
                        },
                    asAlias = null,
                )
        }
        val aggregations =
            rel.measures.map { agg ->
                rejectJsonAggregate(agg.agg.signature.name, agg.isDistinct, agg.args.map { it.type.pType })
                rexToSql.rejectCollectionSubqueryArgument(agg.agg.signature.name, agg.args)
                val args = agg.args.map { SqlArg(rexToSql.apply(it), it.type.pType) }
                transform.getAggregate(
                    routineRef = agg.routineRef,
                    name = agg.agg.signature.name,
                    args = args,
                    distinct = agg.isDistinct,
                )
            }
        sfw.aggregations = aggregations
        return ExprQuerySetFactory(
            queryBody = sfw,
        )
    }

    override fun visitCorrelate(
        rel: RelCorrelate,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val lhs = visitRelSFW(rel.left, ctx)
        val lhsFrom = assertNotNull(lhs.from)

        // Separate the RHS into the scan and the join condition (filter predicate).
        val rhsRel: Rel
        val condition: Expr
        if (rel.right is RelFilter) {
            val filter = rel.right as RelFilter
            rhsRel = filter.input
            // The filter predicate was typed in the RHS scope: depth=0 is RHS, depth=1 is LHS.
            val lhsLocals = Locals(rel.left.type.fields.toList(), outer = outer)
            val filterLocals = Locals(filter.input.type.fields.toList(), outer = outer + listOf(lhsLocals))
            condition = transform.getRexConverter(filterLocals).apply(filter.predicate)
        } else {
            rhsRel = rel.right
            condition = ExprLit(Literal.bool(true))
        }

        val rightConverter = transform.getRelConverter(outer + listOf(Locals(rel.left.type.fields.toList(), outer = outer)))
        val rhs = rightConverter.visitRelSFW(rhsRel, ctx)
        val rhsTableRef = singleTableRef(assertNotNull(rhs.from), "correlated FROM item")

        val joinType =
            when (rel.joinType.code()) {
                JoinType.INNER -> org.partiql.ast.JoinType.INNER()
                JoinType.LEFT -> org.partiql.ast.JoinType.LEFT()
                else -> {
                    listener.reportAndThrow(
                        ScribeProblem.simpleError(
                            code = ScribeProblem.INTERNAL_ERROR,
                            "Unsupported correlated join type: ${rel.joinType}",
                        ),
                    )
                }
            }

        // Chain: wrap all existing LHS table refs into a single join tree if needed
        val lhsTableRef =
            if (lhsFrom.tableRefs.size == 1) {
                lhsFrom.tableRefs.first()
            } else {
                // Multiple table refs from chained correlates — fold them into nested joins
                lhsFrom.tableRefs.reduce { acc, ref ->
                    fromJoin(lhs = acc, rhs = ref, joinType = org.partiql.ast.JoinType.INNER(), condition = ExprLit(Literal.bool(true)))
                }
            }

        lhs.from =
            from(
                tableRefs =
                    listOf(
                        fromJoin(
                            lhs = lhsTableRef,
                            rhs = rhsTableRef,
                            joinType = joinType,
                            condition = condition,
                        ),
                    ),
            )
        return ExprQuerySetFactory(queryBody = lhs)
    }

    override fun visitDistinct(
        rel: RelDistinct,
        ctx: Unit,
    ): ExprQuerySetFactory {
        rejectJson(rel.input.type.fields.map { it.type }, "DISTINCT over")
        val inputQuerySet = visit(rel.input, ctx)
        val sfw = inputQuerySet.queryBody as QueryBodySFWFactory
        sfw.select =
            when (val initSelect = sfw.select) {
                is SelectValue -> selectValue(constructor = initSelect.constructor, setq = SetQuantifier.DISTINCT())
                is SelectList -> selectList(items = initSelect.items, setq = SetQuantifier.DISTINCT())
                is SelectStar -> selectStar(setq = SetQuantifier.DISTINCT())
                else ->
                    listener.reportAndThrow(
                        ScribeProblem.simpleError(
                            code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                            message = "Unsupported select node for DISTINCT ${rel.input}",
                        ),
                    )
            }
        return inputQuerySet
    }

    override fun visitExcept(
        rel: RelExcept,
        ctx: Unit,
    ): ExprQuerySetFactory {
        return visitSetOp(rel.left, rel.right, rel.isAll, SetOpType.EXCEPT())
    }

    private fun Exclusion.Item.toExcludeStep(): ExcludeStep {
        return when (this) {
            is Exclusion.CollWildcard -> excludeStepCollWildcard()
            is Exclusion.CollIndex -> excludeStepCollIndex(this.getIndex())
            is Exclusion.StructKey -> excludeStepStructField(Identifier.Simple.delimited(this.getKey()))
            is Exclusion.StructSymbol -> excludeStepStructField(Identifier.Simple.regular(this.getSymbol()))
            is Exclusion.StructWildcard -> excludeStepStructWildcard()
            else -> {
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        code = ScribeProblem.UNSUPPORTED_OPERATION,
                        message = "Unexpected exclusion item: $this",
                    ),
                )
            }
        }
    }

    private fun exclusionToExcludePaths(
        exclusion: Exclusion,
        rexToSql: RexConverter,
    ): List<ExcludePath> {
        val res = mutableListOf<ExcludePath>()
        val root = rexToSql.visitRex(exclusion.getVar(), Unit) as ExprVarRef
        val stack = ArrayDeque<Pair<Exclusion.Item, List<ExcludeStep>>>()
        exclusion.getItems().forEach { item ->
            stack.addLast(item to listOf(item.toExcludeStep()))
        }
        while (stack.isNotEmpty()) {
            val (item, curSteps) = stack.removeLast()
            if (!item.hasItems()) {
                res.add(
                    excludePath(
                        varRef = root,
                        excludeSteps = curSteps,
                    ),
                )
            } else {
                // Use `.reversed()` here to preserve original order
                item.getItems().reversed().forEach { subItem ->
                    stack.addLast(
                        subItem to curSteps + subItem.toExcludeStep(),
                    )
                }
            }
        }
        return res
    }

    override fun visitExclude(
        rel: RelExclude,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val relCtx = visitRelSFW(rel.input, ctx)
        val rexToSql = transform.getRexConverter(Locals(rel.type.fields.toList(), outer = outer))
        relCtx.exclude =
            exclude(
                rel.exclusions.flatMap { exclusion ->
                    exclusionToExcludePaths(exclusion, rexToSql)
                },
            )
        return ExprQuerySetFactory(
            queryBody = relCtx,
        )
    }

    override fun visitFilter(
        rel: RelFilter,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val sfw = visitRelSFW(rel.input, ctx)
        if (rel.input is RelAggregate) {
            val locals =
                Locals(
                    env = rel.type.fields.toList(),
                    aggregations = constructAggregationSchema(sfw),
                    outer = outer,
                )
            val rexConverter = transform.getRexConverter(locals)
            sfw.having = rexConverter.apply(rel.predicate)
        } else {
            val locals =
                Locals(
                    rel.type.fields.toList(),
                    outer = outer,
                )
            val rexConverter = transform.getRexConverter(locals)
            sfw.where = andPredicate(sfw.where, rexConverter.apply(rel.predicate))
        }
        return ExprQuerySetFactory(
            queryBody = sfw,
        )
    }

    override fun visitIntersect(
        rel: RelIntersect,
        ctx: Unit,
    ): ExprQuerySetFactory {
        return visitSetOp(rel.left, rel.right, rel.isAll, SetOpType.INTERSECT())
    }

    override fun visitIterate(
        rel: RelIterate,
        ctx: Unit,
    ): ExprQuerySetFactory {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "ITERATE is not yet supported",
            ),
        )
    }

    internal fun <T> assertNotNull(v: T?): T {
        if (v == null) {
            listener.report(
                ScribeProblem.simpleError(
                    code = ScribeProblem.INTERNAL_ERROR,
                    "Expect value to not be `null`",
                ),
            )
        }
        return v!!
    }

    override fun visitJoin(
        rel: RelJoin,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val lhs = visitRelSFW(rel.left, ctx)
        val lhsTableRef = singleTableRef(assertNotNull(lhs.from), "join side")

        // The right table has extra scope level
        val rightConverter = transform.getRelConverter(outer + listOf(Locals(rel.left.type.fields.toList(), outer = outer)))
        val rhs = rightConverter.visitRelSFW(rel.right, ctx)

        val rhsTableRef = singleTableRef(assertNotNull(rhs.from), "join side")
        val locals = Locals(rel.left.type.fields.toList() + rel.right.type.fields.toList(), outer = outer)
        val condition = transform.getRexConverter(locals).apply(rel.condition)
        val joinType =
            when (rel.joinType.code()) {
                JoinType.LEFT -> org.partiql.ast.JoinType.LEFT()
                JoinType.RIGHT -> org.partiql.ast.JoinType.RIGHT()
                JoinType.FULL -> org.partiql.ast.JoinType.FULL()
                JoinType.INNER -> org.partiql.ast.JoinType.INNER()
                else -> {
                    listener.reportAndThrow(
                        ScribeProblem.simpleError(
                            code = ScribeProblem.INTERNAL_ERROR,
                            "Unsupported join type: ${rel.joinType}",
                        ),
                    )
                }
            }
        lhs.from =
            from(
                tableRefs =
                    listOf(
                        fromJoin(
                            lhs = lhsTableRef,
                            rhs = rhsTableRef,
                            joinType = joinType,
                            condition = condition,
                        ),
                    ),
            )
        return ExprQuerySetFactory(
            queryBody = lhs,
        )
    }

    override fun visitLimit(
        rel: RelLimit,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val input = visit(rel.input, Unit)
        val rexConverter = transform.getRexConverter(Locals(rel.type.fields.toList(), outer = outer))
        return input.copy(
            limit = rexConverter.visit(rel.limit, Unit),
        )
    }

    override fun visitOffset(
        rel: RelOffset,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val input = visit(rel.input, Unit)
        val rexConverter = transform.getRexConverter(Locals(rel.type.fields.toList(), outer = outer))
        return input.copy(
            offset = rexConverter.visit(rel.offset, Unit),
        )
    }

    override fun visitProject(
        rel: RelProject,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val input = rel.input
        val projections = rel.projections
        val inputQuerySet = visit(rel.input, ctx)
        val sfw = inputQuerySet.queryBody as QueryBodySFWFactory

        val locals =
            Locals(
                env = input.type.fields.toList(),
                aggregations = constructAggregationSchema(sfw),
                windowFunctions = sfw.windowFunctions ?: emptyList(),
                outer = outer,
            )

        val rexConverter = transform.getRexConverter(locals)
        val type = rel.type
        if (type.fields.size != projections.size) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.INVALID_PLAN,
                    message = "Malformed plan, relation output types does not match projections",
                ),
            )
        }
        val selectValue =
            selectValue(
                constructor = rexConverter.apply(projections.first()),
                setq = null,
            )
        val rewrittenSelect = convertSelectValueToSqlSelect(selectValue)
        sfw.select = rewrittenSelect
        return inputQuerySet
    }

    internal fun constructAggregationSchema(sfw: QueryBodySFWFactory): List<Expr> {
        // Group by keys needs to be added to aggregations to match the generated schema in plan.
        val groupByExprs = sfw.groupBy?.keys?.map { it.expr } ?: emptyList()
        val aggregations = (sfw.aggregations ?: emptyList())
        return aggregations + groupByExprs
    }

    private fun convertSelectValueToSqlSelect(select: Select): Select {
        return when (select) {
            is SelectValue -> {
                val constructor = select.constructor
                val projectionItems =
                    if (constructor is ExprStruct) {
                        constructor.fields.map { field ->
                            val key = field.name
                            val value = field.value
                            if (key !is ExprLit || key.lit.code() != Literal.STRING) {
                                return unconvertedSelectValue(select)
                            }
                            val keyName = key.lit.stringValue()
                            // valid key-value pair
                            selectItemExpr(
                                expr = value,
                                asAlias = Identifier.Simple.delimited(keyName),
                            )
                        }
                    } else {
                        return unconvertedSelectValue(select)
                    }
                selectList(
                    items = projectionItems,
                    setq = select.setq,
                )
            }
            else -> select
        }
    }

    private fun unconvertedSelectValue(select: SelectValue): Select {
        if (!selectValueSupported) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                    message =
                        "SELECT VALUE is not supported by SQL targets unless it is a struct with string-literal keys " +
                            "(e.g. SELECT VALUE {'a': a}); use a SELECT list instead",
                ),
            )
        }
        return select
    }

    override fun visitScan(
        rel: RelScan,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val fromRex = rel.rex

        // Init a new SFW context
        val sfw = QueryBodySFWFactory()
        // Validate scan type
        val type = rel.type
        if (type.fields.size != 1) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.INVALID_PLAN,
                    message = "Invalid SCAN schema, expected a single PTypeField but found ${type.dump()}",
                ),
            )
        }
        val rexConverter =
            transform.getRexConverter(
                Locals(
                    env = type.fields.toList(),
                    aggregations = emptyList(),
                    outer = outer,
                    // no projections
                ),
            )
        // convert to FROM clause
        sfw.from =
            from(
                tableRefs =
                    listOf(
                        fromExpr(
                            expr = rexConverter.apply(fromRex),
                            // FROM <rex>
                            fromType = FromType.SCAN(),
                            asAlias = Identifier.Simple.delimited(type.fields[0].name),
                        ),
                    ),
            )
        return ExprQuerySetFactory(
            queryBody = sfw,
        )
    }

    internal fun convertCollationOrder(order: Collation.Order): Order {
        return when (order.code()) {
            Collation.Order.ASC -> Order.ASC()
            Collation.Order.DESC -> Order.DESC()
            else -> {
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                        message = "Unsupported ORDER BY order direction $order",
                    ),
                )
            }
        }
    }

    internal fun convertCollationNulls(nulls: Collation.Nulls): Nulls {
        return when (nulls.code()) {
            Collation.Nulls.FIRST -> Nulls.FIRST()
            Collation.Nulls.LAST -> Nulls.LAST()
            else -> {
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                        message = "Unsupported ORDER BY null ordering $nulls",
                    ),
                )
            }
        }
    }

    override fun visitSort(
        rel: RelSort,
        ctx: Unit,
    ): ExprQuerySetFactory {
        rejectJson(rel.collations.map { it.column.type.pType }, "Ordering by")
        val input = visit(rel.input, Unit)

        val locals =
            when (input.queryBody) {
                is QueryBodySFWFactory -> {
                    val sfw = input.queryBody as QueryBodySFWFactory

                    Locals(
                        env = rel.type.fields.toList(),
                        // OrderBy may contain aggregation function or alias from select
                        aggregations = constructAggregationSchema(sfw),
                        outer = outer,
                    )
                }
                is QueryBodySetOpFactory -> {
                    Locals(
                        env = rel.type.fields.toList(),
                        outer = outer,
                    )
                }

                else ->
                    listener.reportAndThrow(
                        ScribeProblem.simpleError(
                            code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                            message = "Unsupported query body type for ORDER BY: ${input.queryBody::class.simpleName}.",
                        ),
                    )
            }

        val rexConverter = transform.getRexConverter(locals)
        val sorts =
            rel.collations.map { collation ->
                val orderByField = rexConverter.apply(collation.column)
                val order = convertCollationOrder(collation.order)
                val nullOrder = convertCollationNulls(collation.nulls)
                sort(orderByField, order, nullOrder)
            }
        return input.copy(
            orderBy = orderBy(sorts),
        )
    }

    private fun visitSetOp(
        left: Rel,
        right: Rel,
        isAll: Boolean,
        setOpType: SetOpType,
    ): ExprQuerySetFactory {
        if (!isAll) rejectJson(left.type.fields.map { it.type }, "UNION, INTERSECT or EXCEPT without ALL over")
        val lhs = visit(left, Unit) // ctx as second arg
        val rhs = visit(right, Unit) // ctx as second arg
        val setq =
            when (isAll) {
                true -> SetQuantifier.ALL()
                false -> SetQuantifier.DISTINCT()
            }
        return ExprQuerySetFactory(
            QueryBodySetOpFactory(
                lhs = lhs.toExprQuerySet(),
                rhs = rhs.toExprQuerySet(),
                setOp =
                    SetOp.builder()
                        .setOpType(setOpType)
                        .setq(setq)
                        .build(),
            ),
            limit = null,
            offset = null,
            orderBy = null,
            with = null,
        )
    }

    override fun visitUnion(
        rel: RelUnion,
        ctx: Unit,
    ): ExprQuerySetFactory {
        return visitSetOp(rel.left, rel.right, rel.isAll, SetOpType.UNION())
    }

    override fun visitUnpivot(
        rel: RelUnpivot,
        ctx: Unit,
    ): ExprQuerySetFactory {
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "UNPIVOT is not yet supported",
            ),
        )
    }

    override fun visitWith(
        rel: RelWith,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val ctes = rel.elements.map { it.name }
        val withLocals = Locals(rel.type.fields.toList(), outer = outer, ctes = ctes)
        val rexConverter = transform.getRexConverter(withLocals)
        val withElements =
            rel.elements.map { element ->
                val name = element.name
                val columns = element.columns
                // The planner renames the columns of an element having a column list with a projection; the
                // projection is removed, and the column list is emitted instead (see [visitRecursiveUnion]).
                val representation = element.representation
                val asQuery =
                    when {
                        element.isRecursive() -> rexConverter.recursiveDefinition(representation as RexSelect)
                        columns.isEmpty() -> rexConverter.apply(representation)
                        else ->
                            when (val renamed = renamedInput(representation, columns)) {
                                null -> rexConverter.apply(representation)
                                // The planner renames the rows of a query scanning the query of the element.
                                is RelScan -> rexConverter.apply(renamed.rex)
                                // The planner renames the rows of the query of the element, i.e. of its projection.
                                else -> transform.getRelConverter(outer + listOf(withLocals)).apply(renamed, ctx).toExprQuerySet()
                            }
                    }
                withListElement(
                    queryName = Identifier.Simple.delimited(name),
                    asQuery = asQuery as ExprQuerySet,
                    columnList = columns.takeIf { it.isNotEmpty() }?.map { Identifier.Simple.delimited(it) },
                )
            }
        val querySet = transform.getRelConverter(outer + listOf(withLocals)).visit(rel.input, ctx)
        querySet.with =
            Ast.with(
                elements = withElements,
                // The planner only accepts a column list in a WITH RECURSIVE clause, which may have no recursive element.
                isRecursive =
                    rel.elements.any { it.columns.isNotEmpty() || it.isRecursive() },
            )
        return querySet
    }

    /**
     * Converts the body of a recursive WITH list element to `seed UNION [ALL] recursive`.
     *
     * The planner renames the columns of each operand per the column list (which is required, and which [visitWith]
     * emits instead), casting them to the column types; the renaming projections are removed, and the casts are kept in
     * the operands (see [withCasts]). The planner only supports one non-recursive and one recursive operand, which all
     * targets support. The non-recursive operand may be a set operation, e.g. `(a UNION b) UNION ALL recursive`, which
     * is emitted as is (a target that does not support it, e.g. Redshift, reports it). A recursive operand that is a set
     * operation (e.g. several recursive operands, which the plan allows) is reported as unsupported, as targets differ
     * on it.
     */
    override fun visitRecursiveUnion(
        rel: RelRecursiveUnion,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val (seed, recursive) = recursiveOperands(rel)
        // The planner requires the recursive operand to be a SELECT; a set operation (e.g. several recursive operands,
        // which the plan allows) is not supported, as targets differ on it. A non-recursive operand may be a set
        // operation, e.g. `(a UNION b) UNION ALL recursive`; a target that does not support it reports it.
        if (recursive.input.isSetOperation()) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                    message =
                        "Scribe does not support a recursive operand that is a set operation in the recursive common table " +
                            "expression ${rel.name}",
                ),
            )
        }
        val setOp =
            SetOp.builder()
                .setOpType(SetOpType.UNION())
                .setq(if (rel.isAll) SetQuantifier.ALL() else SetQuantifier.DISTINCT())
                .build()
        val lhs = visit(withCasts(rel, seed.input, seed.casts), ctx).toExprQuerySet()
        val rhs = visit(withCasts(rel, recursive.input, recursive.casts), ctx).toExprQuerySet()
        return ExprQuerySetFactory(QueryBodySetOpFactory(lhs = lhs, rhs = rhs, setOp = setOp))
    }

    private fun invalidRecursiveUnion(rel: RelRecursiveUnion): Nothing =
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.INVALID_PLAN,
                message = "Malformed plan, the operands of the recursive WITH list element ${rel.name} do not rename their columns",
            ),
        )

    /**
     * Returns the input of the projection renaming the columns of the rows of [representation] (a `SELECT VALUE` over
     * that projection) per the WITH column list [columns], if any.
     */
    private fun renamedInput(
        representation: Rex,
        columns: List<String>,
    ): Rel? {
        val input = (representation as? RexSelect)?.input ?: return null
        return columnRename(input, columns)?.input
    }

    /**
     * The input of a projection renaming the columns of its rows per a WITH column list, and the type each column is
     * cast to, if any (see [columnRename]).
     */
    internal class Renamed(val input: Rel, val casts: List<PType?>)

    /**
     * Returns the non-recursive and the recursive operand of [rel], without the planner's column renaming projections.
     */
    internal fun recursiveOperands(rel: RelRecursiveUnion): Pair<Renamed, Renamed> {
        val row = rel.type.fields.singleOrNull()?.type?.takeIf { it.code() == PType.ROW } ?: invalidRecursiveUnion(rel)
        val columns = row.fields.map { it.name }
        val seed = columnRename(rel.seed, columns) ?: invalidRecursiveUnion(rel)
        val recursive = columnRename(rel.recursive, columns) ?: invalidRecursiveUnion(rel)
        return seed to recursive
    }

    /**
     * Returns true if this WITH list element is recursive, i.e. its representation is a recursive union.
     */
    internal fun WithListElement.isRecursive(): Boolean = (representation as? RexSelect)?.input is RelRecursiveUnion

    /**
     * Returns true if this relation is a set operation, e.g. `a UNION b`.
     */
    internal fun Rel.isSetOperation(): Boolean = this is RelUnion || this is RelIntersect || this is RelExcept

    /**
     * Returns [operand] with its i-th column cast to the i-th of [casts] (if any), so that the casts of the planner are
     * reproduced in the select list of the operand, e.g. `SELECT CAST(x.n AS BIGINT) ...`.
     *
     * The planner only casts a column to a type that is the same or wider (or from a dynamic type). An operand whose
     * columns cannot be cast (it is not a select list with one expression per column) is reported as unsupported,
     * rather than dropping the casts.
     */
    private fun withCasts(
        rel: RelRecursiveUnion,
        operand: Rel,
        casts: List<PType?>,
    ): Rel {
        if (casts.all { it == null }) {
            return operand
        }
        val operators = Operators.STANDARD
        return when (operand) {
            is RelDistinct -> operators.distinct(withCasts(rel, operand.input, casts)).also { it.type = operand.type }
            is RelProject -> {
                val struct = operand.projections.singleOrNull() as? RexStruct
                if (struct == null || struct.fields.size != casts.size) {
                    uncastableOperand(rel)
                }
                val fields =
                    struct.fields.mapIndexed { i, field ->
                        val target = casts[i]
                        val value = if (target == null) field.value else operators.cast(field.value, target)
                        RexStruct.field(field.key, value)
                    }
                val projection = operators.struct(fields).also { it.type = struct.type }
                operators.project(operand.input, listOf(projection)).also { it.type = operand.type }
            }
            else -> uncastableOperand(rel)
        }
    }

    private fun uncastableOperand(rel: RelRecursiveUnion): Nothing =
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message =
                    "Scribe cannot cast the columns of an operand of the recursive common table expression ${rel.name} to the column types",
            ),
        )

    /**
     * Returns the input of [rel] if [rel] renames the columns of its input per the WITH column list [columns], i.e. it
     * is the projection `{ 'c_1': v['f_1'], ..., 'c_n': v['f_n'] }` of the single binding `v` of its input. A column may
     * also be cast, `'c_i': CAST(v['f_i'] AS t_i)`, as the planner casts the rows of the recursive operand of a recursive
     * WITH list element to the column types.
     *
     * The i-th key is not checked to read the i-th field of the input: the planner renames the columns by position, and
     * the column list (the keys) is what Scribe emits.
     */
    private fun columnRename(
        rel: Rel,
        columns: List<String>,
    ): Renamed? {
        val projection = (rel as? RelProject)?.projections?.singleOrNull() as? RexStruct ?: return null
        val keys = mutableListOf<String>()
        val casts = mutableListOf<PType?>()
        for (field in projection.fields) {
            val key = (field.key as? RexLit)?.datum?.takeIf { it.type.code() == PType.STRING }?.string ?: return null
            val cast = field.value as? RexCast
            val path = (cast?.operand ?: field.value) as? RexPathKey ?: return null
            val root = path.operand as? RexVar ?: return null
            if (root.scope != 0 || root.offset != 0 || path.key !is RexLit) {
                return null
            }
            keys.add(key)
            casts.add(cast?.target)
        }
        return if (keys == columns) Renamed(rel.input, casts) else null
    }

    override fun visitWindow(
        rel: RelWindow,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val sfw = visitRelSFW(rel.input, ctx)
        val locals =
            Locals(
                env = rel.input.type.fields.toList(),
                aggregations = constructAggregationSchema(sfw),
                outer = outer,
            )
        val rexConverter = transform.getRexConverter(locals)

        // Convert window functions to AST expressions
        val windowFunctionExprs =
            rel.windowFunctions.map { windowFunction ->
                convertWindowFunctionToExpr(windowFunction, rel, rexConverter)
            }

        // Store window functions for projection reference
        // Window functions are appended after input fields in the output schema
        if (windowFunctionExprs.isNotEmpty()) {
            sfw.windowFunctions =
                sfw.windowFunctions?.apply { addAll(windowFunctionExprs) } ?: windowFunctionExprs.toMutableList()
        }

        // Create named window definitions if needed
        val namedWindow = createNamedWindowDefinition(rel, rexConverter)
        if (namedWindow != null) {
            // When we create relWindow, we visit each window sequentially.
            // However, we should reversely add to the window list when we reconstruct the window clause.
            sfw.windowDefinitions =
                sfw.windowDefinitions?.apply { add(0, namedWindow) } ?: mutableListOf(namedWindow)
        }
        return ExprQuerySetFactory(
            queryBody = sfw,
        )
    }

    private fun convertWindowFunctionToExpr(
        windowFunction: WindowFunctionNode,
        rel: RelWindow,
        rexConverter: RexConverter,
    ): Expr {
        val windowType = createWindowFunctionType(windowFunction, rel, rexConverter)

        val windowSpec =
            if (rel.name != null) {
                // Named window - reference by name
                windowSpecification(
                    existingName = Identifier.Simple.delimited(rel.name),
                    partitionClause = null,
                    orderByClause = null,
                )
            } else {
                // Inline window specification
                createInlineWindowSpecification(rel, rexConverter)
            }

        return exprWindowFunction(windowType, windowSpec)
    }

    /**
     * Converts [windowFunction] of [rel]; an aggregate window function is first checked by [checkAggregateWindowFunction].
     */
    internal fun createWindowFunctionType(
        windowFunction: WindowFunctionNode,
        rel: RelWindow,
        rexConverter: RexConverter,
    ): WindowFunctionType {
        val aggregate = windowFunction.aggregate
        if (aggregate != null) {
            checkAggregateWindowFunction(windowFunction, aggregate, rel)
            return createAggregateWindowFunctionType(windowFunction, aggregate, rexConverter)
        }
        val functionName = windowFunction.signature.name
        val arguments = windowFunction.arguments

        val nullTreatment =
            if (windowFunction.signature.isIgnoreNulls) {
                WindowFunctionNullTreatment.IGNORE_NULLS()
            } else {
                WindowFunctionNullTreatment.RESPECT_NULLS()
            }

        return when (functionName.uppercase()) {
            "ROW_NUMBER" -> WindowFunctionType.RowNumber()
            "RANK" -> WindowFunctionType.Rank()
            "DENSE_RANK" -> WindowFunctionType.DenseRank()
            "PERCENT_RANK" -> WindowFunctionType.PercentRank()
            "CUME_DIST" -> WindowFunctionType.CumeDist()
            "LAG", "LEAD" -> {
                val expr = rexConverter.apply(arguments[0])
                val offset =
                    if (arguments[1] is RexLit && !(arguments[1] as RexLit).datum.isUnknown()) {
                        (arguments[1] as RexLit).datum.long
                    } else {
                        listener.reportAndThrow(
                            ScribeProblem.simpleError(
                                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                                message = "Unexpected offset type: ${arguments[1]}",
                            ),
                        )
                    }
                val default = rexConverter.apply(arguments[2])

                if (functionName.uppercase() == "LAG") {
                    WindowFunctionType.Lag(
                        expr,
                        offset,
                        default,
                        nullTreatment,
                    )
                } else {
                    WindowFunctionType.Lead(
                        expr,
                        offset,
                        default,
                        nullTreatment,
                    )
                }
            }
            else -> {
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                        message = "Unsupported window function: $functionName",
                    ),
                )
            }
        }
    }

    /**
     * Checks that this target can express the aggregate window function [windowFunction] of [rel]; reports an
     * [ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION] otherwise. Without a frame clause, the window uses the default
     * frame: through the current row's peers with an ORDER BY, the whole partition without one.
     */
    internal open fun checkAggregateWindowFunction(
        windowFunction: WindowFunctionNode,
        aggregate: Agg,
        rel: RelWindow,
    ) {}

    /**
     * Reports and throws a [ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION] with [message].
     */
    internal fun unsupported(message: String): Nothing = listener.unsupported(message)

    /**
     * Converts an aggregate window function, e.g. `SUM(x) OVER (...)`, like a GROUP BY aggregate (see [visitAggregate]).
     */
    private fun createAggregateWindowFunctionType(
        windowFunction: WindowFunctionNode,
        aggregate: Agg,
        rexConverter: RexConverter,
    ): WindowFunctionType {
        val name = aggregate.signature.name
        if (name.uppercase() !in WINDOW_AGGREGATES) {
            unsupported("Unsupported aggregate window function ${name.uppercase()}")
        }
        rejectJsonAggregate(name, windowFunction.isDistinct, windowFunction.arguments.map { it.type.pType })
        val args = windowFunction.arguments.map { SqlArg(rexConverter.apply(it), it.type.pType) }
        val call =
            transform.getAggregate(windowFunction.routineRef, name, args, windowFunction.isDistinct) as? ExprCall
                ?: unsupported("Aggregate ${name.uppercase()} cannot be used as a window function: its rule must return a call")
        return try {
            WindowFunctionType.Aggregate(call.function, call.args, call.setq)
        } catch (e: IllegalArgumentException) {
            unsupported("Unsupported aggregate window function ${name.uppercase()}: ${e.message}")
        }
    }

    private fun createNamedWindowDefinition(
        rel: RelWindow,
        rexConverter: RexConverter,
    ): WindowClause.Definition? {
        return if (rel.name != null) {
            val windowSpec = createInlineWindowSpecification(rel, rexConverter)
            // Create window definition for named window
            windowClauseDefinition(
                name = Identifier.Simple.delimited(rel.name),
                spec = windowSpec,
            )
        } else {
            null
        }
    }

    internal fun createInlineWindowSpecification(
        rel: RelWindow,
        rexConverter: RexConverter,
    ): WindowSpecification {
        val partitionClause =
            if (rel.partitions.isNotEmpty()) {
                rel.partitions.map { partition ->
                    val columnReference = rexConverter.apply(partition).toIdentifier()
                    if (columnReference == null) {
                        listener.reportAndThrow(
                            ScribeProblem.simpleError(
                                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                                message = "Unsupported partition key: $partition",
                            ),
                        )
                    }
                    windowPartition(columnReference)
                }
            } else {
                emptyList()
            }

        val orderClause =
            if (rel.collations.isNotEmpty()) {
                val sorts =
                    rel.collations.map { collation ->
                        val orderByField = rexConverter.apply(collation.column)
                        val order = convertCollationOrder(collation.order)
                        val nullOrder = convertCollationNulls(collation.nulls)
                        sort(orderByField, order, nullOrder)
                    }
                orderBy(sorts)
            } else {
                null
            }

        return windowSpecification(
            existingName = null,
            partitionClause = partitionClause,
            orderByClause = orderClause,
        )
    }

    // Private helpers
    private fun RelType.dump(): String {
        if (this.fields.isEmpty()) return "< empty >"
        val pairs = this.fields.joinToString { "${it.name}: ${it.type}" }
        return "< $pairs >"
    }
}

/**
 * Adds [predicate] to an existing WHERE/ON predicate with AND instead of replacing it. A correlated join can already
 * have put its ON predicate in WHERE, so overwriting would silently drop that filter (#193). Uses the operator form,
 * like [SqlCalls.andFn], so each side is parenthesized: `ExprAnd` would render `a OR b AND c` for `(a OR b) AND c`.
 */
internal fun andPredicate(
    existing: Expr?,
    predicate: Expr,
): Expr = if (existing == null) predicate else Ast.exprOperator("AND", existing, predicate)

/**
 * The aggregates that may be used as window functions.
 */
private val WINDOW_AGGREGATES = listOf("COUNT", "SUM", "AVG", "MIN", "MAX")

/** The aggregates that order their argument, by lowercase name. */
private val ORDERING_AGGREGATES = setOf("min", "max")
