package org.partiql.scribe.sql

import org.partiql.ast.DataType
import org.partiql.plan.rex.Rex
import org.partiql.plan.rex.RexArray
import org.partiql.plan.rex.RexCall
import org.partiql.plan.rex.RexLit
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.scribe.problems.ScribeProblemListener
import org.partiql.spi.types.PType

/**
 * One step of an SQL/JSON path that Scribe translates: a member accessor (`.a`, `."a b"`) or an array accessor with a
 * fixed index (`[0]`).
 */
internal sealed interface JsonStep {
    data class Member(val name: String) : JsonStep

    data class Index(val index: Long) : JsonStep
}

/**
 * A lax-mode SQL/JSON path that has only member accessors and fixed array indexes, the part of the path language
 * every target can express. In lax mode a member accessor on an array unwraps it, and an index on a value that isn't
 * an array wraps it first (SQL:2023 §9.46). Trino does the same; DuckDB, Spark and Redshift don't, so on those targets
 * a path over such data can give a different result than PartiQL.
 */
internal class JsonPath(val steps: List<JsonStep>) {
    /** The path in SQL/JSON syntax, as PartiQL and Trino read it: `lax $.a."b c"[0]`. */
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

    internal companion object {
        /** A member name that can be written without quotes in every target's path syntax. */
        val SIMPLE_NAME = Regex("[A-Za-z_][A-Za-z0-9_]*")

        fun escape(name: String): String = name.replace("\\", "\\\\").replace("\"", "\\\"")
    }
}

/**
 * A SQL/JSON operator as PLK lowers it to a hidden function, read back into the part Scribe translates. Anything
 * outside that part is an error when it is read ([JsonCalls.read]), so a target only handles these cases.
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
 * Reads the hidden functions PLK lowers the SQL/JSON operators to (partiql-planner's `RexConverter`) back into a
 * [JsonCall]. Their arguments are the input, the path string, the `PASSING` names, values and `FORMAT JSON` flags,
 * then each operator's options as string literals.
 */
internal object JsonCalls {
    /** The prefix PLK puts on a hidden function's name. */
    const val HIDDEN_PREFIX = "\uFDEF"

    /**
     * The hidden function PLK wraps the root of a `[*]` or `.*` step in when the root's type isn't known, which no
     * target translates.
     */
    const val PATH_WILDCARD_CHECK = HIDDEN_PREFIX + "path_wildcard_check"

    /** The hidden function names this reads, without [HIDDEN_PREFIX]. */
    private val OPERATORS = setOf("json", "json_unique_keys", "json_value", "json_query", "json_query_returning", "json_exists")

    /** True when [name] is one of the SQL/JSON operators' hidden functions. */
    fun isJsonOperator(name: String): Boolean = name.startsWith(HIDDEN_PREFIX) && name.removePrefix(HIDDEN_PREFIX) in OPERATORS

    /**
     * Reads [rex], a call of one of the operators' hidden functions, converting its input with [convert]. Anything
     * Scribe doesn't translate is reported to [listener] as UNSUPPORTED_PLAN_TO_AST_CONVERSION.
     */
    fun read(
        rex: RexCall,
        listener: ScribeProblemListener,
        convert: (Rex) -> SqlArg,
        dataType: (PType) -> DataType?,
    ): JsonCall {
        val args = rex.args

        fun unsupported(feature: String): Nothing =
            listener.reportAndThrow(
                ScribeProblem.simpleError(ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION, "$feature is not supported yet"),
            )

        fun option(i: Int): String =
            (
                (args[i] as? RexLit)?.datum?.takeIf {
                    !it.isNull
                }?.string
            ) ?: unsupported("A JSON operator option that isn't a literal")

        fun path(operator: String): JsonPath {
            val passing = (args[3] as? RexArray)?.values ?: unsupported("$operator with PASSING")
            if (passing.isNotEmpty()) unsupported("$operator with PASSING")
            val text = option(1)
            return JsonPathReader.read(text)
                ?: listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        ScribeProblem.UNSUPPORTED_PLAN_TO_AST_CONVERSION,
                        "$operator with the path '$text' is not supported yet: only lax mode with .member and [n] steps is",
                    ),
                )
        }

        // A target picks its functions for an input that is JSON text or a value of type JSON when the query is
        // compiled, so an input of any other type, or one whose type isn't known then, is an error.
        fun input(operator: String): SqlArg {
            val input = args[0]
            if (input.type.pType.code() !in INPUT_TYPES) unsupported("$operator with an input of type ${input.type.pType}")
            return convert(input)
        }

        return when (val name = rex.function.signature.name.removePrefix(HIDDEN_PREFIX)) {
            "json" -> JsonCall.Parse(input("JSON(...)"))
            "json_unique_keys" -> unsupported("JSON(... WITH UNIQUE KEYS)")
            "json_value" -> {
                val path = path("JSON_VALUE")
                if (option(5) != "NULL") unsupported("JSON_VALUE with ${option(5)} ON EMPTY")
                if (option(7) != "NULL") unsupported("JSON_VALUE with ${option(7)} ON ERROR")
                val returning = rex.type.pType
                if (returning.code() !in VALUE_TYPES) unsupported("JSON_VALUE RETURNING $returning")
                val returningType = dataType(returning) ?: unsupported("JSON_VALUE RETURNING $returning")
                JsonCall.Value(input("JSON_VALUE"), path, returning, returningType)
            }
            "json_query" -> {
                val path = path("JSON_QUERY")
                val wrapper =
                    when (val w = option(5)) {
                        "WITHOUT" -> false
                        "UNCONDITIONAL" -> true
                        else -> unsupported("JSON_QUERY ... WITH $w ARRAY WRAPPER")
                    }
                if (option(6) != "KEEP") unsupported("JSON_QUERY with OMIT QUOTES")
                if (option(7) != "NULL") unsupported("JSON_QUERY with ${option(7).replace('_', ' ')} ON EMPTY")
                if (option(8) != "NULL") unsupported("JSON_QUERY with ${option(8).replace('_', ' ')} ON ERROR")
                JsonCall.Query(input("JSON_QUERY"), path, wrapper, returnsJson = rex.type.pType.code() == PType.JSON)
            }
            "json_query_returning" -> unsupported("JSON_QUERY with RETURNING")
            "json_exists" -> {
                val path = path("JSON_EXISTS")
                if (option(5) != "FALSE") unsupported("JSON_EXISTS with ${option(5)} ON ERROR")
                JsonCall.Exists(input("JSON_EXISTS"), path)
            }
            else -> error("Not a JSON operator: $name")
        }
    }

    /** What the user wrote for [call], for messages. */
    fun operatorName(call: JsonCall): String =
        when (call) {
            is JsonCall.Parse -> "JSON(...)"
            is JsonCall.Value -> "JSON_VALUE"
            is JsonCall.Query -> "JSON_QUERY"
            is JsonCall.Exists -> "JSON_EXISTS"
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
 * wildcards, filters or item methods, is simply outside this part, and [read] returns null.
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
                    steps +=
                        JsonStep.Member(
                            (if (i < text.length && text[i] == '"') quoted(text, i) else name(text, i))?.also {
                                i = it.second
                            }?.first ?: return null,
                        )
                }
                '[' -> {
                    i++
                    skip()
                    val start = i
                    while (i < text.length && text[i].isDigit()) i++
                    val index = text.substring(start, i).toLongOrNull() ?: return null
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

    /** A double-quoted member name; only `\"` and `\\` escapes, so the name can be written the same way for every target. */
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
