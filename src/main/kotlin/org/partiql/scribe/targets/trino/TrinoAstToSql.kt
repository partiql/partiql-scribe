package org.partiql.scribe.targets.trino

import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprQuerySet
import org.partiql.ast.Ast.orderBy
import org.partiql.ast.Ast.sort
import org.partiql.ast.DataType
import org.partiql.ast.DatetimeField
import org.partiql.ast.IntervalQualifier
import org.partiql.ast.Literal
import org.partiql.ast.QueryBody
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprArray
import org.partiql.ast.expr.ExprBag
import org.partiql.ast.expr.ExprCall
import org.partiql.ast.expr.ExprCast
import org.partiql.ast.expr.ExprLit
import org.partiql.ast.expr.ExprMap
import org.partiql.ast.expr.ExprQuerySet
import org.partiql.ast.expr.ExprSessionAttribute
import org.partiql.ast.expr.ExprStruct
import org.partiql.ast.expr.PathStep
import org.partiql.ast.sql.SqlBlock
import org.partiql.ast.sql.sql
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.sql.AstToSql
import org.partiql.scribe.sql.utils.concat
import org.partiql.scribe.sql.utils.inferredAlias
import org.partiql.scribe.sql.utils.list
import org.partiql.scribe.sql.utils.removePathRoot
import java.math.BigDecimal

public open class TrinoAstToSql(context: ScribeContext) : AstToSql(context) {
    /**
     * Trino names a column after the last part of a variable or field path, as written. It generates a name such as
     * `_col0` for a `CAST`, a subscript `t.m['k']` and any other expression, so those keep their alias.
     */
    override fun outputColumnName(expr: Expr): String? = expr.inferredAlias(throughCast = false, elementKey = false)

    override val jsonArrayType: String = "ARRAY(JSON)"

    private val listener = context.getProblemListener()

    override fun visitFrom(
        node: org.partiql.ast.From,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail
        node.tableRefs.forEachIndexed { i, ref ->
            if (i > 0) {
                val isUnnest =
                    ref is org.partiql.ast.FromExpr && ref.expr is ExprCall &&
                        (ref.expr as ExprCall).function.identifier.getText() == TrinoRelConverter.MARKER_UNNEST
                if (isUnnest) {
                    t = t concat " CROSS JOIN "
                } else {
                    t = t concat ", "
                }
            }
            t = ref.accept(this, t)
        }
        return t
    }

    override fun visitFromExpr(
        node: org.partiql.ast.FromExpr,
        tail: SqlBlock,
    ): SqlBlock {
        var h = tail
        val expr = node.expr
        // UNNEST: render as UNNEST(expr) AS _alias(item)
        if (expr is ExprCall && expr.function.identifier.getText() == TrinoRelConverter.MARKER_UNNEST) {
            h = visitExprWrapped(expr, h)
            val tableAlias = formatIdentifier(node.asAlias!!)
            val itemAlias = quoted(node.asAlias!!.getText().removePrefix("_"))
            h = h concat " AS $tableAlias($itemAlias)"
            return h
        }
        // LATERAL: render as LATERAL (subquery) AS alias
        if (expr is ExprCall && expr.function.identifier.getText() == TrinoRelConverter.MARKER_LATERAL) {
            h = h concat "LATERAL "
            h = visitExprWrapped(expr.args[0], h)
            h = if (node.asAlias != null) h concat " AS ${formatIdentifier(node.asAlias!!)}" else h
            return h
        }
        // Default rendering
        h = visitExprWrapped(node.expr, h)
        h = if (node.asAlias != null) h concat " AS ${formatIdentifier(node.asAlias!!)}" else h
        return h
    }

    override fun visitExprSessionAttribute(
        node: ExprSessionAttribute,
        tail: SqlBlock,
    ): SqlBlock {
        return tail concat node.sessionAttribute.name().lowercase()
    }

