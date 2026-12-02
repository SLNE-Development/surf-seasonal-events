package dev.slne.surf.seasonalevents.paper.command

import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.CommandAPIPaper
import dev.jorel.commandapi.kotlindsl.argument
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.jorel.commandapi.kotlindsl.multiLiteralArgument
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.slne.surf.api.core.command.args.awaiting
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.lifetime
import dev.slne.surf.api.paper.command.args.MiniMessageArgument
import dev.slne.surf.api.paper.command.executors.anyExecutorSuspend
import dev.slne.surf.api.paper.command.executors.playerExecutorSuspend
import dev.slne.surf.seasonalevents.api.event.EventMode
import dev.slne.surf.seasonalevents.api.event.EventState
import dev.slne.surf.seasonalevents.api.event.SeasonalEvent
import dev.slne.surf.seasonalevents.api.progress.PlayerStatus
import dev.slne.surf.seasonalevents.api.result.StartEventResult
import dev.slne.surf.seasonalevents.core.client.rpc.RpcOutcome
import dev.slne.surf.seasonalevents.core.client.rpc.eventRpc
import dev.slne.surf.seasonalevents.core.client.rpc.progressRpc
import dev.slne.surf.seasonalevents.core.client.rpc.rpcCall
import dev.slne.surf.seasonalevents.paper.command.argument.SeasonalEventArgument
import dev.slne.surf.seasonalevents.paper.gui.openLootOverview
import dev.slne.surf.seasonalevents.paper.i18n.language
import dev.slne.surf.seasonalevents.paper.i18n.sendTranslated
import dev.slne.surf.seasonalevents.paper.i18n.translate
import dev.slne.surf.seasonalevents.paper.npc.EventNpcs
import dev.slne.surf.seasonalevents.paper.npc.NpcLinks
import dev.slne.surf.seasonalevents.paper.npc.npcSubcommand
import dev.slne.surf.seasonalevents.paper.plugin
import dev.slne.surf.seasonalevents.paper.render.ViewService
import dev.slne.surf.seasonalevents.paper.time.DateArgumentParser
import dev.slne.surf.seasonalevents.paper.util.permission.SeasonalEventsPermissions
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import java.time.Instant
import kotlin.time.Duration.Companion.minutes

