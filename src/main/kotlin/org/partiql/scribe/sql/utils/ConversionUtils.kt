package org.partiql.scribe.sql.utils

import org.partiql.ast.Ast.exprPath
import org.partiql.ast.Ast.exprVarRef
import org.partiql.ast.AstNode
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprCast
import org.partiql.ast.expr.ExprLit
import org.partiql.ast.expr.ExprPath
import org.partiql.ast.expr.ExprVarRef
import org.partiql.ast.expr.PathStep
import org.partiql.ast.sql.SqlBlock
import org.partiql.ast.sql.SqlDialect
import org.partiql.plan.rex.Rex
import org.partiql.plan.rex.RexPathIndex
import org.partiql.plan.rex.RexPathKey
import org.partiql.plan.rex.RexPathSymbol
import org.partiql.spi.types.PType
import org.partiql.spi.value.Datum

// ////////////////////////////// Datum utils
internal fun Datum.isUnknown(): Boolean = this.isNull || this.isMissing

// ////////////////////////////// Plan -> Plan utils
internal fun Rex.isPathRex() = this is RexPathIndex || this is RexPathKey || this is RexPathSymbol

// Checks if the [PType] has the `CONTAINS_EXCLUDED_FIELD` set to true
internal fun PType.containsExcludedFieldMeta() = this.metas["CONTAINS_EXCLUDED_FIELD"] == true

// ////////////////////////////// AST -> Text utils

internal fun unquotedStringExpr(s: String): Expr {
    return exprVarRef(Identifier.regular(s), isQualified = false)
}

/**
 * How a target engine names a SELECT item that has no `AS` alias. Every engine names a variable, or a path of field
 * steps on a variable, after its last part as written; these flags list the extra cases an engine also names that way.
 * See [unaliasedColumnName].
 */
internal class ColumnNaming(
    /** `CAST(x AS t)` is named after `x`. */
    val throughCast: Boolean = false,
    /** A field after a subscript, `t.a[0].b`, is named after its last field. */
    val fieldAfterSubscript: Boolean = false,
    /** A string subscript, `t.m['k']`, is named after its key. */
    val stringSubscript: Boolean = false,
    /** A regular (unquoted) identifier can be folded to lower case, so only a lower-case one has a known name. */
    val foldsRegular: Boolean = false,
    /**
     * A top-level column (a variable, or one field step on a variable) is named after the name stored in the table,
     * whose case can differ from the query's, so its name isn't known.
     */
    val topLevelFromTable: Boolean = false,
)

/**
 * Returns the name an engine with [naming] gives this SELECT item when it has no `AS` alias, or null if the engine
 * generates the name, names it after the expression's text, or the name isn't known.
 */
internal fun Expr.unaliasedColumnName(naming: ColumnNaming): String? {
    if (naming.topLevelFromTable && (this is ExprVarRef || (this is ExprPath && steps.size <= 1))) return null
    val name: Identifier.Simple =
        when (this) {
            is ExprVarRef -> identifier.identifier
            is ExprCast -> return if (naming.throughCast) value.unaliasedColumnName(naming) else null
            is ExprPath -> {
                if (root !is ExprVarRef) return null
                val last = steps.lastOrNull() ?: return root.unaliasedColumnName(naming)
                val earlierOk =
                    steps.dropLast(1).all {
                        it is PathStep.Field || (naming.fieldAfterSubscript && it is PathStep.Element)
                    }
                if (!earlierOk) return null
                when (last) {
                    is PathStep.Field -> last.field
                    is PathStep.Element -> {
                        val key = last.element
                        if (naming.stringSubscript && key is ExprLit && key.lit.code() == Literal.STRING) {
                            Identifier.Simple.delimited(key.lit.stringValue())
                        } else {
                            return null
                        }
                    }
                    else -> return null
                }
            }
            else -> return null
        }
    if (naming.foldsRegular && name.isRegular && name.text != name.text.lowercase()) return null
    return name.text
}

