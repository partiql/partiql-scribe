package org.partiql.scribe.sql.utils

import org.junit.jupiter.api.Test
import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprPath
import org.partiql.ast.Ast.exprPathStepElement
import org.partiql.ast.Ast.exprPathStepField
import org.partiql.ast.Ast.exprVarRef
import org.partiql.ast.DataType
import org.partiql.ast.Identifier
import org.partiql.ast.Literal.intNum
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FieldPathNameTest {
    private fun v(name: String) = exprVarRef(Identifier.delimited(name), isQualified = false)

    private fun field(name: String) = exprPathStepField(Identifier.Simple.delimited(name))

    @Test
    fun variableAndFieldPath() {
        assertEquals("a", v("a").fieldPathName())
        assertEquals("Cd", exprPath(v("t"), listOf(field("s"), field("Cd"))).fieldPathName())
        assertEquals("t", exprPath(v("t"), emptyList()).fieldPathName())
    }

    @Test
    fun anythingElseHasNoName() {
        // A field after an index: Spark names it `a[0].x`, Trino `_colN`.
        assertNull(exprPath(v("t"), listOf(field("a"), exprPathStepElement(exprLit(intNum(0))), field("x"))).fieldPathName())
        // A CAST, also as the root of a path with no steps.
        val cast = exprCast(v("a"), DataType.BIGINT())
        assertNull(cast.fieldPathName())
        assertNull(exprPath(cast, emptyList()).fieldPathName())
    }
}