    /**
     * Bracket notation is kept as-is for MAP subscript access.
     * For ROW field access, the conversion to dot notation is done at plan level in [TrinoRexConverter].
     */
    override fun visitPathStepElement(
        node: PathStep.Element,
        tail: SqlBlock,
    ): SqlBlock {
        return super.visitPathStepElement(node, tail)
    }

    override fun visitExprLit(
        node: ExprLit,
        tail: SqlBlock,
    ): SqlBlock {
        val v = node.lit
        var t = tail
        if (v.code() == Literal.INT_NUM && intValueOutOfRange(v.bigDecimalValue())) {
            // CAST('<v>' AS DECIMAL(38,0))
            val lit = Literal.string(v.bigDecimalValue().toString())
            val ast = exprCast(exprLit(lit), DataType.DECIMAL(38, 0))
            return visitExprCast(ast, tail)
        }

        if (v.code() == Literal.TYPED_STRING) {
            val lit = node.lit
            val dataType = lit.dataType().code()
            if (dataType == DataType.TIME || dataType == DataType.TIME_WITH_TIME_ZONE) {
                // Trino does not support precision in TIME literal and `WITH TIME ZONE`.
                t = t concat String.format("TIME '%s'", lit.stringValue())
                return t
            }

            if (dataType == DataType.TIMESTAMP || dataType == DataType.TIMESTAMP_WITH_TIME_ZONE) {
                // Trino does not support precision in TIMESTAMP literal and `WITH TIME ZONE`
                t = t concat String.format("TIMESTAMP '%s'", lit.stringValue())
                return t
            }
        }
        return super.visitExprLit(node, tail)
    }

    private fun intValueOutOfRange(value: BigDecimal): Boolean {
        return value < Long.MIN_VALUE.toBigDecimal() || Long.MAX_VALUE.toBigDecimal() < value
    }

    override fun visitExprCall(
        node: ExprCall,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail
        val f = node.function
        // Special case -- DATE_ADD('<datetime_field>', <lhs>, <rhs>) -> DATE_ADD(<datetime_field>, <lhs>, <rhs>)
        // Special case -- DATE_DIFF('<datetime_field>', <lhs>, <rhs>) -> DATE_DIFF(<datetime_field>, <lhs>, <rhs>)
        if (!f.hasQualifier() &&
            (f.identifier.text.uppercase() == "DATE_ADD" || f.identifier.text.uppercase() == "DATE_DIFF") &&
            node.args.size == 3
        ) {
            val start = "("
            t = visitIdentifier(f, t)
            t = t concat list(this, start) { node.args }
            return t
        }
        return when {
            node.function.identifier.text == "transform" -> {
                // Trino's transform function uses `->` to separate between the element variable and the element expr.
                val arrayExpr = node.args[0].sql(dialect = this)
                val elementVar = node.args[1].sql(dialect = this)
                val elementExpr = node.args[2].sql(dialect = this)
                var h = tail
                h = visitIdentifier(node.function, h)
                h = h concat "($arrayExpr, $elementVar -> $elementExpr)"
                h
            }
            else -> super.visitExprCall(node, tail)
        }
    }

