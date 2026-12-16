package org.partiql.scribe.targets.redshift.utils

import org.partiql.ast.Ast.exprPath
import org.partiql.ast.Ast.exprPathStepField
import org.partiql.ast.Ast.exprQuerySet
import org.partiql.ast.Ast.exprVarRef
import org.partiql.ast.Ast.from
import org.partiql.ast.Ast.fromExpr
import org.partiql.ast.Ast.fromJoin
import org.partiql.ast.Ast.groupBy
import org.partiql.ast.Ast.groupByKey
import org.partiql.ast.Ast.identifier
import org.partiql.ast.Ast.queryBodySFW
import org.partiql.ast.Ast.selectItemExpr
import org.partiql.ast.Ast.selectItemStar
import org.partiql.ast.Ast.selectList
import org.partiql.ast.AstNode
import org.partiql.ast.AstRewriter
import org.partiql.ast.FromExpr
import org.partiql.ast.FromJoin
import org.partiql.ast.FromTableRef
import org.partiql.ast.FromType
import org.partiql.ast.GroupBy
import org.partiql.ast.Identifier
import org.partiql.ast.JoinType
import org.partiql.ast.OrderBy
import org.partiql.ast.Select
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprPath
import org.partiql.ast.expr.ExprQuerySet
import org.partiql.ast.expr.ExprVarRef
import org.partiql.ast.expr.PathStep
import org.partiql.scribe.sql.ExprQuerySetFactory
import org.partiql.scribe.sql.QueryBodySFWFactory
import java.util.IdentityHashMap

/** The prefix of a derived-table column that holds a value a path step reads, see [RedshiftPathRoots]. */
private const val ROOT_COLUMN_PREFIX = "__scribe_value_"

/**
 * Redshift applies a path step (`[n]`, `.f`) only to a column or a `FROM` alias. After any other expression, such as a
 * function call, `CASE`, `COALESCE` or an array constructor, it is a syntax error (`SPLIT_TO_ARRAY(c, '|')[1]`), and in
 * parentheses it fails with "applying array subscript on complex expression of SUPER type is currently not supported"
 * (#286). So the expression becomes a column of a derived table that replaces the `FROM` item the expression reads,
 * under the same alias, and the path reads that column:
 *
 * ```
 * SELECT "T"."__scribe_value_0"[1] AS "v"
 * FROM (SELECT "T".*, SPLIT_TO_ARRAY("T"."c", '|') AS "__scribe_value_0" FROM "default"."T" AS "T") AS "T"
 * ```
 *
 * The derived table computes the value once per row before the query block's other clauses, so the path works in every
 * clause: SELECT, WHERE, GROUP BY, HAVING, ORDER BY and a join condition. In a query block with GROUP BY, a path
 * outside an aggregate also becomes a grouping key. It only depends on the existing keys, so the groups don't change,
 * and Redshift then accepts it in the SELECT list. A path whose expression itself holds such a path gets one derived
 * table per level. An expression that can't be read from one `FROM` item is an error:
 * - one that reads more than one `FROM` item, or a variable of an outer query;
 * - one that holds an aggregate, a window function or a subquery;
 * - one whose `FROM` item unnests another item's array, has an `AT` alias or isn't a scan;
 * - one outside an aggregate in a query block that aggregates without GROUP BY;
 * - one in ORDER BY over a set operation, which has no `FROM` item of its own.
 *
 * A path on a column or an alias is unchanged.
 */
