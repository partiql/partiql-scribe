package org.partiql.scribe.sql

import org.partiql.ast.Ast.exprCast
import org.partiql.ast.Ast.exprLit
import org.partiql.ast.DataType
import org.partiql.ast.Literal
import org.partiql.plan.rex.Rex
import org.partiql.plan.rex.RexArray
import org.partiql.plan.rex.RexCall
import org.partiql.plan.rex.RexLit
import org.partiql.scribe.HIDDEN_FN_PREFIX
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.problems.ScribeProblemListener
import org.partiql.spi.types.PType

/**
 * One step of an SQL/JSON path that Scribe translates: a member accessor (`.a`, `."a b"`) or an array accessor with a
 * fixed index (`[0]`).
 */
internal sealed interface JsonStep {
    data class Member(val name: String) : JsonStep

    data class Index(val index: Int) : JsonStep
}

/**
 * A lax-mode SQL/JSON path that has only member accessors and fixed array indexes, the part of the path language
 * every target can express. In lax mode a member accessor on an array unwraps it, and an index on a value that isn't
 * an array wraps it first (SQL:2023 §9.46). Trino does the same; DuckDB, Spark and Redshift don't, so on those targets
 * a path over such data can give a different result than PartiQL.
 */
internal class JsonPath(val steps: List<JsonStep>) {
    /** The path in SQL/JSON syntax, as PartiQL reads it: `lax $.a."b c"[0]`. */
    fun toSqlJson(): String =
        "lax $" +
            steps.joinToString("") {
                when (it) {
                    is JsonStep.Member -> if (SIMPLE_NAME.matches(it.name)) ".${it.name}" else ".\"${escape(it.name)}\""
                    is JsonStep.Index -> "[${it.index}]"
                }
            }

    /** The path without the mode, in the JSONPath syntax DuckDB reads: `$.a."b c"[0]`. */
    fun toJsonPathDoubleQuoted(): String = toSqlJson().removePrefix("lax ")

    companion object {
        /** A member name written without quotes in [toSqlJson] and [toJsonPathDoubleQuoted]. */
        val SIMPLE_NAME = Regex("[A-Za-z_][A-Za-z0-9_]*")

        private fun escape(name: String): String = name.replace("\\", "\\\\").replace("\"", "\\\"")
    }
}

/**
 * A SQL/JSON operator as PLK (partiql-lang-kotlin) lowers it to a hidden function, read back into the part Scribe
 * translates. Anything outside that part is an error when it is read ([JsonCalls.read]), so a target only handles these
 * cases.
 */
internal sealed interface JsonCall {
    /** `JSON(text)`: parses JSON text into a value of type JSON. */
    class Parse(val text: SqlArg) : JsonCall

    /**
     * `JSON_VALUE(input, path RETURNING type)` with `NULL ON EMPTY NULL ON ERROR`: one scalar as [returning], and SQL
     * NULL for an SQL/JSON null, an object, an array, no item, or a value that doesn't convert.
     */
    class Value(val input: SqlArg, val path: JsonPath, val returning: PType, val returningType: DataType) : JsonCall

    /**
     * `JSON_QUERY(input, path)`, without a wrapper or `WITH [UNCONDITIONAL] ARRAY WRAPPER`, with `KEEP QUOTES` and
     * `NULL ON EMPTY NULL ON ERROR`. The result has type JSON when the input does ([returnsJson]), and is JSON text
     * otherwise.
     */
    class Query(val input: SqlArg, val path: JsonPath, val wrapper: Boolean, val returnsJson: Boolean) : JsonCall

    /** `JSON_EXISTS(input, path)` with `FALSE ON ERROR`. */
    class Exists(val input: SqlArg, val path: JsonPath) : JsonCall
}

/**
 * Reads the hidden functions PLK lowers the SQL/JSON operators to (partiql-planner's `RexConverter`, documented in
 * partiql-spi's `FnJsonQueryOperators`) back into a [JsonCall]:
 *
 * ```
 * json(text)
 * json_value(input, path, names, values, formats, onEmpty, emptyDefault, onError, errorDefault, returning)
 * json_query(input, path, names, values, formats, wrapper, quotes, onEmpty, onError)
 * json_query_returning(input, path, names, values, formats, wrapper, quotes, onEmpty, onError, returning)
 * json_exists(input, path, names, values, formats, onError)
 * ```
 *
 * The layout isn't public PLK API (https://github.com/partiql/partiql-lang-kotlin/issues/2055), so a call that doesn't
 * match it is an INTERNAL_ERROR, not a wrong translation. The reader rejects what DuckDB, Spark and Redshift can't
 * write, for every target (https://github.com/partiql/partiql-scribe/issues/268).
 */
internal object JsonCalls {
    /**
     * The hidden function PLK wraps the root of a `[*]` or `.*` step in when the root's type isn't known, which no
     * target translates.
     */
    const val PATH_WILDCARD_CHECK = HIDDEN_FN_PREFIX + "path_wildcard_check"

