package dev.slne.surf.seasonalevents.paper.command

import dev.slne.surf.seasonalevents.api.event.EventState
import dev.slne.surf.seasonalevents.api.event.SeasonalEvent
import dev.slne.surf.seasonalevents.api.result.UpdateLootResult
import dev.slne.surf.seasonalevents.core.client.rpc.RpcOutcome
import dev.slne.surf.seasonalevents.core.client.rpc.lootRpc
import dev.slne.surf.seasonalevents.core.client.rpc.rpcCall
import dev.slne.surf.seasonalevents.paper.i18n.language
import dev.slne.surf.seasonalevents.paper.i18n.translate
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

// Logic of `copyloot`; the command tree is in SeasonalEventsCommand.kt.

/**
 * Copies every package of [from] into [to], e.g. to reuse last year's Christmas loot. Fixed days are not
 * copied, because they belong to a specific year; they have to be set again in the target event.
 */
internal suspend fun Audience.copyLoot(from: SeasonalEvent, to: SeasonalEvent) {
    val language = language()
    if (from.id == to.id) return sendMessage(translate(language, "seasonal-events.copyloot.same-event"))
    if (to.state == EventState.ENDED) return sendMessage(lootOfEndedEventMessage(language, to.name))

    val source = rpcCall { lootRpc.findByEvent(from.id) }
    if (source !is RpcOutcome.Ok) return sendMessage(unavailableMessage(language))
    if (source.value.isEmpty()) return sendMessage(translate(language, "seasonal-events.copyloot.no-packages", "event" to from.name))

    var copied = 0
    for (original in source.value) {
        val created = rpcCall { lootRpc.create(to.id, original.name) }
        if (created !is RpcOutcome.Ok) break
        val copy = (created.value as? UpdateLootResult.Success)?.lootPackage ?: break

        if (original.items.isNotEmpty()) {
            val saved = rpcCall { lootRpc.save(copy.id, expectedItems = copy.items, items = original.items) }
            if ((saved as? RpcOutcome.Ok)?.value !is UpdateLootResult.Success) break
        }
        copied++
    }

    val skippedDays = source.value.count { it.fixedDay != null }
    val placeholders = arrayOf(
        "count" to "$copied/${source.value.size}",
        "from" to from.name,
        "to" to to.name,
    )
    var message = if (copied == source.value.size) {
        translate(language, "seasonal-events.copyloot.copied", *placeholders)
    } else {
        translate(language, "seasonal-events.copyloot.copied-partly", *placeholders)
    }
    if (skippedDays > 0) {
        message = message.append(Component.newline())
            .append(translate(language, "seasonal-events.copyloot.fixed-days-skipped", "count" to skippedDays))
    }
    sendMessage(message)
}