internal class RedshiftPathRoots(
    private val unsupported: (String) -> Nothing,
) {
    /** For each query block, the columns already added for each alias, keyed by the expression they hold. */
    private val columns = IdentityHashMap<QueryBodySFWFactory, MutableMap<String, MutableMap<Expr, String>>>()

    /**
     * Rewrites the paths of [query]'s query block, if it is a SELECT, that step into a computed value. Call it each time
     * a clause is added to the block, as a clause added later (ORDER BY) is checked again.
     */
    fun apply(query: ExprQuerySetFactory) {
        val sfw = query.queryBody as? QueryBodySFWFactory
        if (sfw == null) {
            // ORDER BY over a set operation has no FROM item of its own to read a value through.
            val orderBy = query.orderBy ?: return
            val found = mutableListOf<Occurrence>()
            collectInnermost(orderBy, null, found)
            if (found.isNotEmpty()) unsupported(message("in ORDER BY over a set operation"))
            return
        }
        while (true) {
            val occurrences = computedPaths(sfw, query.orderBy)
            if (occurrences.isEmpty()) return
            hoist(sfw, query, occurrences)
        }
    }

    /** A path that steps into a computed value, and the join whose ON condition holds it, if any. */
    private class Occurrence(val path: ExprPath, val join: FromJoin?)

    /** The innermost paths of the block that step into a computed value. */
    private fun computedPaths(
        sfw: QueryBodySFWFactory,
        orderBy: OrderBy?,
    ): List<Occurrence> {
        val found = mutableListOf<Occurrence>()
        listOfNotNull(sfw.select, sfw.where, sfw.groupBy, sfw.having, orderBy).forEach { collectInnermost(it, null, found) }
        joins(sfw.from?.tableRefs ?: emptyList()).forEach { join -> join.condition?.let { collectInnermost(it, join, found) } }
        return found
    }

    /**
     * Adds each path under [node] that steps into a computed value whose expression holds no such path itself, without
     * entering a subquery, which is its own query block.
     */
    private fun collectInnermost(
        node: AstNode,
        join: FromJoin?,
        found: MutableList<Occurrence>,
    ) {
        if (node is ExprQuerySet) return
        val before = found.size
        node.children.forEach { collectInnermost(it, join, found) }
        // A path found inside this one goes first; this path waits for the next round.
        if (node is ExprPath && isComputedRoot(node.root) && found.size == before) found.add(Occurrence(node, join))
    }

    private fun hoist(
        sfw: QueryBodySFWFactory,
        query: ExprQuerySetFactory,
        occurrences: List<Occurrence>,
    ) {
        val from = sfw.from ?: unsupported(message("in a query without a FROM item"))
        val scope = Scope(from.tableRefs)
        // Aggregates and window functions are compared by value: a rewrite round replaces the nodes that hold a path.
        val aggregates = sfw.aggregations.orEmpty().toSet()
        val windows = sfw.windowFunctions.orEmpty().toSet()
        val blockColumns = columns.getOrPut(sfw) { mutableMapOf() }
        // The columns this round adds to each alias, in order.
        val added = linkedMapOf<String, MutableList<Pair<Expr, String>>>()
        val replacements = mutableMapOf<Expr, Expr>()
        for ((root, uses) in occurrences.groupBy { it.path.root }) {
            checkRoot(root, aggregates, windows)
            val alias = aliasOf(root, uses, scope)
            val aliasColumns = blockColumns.getOrPut(alias) { mutableMapOf() }
            val column =
                aliasColumns.getOrPut(root) {
                    val name = ROOT_COLUMN_PREFIX + blockColumns.values.sumOf { it.size }
                    added.getOrPut(alias) { mutableListOf() }.add(root to name)
                    name
                }
            replacements[root] = exprPath(aliasRef(alias), listOf(exprPathStepField(Identifier.Simple.delimited(column))))
        }
        val rewriter = Replacer(replacements, aggregates)
        rewriteClauses(sfw, query, rewriter)
        // Keep the aggregates and window functions equal to their rewritten uses for the next round and for ORDER BY.
        sfw.aggregations = sfw.aggregations?.map { rewriter.visit(it, false) as Expr }
        sfw.windowFunctions = sfw.windowFunctions?.mapTo(mutableListOf()) { rewriter.visit(it, false) as Expr }
        groupOutsideAggregates(sfw, rewriter.outsideAggregates)
        if (added.isNotEmpty()) sfw.from = from(sfw.from!!.tableRefs.map { wrap(it, added) })
    }

    private fun checkRoot(
        root: Expr,
        aggregates: Set<Expr>,
        windows: Set<Expr>,
    ) {
        if (root.containsAny(aggregates)) unsupported(message("on the result of an aggregate"))
        if (root.containsAny(windows)) unsupported(message("on the result of a window function"))
        if (root.contains { it is ExprQuerySet }) unsupported(message("on a value computed from a subquery"))
    }

    /**
     * The alias of the one `FROM` item that [root] reads, or of the first item that an outer join doesn't pad when it
     * reads none.
     *
     * The derived table computes the value before the joins, and PartiQL computes it after them. On the NULL-padded side
     * of an outer join the two differ for a value that isn't NULL for a padded row, such as `COALESCE(t2.a, [1])`. So a
     * value read from a padded item is only moved there when every use is in the ON condition of the padding join, or of
     * a join inside it, which are evaluated before the padding.
     */
    private fun aliasOf(
        root: Expr,
        uses: List<Occurrence>,
        scope: Scope,
    ): String {
        val names = variables(root)
        if (names.any { it !in scope.aliases }) unsupported(message("on a value computed from a variable of an outer query"))
        val alias =
            when (names.size) {
                0 ->
                    scope.items.firstOrNull { it.asAlias != null && scope.padding(it.asAlias!!.text).isEmpty() }?.asAlias?.text
                        ?: unsupported(message("on a constant when every FROM item is the NULL-padded side of an outer join"))
                1 -> names.single()
                else -> unsupported(message("on a value computed from more than one FROM item"))
            }
        val item = scope.items.first { it.asAlias?.text == alias }
        val unnests = (item.expr as? ExprPath)?.root.let { it is ExprVarRef && it.name() in scope.aliases }
        if (item.atAlias != null || item.fromType.code() != FromType.SCAN || unnests) {
            unsupported(message("on a value computed from a FROM item that unnests an array, or has an AT alias"))
        }
        val padding = scope.padding(alias)
        val beforePadding = uses.all { use -> use.join != null && padding.all { scope.within(use.join, it) } }
        if (padding.isNotEmpty() && !beforePadding) {
            unsupported(message("on a value computed from the NULL-padded side of an outer join, outside that join's ON condition"))
        }
        return alias
    }

    /** The `FROM` items of a query block, and the outer joins that pad each one. */
    private class Scope(refs: List<FromTableRef>) {
        val items: List<FromExpr> = fromItems(refs)
        val aliases: Set<String> = items.mapNotNull { it.asAlias?.text }.toSet()
        private val paddedBy = mutableMapOf<String, MutableList<FromJoin>>()
        private val parent = IdentityHashMap<FromJoin, FromJoin>()

        init {
            refs.forEach { index(it, null) }
        }

        /** The outer joins that pad [alias] with NULLs. */
        fun padding(alias: String): List<FromJoin> = paddedBy[alias].orEmpty()

        /** Whether [join] is [outer] or a join inside it. */
        fun within(
            join: FromJoin,
            outer: FromJoin,
        ): Boolean = generateSequence(join) { parent[it] }.any { it === outer }

        private fun index(
            ref: FromTableRef,
            parentJoin: FromJoin?,
        ) {
            if (ref !is FromJoin) return
            parentJoin?.let { parent[ref] = it }
            index(ref.lhs, ref)
            index(ref.rhs, ref)
            val code = ref.joinType?.code()
            val full = code == JoinType.FULL || code == JoinType.FULL_OUTER
            val padsLeft = full || code == JoinType.RIGHT || code == JoinType.RIGHT_OUTER
            val padsRight = full || code == JoinType.LEFT || code == JoinType.LEFT_OUTER || code == JoinType.LEFT_CROSS
            if (padsLeft) fromItems(listOf(ref.lhs)).forEach { pad(it, ref) }
            if (padsRight) fromItems(listOf(ref.rhs)).forEach { pad(it, ref) }
        }

        private fun pad(
            item: FromExpr,
            join: FromJoin,
        ) {
            item.asAlias?.text?.let { paddedBy.getOrPut(it) { mutableListOf() }.add(join) }
        }
    }

    private fun message(position: String): String =
        "Redshift applies a path step ([n] or .field) only to a column or a FROM alias, so Scribe reads a computed " +
            "value through a derived table; this isn't possible for a path step $position"

    private fun rewriteClauses(
        sfw: QueryBodySFWFactory,
        query: ExprQuerySetFactory,
        rewriter: Replacer,
    ) {
        // Only SELECT, HAVING and ORDER BY are evaluated after grouping, so only a path there must be a grouping key.
        sfw.select = sfw.select?.let { rewriter.visit(it, true) as Select }
        sfw.having = sfw.having?.let { rewriter.visit(it, true) as Expr }
        query.orderBy = query.orderBy?.let { rewriter.visit(it, true) as OrderBy }
        sfw.where = sfw.where?.let { rewriter.visit(it, false) as Expr }
        sfw.groupBy = sfw.groupBy?.let { rewriter.visit(it, false) as GroupBy }
        sfw.from = sfw.from?.let { from(it.tableRefs.map { ref -> rewriteConditions(ref, rewriter) }) }
    }

    private fun rewriteConditions(
        ref: FromTableRef,
        rewriter: Replacer,
    ): FromTableRef =
        when (ref) {
            is FromJoin ->
                fromJoin(
                    lhs = rewriteConditions(ref.lhs, rewriter),
                    rhs = rewriteConditions(ref.rhs, rewriter),
                    joinType = ref.joinType,
                    condition = ref.condition?.let { rewriter.visit(it, false) as Expr },
                )
            else -> ref
        }

    /** Makes each rewritten path outside an aggregate a grouping key, see [RedshiftPathRoots]. */
    private fun groupOutsideAggregates(
        sfw: QueryBodySFWFactory,
        paths: List<ExprPath>,
    ) {
        if (paths.isEmpty()) return
        val grouping = sfw.groupBy
        if (grouping == null) {
            if (sfw.aggregations.isNullOrEmpty()) return
            unsupported(message("outside an aggregate in a query that aggregates without GROUP BY"))
        }
        val keys = grouping.keys.map { it.expr }
        val extra = paths.distinct().filter { it !in keys }
        if (extra.isEmpty()) return
        sfw.groupBy = groupBy(grouping.strategy, grouping.keys + extra.map { groupByKey(it, null) }, grouping.asAlias)
    }

    /** Replaces each `FROM` item that gets columns this round with a derived table that adds them. */
    private fun wrap(
        ref: FromTableRef,
        added: Map<String, List<Pair<Expr, String>>>,
    ): FromTableRef =
        when (ref) {
            is FromJoin -> fromJoin(wrap(ref.lhs, added), wrap(ref.rhs, added), ref.joinType, ref.condition)
            is FromExpr -> {
                val alias = ref.asAlias
                val values = alias?.let { added[it.text] }
                if (values == null) {
                    ref
                } else {
                    val items =
                        listOf(selectItemStar(aliasRef(alias.text))) +
                            values.map { (expr, name) -> selectItemExpr(expr, Identifier.Simple.delimited(name)) }
                    val derived = exprQuerySet(queryBodySFW(select = selectList(items), from = from(listOf(ref))))
                    fromExpr(derived, FromType.SCAN(), alias)
                }
            }
            else -> ref
        }

    /**
     * Replaces computed path roots. The context is true where a path is evaluated after grouping and outside an
     * aggregate; each replaced path there is recorded.
     */
    private class Replacer(
        private val replacements: Map<Expr, Expr>,
        private val aggregates: Set<Expr>,
    ) : AstRewriter<Boolean>() {
        val outsideAggregates = mutableListOf<ExprPath>()

        override fun visitExpr(
            node: Expr,
            ctx: Boolean,
        ): AstNode = super.visitExpr(node, ctx && node !in aggregates)

        override fun visitExprQuerySet(
            node: ExprQuerySet,
            ctx: Boolean,
        ): AstNode = node

        override fun visitExprPath(
            node: ExprPath,
            ctx: Boolean,
        ): AstNode {
            val replacement = replacements[node.root] ?: return super.visitExprPath(node, ctx)
            val steps = node.steps.map { visitPathStep(it, ctx) as PathStep }
            val base = replacement as ExprPath
            val path = exprPath(base.root, base.steps + steps)
            if (ctx) outsideAggregates.add(path)
            return path
        }
    }

    private companion object {
        fun fromItems(refs: List<FromTableRef>): List<FromExpr> =
            refs.flatMap { ref ->
                when (ref) {
                    is FromExpr -> listOf(ref)
                    is FromJoin -> fromItems(listOf(ref.lhs, ref.rhs))
                    else -> emptyList()
                }
            }

        fun joins(refs: List<FromTableRef>): List<FromJoin> =
            refs.flatMap { ref ->
                when (ref) {
                    is FromJoin -> joins(listOf(ref.lhs, ref.rhs)) + ref
                    else -> emptyList()
                }
            }

        /** A root that isn't a variable (a column's alias or a FROM alias) holds a computed value. */
        fun isComputedRoot(root: Expr): Boolean = root !is ExprVarRef

        fun aliasRef(alias: String): ExprVarRef =
            exprVarRef(
                identifier(emptyList(), Identifier.Simple.delimited(alias)),
                isQualified = false,
            )

        fun ExprVarRef.name(): String? = identifier.takeIf { !it.hasQualifier() }?.identifier?.text

        /** The unqualified variables [node] reads, outside subqueries. */
        fun variables(node: AstNode): Set<String> =
            when (node) {
                is ExprQuerySet -> emptySet()
                is ExprVarRef -> setOfNotNull(node.name())
                else -> node.children.flatMapTo(mutableSetOf()) { variables(it) }
            }

        fun AstNode.contains(predicate: (AstNode) -> Boolean): Boolean = predicate(this) || children.any { it.contains(predicate) }

        fun AstNode.containsAny(nodes: Set<Expr>): Boolean = nodes.isNotEmpty() && contains { it in nodes }
    }
}
