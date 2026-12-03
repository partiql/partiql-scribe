package org.partiql.scribe.targets.redshift

import org.partiql.ast.Ast.exprWindowFunction
import org.partiql.ast.expr.Expr
import org.partiql.plan.WindowFunctionNode
import org.partiql.plan.rel.Rel
import org.partiql.plan.rel.RelCorrelate
import org.partiql.plan.rel.RelDistinct
import org.partiql.plan.rel.RelFilter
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
import org.partiql.scribe.sql.RelConverter
import org.partiql.scribe.sql.RexConverter
import org.partiql.scribe.sql.utils.isUnknown
import org.partiql.spi.function.Agg
import org.partiql.spi.types.PType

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
     * Redshift requires a recursive common table expression to be a UNION ALL of exactly two subqueries ("Recursive CTE
     * must be a union all of two subqueries").
     */
    override val multipleRecursiveOperandsSupported: Boolean = false

    override val multipleNonRecursiveOperandsSupported: Boolean = false

    /**
     * Redshift does not support a recursive common table expression within a subquery ("Recursive CTE in subquery are
     * not supported").
     */
    override fun visitWith(
        rel: RelWith,
        ctx: Unit,
    ): ExprQuerySetFactory {
        val recursive = rel.elements.any { (it.representation as? RexSelect)?.input is RelRecursiveUnion }
        // The root query has a single (empty) enclosing scope; a subquery has more (see RexConverter.visitSelect).
        if (recursive && outer.size > 1) {
            unsupportedRecursion("a recursive common table expression within a subquery")
        }
        return super.visitWith(rel, ctx)
    }

    /**
     * Redshift only supports UNION ALL within a recursive common table expression ("UNION is not supported in Recursive
     * CTE"). UNION is not rewritten to UNION ALL, as that changes the result if the recursion produces duplicate rows
     * (and need not terminate).
     */
    override fun visitRecursiveUnion(
        rel: RelRecursiveUnion,
        ctx: Unit,
    ): ExprQuerySetFactory {
        // "The recursive subquery of CTE ... can not have distinct clause", and "Unnesting in recursive CTEs is not
        // supported yet".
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
    private fun Rel.contains(predicate: (Rel) -> Boolean): Boolean =
        predicate(this) || operands.flatMap { it.toList() }.filterIsInstance<Rel>().any { it.contains(predicate) }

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

        // Reject scalar types
        val rexType = rhsScan.rex.type.pType
        if (rexType.code() != PType.ARRAY && rexType.code() != PType.BAG) {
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

        // Redshift supports PartiQL-style path navigation natively
        return super.visitCorrelate(rel, ctx)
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
