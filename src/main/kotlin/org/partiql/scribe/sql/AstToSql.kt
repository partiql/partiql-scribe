package org.partiql.scribe.sql

import org.partiql.ast.FromExpr
import org.partiql.ast.GroupBy
import org.partiql.ast.Identifier
import org.partiql.ast.Let
import org.partiql.ast.SelectItem
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprBag
import org.partiql.ast.expr.ExprCall
import org.partiql.ast.expr.ExprCast
import org.partiql.ast.expr.ExprInCollection
import org.partiql.ast.expr.ExprOperator
import org.partiql.ast.expr.ExprQuerySet
import org.partiql.ast.expr.ExprRowValue
import org.partiql.ast.expr.PathStep
import org.partiql.ast.sql.SqlBlock
import org.partiql.ast.sql.SqlDialect
import org.partiql.ast.sql.SqlPrecedence
import org.partiql.scribe.MARKER_EXISTS
import org.partiql.scribe.MARKER_JSON_ARRAY
import org.partiql.scribe.MARKER_TRY_CAST
import org.partiql.scribe.SCRIBE_MARKER_FN_PREFIX
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.sql.utils.ColumnNaming
import org.partiql.scribe.sql.utils.concat
import org.partiql.scribe.sql.utils.quoteIdentifier
import org.partiql.scribe.sql.utils.unaliasedColumnName

/**
 * Base class for AST to SQL translators.
 *
 * Every identifier is printed through [formatIdentifier], which doubles the [identifierDelimiter] inside a delimited
 * identifier. [SqlDialect] (partiql-lang-kotlin 1.6.1) prints identifiers with a private helper that does not escape
 * it, so the visitors below route each identifier position through [formatIdentifier]. Where the node allows it, they
 * call `super` with the alias removed and append the alias, so other upstream printing changes still apply.
 *
 * TODO: drop these overrides once partiql-lang-kotlin escapes delimited identifiers and exposes an identifier hook
 *  (https://github.com/partiql/partiql-lang-kotlin/issues/2005, https://github.com/partiql/partiql-lang-kotlin/pull/2003,
 *  https://github.com/partiql/partiql-lang-kotlin/pull/2011); [identifierDelimiter] and [formatIdentifier] then
 *  become overrides of the upstream hook.
 */
public abstract class AstToSql(public val context: ScribeContext) : SqlDialect() {
    private companion object {
        /**
         * Text that every target accepts as an unquoted identifier: a letter or underscore, then letters, digits,
         * underscores, or dollar signs.
         */
        val REGULAR_IDENTIFIER = Regex("[A-Za-z_][A-Za-z0-9_$]*")
    }

    private val markerPrefix = SCRIBE_MARKER_FN_PREFIX

    /**
     * Keep unary signs separate from the operand's first token: negating a negative value must not print `--`.
     * Inspect the rendered operand rather than its AST type, since paths and predicates can also start with a sign.
     * Reuse its blocks so target-specific rendering and the selected layout are preserved.
     */
    @Suppress("DEPRECATION") // SqlPrecedence is experimental.
    override fun visitExprOperator(
        node: ExprOperator,
        tail: SqlBlock,
    ): SqlBlock {
        // A non-primary operand is wrapped by the base dialect's precedence rules, so only a primary operand, whose
        // rendered text could still start with a sign, needs the check below.
        if (node.lhs != null || (node.symbol != "+" && node.symbol != "-") ||
            SqlPrecedence.of(node.rhs) < SqlPrecedence.PRIMARY
        ) {
            return super.visitExprOperator(node, tail)
        }
        val operand = SqlBlock.none()
        val end = visitExprWrapped(node.rhs, operand, operator = true)
        val first = firstContentChar(operand)
        val canFollowSign =
            first != null &&
                (first.isLetterOrDigit() || first == '_' || first == '(' || first == '\'' || first == '"' || first == '`')
        val sign = tail concat node.symbol
        return if (canFollowSign) {
            sign.next = operand
            end
        } else {
            sign concat SqlBlock.Nest("(", ")", operand)
        }
    }

