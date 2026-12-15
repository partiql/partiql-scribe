package org.partiql.scribe.targets.redshift

import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprPath
import org.partiql.ast.Ast.exprPathStepField
import org.partiql.ast.Ast.exprQuerySet
import org.partiql.ast.Ast.exprVarRef
import org.partiql.ast.Ast.exprWindowFunction
import org.partiql.ast.Ast.from
import org.partiql.ast.Ast.fromExpr
import org.partiql.ast.Ast.fromJoin
import org.partiql.ast.Ast.identifier
import org.partiql.ast.Ast.queryBodySFW
import org.partiql.ast.Ast.selectItemExpr
import org.partiql.ast.Ast.selectItemStar
import org.partiql.ast.Ast.selectList
import org.partiql.ast.AstNode
import org.partiql.ast.FromExpr
import org.partiql.ast.FromJoin
import org.partiql.ast.FromTableRef
import org.partiql.ast.FromType
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.QueryBody
import org.partiql.ast.SelectList
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprLit
import org.partiql.ast.expr.ExprPath
import org.partiql.ast.expr.ExprQuerySet
import org.partiql.ast.expr.ExprVarRef
import org.partiql.ast.expr.PathStep
import org.partiql.plan.JoinType
import org.partiql.plan.WindowFunctionNode
import org.partiql.plan.rel.Rel
import org.partiql.plan.rel.RelCorrelate
import org.partiql.plan.rel.RelDistinct
import org.partiql.plan.rel.RelFilter
import org.partiql.plan.rel.RelProject
import org.partiql.plan.rel.RelRecursiveUnion
import org.partiql.plan.rel.RelScan
import org.partiql.plan.rel.RelWindow
import org.partiql.plan.rel.RelWith
import org.partiql.plan.rex.RexLit
import org.partiql.plan.rex.RexSelect
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.sql.ExprQuerySetFactory
import org.partiql.scribe.sql.Locals
import org.partiql.scribe.sql.QueryBodySFWFactory
import org.partiql.scribe.sql.RelConverter
import org.partiql.scribe.sql.RexConverter
import org.partiql.scribe.sql.utils.isUnknown
import org.partiql.spi.function.Agg
import org.partiql.spi.types.PType
import org.partiql.ast.JoinType as AstJoinType

/** The prefix of the column that holds the value `FROM` iterates, named after the element variable. */
private const val JSON_COLUMN_PREFIX = "__scribe_json_"

