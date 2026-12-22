package org.partiql.scribe.sql

import org.junit.jupiter.api.Test
import org.partiql.ast.Ast.exprCall
import org.partiql.ast.AstNode
import org.partiql.ast.Identifier
import org.partiql.ast.expr.Expr
import org.partiql.parser.PartiQLParser
import org.partiql.plan.Plan
import org.partiql.plan.RoutineRef
import org.partiql.planner.PartiQLPlanner
import org.partiql.scribe.Scribe
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.targets.redshift.RedshiftCalls
import org.partiql.scribe.targets.redshift.RedshiftTarget
import org.partiql.scribe.utils.PErrorCollector
import org.partiql.spi.Context
import org.partiql.spi.catalog.Name
import org.partiql.spi.catalog.Namespace
import org.partiql.spi.catalog.RoutineBinding
import org.partiql.spi.catalog.RoutineCatalog
import org.partiql.spi.catalog.Session
import org.partiql.spi.catalog.Table
import org.partiql.spi.function.AggOverload
import org.partiql.spi.function.FnOverload
import org.partiql.spi.function.MemRoutineProvider
import org.partiql.spi.types.PType
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.partiql.spi.catalog.Identifier as SpiIdentifier

/**
 * Tests that call rules in [SqlCalls.typedRules] and [SqlCalls.typedRoutineRules] receive the call's resolved return
 * type, and that the untyped rules and overrides keep working.
 */
class TypedCallRulesTest {
    private val custom = function("custom_fn", PType.integer())
    private val dispatchInteger = function("custom_dispatch", PType.integer())
    private val dispatchString = function("custom_dispatch", PType.string())
    private val payload = Table.empty("payload", PType.dynamic())
    private val routines =
        MemRoutineProvider.builder()
            .register(custom, Namespace.of("stable"))
            .register(dispatchInteger, Namespace.of("stable"))
            .register(dispatchString, Namespace.of("stable"))
            .build()
    private val catalog =
        object : RoutineCatalog {
            override fun getName(): String = "demo"

            override fun getTable(
                session: Session,
                name: Name,
            ): Table? = payload.takeIf { it.getName() == name }

            override fun resolveTable(
                session: Session,
                identifier: SpiIdentifier,
            ): Name? = payload.getName().takeIf { identifier.matches(it.getName(), ignoreCase = true) }

            override fun resolveFunctions(
                session: Session,
                identifier: SpiIdentifier,
            ): Collection<RoutineBinding<FnOverload>> = routines.getFunctions(identifier)

            override fun resolveAggregations(
                session: Session,
                identifier: SpiIdentifier,
            ): Collection<RoutineBinding<AggOverload>> = routines.getAggregations(identifier)
        }
    private val session =
        Session.builder()
            .catalog("demo")
            .catalogs(catalog)
            .path(Namespace.of("demo", "stable"))
            .build()

    @Test
    fun `typed rule receives the call's return type`() {
        val target = TypedTarget()
        assertContains(compile("upper(CAST('ab' AS CHAR(3)))", target), "typed_upper(")
        assertContains(compile("substring(CAST('ab' AS CHAR(3)), 1)", target), "typed_substring(")
        assertContains(compile("replace(CAST('ab' AS CHAR(3)), 'a', 'b')", target), "typed_replace(")
        // `upper` keeps its input type; `substring` and `replace` on CHAR(n) return VARCHAR.
        assertEquals(
            listOf(PType.CHAR, PType.VARCHAR, PType.VARCHAR),
            target.received.map { it.second.code() },
        )
        assertEquals(3, target.received[0].second.length)
    }

    @Test
    fun `typed rule matches a hidden built-in by its name without the system prefix`() {
        val target = TypedTarget()
        assertContains(compile("TRIM(CAST('ab' AS CHAR(3)))", target), "typed_trim(")
        assertEquals(PType.VARCHAR, target.received.single().second.code())
    }

    @Test
    fun `typed rule takes precedence over a rule and an overridden method with the same name`() {
        val sql = compile("upper('ab')", TypedTarget())
        assertContains(sql, "typed_upper(")
        assertFalse(sql.contains("untyped_upper"))
    }

    @Test
    fun `untyped rules and overridden methods still apply without a typed rule`() {
        assertContains(compile("lower('ab')", TypedTarget()), "untyped_lower(")
        assertContains(compile("char_length('ab')", TypedTarget()), "CHAR_LENGTH(")
    }

    @Test
    fun `typed routine rules take precedence over typed name rules`() {
        val target = TypedTarget()
        assertContains(compile("custom_fn(1)", target), "typed_routine(1)")
        assertEquals(listOf("typed_routine" to PType.INTEGER), target.received.map { it.first to it.second.code() })
    }

    @Test
    fun `untyped routine rules take precedence over typed name rules`() {
        val target = TypedTarget()
        assertContains(compile("custom_dispatch(1)", target), "untyped_routine(1)")
        assertTrue(target.received.isEmpty())
    }

