package org.partiql.scribe.targets.spark

import org.partiql.ast.Ast.exprQuerySet
import org.partiql.ast.Ast.orderBy
import org.partiql.ast.Ast.sort
import org.partiql.ast.DataType
import org.partiql.ast.FromExpr
import org.partiql.ast.FromType
import org.partiql.ast.Identifier
import org.partiql.ast.IntervalQualifier
import org.partiql.ast.Literal
import org.partiql.ast.QueryBody
import org.partiql.ast.WithListElement
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprArray
import org.partiql.ast.expr.ExprBag
import org.partiql.ast.expr.ExprCall
import org.partiql.ast.expr.ExprLit
import org.partiql.ast.expr.ExprMap
import org.partiql.ast.expr.ExprQuerySet
import org.partiql.ast.expr.ExprStruct
import org.partiql.ast.expr.ExprTrim
import org.partiql.ast.expr.PathStep
import org.partiql.ast.expr.TrimSpec
import org.partiql.ast.sql.SqlBlock
import org.partiql.ast.sql.sql
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.sql.AstToSql
import org.partiql.scribe.sql.utils.concat
import org.partiql.scribe.sql.utils.escapeStringLiteral
import org.partiql.scribe.sql.utils.inferredAlias
import org.partiql.scribe.sql.utils.list
import org.partiql.scribe.sql.utils.removePathRoot
import org.partiql.scribe.sql.utils.type

public open class SparkAstToSql(context: ScribeContext) : AstToSql(context) {
    private val listener = context.getProblemListener()

    /**
     * Spark delimits identifiers with backticks; an embedded backtick is escaped by doubling it.
     * https://spark.apache.org/docs/latest/sql-ref-identifier.html
     */
    override val identifierDelimiter: Char = '`'

    private companion object {
        /** A `'` in a Spark string literal: Spark reads `\uXXXX` as that UTF-16 code unit. */
        private const val ESCAPED_QUOTE = "\\u0027"
    }

    /**
     * Spark has no notion of case sensitivity, so every identifier, regular or delimited, is rendered delimited.
     */
    override fun formatIdentifier(node: Identifier.Simple): String = quoted(node.text)

    /**
     * Spark names a column after the last part of a variable or field path, as written. A subscript `t.m['k']` is
     * named `m[k]`, and a `CAST` keeps its operand's name only when the operand is a top-level column (not for a
     * nested field such as `CAST(t.s.b AS BIGINT)`), so those keep their alias.
     */
    override fun outputColumnName(expr: Expr): String? = expr.inferredAlias(throughCast = false, elementKey = false)

    /**
     * Spark reads `\` as an escape in string literals (by default,
     * `spark.sql.parser.escapedStringLiterals=false`); PartiQL does not. [SparkCalls] builds string literals with plain
     * values (e.g. the single-backslash regexes in `split`) and relies on this override to escape them, so a subclass
     * that overrides this method should still call `super`. A `'` is written as the escape `\u0027`: Spark reads
     * `'it''s'` as the two adjacent literals `'it'` and `'s'`, which it concatenates to `its`. Spark also reads `\'`,
     * but the PartiQL lexer that tests use to check the generated SQL doesn't
     * (https://github.com/partiql/partiql-scribe/issues/272).
     */
    override fun visitExprLit(
        node: ExprLit,
        tail: SqlBlock,
    ): SqlBlock {
        val escaped = escapeStringLiteral(node)
        val lit = escaped.lit
        if (lit.code() != Literal.STRING) return super.visitExprLit(escaped, tail)
        return tail concat "'${lit.stringValue().replace("'", ESCAPED_QUOTE)}'"
    }

    private fun isExplodeMarker(ref: org.partiql.ast.FromTableRef): Boolean {
        if (ref !is FromExpr) return false
        val call = ref.expr as? ExprCall ?: return false
        return call.function.identifier.getText() == SparkRelConverter.MARKER_EXPLODE
    }

    override fun visitFrom(
        node: org.partiql.ast.From,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail
        node.tableRefs.forEachIndexed { i, ref ->
            if (i > 0) {
                if (isExplodeMarker(ref)) {
                    t = t concat " "
                } else {
                    t = t concat ", "
                }
            }
            t = ref.accept(this, t)
        }
        return t
    }