    /**
     * Trino-specific type conversions
     * BOOL -> BOOLEAN
     * INT2 -> SMALLINT
     * INT4 -> INT
     * INT8 -> BIGINT
     * DOUBLE PRECISION -> DOUBLE
     * STRING -> VARCHAR
     */
    override fun visitDataType(
        node: DataType,
        tail: SqlBlock,
    ): SqlBlock {
        return when (node.code()) {
            DataType.BOOL -> tail concat "BOOLEAN"
            DataType.INT2 -> tail concat "SMALLINT"
            DataType.INT4 -> tail concat "INT"
            DataType.INT8 -> tail concat "BIGINT"
            DataType.DOUBLE_PRECISION -> tail concat "DOUBLE"
            DataType.STRING -> tail concat "VARCHAR"
            DataType.TIME -> tail concat "TIME"

            // According to https://trino.io/docs/current/language/types.html#timestamp-p-with-time-zone,
            // Trino does not support precision and `WITH TIME ZONE` in TIME/TIMESTAMP in time literal,
            // but support them in the scenarios like cast or table creation.
            // e.g. SELECT cast(TIMESTAMP '2020-06-10 15:55:23.383345' as TIMESTAMP(12));
            // However, due to limit of Datum limitation, unspecified precision information is not preserved. So we ignore
            // the precision information here.
            // TODO precision https://github.com/partiql/partiql-scribe/issues/145
            DataType.TIME_WITH_TIME_ZONE -> tail concat "TIME WITH TIME ZONE"
            DataType.TIMESTAMP -> tail concat "TIMESTAMP"
            DataType.TIMESTAMP_WITH_TIME_ZONE -> tail concat "TIMESTAMP WITH TIME ZONE"
            DataType.MAP -> {
                var t = tail concat "MAP("
                t = visitDataType(node.keyType, t)
                t = t concat ", "
                t = visitDataType(node.elementType, t)
                t = t concat ")"
                t
            }
            DataType.USER_DEFINED -> {
                // A `ROW(...)` type built by TrinoCalls.castrow is printed as-is; any other name is an identifier.
                val name = node.name
                val text = name.identifier.text
                if (!name.hasQualifier() && name.identifier.isRegular && text.startsWith(TrinoCalls.MARKER_ROW_TYPE)) {
                    tail concat text.removePrefix(TrinoCalls.MARKER_ROW_TYPE)
                } else {
                    super.visitDataType(node, tail)
                }
            }
            else -> super.visitDataType(node, tail)
        }
    }

    override fun visitIntervalQualifier(
        node: IntervalQualifier?,
        ctx: SqlBlock?,
    ): SqlBlock? {
        return super.visitIntervalQualifier(node, ctx)
    }

    override val bagPrintsAsList: Boolean = true

    override fun visitExprBag(
        node: ExprBag,
        tail: SqlBlock,
    ): SqlBlock {
        return tail concat list(this, "(", ")") { node.values }
    }