    private const val JSON = "json"
    private const val JSON_UNIQUE_KEYS = "json_unique_keys"
    private const val JSON_VALUE = "json_value"
    private const val JSON_QUERY = "json_query"
    private const val JSON_QUERY_RETURNING = "json_query_returning"
    private const val JSON_EXISTS = "json_exists"

    /** Each hidden function, by name without [HIDDEN_FN_PREFIX], and its number of arguments. */
    private val ARITY =
        mapOf(JSON to 1, JSON_UNIQUE_KEYS to 1, JSON_VALUE to 10, JSON_QUERY to 9, JSON_QUERY_RETURNING to 10, JSON_EXISTS to 6)

    // The argument positions every operator but JSON(...) shares.
    private const val INPUT = 0
    private const val PATH = 1
    private const val PASSING_VALUES = 3

    // JSON_VALUE's options
    private const val VALUE_ON_EMPTY = 5
    private const val VALUE_ON_ERROR = 7

    // JSON_QUERY's options
    private const val QUERY_WRAPPER = 5
    private const val QUERY_QUOTES = 6
    private const val QUERY_ON_EMPTY = 7
    private const val QUERY_ON_ERROR = 8

    // JSON_EXISTS's option
    private const val EXISTS_ON_ERROR = 5

    // The option names PLK writes, for the options Scribe translates.
    private const val NULL = "NULL"
    private const val FALSE = "FALSE"
    private const val WITHOUT = "WITHOUT"
    private const val UNCONDITIONAL = "UNCONDITIONAL"
    private const val KEEP = "KEEP"

    /**
     * The most SQL/JSON operators nested in one another. Trino, DuckDB and Spark write each input once, so their SQL
     * grows linearly with nesting. Redshift's `JSON_VALUE` writes its input three times (two JSON checks and the
     * value), so `JSON_VALUE` over `JSON_QUERY` grows about three times per level there: four such pairs, 8 operators,
     * are about 20,000 characters. This limit bounds that growth.
     */
    const val MAX_NESTING = 8

    /** True when [name] is one of the SQL/JSON operators' hidden functions. */
    fun isJsonOperator(name: String): Boolean = name.startsWith(HIDDEN_FN_PREFIX) && name.removePrefix(HIDDEN_FN_PREFIX) in ARITY

    /**
     * Reads [rex], a call of one of the operators' hidden functions, converting its input with [convert] and a
     * `RETURNING` type with [dataType]. Anything Scribe doesn't translate is reported to [listener] as
     * UNSUPPORTED_PLAN_TO_AST_CONVERSION.
     */
    fun read(
        rex: RexCall,
        listener: ScribeProblemListener,
        convert: (Rex) -> SqlArg,
        dataType: (PType) -> DataType?,
    ): JsonCall {
        val name = rex.function.signature.name.removePrefix(HIDDEN_FN_PREFIX)
        val args = rex.args

        fun internal(message: String): Nothing =
            listener.reportAndThrow(
                ScribeProblem.simpleError(
                    ScribeProblem.INTERNAL_ERROR,
                    "The hidden function $name doesn't have the argument layout Scribe reads: $message",
                ),
            )

        fun unsupported(feature: String): Nothing =
            listener.reportAndThrow(
                ScribeProblem.simpleError(ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION, "$feature is not supported yet"),
            )

        if (args.size != ARITY[name]) internal("${args.size} arguments, not ${ARITY[name]}")

        fun option(i: Int): String {
            val datum = (args[i] as? RexLit)?.datum ?: internal("argument $i isn't a literal")
            if (datum.isNull || datum.type.code() != PType.STRING) internal("argument $i isn't a string")
            return datum.string
        }

        fun path(operator: String): JsonPath {
            val passing = (args[PASSING_VALUES] as? RexArray)?.values ?: internal("argument $PASSING_VALUES isn't an array")
            if (passing.isNotEmpty()) unsupported("$operator PASSING")
            val text = option(PATH)
            return JsonPathReader.read(text)
                ?: listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                        "$operator path '$text' is not supported yet; use a lax path with only member and [n] steps",
                    ),
                )
        }

        // A target picks its functions for an input that is JSON text or a value of type JSON when the query is
        // compiled. A NULL or MISSING literal is NULL text, as every SQL target has NULL and none has MISSING. CLOB,
        // which PLK also reads, has no target type Scribe maps it to.
        fun input(operator: String): SqlArg {
            val input = args[INPUT]
            return when (input.type.pType.code()) {
                in INPUT_TYPES -> convert(input)
                PType.UNKNOWN -> SqlArg(exprCast(exprLit(Literal.nul()), DataType.VARCHAR()), PType.string())
                else ->
                    unsupported(
                        "$operator with an input that isn't a string or a value of type JSON when the query is compiled",
                    )
            }
        }

        return when (name) {
            JSON -> JsonCall.Parse(input("JSON(...)"))
            JSON_UNIQUE_KEYS -> unsupported("JSON(... WITH UNIQUE KEYS)")
            JSON_VALUE -> {
                val path = path("JSON_VALUE")
                if (option(VALUE_ON_EMPTY) != NULL) unsupported("JSON_VALUE ${option(VALUE_ON_EMPTY)} ON EMPTY")
                if (option(VALUE_ON_ERROR) != NULL) unsupported("JSON_VALUE ${option(VALUE_ON_ERROR)} ON ERROR")
                val returning = rex.type.pType
                if (returning.code() !in VALUE_TYPES) unsupported("JSON_VALUE RETURNING $returning")
                val returningType = dataType(returning) ?: unsupported("JSON_VALUE RETURNING $returning")
                JsonCall.Value(input("JSON_VALUE"), path, returning, returningType)
            }
            JSON_QUERY -> {
                val path = path("JSON_QUERY")
                val wrapper =
                    when (val w = option(QUERY_WRAPPER)) {
                        WITHOUT -> false
                        UNCONDITIONAL -> true
                        else -> unsupported("JSON_QUERY WITH $w ARRAY WRAPPER")
                    }
                if (option(QUERY_QUOTES) != KEEP) unsupported("JSON_QUERY ${option(QUERY_QUOTES)} QUOTES")
                if (option(QUERY_ON_EMPTY) != NULL) unsupported("JSON_QUERY ${option(QUERY_ON_EMPTY).replace('_', ' ')} ON EMPTY")
                if (option(QUERY_ON_ERROR) != NULL) unsupported("JSON_QUERY ${option(QUERY_ON_ERROR).replace('_', ' ')} ON ERROR")
                JsonCall.Query(input("JSON_QUERY"), path, wrapper, returnsJson = rex.type.pType.code() == PType.JSON)
            }
            JSON_QUERY_RETURNING -> unsupported("JSON_QUERY RETURNING")
            JSON_EXISTS -> {
                val path = path("JSON_EXISTS")
                if (option(EXISTS_ON_ERROR) != FALSE) unsupported("JSON_EXISTS ${option(EXISTS_ON_ERROR)} ON ERROR")
                JsonCall.Exists(input("JSON_EXISTS"), path)
            }
            else -> internal("it isn't a SQL/JSON operator")
        }
    }

    /** The input types a target translates: a string holding JSON text, or a value of type JSON. */
    private val INPUT_TYPES = setOf(PType.STRING, PType.VARCHAR, PType.CHAR, PType.JSON)

    /** The `RETURNING` types of `JSON_VALUE` that every target can cast to: string, numeric and boolean types. */
    private val VALUE_TYPES =
        setOf(
            PType.STRING, PType.VARCHAR, PType.CHAR, PType.BOOL, PType.TINYINT, PType.SMALLINT, PType.INTEGER, PType.BIGINT,
            PType.DECIMAL, PType.REAL, PType.DOUBLE,
        )
}

