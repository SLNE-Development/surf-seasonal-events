package dev.slne.surf.seasonalevents.paper.command

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.seasonalevents.api.event.SeasonalEvent
import dev.slne.surf.seasonalevents.api.progress.DailyToday
import dev.slne.surf.seasonalevents.api.progress.PlayerStatus
import dev.slne.surf.seasonalevents.paper.i18n.translate
import net.kyori.adventure.text.Component

// What `/seasonalevents` without a subcommand shows a player.

private const val PROGRESS_BAR_SEGMENTS = 20

fun PlayerStatus.message(language: String): Component = when (this) {
    PlayerStatus.NoActiveEvent -> translate(language, "seasonal-events.status.no-active-event")

    is PlayerStatus.Daily -> statusMessage(
        language,
        event,
        if (npcVisitNeeded) {
            listOf(npcVisitRow(language))
        } else {
            listOfNotNull(
                progressRow(language, found, total),
                todayRow(language, today),
                openEarlier.takeIf { it > 0 }?.let { open ->
                    translate(language, "seasonal-events.status.catch-up", "count" to open)
                },
            )
        },
    )

    is PlayerStatus.Collect -> statusMessage(
        language,
        event,
        if (npcVisitNeeded) {
            listOf(npcVisitRow(language))
        } else {
            listOfNotNull(
                progressRow(language, found, total),
                remainingToday?.let { remaining ->
                    translate(language, "seasonal-events.status.remaining-today", "count" to remaining.toString())
                },
            )
        },
    )
}

/** Blocks stay hidden until the player talked to the event's NPC. */
private fun npcVisitRow(language: String): Component = translate(language, "seasonal-events.status.npc-visit")

private fun todayRow(language: String, today: DailyToday): Component = translate(
    language,
    when (today) {
        DailyToday.HIDDEN -> "seasonal-events.status.today-hidden"
        DailyToday.COLLECTED -> "seasonal-events.status.today-collected"
        DailyToday.NOTHING_LEFT -> "seasonal-events.status.today-nothing-left"
        DailyToday.NO_BLOCK -> "seasonal-events.status.today-no-block"
    },
)

/** A bar of [PROGRESS_BAR_SEGMENTS] segments followed by the count `found/total`. */
private fun progressRow(language: String, found: Int, total: Int): Component {
    val filled = if (total > 0) found.coerceIn(0, total) * PROGRESS_BAR_SEGMENTS / total else 0
    val bar = buildText {
        success("|".repeat(filled))
        darkSpacer("|".repeat(PROGRESS_BAR_SEGMENTS - filled))
    }
    return translate(language, "seasonal-events.status.progress", "bar" to bar, "count" to "$found/$total")
}

/** The event's panel with its mode, the given [rows] and, if set, the end date. */
private fun statusMessage(language: String, event: SeasonalEvent, rows: List<Component>): Component = eventPanel(
    language,
    event,
    buildList {
        add(translate(language, "seasonal-events.status.mode", "mode" to event.mode.text(language)))
        addAll(rows)
        event.endsAt?.let { endsAt -> add(translate(language, "seasonal-events.status.ends", "date" to endsAt.formatted())) }
    },
)