/** `/seasonalevents`: staff commands to manage seasonal events. Messages live in `EventMessages.kt`. */
fun seasonalEventsCommand() = commandTree("seasonalevents") {
    withPermission(SeasonalEventsPermissions.COMMAND_SEASONAL_EVENTS)

    // Without a subcommand: the player's own progress in the active event.
    playerExecutorSuspend { player, _ -> player.showStatus() }

    literalArgument("list") {
        withPermission(SeasonalEventsPermissions.COMMAND_LIST)
        anyExecutorSuspend { sender, _ -> sender.reply({ eventRpc.findAll() }, ::eventListMessage) }
    }

    literalArgument("info") {
        withPermission(SeasonalEventsPermissions.COMMAND_INFO)
        argument(SeasonalEventArgument("event")) {
            anyExecutorSuspend { sender, args -> sender.sendMessage(eventInfoMessage(sender.language(), args.awaiting("event"))) }
        }
    }

    // create <name> <daily|collect> <markerLimit> [dailyLimit]
    literalArgument("create") {
        withPermission(SeasonalEventsPermissions.COMMAND_CREATE)
        stringArgument("name") {
            multiLiteralArgument("mode", "daily", "collect") {
                integerArgument("markerLimit", min = 1) {
                    anyExecutorSuspend { sender, args -> sender.create(args, dailyLimit = 0) }
                    integerArgument("dailyLimit", min = 0) {
                        anyExecutorSuspend { sender, args -> sender.create(args, args["dailyLimit"] as Int) }
                    }
                }
            }
        }
    }

    literalArgument("displayname") {
        withPermission(SeasonalEventsPermissions.COMMAND_EDIT)
        argument(SeasonalEventArgument("event")) {
            // Parsed with the surf MiniMessage tags; a broken tag fails right here.
            argument(MiniMessageArgument("displayName", greedy = true)) {
                anyExecutorSuspend { sender, args ->
                    val event: SeasonalEvent = args.awaiting("event")
                    val displayName = args["displayName"] as Component
                    sender.reply({ eventRpc.setDisplayName(event.id, displayName) }) { language, result -> result.message(language) }
                }
            }
        }
    }

    // start <event> [end]
    literalArgument("start") {
        withPermission(SeasonalEventsPermissions.COMMAND_START)
        argument(SeasonalEventArgument("event")) {
            anyExecutorSuspend { sender, args -> sender.start(args.awaiting("event"), endsAt = null) }
            greedyStringArgument("end") {
                anyExecutorSuspend { sender, args -> sender.start(args.awaiting("event"), sender.parseEnd(args)) }
            }
        }
    }

    // setend <event> <date|none>
    literalArgument("setend") {
        withPermission(SeasonalEventsPermissions.COMMAND_EDIT)
        argument(SeasonalEventArgument("event")) {
            greedyStringArgument("end") {
                anyExecutorSuspend { sender, args ->
                    val event: SeasonalEvent = args.awaiting("event")
                    val endsAt = sender.parseEnd(args)
                    sender.reply({ eventRpc.setEnd(event.id, endsAt) }) { language, result -> result.message(language) }
                }
            }
        }
    }

    // loot <event>: opens the loot package GUI
    literalArgument("loot") {
        withPermission(SeasonalEventsPermissions.COMMAND_LOOT)
        argument(SeasonalEventArgument("event")) {
            playerExecutorSuspend { player, args ->
                val event: SeasonalEvent = args.awaiting("event")
                if (event.state == EventState.ENDED) {
                    return@playerExecutorSuspend player.sendMessage(lootOfEndedEventMessage(player.language(), event.name))
                }
                openLootOverview(player, event)
            }
        }
    }

    // copyloot <from> <to>: copies all packages, e.g. to reuse last year's loot
    literalArgument("copyloot") {
        withPermission(SeasonalEventsPermissions.COMMAND_LOOT)
        argument(SeasonalEventArgument("from")) {
            argument(SeasonalEventArgument("to")) {
                anyExecutorSuspend { sender, args -> sender.copyLoot(args.awaiting("from"), args.awaiting("to")) }
            }
        }
    }

    // edit <event>: toggles edit mode and the marker tool
    literalArgument("edit") {
        withPermission(SeasonalEventsPermissions.COMMAND_EDIT)
        argument(SeasonalEventArgument("event")) {
            playerExecutorSuspend { player, args -> player.toggleEditMode(args.awaiting("event")) }
        }
    }

    // restore <event>: puts all real blocks back (asks for confirmation)
    literalArgument("restore") {
        withPermission(SeasonalEventsPermissions.COMMAND_RESTORE)
        argument(SeasonalEventArgument("event")) {
            anyExecutorSuspend { sender, args -> sender.confirmRestore(args.awaiting("event")) }
        }
    }

    literalArgument("stop") {
        withPermission(SeasonalEventsPermissions.COMMAND_STOP)
        anyExecutorSuspend { sender, _ -> sender.confirmStop() }
    }

    literalArgument("delete") {
        withPermission(SeasonalEventsPermissions.COMMAND_DELETE)
        argument(SeasonalEventArgument("event")) {
            anyExecutorSuspend { sender, args ->
                val event: SeasonalEvent = args.awaiting("event")
                sender.confirm(
                    "seasonal-events.delete.confirm",
                    SeasonalEventsPermissions.COMMAND_DELETE,
                    "event" to event.name,
                ) {
                    reply({ eventRpc.delete(event.id) }) { language, result -> result.message(language, event.name) }
                    ViewService.reloadAll()
                }
            }
        }
    }

    // npc <event> <npc> [remove]: only with surf-npc, whose classes are missing otherwise
    if (EventNpcs.enabled) npcSubcommand()
}

/**
 * Runs an RPC call and sends its message in the receiver's language, or the "unavailable" message if the
 * microservice is down.
 */
internal suspend fun <T> Audience.reply(call: suspend () -> T, message: (language: String, result: T) -> Component) {
    val language = language()
    when (val outcome = rpcCall(call)) {
        is RpcOutcome.Ok -> sendMessage(message(language, outcome.value))
        is RpcOutcome.Unavailable -> sendMessage(unavailableMessage(language))
    }
}

