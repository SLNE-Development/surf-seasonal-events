package dev.slne.surf.seasonalevents.paper.command

import dev.slne.surf.api.core.util.dateTimeFormatter
import dev.slne.surf.seasonalevents.api.SeasonalTime
import dev.slne.surf.seasonalevents.api.event.EventMode
import dev.slne.surf.seasonalevents.api.event.EventState
import dev.slne.surf.seasonalevents.api.event.SeasonalEvent
import dev.slne.surf.seasonalevents.api.result.CreateEventResult
import dev.slne.surf.seasonalevents.api.result.DeleteEventResult
import dev.slne.surf.seasonalevents.api.result.StartEventResult
import dev.slne.surf.seasonalevents.api.result.StopEventResult
import dev.slne.surf.seasonalevents.api.result.UpdateEventResult
import dev.slne.surf.seasonalevents.paper.i18n.plain
import dev.slne.surf.seasonalevents.paper.i18n.translate
import dev.slne.surf.seasonalevents.paper.i18n.translatedPagination
import net.kyori.adventure.text.Component
import java.time.Instant

// Chat messages of /seasonalevents, one per result type. Texts: i18n/seasonal-events/*.yml

private val eventDateTime = dateTimeFormatter.withZone(SeasonalTime.ZONE)

/** The instant as event-local date and time, e.g. "24.12.2026 23:59"; null stays null. */
internal fun Instant?.formattedOrNull(): String? = this?.let(eventDateTime::format)

/** The instant as event-local date and time, or "-" for null. */
internal fun Instant?.formatted(): String = formattedOrNull() ?: "-"

/** The state's name in the color that signals it. */
private fun EventState.text(language: String): Component = translate(
    language,
    when (this) {
        EventState.DRAFT -> "seasonal-events.state.draft"
        EventState.ACTIVE -> "seasonal-events.state.active"
        EventState.ENDED -> "seasonal-events.state.ended"
    },
)

/** The mode's name as a plain word. */
internal fun EventMode.text(language: String): String = plain(
    language,
    when (this) {
        EventMode.DAILY -> "seasonal-events.mode.daily"
        EventMode.COLLECT -> "seasonal-events.mode.collect"
    },
)

fun unavailableMessage(language: String): Component = translate(language, "seasonal-events.common.unavailable")

/** The common "this event no longer exists" error. */
internal fun eventNotFoundMessage(language: String): Component = translate(language, "seasonal-events.common.event-not-found")

fun eventListMessage(language: String, events: List<SeasonalEvent>): Component {
    if (events.isEmpty()) return translate(language, "seasonal-events.list.empty")

    return translatedPagination<SeasonalEvent>(language) {
        title { append(translate(language, "seasonal-events.list.title", "count" to events.size)) }
        rowRendererSimple { event ->
            translate(
                language,
                "seasonal-events.list.entry",
                "name" to event.name,
                "display-name" to event.displayName,
                "mode" to event.mode.text(language),
                "state" to event.state.text(language),
            )
        }
    }.renderComponent(events.sortedByDescending { it.createdAt })
}

/** Framed panel titled with the event's display name, one line per entry of the non-empty [rows]. */
internal fun eventPanel(language: String, event: SeasonalEvent, rows: List<Component>): Component =
    translatedPagination<Component>(language) {
        title = event.displayName
        resultsPerPage = rows.size
        rowRendererSimple { it }
    }.renderComponent(rows)

fun eventInfoMessage(language: String, event: SeasonalEvent): Component {
    fun row(name: String, vararg placeholders: Pair<String, Any?>) =
        translate(language, "seasonal-events.info.$name", *placeholders)

    return eventPanel(
        language,
        event,
        listOf(
            row("name", "name" to event.name),
            row("mode", "mode" to event.mode.text(language)),
            row("state", "state" to event.state.text(language)),
            row("marker-limit", "limit" to event.markerLimit.toString()),
            if (event.dailyLimit > 0) row("daily-limit", "limit" to event.dailyLimit.toString()) else row("daily-limit-none"),
            row("created", "date" to event.createdAt.formatted()),
            row("started", "date" to event.startedAt.formatted()),
            row("end", "date" to event.endsAt.formatted()),
            event.npcName?.let { row("npc", "npc" to it) } ?: row("npc-none"),
        ),
    )
}

