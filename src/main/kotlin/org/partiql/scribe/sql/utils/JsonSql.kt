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
import org.partiql.scribe.MARKER_TRY_CAST
import org.partiql.spi.types.PType

// Small builders for the SQL the engine targets write for the SQL/JSON operators.

internal fun fn(
    name: String,
    vararg args: Expr,
): Expr = exprCall(Identifier.regular(name), args.toList())

internal fun str(s: String): Expr = exprLit(Literal.string(s))

internal fun bool(b: Boolean): Expr = exprLit(Literal.bool(b))

internal fun nullLit(): Expr = exprLit(Literal.nul())

internal fun caseWhen(
    condition: Expr,
    then: Expr,
    otherwise: Expr? = null,
): Expr = exprCase(null, listOf(exprCaseBranch(condition, then)), otherwise)

internal fun isNull(e: Expr): Expr = exprNullPredicate(e, not = false)

internal fun isNotNull(e: Expr): Expr = exprNullPredicate(e, not = true)

internal fun eq(
    lhs: Expr,
    rhs: Expr,
): Expr = exprOperator("=", lhs, rhs)

internal fun ne(
    lhs: Expr,
    rhs: Expr,
): Expr = exprOperator("<>", lhs, rhs)

internal fun concat(vararg parts: Expr): Expr = parts.reduce { acc, e -> exprOperator("||", acc, e) }

/** The integer types; PartiQL's `CAST` to one rounds a number half to even. */
internal val INTEGER_TYPES: Set<Int> = setOf(PType.TINYINT, PType.SMALLINT, PType.INTEGER, PType.BIGINT)

/**
 * A boolean from JSON scalar text that has lost its type (Spark and Redshift read JSON as text): `true` and `false`
 * in any case, and a number is true unless it is 0, as PartiQL's `CAST` to `BOOLEAN` gives. A string that reads as a
 * number, such as `"1"`, is NULL in PartiQL but true here.
 */
internal fun textToBoolean(
    text: Expr,
    lower: String,
    double: DataType,
): Expr =
    exprCase(
        null,
        listOf(
            exprCaseBranch(eq(fn(lower, text), str("true")), bool(true)),
            exprCaseBranch(eq(fn(lower, text), str("false")), bool(false)),
        ),
        ne(tryCast(text, double), exprLit(Literal.intNum(0))),
    )

/** `TRY_CAST(value AS type)`: NULL where the cast would fail. */
internal fun tryCast(
    value: Expr,
    type: DataType,
): Expr = exprCall(Identifier.regular(MARKER_TRY_CAST), listOf(exprCast(value, type)))
