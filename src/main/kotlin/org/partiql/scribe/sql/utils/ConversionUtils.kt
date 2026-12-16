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

// returns the string alias of an expr if an alias can be inferred. returns null when an alias cannot be inferred
// and must be generated
internal fun Expr.inferredAlias(): String? {
    return when (this) {
        is ExprVarRef -> this.identifier.inferredAlias()
        is ExprPath -> this.inferredAlias()
        is ExprCast -> this.value.inferredAlias()
        // ignore other exprs which are commonly generated; if we need to remove some more aliases, could
        // get rid of `Expr.SessionAttribute`'s generated alias
        else -> null
    }
}

/**
 * Returns the name Trino and Spark give this SELECT item when it has no `AS` alias: the last part of a variable, or
 * of a path made only of field steps on a variable, as written. Returns null for anything else, which both engines
 * name some other way: Trino generates `_colN` for a `CAST`, a subscript or an expression, and Spark uses the
 * expression's text, such as `arr[0].b`, `m[k]` or `CAST(s.b AS BIGINT)`.
 */
internal fun Expr.fieldPathName(): String? =
    when (this) {
        is ExprVarRef -> identifier.identifier.text
        is ExprPath -> {
            val last = steps.lastOrNull()
            when {
                root !is ExprVarRef || steps.any { it !is PathStep.Field } -> null
                last == null -> root.fieldPathName()
                else -> (last as PathStep.Field).field.text
            }
        }
        else -> null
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

private fun Identifier.Simple.inferredAlias(): String {
    return this.text
}

private fun Identifier.inferredAlias(): String {
    // get the last symbol in qualified path
    return this.identifier.text
}

private fun ExprPath.inferredAlias(): String? {
    if (steps.isEmpty()) return root.inferredAlias()
    // get last step in a path expr
    return when (val last = steps.last()) {
        // get `aBc` from `t.foo.aBc`
        is PathStep.Field -> last.field.inferredAlias()
        // get `aBc` from `t.foo['aBc']`
        is PathStep.Element -> {
            val k = last.element
            if (k is ExprLit && k.lit.code() == Literal.STRING) {
                k.lit.stringValue()
            } else {
                // ignore generated aliases
                null
            }
        }
        // ignore other path exprs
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