    // A layout may omit Line blocks, so they cannot guarantee separation between SQL tokens.
    private fun firstContentChar(block: SqlBlock): Char? {
        var current: SqlBlock? = block
        while (true) {
            val part = current ?: return null
            val first =
                when (part) {
                    is SqlBlock.None, is SqlBlock.Line -> null
                    is SqlBlock.Text -> part.text.firstOrNull()
                    is SqlBlock.Nest ->
                        part.prefix?.firstOrNull()
                            ?: firstContentChar(part.child)
                            ?: part.postfix?.firstOrNull()
                }
            if (first != null) return first
            current = part.next
        }
    }

    private fun internalError(message: String): Nothing =
        context.getProblemListener().reportAndThrow(ScribeProblem.simpleError(ScribeProblem.INTERNAL_ERROR, message))

    /** The target's array of JSON type, which `FROM` over an SQL/JSON array casts to before `UNNEST`. */
    internal open val jsonArrayType: String? = null

    /**
     * The character that wraps a delimited identifier in the target dialect.
     */
    protected open val identifierDelimiter: Char = '"'

    /**
     * Returns [text] as a delimited identifier, wrapped in [identifierDelimiter] with each embedded
     * [identifierDelimiter] doubled.
     */
    protected fun quoted(text: String): String = quoteIdentifier(text, identifierDelimiter)

    /**
     * Returns the SQL text for [node]. A regular identifier whose text is a valid unquoted identifier
     * ([REGULAR_IDENTIFIER]) is printed as-is. Any other identifier is [quoted], including a regular identifier whose
     * text could not be printed unquoted, e.g. a name with a space, quote, or parenthesis built from plan or catalog
     * text.
     */
    protected open fun formatIdentifier(node: Identifier.Simple): String =
        when (node.isRegular && REGULAR_IDENTIFIER.matches(node.text)) {
            true -> node.text
            false -> quoted(node.text)
        }

    override fun visitIdentifierSimple(
        node: Identifier.Simple,
        tail: SqlBlock,
    ): SqlBlock = tail concat formatIdentifier(node)

    override fun visitIdentifier(
        node: Identifier,
        tail: SqlBlock,
    ): SqlBlock {
        val path = (node.qualifier + node.identifier).joinToString(".") { formatIdentifier(it) }
        return tail concat path
    }

    override fun visitPathStepField(
        node: PathStep.Field,
        tail: SqlBlock,
    ): SqlBlock = tail concat ".${formatIdentifier(node.field)}"

    override fun visitSelectItemExpr(
        node: SelectItem.Expr,
        tail: SqlBlock,
    ): SqlBlock {
        val asAlias = node.asAlias ?: return super.visitSelectItemExpr(node, tail)
        val t = super.visitSelectItemExpr(SelectItem.Expr(node.expr, null), tail)
        // The alias is redundant when the engine gives the column the same name without it.
        val naming = columnNaming
        if (naming != null && node.expr.unaliasedColumnName(naming) == asAlias.text) return t
        return t concat " AS ${formatSelectAlias(asAlias)}"
    }

    /**
     * How the target engine names a SELECT item that has no `AS` alias, or null to keep every alias. A SELECT item
     * whose alias equals that name prints without the alias, which keeps the output short for a wide `SELECT *`.
     * Wrong flags change output column names, so set only what has been checked on the engine.
     */
    internal open val columnNaming: ColumnNaming? = null

    /** Returns the SQL text for a SELECT item's `AS` alias. */
    internal open fun formatSelectAlias(alias: Identifier.Simple): String = formatIdentifier(alias)

    override fun visitFromExpr(
        node: FromExpr,
        tail: SqlBlock,
    ): SqlBlock {
        val asAlias = node.asAlias
        val atAlias = node.atAlias
        if (asAlias == null && atAlias == null) return super.visitFromExpr(node, tail)
        var t = super.visitFromExpr(FromExpr(node.expr, node.fromType, null, null), tail)
        t = if (asAlias != null) t concat " AS ${formatIdentifier(asAlias)}" else t
        t = if (atAlias != null) t concat " AT ${formatIdentifier(atAlias)}" else t
        return t
    }

