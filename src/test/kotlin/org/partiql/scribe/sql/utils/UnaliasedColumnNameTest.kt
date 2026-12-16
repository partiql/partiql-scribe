package org.partiql.scribe.sql.utils

import org.junit.jupiter.api.Test
import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprPath
import org.partiql.ast.Ast.exprPathStepElement
import org.partiql.ast.Ast.exprPathStepField
import org.partiql.ast.Ast.exprVarRef
import org.partiql.ast.DataType
import org.partiql.ast.Identifier
import org.partiql.ast.Literal.intNum
import org.partiql.ast.Literal.string
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UnaliasedColumnNameTest {
    private val plain = ColumnNaming()
    private val all = ColumnNaming(throughCast = true, fieldAfterSubscript = true, stringSubscript = true)
    private val folding = ColumnNaming(foldsRegular = true)

    private fun v(name: String) = exprVarRef(Identifier.delimited(name), isQualified = false)

    private fun field(name: String) = exprPathStepField(Identifier.Simple.delimited(name))

    private fun regularField(name: String) = exprPathStepField(Identifier.Simple.regular(name))

    private val index = exprPathStepElement(exprLit(intNum(0)))

    @Test
    fun variableAndFieldPath() {
        assertEquals("a", v("a").unaliasedColumnName(plain))
        assertEquals("Cd", exprPath(v("t"), listOf(field("s"), field("Cd"))).unaliasedColumnName(plain))
        assertEquals("t", exprPath(v("t"), emptyList()).unaliasedColumnName(plain))
    }

    @Test
    fun cast() {
        val cast = exprCast(v("a"), DataType.BIGINT())
        assertNull(cast.unaliasedColumnName(plain))
        assertEquals("a", cast.unaliasedColumnName(all))
        // A CAST as the root of a path with no steps, and a path rooted at a call, have no name.
        assertNull(exprPath(cast, emptyList()).unaliasedColumnName(all))
        assertNull(exprPath(exprCall(Identifier.regular("f"), emptyList(), null), listOf(field("x"))).unaliasedColumnName(all))
    }

    @Test
    fun subscripts() {
        val afterIndex = exprPath(v("t"), listOf(field("a"), index, field("x")))
        assertNull(afterIndex.unaliasedColumnName(plain))
        assertEquals("x", afterIndex.unaliasedColumnName(all))
        val key = exprPath(v("t"), listOf(field("m"), exprPathStepElement(exprLit(string("k")))))
        assertNull(key.unaliasedColumnName(plain))
        assertEquals("k", key.unaliasedColumnName(all))
    }

    @Test
    fun topLevelFromTable() {
        val fromTable = ColumnNaming(topLevelFromTable = true)
        assertNull(v("a").unaliasedColumnName(fromTable))
        assertNull(exprPath(v("t"), listOf(field("a"))).unaliasedColumnName(fromTable))
        assertEquals("Cd", exprPath(v("t"), listOf(field("s"), field("Cd"))).unaliasedColumnName(fromTable))
    }

    @Test
    fun regularIdentifiers() {
        assertEquals("MdsDate", exprPath(v("t"), listOf(regularField("MdsDate"))).unaliasedColumnName(plain))
        assertNull(exprPath(v("t"), listOf(regularField("MdsDate"))).unaliasedColumnName(folding))
        assertEquals("mds_date", exprPath(v("t"), listOf(regularField("mds_date"))).unaliasedColumnName(folding))
        assertEquals("MdsDate", exprPath(v("t"), listOf(field("MdsDate"))).unaliasedColumnName(folding))
    }
}
