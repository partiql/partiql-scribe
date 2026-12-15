package org.partiql.scribe

import org.partiql.ast.Identifier

/**
 * Scribe uses a marker function pattern to communicate between the plan-to-AST layer (RelConverter)
 * and the AST-to-SQL text layer (AstToSql).
 *
 * Problem: Some SQL constructs (e.g., Spark's LATERAL VIEW EXPLODE, Trino's CROSS JOIN UNNEST)
 * have no direct representation in the PartiQL AST. The AST only supports standard FROM expressions
 * and JOINs.
 *
 * Solution: RelConverter produces a standard ExprCall AST node with a prefixed function name
 * (e.g., "SCRIBE_MARKER_FN_EXPLODE"). The target's AstToSql detects this prefix and renders
 * the appropriate dialect-specific syntax instead of a normal function call. The base AstToSql
 * strips the prefix before rendering, so if a marker reaches the default rendering path, it
 * produces the real function name (e.g., "EXPLODE").
 */
internal const val SCRIBE_MARKER_FN_PREFIX: String = "SCRIBE_MARKER_FN_"

/**
 * Marks an `EXISTS (<subquery>)` predicate. There is no EXISTS AST node, and rendering it as a plain call would
 * emit `exists(SELECT ...)` or a quoted function name, so [org.partiql.scribe.sql.AstToSql] renders it directly.
 */
internal const val MARKER_EXISTS: String = "${SCRIBE_MARKER_FN_PREFIX}EXISTS"

/** The prefix PLK (partiql-lang-kotlin) puts on a hidden function's name, which PartiQL text can't call. */
internal const val HIDDEN_FN_PREFIX: String = "\uFDEF"

/**
 * Wraps a CAST that the target's AstToSql renders as `TRY_CAST(... AS ...)`: the cast gives NULL where it would fail.
 */
internal const val MARKER_TRY_CAST: String = "${SCRIBE_MARKER_FN_PREFIX}TRY_CAST"

/**
 * Wraps a value of type JSON that `FROM` iterates, which the target's AstToSql renders as a cast to its array of JSON
 * type ([org.partiql.scribe.sql.AstToSql.jsonArrayType]), the form its `UNNEST` reads.
 */
internal const val MARKER_JSON_ARRAY: String = "${SCRIBE_MARKER_FN_PREFIX}JSON_ARRAY"

/**
 * Wraps a scalar subquery, which [org.partiql.scribe.sql.AstToSql] renders as `(<subquery>)`. The upstream printer
 * writes a subquery in an argument list without the parentheses it needs (#242). Only a scalar subquery
 * ([org.partiql.plan.rex.RexSubquery]) is wrapped: a collection subquery keeps its SQL, as in `x IN (SELECT ...)`.
 */
internal const val MARKER_PARENS: String = "${SCRIBE_MARKER_FN_PREFIX}PARENS"

/**
 * The function of every [MARKER_PARENS] call. [org.partiql.scribe.sql.AstToSql] matches the marker by this instance,
 * so no function from a catalog can be read as it.
 */
internal val SCALAR_SUBQUERY_FN: Identifier = Identifier.regular(MARKER_PARENS)