internal fun Expr.toIdentifier(): Identifier? {
    return when (this) {
        is ExprVarRef -> this.identifier
        is ExprPath -> {
            val rootId = this.root.toIdentifier() ?: return null
            val pathParts = mutableListOf(rootId.identifier.text)

            for (step in this.steps) {
                when (step) {
                    is PathStep.Field -> pathParts.add(step.field.text)
                    is PathStep.Element -> {
                        val element = step.element
                        if (element is ExprLit && element.lit.code() == Literal.STRING) {
                            pathParts.add(element.lit.stringValue())
                        } else {
                            return null
                        }
                    }
                    else -> return null
                }
            }

            Identifier.delimited(pathParts)
        }
        else -> null
    }
}

internal infix fun SqlBlock.concat(rhs: String): SqlBlock {
    next = SqlBlock.Text(rhs)
    return next!!
}

internal infix fun SqlBlock.concat(rhs: SqlBlock): SqlBlock {
    next = rhs
    return next!!
}

internal fun type(
    symbol: String,
    vararg args: Int?,
    gap: Boolean = false,
): SqlBlock {
    val p = args.filterNotNull()
    val t =
        when {
            p.isEmpty() -> symbol
            else -> {
                val a = p.joinToString(",")
                when (gap) {
                    true -> "$symbol ($a)"
                    else -> "$symbol($a)"
                }
            }
        }
    // types are modeled as text; as we don't way to reflow
    return SqlBlock.Text(t)
}

/**
 * Prints [children] as a delimited list. An expression element goes through [SqlDialect.visitExprWrapped], so a query
 * expression keeps its parentheses as a constructor element or argument, as it does in the base dialect.
 */
internal fun list(
    visitor: SqlDialect,
    start: String? = "(",
    end: String? = ")",
    delimiter: String? = ", ",
    children: () -> List<AstNode>,
): SqlBlock {
    val kids = children()
    val h = SqlBlock.none()
    var t = h
    kids.forEachIndexed { i, child ->
        t = if (child is Expr) visitor.visitExprWrapped(child, t) else child.accept(visitor, t)
        t = if (delimiter != null && (i + 1) < kids.size) t concat delimiter else t
    }
    return SqlBlock.Nest(
        prefix = start,
        postfix = end,
        child = h,
    )
}

/**
 * If the [expr] is an [ExprPath], removes the path's root and return the remaining [Expr] or [ExprPath].
 *
 * For example,
 * T['a'] -> "a"
 * T['a']['b'] -> "a"['b']
 */
internal fun removePathRoot(expr: Expr): Expr {
    return when (expr) {
        is ExprPath -> {
            val steps = expr.steps
            // An ExprPath can carry an empty steps list; guard before accessing the first step
            // so a root-only path is returned unchanged rather than throwing NoSuchElementException.
            if (steps.isEmpty()) return expr
            val first = steps.first()
            if (first is PathStep.Element && first.element is ExprLit &&
                (first.element as ExprLit).lit.code() == Literal.STRING
            ) { // e.g. T['a'] — bracket notation with a string literal key
                val newFirst = exprVarRef(Identifier.delimited((first.element as ExprLit).lit.stringValue()), isQualified = false)
                if (steps.size == 1) { // T['a'] -> "a"
                    newFirst
                } else { // T['a']['b'] -> "a"['b']
                    exprPath(
                        newFirst,
                        steps.drop(1),
                    )
                }
            } else if (first is PathStep.Field) { // e.g. T.a — dot notation field access
                val newFirst = exprVarRef(Identifier.delimited(first.field.text), isQualified = false)
                if (steps.size == 1) { // T.a -> "a"
                    newFirst
                } else { // T.a.b -> "a".b
                    exprPath(
                        newFirst,
                        steps.drop(1),
                    )
                }
            } else { // unsupported path step type (e.g. wildcard), return as-is
                expr
            }
        }
        else -> expr
    }
}
