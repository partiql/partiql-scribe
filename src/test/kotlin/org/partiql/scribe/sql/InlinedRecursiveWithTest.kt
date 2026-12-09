package org.partiql.scribe.sql

import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.TestFactory
import org.partiql.parser.PartiQLParser
import org.partiql.plan.Plan
import org.partiql.planner.PartiQLPlanner
import org.partiql.planner.builder.PartiQLPlannerBuilder
import org.partiql.scribe.Scribe
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeException
import org.partiql.scribe.targets.duckdb.DuckDBTarget
import org.partiql.scribe.targets.partiql.PartiQLTarget
import org.partiql.scribe.targets.redshift.RedshiftTarget
import org.partiql.scribe.targets.spark.SparkTarget
import org.partiql.scribe.targets.trino.TrinoTarget
import org.partiql.scribe.utils.ScribeTest
import org.partiql.scribe.utils.ScribeTestProvider
import org.partiql.scribe.utils.SessionProvider
import org.partiql.spi.catalog.Session
import java.util.stream.Stream
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * A planner that inlines the WITH clause (the default, see [PartiQLPlannerBuilder.forceInlineWithClause]) replaces each
 * reference to a recursive WITH list element with its definition, which only holds as the body of the element. Such a
 * reference is emitted as a reference to the element, so the output is the same as for a plan without inlining (which
 * the target suites use).
 */
class InlinedRecursiveWithTest {
    private val inputs = ScribeTestProvider().apply { load() }
    private val parser = PartiQLParser.standard()
    private val inlining = PartiQLPlanner.builder().build()
    private val notInlining = PartiQLPlannerBuilder().forceInlineWithClause(replaceWith = false).build()
    private val session = SessionProvider().getSession()
    private val targets =
        listOf(
            "redshift" to RedshiftTarget(),
            "spark" to SparkTarget(),
            "trino" to TrinoTarget(),
            "duckdb" to DuckDBTarget(),
            "partiql" to PartiQLTarget,
        )

    /**
     * The `with-recursive` tests whose WITH clauses only have recursive elements; a non-recursive element is emitted
     * inlined where it is referenced, so its output differs when the WITH clause is inlined.
     */
    private val tests = listOf(0, 1, 2, 4, 5, 7, 8, 9, 11, 12, 13, 14, 16, 17).map { "with-recursive-%02d".format(it) }

    @TestFactory
    fun inlinedReferences(): Stream<DynamicTest> =
        tests.flatMap { name ->
            val statement = (inputs[ScribeTest.Key("basics", name)] ?: error("No test $name")).statement
            targets.map { (targetName, target) ->
                dynamicTest("$name ($targetName)") {
                    val expected = compile(statement, notInlining, target)
                    val actual = compile(statement, inlining, target)
                    assertEquals(expected, actual, "Input query: $statement")
                }
            }
        }.stream()

    /** Returns the output of [statement] for [target], or the message of the error that Scribe reports. */
    private fun compile(
        statement: String,
        planner: PartiQLPlanner,
        target: SqlTarget,
    ): String {
        val plan = plan(statement, planner, session)
        return try {
            Scribe(ScribeContext.standard()).compile(plan, session, target).output.value
        } catch (e: ScribeException) {
            "ERROR: ${e.message}"
        }
    }

    private fun plan(
        statement: String,
        planner: PartiQLPlanner,
        session: Session,
    ): Plan {
        val ast = parser.parse(statement).statements.singleOrNull() ?: fail("Expected one statement: $statement")
        return planner.plan(ast, session).plan
    }
}