/**
 * Reads the part of the SQL/JSON path language (SQL:2023 §9.46) Scribe translates: `lax $` then any number of
 * `.name`, `."quoted name"` and `[n]` steps. PLK has already checked the path, so anything else, such as strict mode,
 * wildcards, filters, item methods, or an index past [Int.MAX_VALUE], is simply outside this part, and [read] returns
 * null.
 */
internal object JsonPathReader {
    fun read(text: String): JsonPath? {
        var i = 0

        fun skip() {
            while (i < text.length && text[i].isWhitespace()) i++
        }

        fun take(word: String): Boolean {
            if (!text.startsWith(word, i)) return false
            i += word.length
            return true
        }

        skip()
        if (!take("lax")) return null
        if (i < text.length && !text[i].isWhitespace()) return null
        skip()
        if (!take("$")) return null
        val steps = mutableListOf<JsonStep>()
        while (true) {
            skip()
            if (i == text.length) return JsonPath(steps)
            when (text[i]) {
                '.' -> {
                    i++
                    skip()
                    val (name, end) = (if (i < text.length && text[i] == '"') quoted(text, i) else name(text, i)) ?: return null
                    i = end
                    steps += JsonStep.Member(name)
                }
                '[' -> {
                    i++
                    skip()
                    val start = i
                    while (i < text.length && text[i].isDigit()) i++
                    val index = text.substring(start, i).toIntOrNull() ?: return null
                    skip()
                    if (!take("]")) return null
                    steps += JsonStep.Index(index)
                }
                else -> return null
            }
        }
    }

    /** An unquoted member name: ASCII letters, digits, `_` and `$`, not starting with a digit. */
    private fun name(
        text: String,
        start: Int,
    ): Pair<String, Int>? {
        var i = start
        while (i < text.length && (text[i].isLetterOrDigit() && text[i].code < 128 || text[i] == '_' || text[i] == '$')) i++
        if (i == start || text[start].isDigit()) return null
        return text.substring(start, i) to i
    }

    /** A double-quoted member name, with only the `\"` and `\\` escapes. */
    private fun quoted(
        text: String,
        start: Int,
    ): Pair<String, Int>? {
        val sb = StringBuilder()
        var i = start + 1
        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> return sb.toString() to i + 1
                c == '\\' && i + 1 < text.length && (text[i + 1] == '"' || text[i + 1] == '\\') -> {
                    sb.append(text[i + 1])
                    i += 2
                }
                c == '\\' -> return null
                else -> {
                    sb.append(c)
                    i++
                }
            }
        }
        return null
    }
}
