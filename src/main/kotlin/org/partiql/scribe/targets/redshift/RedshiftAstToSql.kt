package org.partiql.scribe.targets.redshift

import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprPathStepField
import org.partiql.ast.Ast.exprQuerySet
import org.partiql.ast.Ast.orderBy
import org.partiql.ast.Ast.sort
import org.partiql.ast.DataType
import org.partiql.ast.Identifier
import org.partiql.ast.IntervalQualifier
import org.partiql.ast.Literal
import org.partiql.ast.QueryBody
import org.partiql.ast.WindowFunctionNullTreatment
import org.partiql.ast.WindowFunctionType
import org.partiql.ast.expr.Expr
import org.partiql.ast.expr.ExprArray
import org.partiql.ast.expr.ExprBag
import org.partiql.ast.expr.ExprCall
import org.partiql.ast.expr.ExprLit
import org.partiql.ast.expr.ExprMap
import org.partiql.ast.expr.ExprPath
import org.partiql.ast.expr.ExprQuerySet
import org.partiql.ast.expr.ExprStruct
import org.partiql.ast.expr.ExprTrim
import org.partiql.ast.expr.PathStep
import org.partiql.ast.sql.SqlBlock
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.sql.AstToSql
import org.partiql.scribe.sql.utils.ColumnNaming
import org.partiql.scribe.sql.utils.concat
import org.partiql.scribe.sql.utils.escapeStringLiteral
import org.partiql.scribe.sql.utils.hasLineBreak
import org.partiql.scribe.sql.utils.isLineBreak
import org.partiql.scribe.sql.utils.list
import org.partiql.scribe.sql.utils.removePathRoot
import org.partiql.scribe.sql.utils.splitLineBreaks
import org.partiql.scribe.sql.utils.type

public open class RedshiftAstToSql(context: ScribeContext) : AstToSql(context) {
    private val listener = context.getProblemListener()

