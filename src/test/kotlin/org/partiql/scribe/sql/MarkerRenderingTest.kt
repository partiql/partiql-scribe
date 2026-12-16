package org.partiql.scribe.sql

import org.junit.jupiter.api.Test
import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.expr.Expr
import org.partiql.ast.sql.SqlLayout
import org.partiql.ast.sql.sql
import org.partiql.scribe.MARKER_EXISTS
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeException
import org.partiql.scribe.targets.redshift.RedshiftAstToSql
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MarkerRenderingTest {
    private fun render(call: Expr): String = RedshiftAstToSql(ScribeContext.standard()).transform(call).sql(SqlLayout.STANDARD)

    @Test
    fun `a marker without one argument is an internal error`() {
        val error = assertFailsWith<ScribeException> { render(exprCall(Identifier.regular(MARKER_EXISTS), emptyList(), null)) }
        assertEquals("INTERNAL_ERROR", error.error.name())
    }

    @Test
    fun `a delimited function named like a marker is printed as a call`() {
        val call = exprCall(Identifier.delimited(MARKER_EXISTS), listOf(exprLit(Literal.intNum(1))), null)
        assertEquals("\"$MARKER_EXISTS\"(1)", render(call))
    }
}