    @Test
    fun `typed dispatch receives the dispatch's type`() {
        val target = TypedTarget(typedDispatch = true)
        assertContains(compile("SELECT custom_dispatch(x) AS v FROM payload AS x", target), "typed_dispatch(")
        assertEquals(PType.DYNAMIC, target.received.single().second.code())
    }

    @Test
    fun `plan to ast override of the untyped overload still applies without a typed rule`() {
        val target = FactoryTarget()
        assertContains(compile("lower('ab')", target), "factory_lower(")
        assertContains(compile("upper('ab')", target), "typed_upper(")
    }

    @Test
    fun `plan to ast can override the typed overload`() {
        assertContains(compile("lower('ab')", TypedFactoryTarget()), "factory_lower_string(")
    }

    @Test
    fun `redshift passes the return type to typed rules`() {
        val target = RedshiftTypedTarget()
        assertContains(compile("substring(CAST('ab' AS CHAR(3)), 1)", target), "typed_substring(")
        assertEquals(PType.VARCHAR, target.received.single().code())
    }

    private fun compile(
        query: String,
        target: SqlTarget,
    ): String {
        val errors = PErrorCollector()
        val context = Context.of(errors)
        val statement = PartiQLParser.standard().parse(query, context).statements.single()
        val plan = PartiQLPlanner.standard().plan(statement, session, context).plan
        assertTrue(errors.errors.isEmpty(), errors.errors.joinToString())
        return Scribe(ScribeContext.standard()).compile(plan, session, target).output.value
    }

    /**
     * A target with typed name rules for `upper`, `trim`, `substring`, `replace`, `custom_fn` and `custom_dispatch`; a
     * typed routine rule for `custom_fn`; untyped rules or overrides for `upper` and `lower`; and, unless
     * [typedDispatch], an untyped routine rule for `custom_dispatch`.
     */
    private open class TypedTarget(private val typedDispatch: Boolean = false) : SqlTarget() {
        override val target: String = "Typed"
        override val version: String = "1"
        override val features: SqlFeatures = SqlFeatures.Permissive()

        /** The (name, return type) each typed rule received, in call order. */
        val received = mutableListOf<Pair<String, PType>>()

        override fun getCalls(context: ScribeContext): SqlCalls =
            object : SqlCalls(context) {
                override val rules: Map<String, SqlCallFn> =
                    super.rules + ("lower" to call("untyped_lower"))

                override fun upper(args: SqlArgs): Expr = call("untyped_upper")(args)

                override val typedRules: Map<String, SqlTypedCallFn> =
                    listOf("upper", "trim", "substring", "replace", "custom_fn").associateWith { typed("typed_$it") } +
                        ("custom_dispatch" to typed("typed_dispatch"))

                override val typedRoutineRules: Map<RoutineRef, SqlTypedCallFn> =
                    mapOf(RoutineRef("demo", Name.of("stable", "custom_fn")) to typed("typed_routine"))

                override val routineRules: Map<RoutineRef, SqlCallFn> =
                    if (typedDispatch) {
                        emptyMap()
                    } else {
                        mapOf(RoutineRef("demo", Name.of("stable", "custom_dispatch")) to call("untyped_routine"))
                    }
            }

        override fun rewrite(
            plan: Plan,
            context: ScribeContext,
        ): Plan = plan

        private fun typed(name: String): SqlTypedCallFn =
            { args, returnType ->
                received += name to returnType
                call(name)(args)
            }
    }

    private class FactoryTarget : TypedTarget() {
        override fun planToAst(
            newPlan: Plan,
            session: Session,
            context: ScribeContext,
        ): AstNode =
            object : PlanToAst(session, getCalls(context), context) {
                override fun getFunction(
                    name: String,
                    args: SqlArgs,
                ): Expr = if (name == "lower") call("factory_lower")(args) else super.getFunction(name, args)
            }.apply(newPlan)
    }

    private class TypedFactoryTarget : TypedTarget() {
        override fun planToAst(
            newPlan: Plan,
            session: Session,
            context: ScribeContext,
        ): AstNode =
            object : PlanToAst(session, getCalls(context), context) {
                override fun getFunction(
                    name: String,
                    args: SqlArgs,
                    returnType: PType,
                ): Expr =
                    if (name == "lower" && returnType.code() == PType.STRING) {
                        call("factory_lower_string")(args)
                    } else {
                        super.getFunction(name, args, returnType)
                    }
            }.apply(newPlan)
    }

    private class RedshiftTypedTarget : RedshiftTarget() {
        val received = mutableListOf<PType>()

        override fun getCalls(context: ScribeContext): SqlCalls =
            object : RedshiftCalls(context) {
                override val typedRules: Map<String, SqlTypedCallFn> =
                    mapOf(
                        "substring" to { args, returnType ->
                            received += returnType
                            call("typed_substring")(args)
                        },
                    )
            }
    }

    private fun function(
        name: String,
        parameter: PType,
    ): FnOverload =
        FnOverload.Builder(name)
            .addParameter(parameter)
            .returns(parameter)
            .body { args -> args[0] }
            .build()
}

private fun call(name: String): SqlCallFn =
    { args ->
        exprCall(Identifier.regular(name), args.map { it.expr })
    }