    override fun visitFromJoin(
        node: org.partiql.ast.FromJoin,
        tail: SqlBlock,
    ): SqlBlock {
        // LEFT JOIN with EXPLODE RHS → LATERAL VIEW OUTER EXPLODE
        if (isExplodeMarker(node.rhs)) {
            val rhs = node.rhs as FromExpr
            var t = visitFromTableRef(node.lhs, tail)
            t = t concat " LATERAL VIEW OUTER "
            val expr = rhs.expr as ExprCall
            t = visitExprWrapped(expr, t)
            val tableAlias = formatIdentifier(rhs.asAlias!!)
            val itemAlias = quoted(rhs.asAlias!!.getText().removePrefix("_"))
            t = t concat " $tableAlias AS $itemAlias"
            return t
        }
        return super.visitFromJoin(node, tail)
    }

    override fun visitFromExpr(
        node: FromExpr,
        tail: SqlBlock,
    ): SqlBlock {
        var h = tail
        val expr = node.expr
        // LATERAL VIEW EXPLODE (INNER join case — appended as table ref)
        if (isExplodeMarker(node)) {
            h = h concat "LATERAL VIEW "
            h = visitExprWrapped(expr, h)
            val tableAlias = formatIdentifier(node.asAlias!!)
            val itemAlias = quoted(node.asAlias!!.getText().removePrefix("_"))
            h = h concat " $tableAlias AS $itemAlias"
            return h
        }
        // Check if this is a LATERAL subquery (correlated subquery join)
        if (expr is org.partiql.ast.expr.ExprCall && expr.function.identifier.getText() == SparkRelConverter.MARKER_LATERAL) {
            h = h concat "LATERAL "
            h = visitExprWrapped(expr.args[0], h)
            h = if (node.asAlias != null) h concat " AS ${formatIdentifier(node.asAlias!!)}" else h
            return h
        }
        h =
            when (node.fromType.code()) {
                FromType.SCAN -> h
                else ->
                    // Filter out unsupported `FromType`s such as `FromType.UNPIVOT`
                    listener.reportAndThrow(
                        ScribeProblem.simpleError(
                            ScribeProblem.UNSUPPORTED_AST_TO_TEXT_CONVERSION,
                            "${node.fromType.name()} is an unsupported feature by spark",
                        ),
                    )
            }
        h = visitExprWrapped(node.expr, h)
        h = if (node.asAlias != null) h concat " AS ${formatIdentifier(node.asAlias!!)}" else h
        // AT and BY should be stopped by feature validation.
        return h
    }

    /**
     * Use the Spark backticks as the delimiter for the With query name.
     */
    override fun visitWithListElement(
        node: WithListElement,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail
        t = t concat formatIdentifier(node.queryName)
        t = node.columnList?.let { columns -> t concat list(this, " (", ")") { columns } } ?: t
        t = t concat " AS "
        t = visitExprWrapped(node.asQuery, t)
        return t
    }

    override fun visitPathStepElement(
        node: PathStep.Element,
        tail: SqlBlock,
    ): SqlBlock {
        return super.visitPathStepElement(node, tail)
    }

    // Spark's equivalent for PartiQL's STRUCT type is struct type. Can use the `NAMED_STRUCT` function to create Spark
    // structs: https://spark.apache.org/docs/latest/api/sql/#named_struct.
    override fun visitExprStruct(
        node: ExprStruct,
        tail: SqlBlock,
    ): SqlBlock {
        return tail concat list(this, "NAMED_STRUCT(", ")") { node.fields }
    }

    override fun visitExprStructField(
        node: ExprStruct.Field,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail
        t = visitExprWrapped(node.name, t)
        t = t concat ", "
        t = visitExprWrapped(node.value, t)
        return t
    }

    // Spark's MAP constructor: MAP(key1, val1, key2, val2, ...)
    // https://spark.apache.org/docs/latest/api/sql/#map
    @Suppress("DEPRECATION")
    override fun visitExprMap(
        node: ExprMap,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail concat "MAP("
        node.entries.forEachIndexed { index, entry ->
            t = visitExprWrapped(entry.key, t)
            t = t concat ", "
            t = visitExprWrapped(entry.value, t)
            if (index < node.entries.size - 1) {
                t = t concat ", "
            }
        }
        t = t concat ")"
        return t
    }

    override fun visitExprArray(
        node: ExprArray,
        tail: SqlBlock,
    ): SqlBlock {
        return tail concat list(this, "ARRAY(", ")") { node.values }
    }

