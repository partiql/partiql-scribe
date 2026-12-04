package org.partiql.scribe.targets.spark

import org.partiql.ast.Ast.exprArray
import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.Ast.exprVarRef
import org.partiql.ast.Identifier
import org.partiql.ast.Literal
import org.partiql.ast.expr.Expr
import org.partiql.scribe.sql.utils.JsonSql.concat
import org.partiql.scribe.sql.utils.JsonSql.fn
import org.partiql.scribe.sql.utils.JsonSql.str

/**
 * Builders for the SQL the Spark target writes for SQL/JSON: the operators in [SparkCalls] and `FROM` over an SQL/JSON
 * array in [SparkRelConverter]. A value of type JSON is its JSON text, read with Spark's JSON string functions,
 * checked on Spark 3.5.
 */
internal object SparkJson {
    /** The variable of the lambda [bind] writes. Its body refers to nothing else, so nested binds can share it. */
    private const val BOUND = "j"

    /** The variables of the lambda [elements] writes: an element, which it doesn't use, and its index. */
    private const val ELEMENT = "e"
    private const val INDEX = "i"

    /**
     * The path prefix [item] adds: the input wrapped in a one-element array, and a wildcard over that array. Under a
     * wildcard, `get_json_object` writes a string with its quotes, so an item is JSON text whatever its type.
     */
    private const val WRAPPED_ROOT = "$[*]"

    /**
     * [body] of [value], with [value] written once however many times [body] refers to it, so nested SQL/JSON
     * operators grow linearly: `element_at(transform(array(value), j -> body(j)), 1)`.
     */
    fun bind(
        value: Expr,
        body: (Expr) -> Expr,
    ): Expr {
        val bound = exprVarRef(Identifier.regular(BOUND), isQualified = false)
        val lambda = exprCall(Identifier.regular("transform"), listOf(exprArray(listOf(value)), bound, body(bound)))
        return fn("element_at", lambda, exprLit(Literal.intNum(1)))
    }

    /** [json] wrapped in a one-element JSON array: `'[' || json || ']'`. NULL when [json] is NULL. */
    fun wrap(json: Expr): Expr = concat(str("["), json, str("]"))

    /**
     * The JSON text of the item at [path] (Spark JSONPath steps after `$`, such as `.a[0]`) in [json]:
     * `get_json_object('[' || json || ']', '$[*]' || path)`. A string keeps its quotes, and an object or an array is
     * its JSON text. It is NULL when there is no item, when the item is a member that holds an SQL/JSON null (an index
     * step gives `null`), and when [json] isn't JSON text. Parsing the wrapped text also rejects text after the JSON,
     * unless that text starts by closing the array, as in `1] x`.
     */
    fun item(
        json: Expr,
        path: String,
    ): Expr = fn("get_json_object", wrap(json), str(WRAPPED_ROOT + path))

    /**
     * The elements of the JSON array [json], each as its JSON text as [item] gives it, or NULL when [json] isn't an
     * array: `transform(from_json(json, 'array<string>'), (e, i) -> get_json_object('[' || json || ']',
     * format_string('$[*][%d]', i)))`. `from_json` only gives the number of elements, because it drops a string's
     * quotes. [json] is written twice, so the caller binds it.
     */
    fun elements(json: Expr): Expr {
        val element = exprVarRef(Identifier.regular(ELEMENT), isQualified = false)
        val index = exprVarRef(Identifier.regular(INDEX), isQualified = false)
        val text = fn("get_json_object", wrap(json), fn("format_string", str("$WRAPPED_ROOT[%d]"), index))
        return exprCall(Identifier.regular("transform"), listOf(fn("from_json", json, str("array<string>")), element, index, text))
    }
}
