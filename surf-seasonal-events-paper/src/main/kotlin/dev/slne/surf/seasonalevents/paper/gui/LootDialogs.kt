@file:Suppress("UnstableApiUsage")

package dev.slne.surf.seasonalevents.paper.gui

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.api.paper.dialog.base
import dev.slne.surf.api.paper.dialog.dialog
import dev.slne.surf.api.paper.dialog.type
import dev.slne.surf.seasonalevents.api.event.SeasonalEvent
import dev.slne.surf.seasonalevents.api.loot.LootPackage
import dev.slne.surf.seasonalevents.api.result.UpdateLootResult
import dev.slne.surf.seasonalevents.core.client.rpc.RpcOutcome
import dev.slne.surf.seasonalevents.core.client.rpc.lootRpc
import dev.slne.surf.seasonalevents.core.client.rpc.rpcCall
import dev.slne.surf.seasonalevents.paper.command.message
import dev.slne.surf.seasonalevents.paper.command.unavailableMessage
import dev.slne.surf.seasonalevents.paper.i18n.language
import dev.slne.surf.seasonalevents.paper.i18n.translate
import dev.slne.surf.seasonalevents.paper.plugin
import dev.slne.surf.seasonalevents.paper.time.DayInput
import io.papermc.paper.dialog.Dialog
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import java.time.LocalDate

// Dialogs of the loot editor, in the viewer's language. Built per show, because their click callbacks work once.

private const val DAY_KEY = "day"

/** Asks for the fixed day of [lootPackage] (`dd.MM.yyyy`, empty for none), then reopens the editor. */
fun fixedDayDialog(language: String, event: SeasonalEvent, lootPackage: LootPackage, error: Component? = null): Dialog = dialog {
    base {
        title { append(translate(language, "seasonal-events.dialog.fixed-day.title", "package" to lootPackage.name)) }
        body {
            plainMessage { append(translate(language, "seasonal-events.dialog.fixed-day.body")) }
            plainMessage { append(translate(language, "seasonal-events.dialog.fixed-day.format")) }
            if (error != null) plainMessage { append(error) }
        }
        input {
            text(DAY_KEY) {
                label { append(translate(language, "seasonal-events.dialog.day-label")) }
                initial(lootPackage.fixedDay?.let(LootItems::formatDay).orEmpty())
                maxLength(10)
            }
        }
    }
    type {
        confirmation {
            yes {
                label { append(translate(language, "seasonal-events.dialog.save")) }
                action {
                    customPlayerClick { response, player ->
                        val input = response.getText(DAY_KEY).orEmpty().trim()
                        val day = parseDay(input)
                            ?: return@customPlayerClick player.showDialog(
                                fixedDayDialog(
                                    language,
                                    event,
                                    lootPackage,
                                    translate(language, "seasonal-events.dialog.invalid-date", "input" to input),
                                ),
                            )
                        plugin.launch { setFixedDay(player, event, lootPackage, day.value) }
                    }
                }
            }
            no {
                label { append(translate(language, "seasonal-events.dialog.cancel")) }
                action { playerCallback { player -> reopenEditor(player, event, lootPackage.id) } }
            }
        }
    }
}

/** Asks whether [lootPackage] should really be deleted; afterwards the overview opens. */
fun deletePackageDialog(language: String, event: SeasonalEvent, lootPackage: LootPackage): Dialog = dialog {
    base {
        title { append(translate(language, "seasonal-events.dialog.delete-package.title")) }
        body {
            plainMessage { append(translate(language, "seasonal-events.dialog.delete-package.question", "package" to lootPackage.name)) }
            plainMessage { append(translate(language, "seasonal-events.dialog.delete-package.note")) }
        }
    }
    type {
        confirmation {
            yes {
                label { append(translate(language, "seasonal-events.dialog.delete-package.confirm")) }
                action {
                    playerCallback { player ->
                        plugin.launch {
                            val outcome = rpcCall { lootRpc.delete(lootPackage.id) }
                            player.sendMessage(
                                if (outcome is RpcOutcome.Ok) outcome.value.message(language) else unavailableMessage(language),
                            )
                            withContext(plugin.entityDispatcher(player)) { openLootOverview(player, event) }
                        }
                    }
                }
            }
            no {
                label { append(translate(language, "seasonal-events.dialog.cancel")) }
                action { playerCallback { player -> reopenEditor(player, event, lootPackage.id) } }
            }
        }
    }
}

/** Wraps the result so "no fixed day" (null) can be told apart from invalid input. */
private class Day(val value: LocalDate?)

private fun parseDay(input: String): Day? {
    if (input.isEmpty()) return Day(null)
    return DayInput.parse(input)?.let(::Day)
}

private suspend fun setFixedDay(player: Player, event: SeasonalEvent, lootPackage: LootPackage, day: LocalDate?) {
    val language = player.language()
    val outcome = rpcCall { lootRpc.setFixedDay(lootPackage.id, day) }
    if (outcome !is RpcOutcome.Ok) return player.sendMessage(unavailableMessage(language))

    val result = outcome.value
    if (result is UpdateLootResult.FixedDayTaken) {
        withContext(plugin.entityDispatcher(player)) {
            player.showDialog(
                fixedDayDialog(language, event, lootPackage, translate(language, "seasonal-events.dialog.fixed-day.taken")),
            )
        }
        return
    }
    player.sendMessage(result.message(language))
    reopenEditor(player, event, lootPackage.id)
}

/**
 * Makes [lootPackage] the reward of the event's NPC or turns that off again, then reopens the editor.
 * The NPC hands the reward out from the package's fixed day on, so that day has to be set first.
 */
fun toggleNpcReward(player: Player, event: SeasonalEvent, lootPackage: LootPackage) {
    plugin.launch {
        val language = player.language()
        val outcome = rpcCall { lootRpc.setNpcReward(lootPackage.id, !lootPackage.npcReward) }
        if (outcome !is RpcOutcome.Ok) return@launch player.sendMessage(unavailableMessage(language))
        player.sendMessage(outcome.value.message(language))
        reopenEditor(player, event, lootPackage.id)
    }
}

/** Loads the package again, so the editor shows the saved state, and opens it. */
private fun reopenEditor(player: Player, event: SeasonalEvent, packageId: ULong) {
    plugin.launch {
        val lootPackage = (rpcCall { lootRpc.findByEvent(event.id) } as? RpcOutcome.Ok)?.value?.firstOrNull { it.id == packageId }
        withContext(plugin.entityDispatcher(player)) {
            if (lootPackage == null) openLootOverview(player, event) else LootEditor.open(player, event, lootPackage)
        }
    }
}
