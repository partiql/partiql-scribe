package org.partiql.scribe.sql

import org.partiql.ast.Ast.exprCall
import org.partiql.ast.Ast.identifier
import org.partiql.ast.Ast.identifierSimple
import org.partiql.ast.Ast.query
import org.partiql.ast.AstNode
import org.partiql.ast.Identifier
import org.partiql.ast.SetQuantifier
import org.partiql.ast.expr.Expr
import org.partiql.plan.Action
import org.partiql.plan.Plan
import org.partiql.plan.RoutineRef
import org.partiql.scribe.ScribeContext
import org.partiql.scribe.problems.ScribeProblem
import org.partiql.spi.catalog.Session
import org.partiql.spi.types.PType
import org.partiql.ast.Identifier as AstIdentifier
import org.partiql.spi.catalog.Identifier as SpiIdentifier

/**
 * Translates a [Plan] to an [AstNode].
 *
 * @param session the current session
 * @param calls the [SqlCalls] to use for translating function calls
 * @param context the [ScribeContext] to use for error reporting and other Scribe-specific context fields
 */
public open class PlanToAst(
    private val session: Session,
    private val calls: SqlCalls,
    private val context: ScribeContext,
) {
    private val listener = context.getProblemListener()

    public open fun apply(plan: Plan): AstNode {
        when (val action = plan.action) {
            is Action.Query -> {
                val transform = getRexConverter(Locals(emptyList()).also { it.root = true })
                val expr = transform.apply(action.rex)
                return query(expr)
            }
            else ->
                listener.reportAndThrow(
                    ScribeProblem.simpleError(
                        ScribeProblem.UNSUPPORTED_OPERATION,
                        "Can only translate a query statement. Received $action",
                    ),
                )
        }
    }

    public open fun getRexConverter(locals: Locals): RexConverter = RexConverter(this, locals, context)

    @JvmOverloads
    public open fun getRelConverter(outer: List<Locals> = emptyList()): RelConverter = RelConverter(this, context, outer)

    public open fun getFunction(
        name: String,
        args: SqlArgs,
    ): Expr = calls.retarget(name, args)

    /**
     * Translates a call given its resolved [returnType]. Uses a [SqlCalls.typedRules] entry for [name] if there is one,
     * else [getFunction] without the return type, so overrides of that overload still apply.
     */
    public open fun getFunction(
        name: String,
        args: SqlArgs,
        returnType: PType,
    ): Expr = calls.typedRule(name)?.invoke(args, returnType) ?: getFunction(name, args)

    internal fun getFunction(
        routineRef: RoutineRef?,
        name: String,
        args: SqlArgs,
        returnType: PType,
    ): Expr = routineRef?.let { calls.retarget(it, args, returnType) } ?: getFunction(name, args, returnType)

    internal fun getJson(call: JsonCall): Expr = calls.json(call)

    internal fun getAggregate(
        routineRef: RoutineRef?,
        name: String,
        args: SqlArgs,
        distinct: Boolean,
    ): Expr =
        routineRef?.let { calls.retargetAggregate(it, args, distinct) }
            ?: exprCall(
                function = Identifier.regular(name),
                args = args.map { it.expr },
                setq = if (distinct) SetQuantifier.DISTINCT() else null,
            )

    public open fun getGlobal(ref: SpiIdentifier): AstIdentifier? {
        val currentCatalogName = session.getCatalog()
        val currentCatalog = session.getCatalogs().getCatalog(currentCatalogName)
        val resolved = currentCatalog?.resolveTable(session, ref) ?: return null
        return when (resolved.hasNamespace()) {
            true ->
                identifier(
                    qualifier =
                        listOf(identifierSimple(currentCatalogName, isRegular = false)) +
                            resolved.getNamespace().getLevels().map {
                                identifierSimple(it, isRegular = false)
                            },
                    identifier = identifierSimple(resolved.getName(), isRegular = false),
                )
            false ->
                identifier(
                    qualifier = listOf(identifierSimple(currentCatalogName, isRegular = false)),
                    identifier = identifierSimple(resolved.getName(), isRegular = false),
                )
        }
    }
}