/** Reads the `end` argument; an invalid date becomes a normal command error in this sender's language. */
private fun Audience.parseEnd(args: CommandArguments): Instant? = try {
    DateArgumentParser.parse(args["end"] as String)
} catch (_: IllegalArgumentException) {
    throw CommandAPIPaper.failWithAdventureComponent(
        translate(language(), "seasonal-events.command.invalid-date", "example" to DateArgumentParser.EXAMPLE),
    )
}

/**
 * Asks for confirmation with the question of [questionKey] (with [placeholders]) followed by a clickable
 * button (`{button}` in the text). The click works once, within one minute, and only for someone holding
 * [permission]; [action] then runs on the plugin scope.
 */
internal fun Audience.confirm(
    questionKey: String,
    permission: String,
    vararg placeholders: Pair<String, Any?>,
    action: suspend Audience.() -> Unit,
) {
    val language = language()
    val button = buildText {
        append(translate(language, "seasonal-events.confirm.button"))
        hoverEvent(translate(language, "seasonal-events.confirm.hover"))
        clickCallbackWithOptions {
            requiresPermission(permission)
            callback { clicker -> plugin.launch { clicker.action() } }
            options { uses(1).lifetime(1.minutes) }
        }
    }
    sendMessage(translate(language, questionKey, *placeholders, "button" to button))
}

private suspend fun Audience.create(args: CommandArguments, dailyLimit: Int) {
    val name = args["name"] as String
    val mode = EventMode.valueOf((args["mode"] as String).uppercase())
    val markerLimit = args["markerLimit"] as Int
    reply({ eventRpc.create(name, mode, markerLimit, dailyLimit) }) { language, result -> result.message(language, name) }
}

private suspend fun Audience.start(event: SeasonalEvent, endsAt: Instant?) {
    val language = language()
    val outcome = rpcCall { eventRpc.start(event.id, endsAt) }
    if (outcome !is RpcOutcome.Ok) return sendMessage(unavailableMessage(language))
    sendMessage(outcome.value.message(language, event))
    ViewService.reloadAll()

    // While an NPC is required, nobody sees a block without it, so a missing NPC must not go unnoticed.
    val started = (outcome.value as? StartEventResult.Success)?.event ?: return
    if (!started.npcVisitRequired) return
    if (!EventNpcs.enabled) return sendTranslated("seasonal-events.start.npc-plugin-missing", "npc" to started.npcName)
    NpcLinks.missingNpcWarning(language, started)?.let(::sendMessage)
}

private suspend fun Audience.confirmStop() {
    val active = when (val outcome = rpcCall { eventRpc.getActiveEvent() }) {
        is RpcOutcome.Unavailable -> return sendMessage(unavailableMessage(language()))
        is RpcOutcome.Ok -> outcome.value ?: return sendTranslated("seasonal-events.common.no-active-event")
    }

    confirm("seasonal-events.stop.confirm", SeasonalEventsPermissions.COMMAND_STOP, "event" to active.name) {
        // Do not stop a different event that was started after the confirmation was sent.
        val current = rpcCall { eventRpc.getActiveEvent() }
        if (current is RpcOutcome.Ok && current.value?.id != active.id) {
            return@confirm sendTranslated("seasonal-events.stop.no-longer-active", "event" to active.name)
        }
        reply({ eventRpc.stop() }) { language, result -> result.message(language) }
        ViewService.reloadAll()
    }
}

/**
 * Shows the player's progress. If the event has just ended (the microservice ends it lazily on this
 * call), the player's blocks are removed right away instead of on the next ticker run.
 */
private suspend fun Player.showStatus() {
    val language = language()
    val outcome = rpcCall { progressRpc.getStatus(uniqueId) }
    if (outcome !is RpcOutcome.Ok) return sendMessage(unavailableMessage(language))

    sendMessage(outcome.value.message(language))
    if (outcome.value == PlayerStatus.NoActiveEvent && ViewService.cache.markers(uniqueId).isNotEmpty()) {
        ViewService.reload(this)
    }
}
