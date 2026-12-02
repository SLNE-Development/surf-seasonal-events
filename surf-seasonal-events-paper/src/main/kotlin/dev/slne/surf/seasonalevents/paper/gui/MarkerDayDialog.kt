@file:Suppress("UnstableApiUsage")

package dev.slne.surf.seasonalevents.paper.gui

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.api.paper.dialog.base
import dev.slne.surf.api.paper.dialog.dialog
import dev.slne.surf.api.paper.dialog.type
import dev.slne.surf.seasonalevents.api.marker.EventMarker
import dev.slne.surf.seasonalevents.api.result.MarkerDayResult
import dev.slne.surf.seasonalevents.core.client.rpc.RpcOutcome
import dev.slne.surf.seasonalevents.core.client.rpc.markerRpc
import dev.slne.surf.seasonalevents.core.client.rpc.rpcCall
import dev.slne.surf.seasonalevents.paper.command.message
import dev.slne.surf.seasonalevents.paper.command.unavailableMessage
import dev.slne.surf.seasonalevents.paper.i18n.translate
import dev.slne.surf.seasonalevents.paper.plugin
import dev.slne.surf.seasonalevents.paper.render.ViewService
import dev.slne.surf.seasonalevents.paper.time.DayInput
import io.papermc.paper.dialog.Dialog
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import java.time.LocalDate

// Dialog of the marker tool to pin a marker to a day, in the viewer's language. Built per show, because its
// click callback works once.

private const val DAY_KEY = "day"

/** Asks for the day [marker] is the hiding spot for (`dd.MM.yyyy`, empty for the random pool). */
fun markerDayDialog(language: String, marker: EventMarker, error: Component? = null): Dialog = dialog {
    base {
        title { append(translate(language, "seasonal-events.dialog.marker-day.title")) }
        body {
            plainMessage { append(translate(language, "seasonal-events.dialog.marker-day.body-1")) }
            plainMessage { append(translate(language, "seasonal-events.dialog.marker-day.body-2")) }
            plainMessage { append(translate(language, "seasonal-events.dialog.marker-day.format")) }
            if (error != null) plainMessage { append(error) }
        }
        input {
            text(DAY_KEY) {
                label { append(translate(language, "seasonal-events.dialog.day-label")) }
                initial(marker.day?.let(LootItems::formatDay).orEmpty())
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
                        val day = if (input.isEmpty()) {
                            null
                        } else {
                            DayInput.parse(input) ?: return@customPlayerClick player.showDialog(
                                markerDayDialog(
                                    language,
                                    marker,
                                    translate(language, "seasonal-events.dialog.invalid-date", "input" to input),
                                ),
                            )
                        }
                        plugin.launch { setDay(player, language, marker, day) }
                    }
                }
            }
            no { label { append(translate(language, "seasonal-events.dialog.cancel")) } }
        }
    }
}

private suspend fun setDay(player: Player, language: String, marker: EventMarker, day: LocalDate?) {
    val outcome = rpcCall { markerRpc.setDay(marker.id, day) }
    if (outcome !is RpcOutcome.Ok) return player.sendMessage(unavailableMessage(language))

    val result = outcome.value
    if (result is MarkerDayResult.DayTaken) {
        withContext(plugin.entityDispatcher(player)) {
            player.showDialog(markerDayDialog(language, marker, translate(language, "seasonal-events.dialog.marker-day.taken")))
        }
        return
    }
    player.sendMessage(result.message(language))
    if (result is MarkerDayResult.Success) ViewService.reloadAfterMarkerChange(marker.eventId)
}
