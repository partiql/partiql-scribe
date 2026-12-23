package org.partiql.scribe.sql.utils

import org.junit.jupiter.api.Test
import org.partiql.plan.rex.RexLit
import org.partiql.plan.rex.RexVar
import org.partiql.scribe.problems.ScribeException
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.problems.ScribeProblemListener
import org.partiql.spi.types.PType
import org.partiql.spi.value.Datum
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ArrayIndexesTest {
    // reportAndThrow throws after report, so the listener only has to accept the problem.
    private val listener =
        object : ScribeProblemListener {
            override fun report(problem: ScribeProblem) {}
        }

    private fun index(
        datum: Datum,
        oneBased: Boolean = false,
    ) = literalArrayIndex(RexLit.create(datum), "T", listener, oneBased)

    @Test
    fun integerLiteral() {
        assertEquals(0L, index(Datum.integer(0)))
        assertEquals(2L, index(Datum.tinyint(2.toByte())))
        assertEquals(3L, index(Datum.smallint(3)))
        assertEquals(Long.MAX_VALUE, index(Datum.bigint(Long.MAX_VALUE)))
        assertEquals(1L, index(Datum.integer(1), oneBased = true))
    }

    @Test
    fun nonLiteral() {
        assertNull(literalArrayIndex(RexVar.create(0, 0, PType.integer()), "T", listener))
    }

    @Test
    fun negativeOrNullLiteral() {
        assertFailsWith<ScribeException> { index(Datum.integer(-1)) }
        assertFailsWith<ScribeException> { index(Datum.nullValue()) }
    }

    @Test
    fun maxValueOnlyWhenOneBased() {
        assertFailsWith<ScribeException> { index(Datum.bigint(Long.MAX_VALUE), oneBased = true) }
    }
}