    override fun visitExprCall(
        node: ExprCall,
        tail: SqlBlock,
    ): SqlBlock {
        return when {
            node.function.identifier.text == "transform" -> {
                // Spark's transform function uses `->` to separate between the element variable and the element expr.
                // With four arguments, the lambda also has an index variable: `transform(array, (e, i) -> expr)`.
                val arrayExpr = node.args[0].sql(dialect = this)
                val variables = node.args.subList(1, node.args.size - 1).map { it.sql(dialect = this) }
                val elementExpr = node.args.last().sql(dialect = this)
                val lambdaArgs = variables.singleOrNull() ?: variables.joinToString(", ", "(", ")")
                var h = tail
                h = visitIdentifier(node.function, h)
                h = h concat "($arrayExpr, $lambdaArgs -> $elementExpr)"
                h
            }
            else -> super.visitExprCall(node, tail)
        }
    }

    /**
     * Type mappings for Spark
     * INT2 -> SMALLINT
     * INT4 -> INT
     * INT8 -> BIGINT
     * DOUBLE PRECISION -> DOUBLE
     * VARCHAR -> no params given default of 20 (https://spark.apache.org/docs/latest/api/java/org/apache/spark/sql/types/VarcharType.html#defaultSize())
     * CHAR -> no params given default of 20 (https://spark.apache.org/docs/latest/api/java/org/apache/spark/sql/types/CharType.html#defaultSize())
     * TIMESTAMP -> TIMESTAMP_NTZ; parameters removed
     * TIMESTAMP WITH TIME ZONE -> TIMESTAMP; parameters removed
     * TIME + TIME WITH TIME ZONE -> error since Spark does not have a TIME type
     */
    override fun visitDataType(
        node: DataType,
        tail: SqlBlock,
    ): SqlBlock {
        return when (node.code()) {
            // Spark has no BOOL type name
            DataType.BOOL -> tail concat "BOOLEAN"
            DataType.INT2 -> tail concat "SMALLINT"
            DataType.INT4 -> tail concat "INT"
            DataType.INT8 -> tail concat "BIGINT"
            DataType.DOUBLE_PRECISION -> tail concat "DOUBLE"
            DataType.VARCHAR ->
                when (node.length) {
                    null -> {
                        listener.report(
                            ScribeProblem.simpleInfo(
                                code = ScribeProblem.TRANSLATION_INFO,
                                message =
                                    "SparkSQL requires a precision argument for VARCHAR. " +
                                        "Set to default of 20.",
                            ),
                        )
                        tail concat "VARCHAR(20)"
                    }
                    else -> tail concat "VARCHAR(${node.length})"
                }
            DataType.CHAR ->
                when (node.length) {
                    null -> {
                        listener.report(
                            ScribeProblem.simpleInfo(
                                code = ScribeProblem.TRANSLATION_INFO,
                                message =
                                    "SparkSQL requires a precision argument for CHAR. " +
                                        "Set to default of 20.",
                            ),
                        )
                        tail concat "CHAR(20)"
                    }
                    else -> tail concat "CHAR(${node.length})"
                }
            DataType.TIMESTAMP -> {
                if (node.precision != null) {
                    listener.report(
                        ScribeProblem.simpleInfo(
                            code = ScribeProblem.TRANSLATION_INFO,
                            message =
                                "SparkSQL does not support PartiQL's timestamp precision. " +
                                    "Replaced with TIMESTAMP_NTZ type.",
                        ),
                    )
                }
                tail concat type("TIMESTAMP_NTZ", null, gap = true)
            }
            DataType.TIMESTAMP_WITH_TIME_ZONE -> {
                if (node.precision != null) {
                    listener.report(
                        ScribeProblem.simpleInfo(
                            code = ScribeProblem.TRANSLATION_INFO,
                            message =
                                "SparkSQL does not support PartiQL's timestamp with time zone precision. " +
                                    "Replaced with TIMESTAMP type.",
                        ),
                    )
                }
                tail concat type("TIMESTAMP", null, gap = true)
            }
            DataType.TIME ->
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        ScribeProblem.UNSUPPORTED_AST_TO_TEXT_CONVERSION,
                        "TIME type is not supported in Spark.",
                    ),
                )
            DataType.TIME_WITH_TIME_ZONE ->
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        ScribeProblem.UNSUPPORTED_AST_TO_TEXT_CONVERSION,
                        "TIME WITH TIME ZONE type is not supported in Spark.",
                    ),
                )
            DataType.MAP -> {
                var t = tail concat "MAP<"
                t = visitDataType(node.keyType, t)
                t = t concat ", "
                t = visitDataType(node.elementType, t)
                t = t concat ">"
                t
            }
            else -> super.visitDataType(node, tail)
        }
    }

    override val bagPrintsAsList: Boolean = true

    override fun visitExprBag(
        node: ExprBag,
        tail: SqlBlock,
    ): SqlBlock {
        return tail concat list(this, "(", ")") { node.values }
    }

    override fun visitLiteral(
        node: Literal,
        ctx: SqlBlock,
    ): SqlBlock {
        if (node.code() == Literal.TYPED_STRING) {
            if (node.dataType().code() == DataType.TIME || node.dataType().code() == DataType.TIME_WITH_TIME_ZONE) {
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        ScribeProblem.UNSUPPORTED_AST_TO_TEXT_CONVERSION,
                        "Time type is not supported in Spark. Trying to convert literal ${node.stringValue()}",
                    ),
                )
            }
        }
        return super.visitLiteral(node, ctx)
    }

    override fun visitExprTrim(
        node: ExprTrim,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail
        val trimSpec = node.trimSpec
        if (node.chars == null) {
            // special forms
            t = t concat
                when (trimSpec?.code()) {
                    TrimSpec.BOTH -> "trim("
                    TrimSpec.LEADING -> "ltrim("
                    TrimSpec.TRAILING -> "rtrim("
                    else -> "trim("
                }
        } else {
            t = t concat "trim("
            t = t concat if (trimSpec == null) "BOTH" else trimSpec.name()
            t = t concat " "
            t = visitExprWrapped(node.chars!!, t)
            t = t concat " FROM "
        }
        t = visitExprWrapped(node.value, t)
        t = t concat ")"
        return t
    }

    /**
     * The PartiQL plan and thus AST will fully-qualify ORDER BY variable references and paths with an implicit
     * binding tuple name for set operations. For Spark, there is no implicit binding tuple name for the set ops. So
     * we must remove the prefix binding tuple name from paths.
     *
     * For example, the query
     *   (SELECT a FROM ...) UNION (SELECT a FROM ...) ORDER BY a
     * will have an extra qualification
     *   (SELECT a FROM ...) UNION (SELECT a FROM ...) ORDER BY "_1".a
     * The additional qualification is invalid SparkSQL, hence why we remove it.
     */
    override fun visitExprQuerySet(
        node: ExprQuerySet,
        tail: SqlBlock,
    ): SqlBlock {
        if (node.body is QueryBody.SetOp && node.orderBy != null) {
            val orderBy = node.orderBy!!
            val newSorts =
                orderBy.sorts.map { sort ->
                    val newExpr = removePathRoot(sort.expr)
                    sort(newExpr, sort.order, sort.nulls)
                }
            val newNode =
                exprQuerySet(
                    body = node.body,
                    limit = node.limit,
                    offset = node.offset,
                    orderBy = orderBy(newSorts),
                )
            return super.visitExprQuerySet(newNode, tail)
        }
        return super.visitExprQuerySet(node, tail)
    }

    /**
     * Spark does not support precision and fractional precision components in the output SQL.
     */
    override fun visitIntervalQualifierSingle(
        node: IntervalQualifier.Single,
        tail: SqlBlock,
    ): SqlBlock {
        if (node.precision != null) {
            listener.report(
                ScribeProblem.simpleInfo(
                    code = ScribeProblem.TRANSLATION_INFO,
                    message =
                        "Spark does not support a datetime field INTERVAL precision. " +
                            "Precision has been omitted in the output.",
                ),
            )
        }
        if (node.fractionalPrecision != null) {
            listener.report(
                ScribeProblem.simpleInfo(
                    code = ScribeProblem.TRANSLATION_INFO,
                    message =
                        "Spark does not support a fractional second INTERVAL precision. " +
                            "Fractional second precision has been omitted in the output.",
                ),
            )
        }
        return tail concat node.field.name()
    }

    /**
     * Spark does not support precision and fractional precision components in the output SQL.
     */
    override fun visitIntervalQualifierRange(
        node: IntervalQualifier.Range,
        tail: SqlBlock,
    ): SqlBlock {
        val startField = node.startField
        val endField = node.endField
        var datetimeField = startField.name()
        if (node.startFieldPrecision != null) {
            listener.report(
                ScribeProblem.simpleInfo(
                    code = ScribeProblem.TRANSLATION_INFO,
                    message =
                        "Spark does not support a datetime field INTERVAL precision. " +
                            "Precision has been omitted in the output.",
                ),
            )
        }
        datetimeField += " TO ${endField.name()}"
        if (node.endFieldFractionalPrecision != null) {
            listener.report(
                ScribeProblem.simpleInfo(
                    code = ScribeProblem.TRANSLATION_INFO,
                    message =
                        "Spark does not support a fractional second INTERVAL precision. " +
                            "Fractional second precision has been omitted in the output.",
                ),
            )
        }
        return tail concat datetimeField
    }
}
