package dev.slne.surf.seasonalevents.paper.command

import dev.slne.surf.seasonalevents.api.event.EventMode
import dev.slne.surf.seasonalevents.api.marker.MarkerPosition
import dev.slne.surf.seasonalevents.api.result.MarkResult
import dev.slne.surf.seasonalevents.api.result.MarkerDayResult
import dev.slne.surf.seasonalevents.api.result.RestoreResult
import dev.slne.surf.seasonalevents.api.result.UnmarkResult
import dev.slne.surf.seasonalevents.paper.gui.LootItems
import dev.slne.surf.seasonalevents.paper.i18n.translate
import net.kyori.adventure.text.Component

// Chat messages of the marker tool and `restore`, one per result type.

private val MarkerPosition.text get() = "$x, $y, $z"

/** E.g. "Block markiert (3/4) bei 12, 64, -30". */
private fun markerMessage(language: String, key: String, count: Int, limit: Int, position: MarkerPosition) =
    translate(language, key, "count" to "$count/$limit", "position" to position.text)

fun MarkResult.message(language: String): Component = when (this) {
    is MarkResult.Success ->
        markerMessage(language, "seasonal-events.marker.marked", markerCount, markerLimit, marker.position)
    is MarkResult.LimitReached -> translate(language, "seasonal-events.marker.limit-reached", "limit" to limit.toString())
    is MarkResult.NotEnoughPackages -> packageShortageMessage(
        language,
        "seasonal-events.marker.not-enough-packages-mark",
        filled,
        needed,
        EventMode.COLLECT,
    )
    MarkResult.AlreadyMarked -> translate(language, "seasonal-events.marker.already-marked")
    MarkResult.EventEnded -> translate(language, "seasonal-events.marker.mark-event-ended")
    MarkResult.NotFound -> translate(language, "seasonal-events.marker.tool-event-not-found")
}

/** A block with stored contents or data (chest, sign, banner …) would lose them when it is marked. */
fun unsupportedBlockMessage(language: String): Component = translate(language, "seasonal-events.marker.unsupported-block")

fun UnmarkResult.message(language: String): Component = when (this) {
    is UnmarkResult.Success ->
        markerMessage(language, "seasonal-events.marker.unmarked", markerCount, markerLimit, marker.position)
    UnmarkResult.NotMarked -> translate(language, "seasonal-events.marker.not-marked")
}

fun MarkerDayResult.message(language: String): Component = when (this) {
    is MarkerDayResult.Success -> when (val day = marker.day) {
        null -> translate(language, "seasonal-events.marker.day-random", "position" to marker.position.text)
        else -> translate(
            language,
            "seasonal-events.marker.day-set",
            "position" to marker.position.text,
            "day" to LootItems.formatDay(day),
        )
    }

    MarkerDayResult.NotFound -> translate(language, "seasonal-events.marker.not-found")
    MarkerDayResult.NotDailyEvent -> translate(language, "seasonal-events.marker.not-daily-event")
    MarkerDayResult.DayTaken -> translate(language, "seasonal-events.marker.day-taken")
    MarkerDayResult.EventEnded -> translate(language, "seasonal-events.marker.event-ended")
    is MarkerDayResult.NotEnoughPackages -> packageShortageMessage(
        language,
        "seasonal-events.marker.not-enough-packages-day",
        filled,
        needed,
        EventMode.DAILY,
    )
}

fun RestoreResult.message(language: String, eventName: String): Component = when (this) {
    is RestoreResult.Success ->
        translate(language, "seasonal-events.restore.success", "count" to markers.size.toString(), "event" to eventName)
    RestoreResult.IsActive -> translate(language, "seasonal-events.restore.is-active")
    RestoreResult.NotFound -> eventNotFoundMessage(language)
}