    /**
     * The PartiQL plan and thus AST will fully-qualify ORDER BY variable references and paths with an implicit
     * binding tuple name for set operations. For Trino, there is no implicit binding tuple name for the set ops. So
     * we must remove the prefix binding tuple name from paths.
     *
     * For example, the query
     *   (SELECT a FROM ...) UNION (SELECT a FROM ...) ORDER BY a
     * will have an extra qualification
     *   (SELECT a FROM ...) UNION (SELECT a FROM ...) ORDER BY "_1".a
     * The additional qualification is invalid Trino, hence why we remove it.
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
            return visitExprQuerySetLimitOffsetTReorder(newNode, tail)
        }
        return visitExprQuerySetLimitOffsetTReorder(node, tail)
    }

    private fun visitExprQuerySetLimitOffsetTReorder(
        node: ExprQuerySet,
        tail: SqlBlock,
    ): SqlBlock {
        var t = super.visitExprQuerySet(node, tail)

        if (node.limit != null && node.offset != null) {
            var current = tail
            var limitBlock: SqlBlock? = null
            var offsetBlock: SqlBlock? = null

            // locate last occurence of LIMIT and OFFSET node
            while (current.next != null) {
                val next = current.next!!
                if (next is SqlBlock.Text) {
                    if (next.text.trim() == "LIMIT") {
                        limitBlock = current
                    } else if (next.text.trim() == "OFFSET") {
                        offsetBlock = current
                    }
                }
                current = next
            }

            if (limitBlock != null && offsetBlock != null) {
                // swap the order of LIMIT and OFFSET clauses
                val limit = limitBlock.next!!
                val offset = offsetBlock.next!!
                val end = offset.next!!.next
                limitBlock.next = offset
                offset.next!!.next = limit
                limit.next!!.next = end

                // update the tail to point to the new end if needed
                if (end == null) {
                    t = limit.next!!
                }
            }
        }

        return t
    }

    /**
     * Trino does not support precision and fractional precision components in the output SQL.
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
                        "Trino does not support a datetime field INTERVAL precision. " +
                            "Precision has been omitted in the output.",
                ),
            )
        }
        if (node.fractionalPrecision != null) {
            listener.report(
                ScribeProblem.simpleInfo(
                    code = ScribeProblem.TRANSLATION_INFO,
                    message =
                        "Trino does not support a fractional second INTERVAL precision. " +
                            "Fractional second precision has been omitted in the output.",
                ),
            )
        }
        return tail concat node.field.name()
    }

    /**
     * Trino does not support precision and fractional precision components in the output SQL.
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
                        "Trino does not support a datetime field INTERVAL precision. " +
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
                        "Trino does not support a fractional second INTERVAL precision. " +
                            "Fractional second precision has been omitted in the output. " +
                            "Trino has a default fractional precision `3` for INTERVAL second.",
                ),
            )
        }
        return tail concat datetimeField
    }

    override fun visitExprCast(
        node: ExprCast,
        tail: SqlBlock,
    ): SqlBlock {
        val asType = node.asType
        if (asType.code() == DataType.INTERVAL) {
            val intervalQualifier = asType.intervalQualifier!!
            val isSingle = intervalQualifier is IntervalQualifier.Single
            val isYearMonth =
                intervalQualifier is IntervalQualifier.Range &&
                    intervalQualifier.startField.code() == DatetimeField.YEAR &&
                    intervalQualifier.endField.code() == DatetimeField.MONTH
            val isDaySecond =
                intervalQualifier is IntervalQualifier.Range &&
                    intervalQualifier.startField.code() == DatetimeField.DAY &&
                    intervalQualifier.endField.code() == DatetimeField.SECOND
            if (isSingle || !(isYearMonth || isDaySecond)) {
                listener.report(
                    ScribeProblem.simpleError(
                        code = ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                        message =
                            "Trino only supports casting to INTERVAL YEAR TO MONTH and INTERVAL DAY TO SECOND. " +
                                "Receieved: $intervalQualifier",
                    ),
                )
            }
        }
        var t = tail
        t = t concat "CAST("
        t = visitExprWrapped(node.value, t)
        t = t concat " AS "
        t = visitDataType(node.asType, t)
        t = t concat ")"
        return t
    }

    override fun visitExprArray(
        node: ExprArray,
        tail: SqlBlock,
    ): SqlBlock {
        return tail concat list(this, "ARRAY[", "]") { node.values }
    }

    private fun type(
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
        // types are modeled as text; as we don't want to reflow
        return SqlBlock.Text(t)
    }

    override fun visitExprStruct(
        node: ExprStruct,
        tail: SqlBlock,
    ): SqlBlock {
        listener.report(
            ScribeProblem.simpleError(
                code = ScribeProblem.INVALID_PLAN,
                message = "Error when converting PartiQL struct. `Struct` is rewritten in plan to ROW function and should not reach here.",
            ),
        )
        return tail
    }

    // Trino's MAP constructor: MAP(ARRAY[key1, key2, ...], ARRAY[val1, val2, ...])
    // https://trino.io/docs/current/functions/map.html
    @Suppress("DEPRECATION")
    override fun visitExprMap(
        node: ExprMap,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail concat "MAP(ARRAY["
        node.entries.forEachIndexed { index, entry ->
            t = visitExprWrapped(entry.key, t)
            if (index < node.entries.size - 1) {
                t = t concat ", "
            }
        }
        t = t concat "], ARRAY["
        node.entries.forEachIndexed { index, entry ->
            t = visitExprWrapped(entry.value, t)
            if (index < node.entries.size - 1) {
                t = t concat ", "
            }
        }
        t = t concat "])"
        return t
    }
}
