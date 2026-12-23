package org.partiql.scribe.targets.spark

import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprPath
import org.partiql.ast.Ast.exprPathStepField
import org.partiql.ast.Identifier
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprPath
import org.partiql.ast.expr.ExprVarRef
import org.partiql.plan.rex.RexCall
import org.partiql.plan.rex.RexLit
import org.partiql.plan.rex.RexPathIndex
import org.partiql.plan.rex.RexPathKey
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.sql.Locals
import org.partiql.scribe.sql.PlanToAst
import org.partiql.scribe.sql.RexConverter
import org.partiql.scribe.sql.utils.isArrayIndex
import org.partiql.scribe.sql.utils.isUnknown
import org.partiql.scribe.sql.utils.unquotedStringExpr
import org.partiql.scribe.targets.spark.utils.TRANSFORM_VAR
import org.partiql.spi.types.PType

/**
 * Converts PartiQL expressions to Spark SQL. Spark resolves an outer reference only from the immediately enclosing
 * scalar, `EXISTS`, or `IN` subquery, so a reference across two such subqueries fails in Spark (`UNRESOLVED_COLUMN`, partiql-scribe#251).
 */
public open class SparkRexConverter(
    private val transform: PlanToAst,
    private val locals: Locals,
    private val context: ScribeContext,
) : RexConverter(transform, locals, context) {
    /**
     * Convert any plan string literals (i.e. [RexLit]s) that have a string value of [TRANSFORM_VAR] into an unquoted
     * string AST expr (i.e. [ExprVarRef]).
     */
    override fun visitLit(
        rex: RexLit,
        ctx: Unit,
    ): Expr {
        return when (rex.type.pType.code()) {
            PType.STRING -> {
                val stringValue = if (rex.datum.isUnknown()) null else rex.datum.string
                if (stringValue == TRANSFORM_VAR) {
                    unquotedStringExpr(stringValue)
                } else {
                    super.visitLit(rex, ctx)
                }
            }
            else -> super.visitLit(rex, ctx)
        }
    }

    /**
     * An array index prints as `get(array, i)`, which is 0-based like PartiQL and gives NULL for a position the array
     * doesn't have, also in ANSI mode, where `array[i]` fails. `array[i]` also fails for a negative runtime index in
     * ANSI mode, where PartiQL gives MISSING. A MAP keeps `map[key]`, which gives NULL for a missing key in both modes.
     */
    override fun visitPathIndex(
        rex: RexPathIndex,
        ctx: Unit,
    ): Expr {
        if (!rex.isArrayIndex()) return super.visitPathIndex(rex, ctx)
        val array = visitPathRoot(rex.operand, ctx)
        return exprCall(Identifier.regular("get"), listOf(array, visitRex(rex.index, ctx)), null)
    }

    /**
     * For MAP operands, keep bracket notation (SparkSQL requires `map_col['key']`).
     * For STRUCT operands, use dot notation via [exprPathStepField] (SparkSQL uses `struct_col.field`).
     */
    override fun visitPathKey(
        rex: RexPathKey,
        ctx: Unit,
    ): Expr {
        // Resolve the operand's type to decide bracket vs dot notation; may throw if type is not available.
        // Operand type may be unresolved in partially-compiled plans
        val operandType =
            try {
                rex.operand.type.pType
            } catch (_: UnsupportedOperationException) {
                null
            }
        if (operandType != null && operandType.code() == PType.MAP) {
            return super.visitPathKey(rex, ctx)
        }
        val key = rex.key
        if (key is RexLit && key.type.pType.code() == PType.STRING && !key.datum.isUnknown()) {
            val prev = visitPathRoot(rex.operand, ctx)
            val step = exprPathStepField(Identifier.Simple.regular(key.datum.string))
            return if (prev is ExprPath) {
                exprPath(prev.root, prev.steps + step)
            } else {
                exprPath(prev, listOf(step))
            }
        }
        return super.visitPathKey(rex, ctx)
    }

    /**
     * Throw an error on any function call argument that is of type TIME/TIMEZ.
     */
    override fun visitCall(
        rex: RexCall,
        ctx: Unit,
    ): Expr {
        if (rex.args.any { arg -> arg.type.pType.code() == PType.TIME || arg.type.pType.code() == PType.TIMEZ }) {
            context.getProblemListener().report(
                ScribeProblem.simpleError(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    "Spark does not support Time types.",
                ),
            )
        }
        return super.visitCall(rex, ctx)
    }
}
