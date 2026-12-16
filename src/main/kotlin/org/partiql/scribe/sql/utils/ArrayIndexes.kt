package org.partiql.scribe.sql.utils

import org.partiql.plan.rex.Rex
import org.partiql.plan.rex.RexLit
import org.partiql.plan.rex.RexPathIndex
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.problems.ScribeProblemListener
import org.partiql.spi.types.PType

/**
 * Whether this index looks up a key in a MAP rather than a position.
 */
internal fun RexPathIndex.isMapLookup(): Boolean = operand.pTypeOrNull()?.code() == PType.MAP

/**
 * Whether this index finds an ARRAY element by position.
 */
internal fun RexPathIndex.isArrayIndex(): Boolean = operand.pTypeOrNull()?.code() == PType.ARRAY

/**
 * The type of this [Rex], or null when the plan has none.
 */
internal fun Rex.pTypeOrNull(): PType? =
    try {
        type.pType
    } catch (_: UnsupportedOperationException) {
        null
    }

/**
 * Returns the 0-based position that [index] holds when it is an integer literal, or null when it is another expression.
 *
 * PartiQL gives MISSING for an index that is a NULL literal or a negative integer, because no element has that position
 * (`ExprPathIndexCollection` in partiql-lang-kotlin). Redshift rejects such an index, and Trino and DuckDB would fail or
 * count it from the end of the array after the shift to 1-based positions, so on those targets it is an error rather than
 * a different result. Spark's `get` already gives NULL for it, so the Spark target doesn't check.
 *
 * @param target the target's name, for the error message.
 * @param oneBased whether the target's positions start at 1, so the index is shifted by one and [Long.MAX_VALUE]
 * would overflow.
 */
internal fun literalArrayIndex(
    index: Rex,
    target: String,
    listener: ScribeProblemListener,
    oneBased: Boolean = false,
): Long? {
    if (index !is RexLit) return null
    val datum = index.datum
    val position =
        if (datum.isUnknown()) {
            null
        } else {
            when (datum.type.code()) {
                PType.TINYINT -> datum.byte.toLong()
                PType.SMALLINT -> datum.short.toLong()
                PType.INTEGER -> datum.int.toLong()
                PType.BIGINT -> datum.long
                else -> null
            }
        }
    if (position == null || position < 0 || (oneBased && position == Long.MAX_VALUE)) {
        val limit = if (oneBased) " less than ${Long.MAX_VALUE}" else ""
        listener.reportAndThrow(
            ScribeProblem.simpleError(
                ScribeProblem.INVALID_PLAN,
                "$target array index must be a non-negative integer$limit " +
                    "(PartiQL indexes are 0-based, and a negative or NULL index finds no element).",
            ),
        )
    }
    return position
}
