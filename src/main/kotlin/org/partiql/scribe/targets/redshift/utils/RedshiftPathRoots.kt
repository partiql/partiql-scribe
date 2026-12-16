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
import org.partiql.ast.OrderBy
import org.partiql.ast.Select
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprPath
import org.partiql.ast.expr.ExprQuerySet
import org.partiql.ast.expr.ExprVarRef
import org.partiql.ast.expr.PathStep
import org.partiql.scribe.sql.ExprQuerySetFactory
import org.partiql.scribe.sql.QueryBodySFWFactory
import java.util.Collections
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
 * - one outside an aggregate in a query block that aggregates without GROUP BY.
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
        val sfw = query.queryBody as? QueryBodySFWFactory ?: return
        while (true) {
            val paths = computedPaths(sfw, query.orderBy)
            if (paths.isEmpty()) return
            hoist(sfw, query, paths)
        }
    }

    /** The innermost paths of the block that step into a computed value. */
    private fun computedPaths(
        sfw: QueryBodySFWFactory,
        orderBy: OrderBy?,
    ): List<ExprPath> {
        val found = mutableListOf<ExprPath>()
        clauses(sfw, orderBy).forEach { collectInnermost(it, found) }
        return found
    }

    private fun clauses(
        sfw: QueryBodySFWFactory,
        orderBy: OrderBy?,
    ): List<AstNode> =
        listOfNotNull(sfw.select, sfw.where, sfw.groupBy, sfw.having, orderBy) +
            joinConditions(sfw.from?.tableRefs ?: emptyList())

    private fun joinConditions(refs: List<FromTableRef>): List<Expr> =
        refs.flatMap { ref ->
            when (ref) {
                is FromJoin -> joinConditions(listOf(ref.lhs, ref.rhs)) + listOfNotNull(ref.condition)
                else -> emptyList()
            }
        }

    /**
     * Adds each path under [node] that steps into a computed value whose expression holds no such path itself, without
     * entering a subquery, which is its own query block.
     */
    private fun collectInnermost(
        node: AstNode,
        found: MutableList<ExprPath>,
    ) {
        if (node is ExprQuerySet) return
        val before = found.size
        node.children.forEach { collectInnermost(it, found) }
        // A path found inside this one goes first; this path waits for the next round.
        if (node is ExprPath && isComputedRoot(node.root) && found.size == before) found.add(node)
    }

    private fun hoist(
        sfw: QueryBodySFWFactory,
        query: ExprQuerySetFactory,
        paths: List<ExprPath>,
    ) {
        val from = sfw.from ?: unsupported(message("in a query without a FROM item"))
        val items = fromItems(from.tableRefs)
        val aliases = items.mapNotNull { it.asAlias?.text }.toSet()
        val aggregates = sfw.aggregations.orEmpty().toIdentitySet()
        val windows = sfw.windowFunctions.orEmpty().toIdentitySet()
        val blockColumns = columns.getOrPut(sfw) { mutableMapOf() }
        // The columns this round adds to each alias, in order.
        val added = linkedMapOf<String, MutableList<Pair<Expr, String>>>()
        val replacements = mutableMapOf<Expr, Expr>()
        for (path in paths) {
            val root = path.root
            if (replacements.containsKey(root)) continue
            checkRoot(root, aggregates, windows)
            val alias = aliasOf(root, aliases, items)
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
        groupOutsideAggregates(sfw, rewriter.outsideAggregates)
        if (added.isNotEmpty()) sfw.from = from(from.tableRefs.map { wrap(it, added) })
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

    /** The alias of the one `FROM` item that [root] reads, or of the first item when it reads none. */
    private fun aliasOf(
        root: Expr,
        aliases: Set<String>,
        items: List<FromExpr>,
    ): String {
        val names = variables(root)
        if (names.any { it !in aliases }) unsupported(message("on a value computed from a variable of an outer query"))
        val alias =
            when (names.size) {
                0 -> items.firstOrNull()?.asAlias?.text ?: unsupported(message("in a query without a FROM alias"))
                1 -> names.single()
                else -> unsupported(message("on a value computed from more than one FROM item"))
            }
        val item = items.first { it.asAlias?.text == alias }
        val unnests = (item.expr as? ExprPath)?.root.let { it is ExprVarRef && it.name() in aliases }
        if (item.atAlias != null || item.fromType.code() != FromType.SCAN || unnests) {
            unsupported(message("on a value computed from a FROM item that unnests an array, or has an AT alias"))
        }
        return alias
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

        fun List<Expr>.toIdentitySet(): Set<Expr> = Collections.newSetFromMap(IdentityHashMap<Expr, Boolean>()).also { it.addAll(this) }
    }
}