    /**
     * Redshift reads `\` as an escape in string literals; PartiQL does not. [RedshiftCalls] builds string literals with
     * plain values and relies on this override to escape them, so a subclass that overrides this method should still
     * call `super`.
     *
     * A string with a carriage return or line feed is written as a concatenation with `CHR(13)` / `CHR(10)`, e.g.
     * `'a<LF>b'` -> `('a' || CHR(10) || 'b')`, so the SQL text holds no line break and the value is unchanged. A line
     * break in the SQL text can end text that Redshift ignores after some select-list expressions, so the rest of the
     * literal would run as SQL. The escapes `\n` and `\r` do not help: Redshift decodes them and the same happens.
     * A datetime literal with a line break is an error. The planner already formats datetime literals from their value,
     * so this only guards one built by a rewrite or a subclass.
     */
    override fun visitExprLit(
        node: ExprLit,
        tail: SqlBlock,
    ): SqlBlock {
        val lit = node.lit
        if (lit.code() == Literal.TYPED_STRING && hasLineBreak(lit.stringValue())) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_AST_TO_TEXT_CONVERSION,
                    message = "Redshift does not support a carriage return or line feed in a datetime literal.",
                ),
            )
        }
        if (lit.code() != Literal.STRING || !hasLineBreak(lit.stringValue())) {
            return super.visitExprLit(escapeStringLiteral(node), tail)
        }
        var t = tail concat "("
        splitLineBreaks(lit.stringValue()).forEachIndexed { i, part ->
            if (i > 0) t = t concat " || "
            t =
                if (part.length == 1 && isLineBreak(part[0])) {
                    t concat "CHR(${part[0].code})"
                } else {
                    super.visitExprLit(escapeStringLiteral(exprLit(Literal.string(part))), t)
                }
        }
        return t concat ")"
    }

    /**
     * Redshift has no escape for a line break inside a delimited identifier, and a raw one can end text that Redshift
     * ignores after some select-list expressions. An identifier or alias with a carriage return or line feed is an error.
     */
    override fun formatIdentifier(node: Identifier.Simple): String {
        checkNoLineBreak(node.text)
        return super.formatIdentifier(node)
    }

    private fun checkNoLineBreak(text: String) {
        if (hasLineBreak(text)) {
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    code = ScribeProblem.UNSUPPORTED_AST_TO_TEXT_CONVERSION,
                    message = "Redshift does not support a carriage return or line feed in an identifier or alias.",
                ),
            )
        }
    }

    /**
     * Redshift does not support x['y'] syntax; replace with x.y
     */
    override fun visitPathStepElement(
        node: PathStep.Element,
        tail: SqlBlock,
    ): SqlBlock {
        val key = node.element
        return if (key is ExprLit && key.lit.code() == Literal.STRING) {
            listener.report(
                ScribeProblem.simpleInfo(
                    code = ScribeProblem.TRANSLATION_INFO,
                    message =
                        "Redshift does not support PartiQL's path element syntax (e.g. x['y']). " +
                            "Replaced with path step field syntax (e.g. x.y)",
                ),
            )
            val elemString = key.lit.stringValue()
            val stepField = exprPathStepField(Identifier.Simple.delimited(elemString))
            visitPathStepField(stepField, tail)
        } else {
            super.visitPathStepElement(node, tail)
        }
    }

    // Redshift's equivalent for PartiQL's STRUCT type is SUPER OBJECT. Can use the `OBJECT` function to create SUPER
    // OBJECTs: https://docs.aws.amazon.com/redshift/latest/dg/r_object_function.html
    override fun visitExprStruct(
        node: ExprStruct,
        tail: SqlBlock,
    ): SqlBlock {
        return tail concat list(this, "OBJECT(", ")") { node.fields }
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

    // Redshift's equivalent for PartiQL's MAP type is SUPER OBJECT. Use the `OBJECT` function.
    // https://docs.aws.amazon.com/redshift/latest/dg/r_object_function.html
    @Suppress("DEPRECATION")
    override fun visitExprMap(
        node: ExprMap,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail concat "OBJECT("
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

    override fun visitExprCall(
        node: ExprCall,
        tail: SqlBlock,
    ): SqlBlock {
        val fn = node.function
        return when {
            // https://docs.aws.amazon.com/redshift/latest/dg/r_object_transform_function.html
            // Function has a special form:
            // OBJECT_TRANSFORM(
            //     <input SUPER OBJECT>                         // arg[0]
            //     KEEP                                         // arg[1]
            //         <keep path string 1>,
            //         ...
            //         <keep path string m>
            //     [SET (optional)                              // arg[2]
            //         <set path string 1>, <set path value 1>,
            //         ...
            //         <set path string n>, <set path value n>]
            // )
            fn.identifier.text == "OBJECT_TRANSFORM" -> {
                val input = node.args[0]
                val keepPaths = (node.args[1] as ExprArray).values
                val setPaths = (node.args[2] as ExprArray).values
                // The KEEP and SET paths are field names that Redshift requires as constant strings, so a line break in
                // one can't be written as a CHR() concatenation. Reject it, as for any other identifier.
                (keepPaths + setPaths.filterIndexed { i, _ -> i % 2 == 0 }).forEach { path ->
                    if (path is ExprLit && path.lit.code() == Literal.STRING) checkNoLineBreak(path.lit.stringValue())
                }
                var t = tail
                t = t concat "OBJECT_TRANSFORM("
                t = visitExprWrapped(input, t)
                t = t concat list(this, start = " KEEP ", end = "") { keepPaths }
                if (setPaths.isNotEmpty()) {
                    // no need for an empty block, just don't link it
                    t = t concat list(this, start = " SET ", end = "") { setPaths }
                }
                t = t concat ")"
                t
            }
            else -> super.visitExprCall(node, tail)
        }
    }

    /**
     * Redshift names a variable or a path of field steps after its last part, and also keeps that name through a
     * `CAST`, for a field after a subscript and for a string subscript. It folds a regular identifier to lower case
     * (and a delimited one too unless `enable_case_sensitive_identifier` is on), so a mixed-case regular one keeps
     * its alias. See `docs/targets/redshift.adoc`.
     */
    override val columnNaming: ColumnNaming =
        ColumnNaming(
            throughCast = true,
            fieldAfterSubscript = true,
            stringSubscript = true,
            foldsRegular = true,
        )

    /**
     * Redshift always delimits a SELECT alias, so its case survives when `enable_case_sensitive_identifier` is on. Like
     * [formatIdentifier], an alias with a carriage return or line feed is an error.
     */
    override fun formatSelectAlias(alias: Identifier.Simple): String {
        checkNoLineBreak(alias.text)
        return quoted(alias.text)
    }

    /**
     * Redshift TRIM without specified chars does not need FROM.
     */
    override fun visitExprTrim(
        node: ExprTrim,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail
        t = t concat "TRIM("
        // [LEADING|TRAILING|BOTH] [chars FROM]
        val trimSpec = node.trimSpec
        val chars = node.chars
        when {
            trimSpec != null && chars != null -> {
                t = t concat trimSpec.name()
                t = t concat " "
                t = visitExprWrapped(chars, t)
                t = t concat " FROM "
            }
            trimSpec != null -> {
                t = t concat trimSpec.name()
                t = t concat " " // omit the FROM
            }
            chars != null -> {
                t = visitExprWrapped(chars, t)
                t = t concat " FROM "
            }
        }
        t = visitExprWrapped(node.value, t)
        t = t concat ")"
        return t
    }

    override val bagPrintsAsList: Boolean = true

    override fun visitExprBag(
        node: ExprBag,
        tail: SqlBlock,
    ): SqlBlock {
        return tail concat list(this, "(", ")") { node.values }
    }

    override fun visitExprArray(
        node: ExprArray,
        tail: SqlBlock,
    ): SqlBlock {
        return tail concat list(this, "ARRAY(", ")") { node.values }
    }

    /**
     * Type mappings for Redshift
     * - STRING -> VARCHAR(65535)
     * - TINYINT -> error
     */
    override fun visitDataType(
        node: DataType,
        tail: SqlBlock,
    ): SqlBlock {
        return when (node.code()) {
            DataType.TINYINT ->
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        code = ScribeProblem.UNSUPPORTED_AST_TO_TEXT_CONVERSION,
                        message = "Redshift does not support TINYINT type.",
                    ),
                )
            DataType.STRING -> {
                listener.report(
                    ScribeProblem.simpleInfo(
                        code = ScribeProblem.TRANSLATION_INFO,
                        message =
                            "Redshift does not support PartiQL's STRING type. " +
                                "Replaced with VARCHAR(65535).",
                    ),
                )
                tail concat type("VARCHAR", 65535, gap = false)
            }
            DataType.MAP -> {
                listener.report(
                    ScribeProblem.simpleInfo(
                        code = ScribeProblem.TRANSLATION_INFO,
                        message =
                            "Redshift does not support PartiQL's MAP type. " +
                                "Replaced with SUPER.",
                    ),
                )
                tail concat "SUPER"
            }

            // Redshift does not honor the precision but store values with up to a maximum of six digits of precision for fractional seconds.
            // https://docs.aws.amazon.com/redshift/latest/dg/r_Datetime_types.html
            DataType.TIME, DataType.TIMESTAMP -> tail concat node.name()
            DataType.TIME_WITH_TIME_ZONE -> tail concat "TIMETZ"
            DataType.TIMESTAMP_WITH_TIME_ZONE -> tail concat "TIMESTAMPTZ"
            else -> super.visitDataType(node, tail)
        }
    }

    /**
     * The PartiQL plan and thus AST will fully-qualify ORDER BY variable references and paths with an implicit
     * binding tuple name for set operations. For Redshift, there is no implicit binding tuple name for the set ops. So
     * we must remove the prefix binding tuple name from paths.
     *
     * For example, the query
     *   (SELECT a FROM ...) UNION (SELECT a FROM ...) ORDER BY a
     * will have an extra qualification
     *   (SELECT a FROM ...) UNION (SELECT a FROM ...) ORDER BY "_1".a
     * The additional qualification is invalid Redshift, hence why we remove it.
     *
     * Additionally, Redshift does not support path expressions in ORDER BY applied to set operations. See
     * #[order-by-10] for an example of such an unsupported query.
     */
    override fun visitExprQuerySet(
        node: ExprQuerySet,
        tail: SqlBlock,
    ): SqlBlock {
        if (node.body is QueryBody.SetOp && node.orderBy != null) {
            val orderBy = node.orderBy!!
            val newSorts =
                orderBy.sorts.map { sort ->
                    val sortExpr = sort.expr
                    if (sortExpr is ExprPath && sortExpr.steps.size > 1) {
                        listener.report(
                            ScribeProblem.simpleError(
                                code = ScribeProblem.UNSUPPORTED_AST_TO_TEXT_CONVERSION,
                                message =
                                    "Redshift does not support path expressions in the ORDER BY clause when " +
                                        "applied to a set operation.",
                            ),
                        )
                    }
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
     * Redshift supports fractional precision for an interval which contains SECOND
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
                        "Redshift does not support a datetime field INTERVAL precision. " +
                            "Precision has been omitted in the output.",
                ),
            )
        }
        var intervalField = node.field.name()

        if (node.fractionalPrecision != null && node.fractionalPrecision != 0) {
            if (node.fractionalPrecision!! > 6) {
                listener.report(
                    ScribeProblem.simpleInfo(
                        code = ScribeProblem.TRANSLATION_INFO,
                        message =
                            "Redshift does not support fractional precision greater than 6 for " +
                                "INTERVAL SECOND.",
                    ),
                )
            }

            intervalField += " (${node.fractionalPrecision})"
        }

        return tail concat intervalField
    }

    /**
     * Redshift supports fractional precision for an interval which contains SECOND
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
                        "Redshift does not support a datetime field INTERVAL precision. " +
                            "Precision has been omitted in the output.",
                ),
            )
        }
        datetimeField += " TO ${endField.name()}"

        if (node.endFieldFractionalPrecision != null && node.endFieldFractionalPrecision != 0) {
            datetimeField += " (${node.endFieldFractionalPrecision})"
        }
        return tail concat datetimeField
    }

    @Deprecated("This feature is experimental and is subject to change.")
    override fun visitWindowFunctionTypeLead(
        node: WindowFunctionType.Lead,
        tail: SqlBlock,
    ): SqlBlock {
        return visitWindowFunctionTypeLeadOrLag("LEAD(", node.extent, node.offset, node.defaultValue, node.nullTreatment, tail)
    }

    @Deprecated("This feature is experimental and is subject to change.")
    override fun visitWindowFunctionTypeLag(
        node: WindowFunctionType.Lag,
        tail: SqlBlock,
    ): SqlBlock {
        return visitWindowFunctionTypeLeadOrLag("LAG(", node.extent, node.offset, node.defaultValue, node.nullTreatment, tail)
    }

    private fun visitWindowFunctionTypeLeadOrLag(
        prefix: String,
        extent: Expr,
        offset: Long?,
        defaultValue: Expr?,
        nullTreatment: WindowFunctionNullTreatment?,
        tail: SqlBlock,
    ): SqlBlock {
        var t = tail concat prefix
        t = visitExpr(extent, t)
        offset?.let {
            t = t concat ", $it"
        }

        // Redshift does not support DEFAULT in window functions LEAD and LAG
        defaultValue?.let {
            listener.report(
                ScribeProblem.simpleInfo(
                    code = ScribeProblem.TRANSLATION_INFO,
                    message =
                        "Redshift does not support DEFAULT in window functions LEAD and LAG. " +
                            "DEFAULT has been omitted in the output.",
                ),
            )
        }
        t = t concat ")"
        nullTreatment?.let { nullTreatment ->
            t = t concat " ${nullTreatment.name()}"
        }
        return t
    }
}
