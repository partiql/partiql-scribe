package org.partiql.scribe.extensions.functions

import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprVarRef
import org.partiql.ast.DataType
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprLit
import org.partiql.plan.RoutineRef
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.sql.SqlArgs
import org.partiql.scribe.sql.SqlCallFn
import org.partiql.scribe.sql.SqlCalls
import org.partiql.scribe.targets.redshift.RedshiftCalls
import org.partiql.scribe.targets.redshift.RedshiftTarget

public class RedshiftFunctionExtensionTarget(
    routines: Set<RoutineRef>,
) : RedshiftTarget() {
    private val routines: Set<RoutineRef> = routines.toSet()

    override fun getCalls(context: ScribeContext): SqlCalls = RedshiftFunctionExtensionCalls(context, routines)
}

/**
 * Redshift translations for explicitly bound PartiQL function extensions.
 */
public open class RedshiftFunctionExtensionCalls(
    context: ScribeContext,
    routines: Set<RoutineRef>,
) : RedshiftCalls(context) {
    private val listener = context.getProblemListener()

    public override val routineRules: Map<RoutineRef, SqlCallFn> =
        bind(
            routines,
            commonRules(this, listener) +
                mapOf(
                    CONTAINS to ::contains,
                    TO_UNIXTIME to ::toUnixTime,
                    HEX_TO_BIGINT to ::hexToBigInt,
                    TO_CHAR to { args -> toChar(listener, args, "TO_CHAR", TO_CHAR_POSTGRES, reparse = true) },
                ),
        )

    // PartiQL drops the fractional second (`...05.6` -> `...05`, `1969-12-31 23:59:59.6` -> `-1`).
    // `DATE_PART(EPOCH, ...)` returns a DOUBLE, which can't hold microseconds far from 1970
    // (`9999-12-31 23:59:59.999999` rounds up a second) and which CAST to BIGINT rounds, so truncate to whole seconds
    // first.
    private fun toUnixTime(args: SqlArgs): Expr =
        exprCast(
            exprCall(
                Identifier.regular("DATE_PART"),
                listOf(exprVarRef(Identifier.regular("EPOCH"), false), truncateToSecond(args[0].expr)),
            ),
            DataType.BIGINT(),
        )

    private fun hexToBigInt(args: SqlArgs): Expr =
        exprCall(
            Identifier.regular("STRTOL"),
            listOf(args[0].expr, intLiteral(16)),
        )

    /**
     * `contains(<array>, <string>)` -> `array_contains(<array>, <string>)`. Both are NULL for a NULL array, and
     * neither matches a null element against a string, so a NULL element gives false as in PartiQL. The element must
     * be a literal: a NULL value is NULL in PartiQL, but `array_contains(<array>, NULL)` is true for an array with a
     * null element, so a NULL literal gives `CAST(NULL AS BOOLEAN)`. With no subquery, the SQL is valid in any clause,
     * including the SELECT list of a Glue Data Catalog view (#281).
     */
    private fun contains(args: SqlArgs): Expr {
        val element = args.getOrNull(1)?.expr as? ExprLit
        if (args.size != 2 || element == null) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    ScribeProblem.UNSUPPORTED_OPERATION,
                    "Redshift `contains` requires a literal element",
                ),
            )
        }
        if (element.lit.code() == Literal.NULL) {
            return exprCast(element, DataType.BOOLEAN())
        }
        return exprCall(Identifier.regular("array_contains"), listOf(args[0].expr, element))
    }
}
