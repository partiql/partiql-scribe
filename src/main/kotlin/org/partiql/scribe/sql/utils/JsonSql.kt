package org.partiql.scribe.sql.utils

import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprCase
import org.partiql.ast.Ast.exprCaseBranch
import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprNullPredicate
import org.partiql.ast.Ast.exprOperator
import org.partiql.ast.DataType
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.expr.Expr
import org.partiql.scribe.MARKER_JSON_ARRAY
import org.partiql.scribe.MARKER_TRY_CAST
import org.partiql.spi.types.PType

/** Small builders for the SQL the engine targets write for the SQL/JSON operators. */
internal object JsonSql {
    fun fn(
        name: String,
        vararg args: Expr,
    ): Expr = exprCall(Identifier.regular(name), args.toList())

    fun str(s: String): Expr = exprLit(Literal.string(s))

    fun bool(b: Boolean): Expr = exprLit(Literal.bool(b))

    fun nullLit(): Expr = exprLit(Literal.nul())

    fun caseWhen(
        condition: Expr,
        then: Expr,
        otherwise: Expr? = null,
    ): Expr = exprCase(null, listOf(exprCaseBranch(condition, then)), otherwise)

    fun isNull(e: Expr): Expr = exprNullPredicate(e, not = false)

    fun isNotNull(e: Expr): Expr = exprNullPredicate(e, not = true)

    fun eq(
        lhs: Expr,
        rhs: Expr,
    ): Expr = exprOperator("=", lhs, rhs)

    fun ne(
        lhs: Expr,
        rhs: Expr,
    ): Expr = exprOperator("<>", lhs, rhs)

    fun concat(vararg parts: Expr): Expr = parts.reduce { acc, e -> exprOperator("||", acc, e) }

    /** The integer types; PartiQL's `CAST` to one rounds a number half to even. */
    val INTEGER_TYPES: Set<Int> = setOf(PType.TINYINT, PType.SMALLINT, PType.INTEGER, PType.BIGINT)

    /**
     * A boolean from JSON scalar text that has lost its type (Spark and Redshift read JSON as text): `true` and `false`
     * in any case and with spaces around them, as PartiQL's `CAST` to `BOOLEAN` reads text, and a number is true unless
     * it is 0. A string that reads as a number, such as `"1"`, is NULL in PartiQL but true here.
     *
     * @param lowerFunction the target's name for the lowercase function, as written in its SQL
     * @param double the target's double precision type, which the number is read as
     */
    fun textToBoolean(
        text: Expr,
        lowerFunction: String,
        double: DataType,
    ): Expr =
        exprCase(
            fn(lowerFunction, fn(TRIM, text)),
            listOf(exprCaseBranch(str("true"), bool(true)), exprCaseBranch(str("false"), bool(false))),
            ne(tryCast(text, double), exprLit(Literal.intNum(0))),
        )

    /** The trim function, which every SQL target writes this way. */
    private const val TRIM = "trim"

    /**
     * [source], a `FROM` source of type [type]: a value of type JSON becomes the target's array of JSON
     * ([org.partiql.scribe.sql.AstToSql.jsonArrayType]), which its `UNNEST` reads; any other source is unchanged.
     */
    fun jsonArraySource(
        source: Expr,
        type: PType,
    ): Expr = if (type.code() == PType.JSON) exprCall(Identifier.regular(MARKER_JSON_ARRAY), listOf(source)) else source

    /** `TRY_CAST(value AS type)`: NULL where the cast would fail. */
    fun tryCast(
        value: Expr,
        type: DataType,
    ): Expr = exprCall(Identifier.regular(MARKER_TRY_CAST), listOf(exprCast(value, type)))
}