    // The LET alias is required, so this cannot delegate to `super` with the alias removed.
    override fun visitLetBinding(
        node: Let.Binding,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail
        t = visitExprWrapped(node.expr, t)
        t = t concat " AS ${formatIdentifier(node.asAlias)}"
        return t
    }

    override fun visitGroupBy(
        node: GroupBy,
        tail: SqlBlock,
    ): SqlBlock {
        val asAlias = node.asAlias ?: return super.visitGroupBy(node, tail)
        val t = super.visitGroupBy(GroupBy(node.strategy, node.keys, null), tail)
        return t concat " GROUP AS ${formatIdentifier(asAlias)}"
    }

    override fun visitGroupByKey(
        node: GroupBy.Key,
        tail: SqlBlock,
    ): SqlBlock {
        val asAlias = node.asAlias ?: return super.visitGroupByKey(node, tail)
        val t = super.visitGroupByKey(GroupBy.Key(node.expr, null), tail)
        return t concat " AS ${formatIdentifier(asAlias)}"
    }

    /**
     * Whether this target prints a bag as a parenthesized list, `(a, b)`, as the SQL targets that have no bag type do.
     */
    internal open val bagPrintsAsList: Boolean = false

    /**
     * `x IN ((SELECT ...))`, a list with one scalar subquery, reads as `x IN (SELECT ...)` in most SQL grammars (and in
     * PartiQL), a set of rows rather than one value. `x IN (e)` means `x = e`, so a one-element row value, or a bag on a
     * target that prints it as a list ([bagPrintsAsList]), prints as `x = (SELECT ...)` (`<>` for `NOT IN`). A
     * collection subquery can't reach here on the SQL targets: [RexConverter] rejects one as a bag or array element. On
     * PartiQL, `x = (SELECT VALUE ...)` compares `x` with the collection, as the one-element `IN` does.
     */
    override fun visitExprInCollection(
        node: ExprInCollection,
        tail: SqlBlock,
    ): SqlBlock {
        val only =
            when (val rhs = node.rhs) {
                is ExprRowValue -> if (rhs.isExplicit) null else rhs.values.singleOrNull()
                is ExprBag -> if (bagPrintsAsList) rhs.values.singleOrNull() else null
                else -> null
            }
        if (only is ExprQuerySet) {
            return visitExprOperator(ExprOperator(if (node.isNot) "<>" else "=", node.lhs, only), tail)
        }
        return super.visitExprInCollection(node, tail)
    }

    /**
     * Strip the marker prefix from function calls so the rendered SQL uses the real function name. A subclass that
     * prints a call itself must pass `SCRIBE_MARKER_FN_*` calls to `super`.
     *
     * Markers are matched by a regular, unqualified name, as every marker is built. That keeps a scalar catalog
     * function, whose name is delimited, from being read as one, but not an aggregate whose name has the marker prefix.
     */
    override fun visitExprCall(
        node: ExprCall,
        tail: SqlBlock,
    ): SqlBlock {
        val fn = node.function
        val fnName = fn.identifier.getText()
        val isMarker = fn.identifier.isRegular && !fn.hasQualifier() && fnName.startsWith(markerPrefix)
        if (isMarker && fnName == MARKER_EXISTS) {
            return visitExpr(singleArg(node, fnName), tail concat "EXISTS (") concat ")"
        }
        if (isMarker && fnName == MARKER_JSON_ARRAY) {
            val type = jsonArrayType ?: internalError("$fnName has no array of JSON type for this target")
            return visitExpr(singleArg(node, fnName), tail concat "CAST(") concat " AS $type)"
        }
        if (isMarker && fnName == MARKER_TRY_CAST) {
            val cast = node.args.singleOrNull() as? ExprCast ?: internalError("$fnName takes one CAST")
            return visitExprCast(cast, tail concat "TRY_")
        }
        if (isMarker) {
            val realName = fnName.removePrefix(markerPrefix)
            val newFn = Identifier.regular(realName)
            val rewritten = ExprCall(newFn, node.args, node.setq)
            return super.visitExprCall(rewritten, tail)
        }
        return super.visitExprCall(node, tail)
    }

    private fun singleArg(
        node: ExprCall,
        fnName: String,
    ): Expr = node.args.singleOrNull() ?: internalError("$fnName takes one argument")
}