public open class RedshiftRelConverter(
    transform: RedshiftPlanToAst,
    context: ScribeContext,
    outer: List<Locals> = emptyList(),
) : RelConverter(
        transform,
        context,
        outer,
    ) {
    override val selectValueSupported: Boolean = false

    /**
     * Redshift does not support a recursive common table expression within a subquery ("Recursive CTE in subquery are
     * not supported"), e.g. a derived table, or the query of another WITH list element.
     */
    override fun visitWith(
        rel: RelWith,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val recursive = rel.elements.any { it.isRecursive() }
        if (recursive && !isRoot) {
            unsupportedRecursion("a recursive common table expression within a subquery")
        }
        return super.visitWith(rel, ctx)
    }

    /**
     * Reports the forms of a recursive common table expression that Redshift does not support:
     * - a non-recursive operand that is a set operation ("Recursive CTE must be a union all of two subqueries");
     * - DISTINCT in the recursive operand ("The recursive subquery of CTE ... can not have distinct clause");
     * - a lateral join in the recursive operand ("Unnesting in recursive CTEs is not supported yet");
     * - UNION (DISTINCT) ("UNION is not supported in Recursive CTE"). UNION is not rewritten to UNION ALL, as that
     *   changes the result if the recursion produces duplicate rows (and need not terminate).
     */
    override fun visitRecursiveUnion(
        rel: RelRecursiveUnion,
        ctx: Unit,
    ): ExprQuerySetFactory {
        if (recursiveOperands(rel).first.input.isSetOperation()) {
            unsupportedRecursion("a non-recursive operand that is a set operation in a recursive common table expression")
        }
        if (rel.recursive.contains { it is RelDistinct }) {
            unsupportedRecursion("DISTINCT in the recursive operand of a recursive common table expression")
        }
        if (rel.recursive.contains { it is RelCorrelate }) {
            unsupportedRecursion("a lateral join (unnesting) in the recursive operand of a recursive common table expression")
        }
        if (!rel.isAll) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                    message = "Redshift does not support UNION (DISTINCT) in a recursive common table expression; use UNION ALL",
                ),
            )
        }
        return super.visitRecursiveUnion(rel, ctx)
    }

    private fun unsupportedRecursion(feature: String): Nothing =
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                message = "Redshift does not support $feature",
            ),
        )

    /**
     * Returns true if this relation, or a relation it contains (excluding subqueries), matches [predicate].
     */
    private fun Rel.contains(predicate: (Rel) -> Boolean): Boolean = predicate(this) || childRels().any { it.contains(predicate) }

    /** The relations among this relation's operands (excluding subqueries). */
    private fun Rel.childRels(): List<Rel> = operands.flatMap { it.toList() }.filterIsInstance<Rel>()

    override fun visitCorrelate(
        rel: RelCorrelate,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val rhsScan =
            when (val rhs = rel.right) {
                is RelScan -> rhs
                is RelFilter -> rhs.input as? RelScan
                else -> null
            }

        // Redshift does not support lateral correlated subqueries
        if (rhsScan == null ||
            rhsScan.rex is org.partiql.plan.rex.RexSelect ||
            rhsScan.rex is org.partiql.plan.rex.RexSubquery
        ) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_OPERATION,
                    message = "Redshift does not support lateral correlated subqueries",
                ),
            )
        }

        val rexType = rhsScan.rex.type.pType
        if (rexType.code() != PType.ARRAY && rexType.code() != PType.BAG && rexType.code() != PType.JSON) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                    message = "Redshift does not support correlated join on non-collection type: $rexType",
                ),
            )
        }

        // Redshift SUPER unnest join only supports ON TRUE — reject non-trivial conditions
        if (rel.right is RelFilter) {
            val predicate = (rel.right as RelFilter).predicate
            val isLiteralTrue =
                predicate is RexLit &&
                    predicate.datum.type.code() == PType.BOOL &&
                    !predicate.datum.isUnknown() &&
                    predicate.datum.boolean
            if (!isLiteralTrue) {
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        code = ScribeProblem.UNSUPPORTED_OPERATION,
                        message = "Redshift does not support correlated join with a condition other than ON TRUE for SUPER unnest joins",
                    ),
                )
            }
        }

        if (rexType.code() == PType.JSON) return visitJsonCorrelate(rel, rhsScan)

        // Redshift supports PartiQL-style path navigation natively
        return super.visitCorrelate(rel, ctx)
    }

    /**
     * `FROM o, <json> AS i` over a value of type JSON, which is a `SUPER` in Redshift. Redshift unnests a `SUPER` only
     * from a path on a `FROM` variable, so the left side becomes a subquery that adds the value as a column, and the
     * element variable unnests that column:
     *
     * ```
     * FROM (SELECT "o".*, JSON_PARSE("o"."payload") AS "__scribe_json_i" FROM t AS "o") AS "o"
     *     INNER JOIN "o"."__scribe_json_i" AS "i" ON true
     * ```
     *
     * Each element is a `SUPER`, a value of type JSON. A value that isn't an array gives no rows, where PartiQL gives
     * one row in permissive mode. The left side must be one `FROM` item with an alias.
     */
    private fun visitJsonCorrelate(
        rel: RelCorrelate,
        rhsScan: RelScan,
    ): ExprQuerySetFactory {
        val lhs = visitRelSFW(rel.left, Unit)
        val lhsRef = assertNotNull(lhs.from).tableRefs.singleOrNull() as? FromExpr
        val lhsAlias =
            lhsRef?.asAlias
                ?: unsupported("FROM over a value of type JSON is supported for Redshift only after a single FROM item with an alias")
        val lhsLocals = Locals(rel.left.type.fields.toList(), outer = outer)
        val rhsLocals = Locals(rel.right.type.fields.toList(), outer = outer + listOf(lhsLocals))
        val json = transform.getRexConverter(rhsLocals).apply(rhsScan.rex)

        val itemAlias = rel.right.type.fields[0].name
        val column = Identifier.Simple.delimited(JSON_COLUMN_PREFIX + itemAlias)
        val lhsVar = exprVarRef(identifier(emptyList(), lhsAlias), isQualified = false)
        val items = exprPath(lhsVar, listOf(exprPathStepField(column)))
        val withJson =
            exprQuerySet(
                queryBodySFW(
                    select = selectList(listOf(selectItemStar(lhsVar), selectItemExpr(json, column))),
                    from = from(listOf(lhsRef)),
                ),
            )
        val joinType =
            when (rel.joinType.code()) {
                JoinType.INNER -> AstJoinType.INNER()
                JoinType.LEFT -> AstJoinType.LEFT()
                else -> unsupported("Unsupported correlated join type: ${rel.joinType}")
            }
        lhs.from =
            from(
                listOf(
                    fromJoin(
                        lhs = fromExpr(withJson, FromType.SCAN(), lhsAlias),
                        rhs = fromExpr(items, FromType.SCAN(), Identifier.Simple.delimited(itemAlias)),
                        joinType = joinType,
                        condition = exprLit(Literal.bool(true)),
                    ),
                ),
            )
        return ExprQuerySetFactory(queryBody = lhs)
    }

    /**
     * Redshift aggregate window functions do not support DISTINCT, and with an ORDER BY require a ROWS frame, which
     * cannot express the default frame (through the current row's peers).
     * See https://docs.aws.amazon.com/redshift/latest/dg/c_Window_functions.html.
     */
    override fun checkAggregateWindowFunction(
        windowFunction: WindowFunctionNode,
        aggregate: Agg,
        rel: RelWindow,
    ) {
        val name = aggregate.signature.name.uppercase()
        if (windowFunction.isDistinct) {
            unsupported(
                "Unsupported aggregate window function $name: Redshift does not support DISTINCT in aggregate window " +
                    "functions. Remove DISTINCT or use another target",
            )
        }
        // TODO: translate with a frame clause once PartiQL supports window frames (partiql-lang-kotlin#1837).
        if (rel.collations.isNotEmpty()) {
            unsupported(
                "Unsupported aggregate window function $name: Redshift requires a ROWS frame here, and PartiQL does not " +
                    "support window frames yet (partiql/partiql-lang-kotlin#1837). Use another target, or remove ORDER BY " +
                    "if a whole-partition value is intended",
            )
        }
    }

    /**
     * Redshift rejects a Glue Data Catalog view whose SELECT list holds a subquery over an array of a table's own
     * `FROM` alias ("could not open relation with OID 0", #281). The `contains(arr, x)` and `x IN arr` rewrites both
     * emit one:
     *
     * ```
     * SELECT CASE WHEN 1 <= (SELECT COUNT(el) FROM "e"."skills" AS el ...) ... FROM "db"."t" AS "e"
     * ```
     *
     * The same subquery passes when the table is read through a derived table, so each such table becomes one that
     * projects the columns the query reads from it, or every column when the query uses the whole row:
     *
     * ```
     * FROM (SELECT "e"."event_id", "e"."skills" FROM "db"."t" AS "e") AS "e"
     * ```
     *
     * The check looks at the converted SELECT list, because the subquery only exists once a call such as `contains`
     * is rewritten to SQL. A subquery only in WHERE already passes, so such a query is left unchanged. A table without
     * a known row type is also left unchanged, as its columns can't be listed.
     */
    override fun visitProject(
        rel: RelProject,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val result = super.visitProject(rel, ctx)
        val sfw = result.queryBody as? QueryBodySFWFactory ?: return result
        val select = sfw.select as? SelectList ?: return result
        val from = sfw.from ?: return result
        val aliases = select.items.flatMapTo(mutableSetOf()) { arraySubqueryAliases(it) }
        if (aliases.isEmpty()) return result
        val query = result.toExprQuerySet()
        sfw.from = from(from.tableRefs.map { readThroughDerivedTable(it, aliases, rel.input, query) })
        return result
    }

    /** The alias of each `FROM <alias>.<path>` in a subquery under [node]. */
    private fun arraySubqueryAliases(node: AstNode): Set<String> {
        val own =
            (node as? ExprQuerySet)?.let { query ->
                (query.body as? QueryBody.SFW)?.from?.tableRefs?.mapNotNull { ref ->
                    val root = ((ref as? FromExpr)?.expr as? ExprPath)?.root as? ExprVarRef
                    root?.takeIf { !it.identifier.hasQualifier() }?.identifier?.identifier?.text
                }
            } ?: emptyList()
        return own.toSet() + node.children.flatMap { arraySubqueryAliases(it) }
    }

    /**
     * A table `FROM` item whose alias is in [aliases] becomes a derived table that projects the columns [query] reads
     * from it.
     */
    private fun readThroughDerivedTable(
        ref: FromTableRef,
        aliases: Set<String>,
        input: Rel,
        query: AstNode,
    ): FromTableRef =
        when (ref) {
            is FromJoin ->
                fromJoin(
                    lhs = readThroughDerivedTable(ref.lhs, aliases, input, query),
                    rhs = readThroughDerivedTable(ref.rhs, aliases, input, query),
                    joinType = ref.joinType,
                    condition = ref.condition,
                )
            is FromExpr -> {
                val alias = ref.asAlias?.takeIf { it.text in aliases && ref.expr is ExprVarRef }
                val columns = alias?.let { scanColumns(input, it.text) }
                if (alias == null || columns.isNullOrEmpty()) {
                    ref
                } else {
                    val tableVar = exprVarRef(identifier(emptyList(), alias), isQualified = false)
                    val items =
                        readColumns(query, alias.text, columns).map { name ->
                            selectItemExpr(exprPath(tableVar, listOf(exprPathStepField(Identifier.Simple.delimited(name)))))
                        }
                    val derived =
                        exprQuerySet(
                            queryBodySFW(
                                select = selectList(items),
                                from = from(listOf(fromExpr(ref.expr, FromType.SCAN(), alias))),
                            ),
                        )
                    fromExpr(derived, FromType.SCAN(), alias)
                }
            }
            else -> ref
        }

    /**
     * The [columns] that [query] reads as `<alias>.<column>`, in table order. It is every column when [query] uses
     * `<alias>` in another way, e.g. as a whole row, or reads a field that isn't one of [columns].
     */
    private fun readColumns(
        query: AstNode,
        alias: String,
        columns: List<String>,
    ): List<String> {
        val read = mutableSetOf<String>()
        var wholeRow = false

        fun AstNode.isAlias(): Boolean = this is ExprVarRef && !identifier.hasQualifier() && identifier.identifier.text == alias

        fun visit(node: AstNode) {
            if (node is ExprPath && node.root.isAlias()) {
                // A column is a field step, or an element step with a string key, which prints as `"e"."c"`.
                val column =
                    when (val first = node.steps.firstOrNull()) {
                        is PathStep.Field -> first.field.text
                        is PathStep.Element ->
                            (first.element as? ExprLit)?.lit?.takeIf { it.code() == Literal.STRING }?.stringValue()
                        else -> null
                    }
                if (column != null) read.add(column) else wholeRow = true
                node.steps.forEach { visit(it) }
                return
            }
            if (node.isAlias()) {
                wholeRow = true
                return
            }
            node.children.forEach { visit(it) }
        }
        visit(query)
        val known = columns.map { it.lowercase() }.toSet()
        if (wholeRow || read.any { it.lowercase() !in known }) return columns
        val readLower = read.map { it.lowercase() }.toSet()
        return columns.filter { it.lowercase() in readLower }
    }

    /**
     * The column names of the table that [input] scans under [alias], or null when it is not a table with a known
     * row type.
     */
    private fun scanColumns(
        input: Rel,
        alias: String,
    ): List<String>? {
        if (input is RelScan) {
            val field = input.type.fields.singleOrNull() ?: return null
            val row = field.type
            if (field.name != alias || row.code() != PType.ROW) return null
            return row.fields.map { column -> column.name }
        }
        return input.childRels().firstNotNullOfOrNull { scanColumns(it, alias) }
    }

    // Redshift does not support the SQL window clause. So we convert window clauses to inline window specifications.
    override fun visitWindow(
        rel: RelWindow,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val sfw = visitRelSFW(rel.input, ctx)
        val locals =
            Locals(
                env = rel.input.type.fields.toList(),
                aggregations = constructAggregationSchema(sfw),
            )

        val rexConverter = transform.getRexConverter(locals)

        val windowFunctionExprs =
            rel.windowFunctions.map { windowFunction ->
                convertWindowFunctionToExpr(windowFunction, rel, rexConverter)
            }

        if (windowFunctionExprs.isNotEmpty()) {
            sfw.windowFunctions =
                sfw.windowFunctions?.apply { addAll(windowFunctionExprs) } ?: windowFunctionExprs.toMutableList()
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
        val windowSpec = createInlineWindowSpecification(rel, rexConverter)
        return exprWindowFunction(windowType, windowSpec)
    }
}