fun CreateEventResult.message(language: String, name: String): Component = when (this) {
    is CreateEventResult.Success -> translate(language, "seasonal-events.create.success", "event" to event.name)
    CreateEventResult.NameTaken -> translate(language, "seasonal-events.create.name-taken", "event" to name)
    CreateEventResult.InvalidName ->
        translate(language, "seasonal-events.create.invalid-name", "max" to SeasonalEvent.MAX_NAME_LENGTH.toString())
    CreateEventResult.InvalidLimit -> translate(language, "seasonal-events.create.invalid-limit")
}

/**
 * Explains the package rule after a refused action. The text of [key] holds the problem with the count
 * `filled/needed` (`{count}`), why that many are needed in [mode] (`{reason}`, generic if the mode is
 * unknown) and how to fix it.
 */
internal fun packageShortageMessage(
    language: String,
    key: String,
    filled: Int,
    needed: Int,
    mode: EventMode?,
    vararg placeholders: Pair<String, Any?>,
): Component {
    val reasonKey = when (mode) {
        EventMode.COLLECT -> "seasonal-events.packages.reason-collect"
        EventMode.DAILY -> "seasonal-events.packages.reason-daily"
        null -> "seasonal-events.packages.reason-generic"
    }
    return translate(
        language,
        key,
        "count" to "$filled/$needed",
        "reason" to translate(language, reasonKey),
        *placeholders,
    )
}

fun StartEventResult.message(language: String, event: SeasonalEvent): Component = when (this) {
    is StartEventResult.Success -> translate(
        language,
        "seasonal-events.start.success",
        "event" to this.event.name,
        "end" to this.event.endsAt.formatted(),
    )
    is StartEventResult.AnotherEventActive ->
        translate(language, "seasonal-events.start.another-active", "event" to activeEventName)
    StartEventResult.AlreadyEnded -> translate(language, "seasonal-events.start.already-ended")
    StartEventResult.NoMarkers -> translate(language, "seasonal-events.start.no-markers")
    StartEventResult.NoPackages -> translate(language, "seasonal-events.start.no-packages")
    is StartEventResult.NotEnoughPackages -> packageShortageMessage(
        language,
        when (event.mode) {
            EventMode.COLLECT -> "seasonal-events.start.not-enough-packages-collect"
            EventMode.DAILY -> "seasonal-events.start.not-enough-packages-daily"
        },
        filled,
        needed,
        event.mode,
        "missing" to (needed - filled).toString(),
        "command" to "/seasonalevents loot ${event.name}",
    )
    StartEventResult.NotFound -> eventNotFoundMessage(language)
}

/** Shared by `displayname`, `setend` and `npc`. */
fun UpdateEventResult.message(language: String): Component = when (this) {
    is UpdateEventResult.Success -> translate(
        language,
        "seasonal-events.update.success",
        "event" to event.name,
        "display-name" to event.displayName,
        "end" to (event.endsAt.formattedOrNull() ?: plain(language, "seasonal-events.update.no-end")),
    )

    UpdateEventResult.NotFound -> eventNotFoundMessage(language)
    UpdateEventResult.AlreadyEnded -> translate(language, "seasonal-events.update.already-ended")
    is UpdateEventResult.NotEnoughPackages -> packageShortageMessage(
        language,
        "seasonal-events.update.not-enough-packages",
        filled,
        needed,
        EventMode.DAILY,
        "missing" to (needed - filled).toString(),
    )
    UpdateEventResult.InvalidDisplayName -> translate(
        language,
        "seasonal-events.update.invalid-display-name",
        "max" to SeasonalEvent.MAX_DISPLAY_NAME_LENGTH.toString(),
    )
    UpdateEventResult.InvalidNpcName ->
        translate(language, "seasonal-events.update.invalid-npc-name", "max" to SeasonalEvent.MAX_NPC_NAME_LENGTH.toString())
}

fun StopEventResult.message(language: String): Component = when (this) {
    // Marker positions stay reserved until the real blocks are back.
    is StopEventResult.Success -> translate(
        language,
        "seasonal-events.stop.success",
        "event" to event.name,
        "command" to "/seasonalevents restore ${event.name}",
    )
    StopEventResult.NoActiveEvent -> translate(language, "seasonal-events.common.no-active-event")
}

fun DeleteEventResult.message(language: String, name: String): Component = when (this) {
    DeleteEventResult.Success -> translate(language, "seasonal-events.delete.success", "event" to name)
    DeleteEventResult.IsActive -> translate(language, "seasonal-events.delete.is-active")
    is DeleteEventResult.HasMarkers -> translate(
        language,
        "seasonal-events.delete.has-markers",
        "count" to markerCount.toString(),
        "command" to "/seasonalevents restore $name",
    )
    DeleteEventResult.NotFound -> eventNotFoundMessage(language)
}
