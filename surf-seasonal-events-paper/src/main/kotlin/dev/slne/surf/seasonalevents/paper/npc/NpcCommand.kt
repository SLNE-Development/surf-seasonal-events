package dev.slne.surf.seasonalevents.paper.npc

import dev.jorel.commandapi.CommandAPIPaper
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.kotlindsl.argument
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.slne.surf.api.core.command.args.awaiting
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.paper.command.executors.anyExecutorSuspend
import dev.slne.surf.npc.api.npc.Npc
import dev.slne.surf.seasonalevents.api.event.SeasonalEvent
import dev.slne.surf.seasonalevents.api.result.UpdateEventResult
import dev.slne.surf.seasonalevents.core.client.rpc.RpcOutcome
import dev.slne.surf.seasonalevents.core.client.rpc.eventRpc
import dev.slne.surf.seasonalevents.core.client.rpc.rpcCall
import dev.slne.surf.seasonalevents.paper.command.argument.SeasonalEventArgument
import dev.slne.surf.seasonalevents.paper.command.message
import dev.slne.surf.seasonalevents.paper.command.unavailableMessage
import dev.slne.surf.seasonalevents.paper.i18n.language
import dev.slne.surf.seasonalevents.paper.i18n.sendTranslated
import dev.slne.surf.seasonalevents.paper.i18n.translate
import dev.slne.surf.seasonalevents.paper.render.ViewService
import dev.slne.surf.seasonalevents.paper.util.permission.SeasonalEventsPermissions
import net.kyori.adventure.audience.Audience

/**
 * `npc <event> <npc> [remove]`: links a surf-npc NPC to an event, so clicking it talks to the player about
 * their progress, or removes the link again. An event has at most one NPC; linking another one replaces it.
 * While linked, players see the event's blocks only after talking to the NPC once. Only registered when
 * [EventNpcs.enabled].
 */
internal fun CommandTree.npcSubcommand() = literalArgument("npc") {
    withPermission(SeasonalEventsPermissions.COMMAND_NPC)
    argument(SeasonalEventArgument("event")) {
        stringArgument("npc") {
            replaceSuggestions(ArgumentSuggestions.strings { NpcLinks.names().toTypedArray() })

            anyExecutorSuspend { sender, args -> sender.link(args.npc(sender), args.awaiting("event")) }

            literalArgument("remove") {
                anyExecutorSuspend { sender, args -> sender.unlink(args.npc(sender), args.awaiting("event")) }
            }
        }
    }
}

/** Reads the `npc` argument; an unknown name becomes a normal command error in the [sender]'s language. */
private fun CommandArguments.npc(sender: Audience): Npc {
    val name = this["npc"] as String
    return NpcLinks.find(name) ?: throw CommandAPIPaper.failWithAdventureComponent(
        translate(sender.language(), "seasonal-events.npc.unknown", "npc" to name),
    )
}

/**
 * Stores the link at the event first, which is the authority, then on the NPC. If the NPC cannot be
 * written, the event gets its previous NPC back, so it is never gated behind an NPC that does not answer.
 */
private suspend fun Audience.link(npc: Npc, event: SeasonalEvent) {
    val previous = event.npcName
    if (!setNpc(event, npc.uniqueName)) return

    try {
        NpcLinks.link(npc, event)
    } catch (e: Exception) {
        log.atWarning().withCause(e).log("Could not link NPC %s to event %s", npc.uniqueName, event.name)
        setNpc(event, previous)
        return sendTranslated("seasonal-events.npc.link-failed")
    }
    // The previous NPC no longer talks for the event; its leftover property is only cleaned up.
    val replaced = previous?.takeIf { it != npc.uniqueName }
    if (replaced != null) NpcLinks.find(replaced)?.let { runCatching { NpcLinks.unlink(it) } }

    if (replaced != null) {
        sendTranslated("seasonal-events.npc.linked-replacing", "npc" to npc.uniqueName, "event" to event.name, "previous" to replaced)
    } else {
        sendTranslated("seasonal-events.npc.linked", "npc" to npc.uniqueName, "event" to event.name)
    }
}

private suspend fun Audience.unlink(npc: Npc, event: SeasonalEvent) {
    if (event.npcName != npc.uniqueName) {
        return sendTranslated("seasonal-events.npc.not-linked", "npc" to npc.uniqueName, "event" to event.name)
    }
    if (!setNpc(event, null)) return
    // The event no longer points to the NPC, so a failure here leaves only a harmless leftover property.
    runCatching { NpcLinks.unlink(npc) }
    sendTranslated("seasonal-events.npc.unlinked", "npc" to npc.uniqueName)
}

/**
 * Stores [npcName] as the NPC of [event] and reloads every view, so blocks appear or vanish right away.
 * Returns false and tells the sender if it failed.
 */
private suspend fun Audience.setNpc(event: SeasonalEvent, npcName: String?): Boolean {
    val outcome = rpcCall { eventRpc.setNpc(event.id, npcName) }
    if (outcome !is RpcOutcome.Ok) {
        sendMessage(unavailableMessage(language()))
        return false
    }
    if (outcome.value !is UpdateEventResult.Success) {
        sendMessage(outcome.value.message(language()))
        return false
    }
    ViewService.reloadAll()
    return true
}

private val log = logger()
