package org.partiql.scribe.targets.redshift

import org.partiql.plan.Operator
import org.partiql.plan.OperatorRewriter
import org.partiql.plan.rel.RelExclude
import org.partiql.plan.rel.RelProject
import org.partiql.plan.rex.RexPathIndex
import org.partiql.plan.rex.RexPathKey
import org.partiql.plan.rex.RexPathSymbol
import org.partiql.plan.rex.RexStruct
import org.partiql.plan.rex.RexVar
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.sql.utils.isMapLookup
import org.partiql.scribe.sql.utils.isPathRex
import org.partiql.scribe.sql.utils.literalArrayIndex
import org.partiql.scribe.targets.redshift.utils.rewriteToObjectTransform
import org.partiql.spi.types.PType

public open class RedshiftRewriter(context: ScribeContext) : OperatorRewriter<ScribeContext>() {
    private val listener = context.getProblemListener()

    override fun visitProject(
        rel: RelProject,
        ctx: ScribeContext?,
    ): Operator {
        val input = rel.input
        // Substitute any `RelExclude` with the `RelExclude`'s input
        val newNode =
            if (input is RelExclude) {
                val inputToExclude = input.input
                val newProject =
                    RelProject.create(
                        inputToExclude,
                        rel.projections,
                    )
                newProject.type = rel.type
                newProject
            } else {
                rel
            }
        return super.visitProject(newNode, ctx)
    }

    override fun visitPathKey(
        rex: RexPathKey,
        ctx: ScribeContext,
    ): Operator {
        val visited = super.visitPathKey(rex, ctx) as RexPathKey
        if (visited.operand is RexStruct) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_OPERATION,
                    message = "Redshift does not support field access on constructed structs.",
                ),
            )
        }
        return visited
    }

    override fun visitPathSymbol(
        rex: RexPathSymbol,
        ctx: ScribeContext,
    ): Operator {
        val visited = super.visitPathSymbol(rex, ctx) as RexPathSymbol
        if (visited.operand is RexStruct) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_OPERATION,
                    message = "Redshift does not support field access on constructed structs.",
                ),
            )
        }
        return visited
    }

    override fun visitStruct(
        rex: RexStruct,
        ctx: ScribeContext,
    ): Operator {
        val struct = super.visitStruct(rex, ctx) as RexStruct
        val newStructFields =
            struct.fields.map { field ->
                val fieldValue = field.value
                val type = field.value.type
                // Rewrite any structs that have a field that's a ROW type and is a var reference or path.
                val newOp =
                    if (type.pType.code() == PType.ROW && (fieldValue is RexVar || fieldValue.isPathRex())) {
                        rewriteToObjectTransform(fieldValue)
                    } else {
                        fieldValue
                    }
                RexStruct.field(
                    field.key,
                    newOp,
                )
            }
        return RexStruct.create(newStructFields)
    }

    /**
     * A NULL or negative literal index finds no element in PartiQL, and Redshift rejects it, so it is an error
     * (see [literalArrayIndex]). A MAP is looked up by key and isn't checked.
     */
    override fun visitPathIndex(
        rex: RexPathIndex,
        ctx: ScribeContext,
    ): Operator {
        val visited = super.visitPathIndex(rex, ctx) as RexPathIndex
        if (!visited.isMapLookup()) literalArrayIndex(visited.index, "Redshift", listener)
        return visited
    }
}
