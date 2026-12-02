package dev.slne.surf.seasonalevents.paper.command

import dev.slne.surf.seasonalevents.api.result.CollectResult
import dev.slne.surf.seasonalevents.api.result.PreviewResult
import dev.slne.surf.seasonalevents.paper.i18n.translate
import net.kyori.adventure.text.Component

// Chat messages when a player clicks their block.

private const val NOT_YOURS = "seasonal-events.collect.not-yours"
private const val ALREADY_COLLECTED = "seasonal-events.collect.already-collected"
private const val DAILY_LIMIT_REACHED = "seasonal-events.collect.daily-limit-reached"
private const val NOTHING_LEFT = "seasonal-events.collect.nothing-left"
private const val NO_ACTIVE_EVENT = "seasonal-events.collect.no-active-event"

/** Only for the cases that deny collecting; a preview itself is not shown. */
fun PreviewResult.denialMessage(language: String): Component? = when (this) {
    is PreviewResult.Preview -> null
    PreviewResult.NotYours -> translate(language, NOT_YOURS)
    PreviewResult.AlreadyCollected -> translate(language, ALREADY_COLLECTED)
    PreviewResult.DailyLimitReached -> translate(language, DAILY_LIMIT_REACHED)
    PreviewResult.NothingLeft -> translate(language, NOTHING_LEFT)
    PreviewResult.NoActiveEvent -> translate(language, NO_ACTIVE_EVENT)
}

fun CollectResult.message(language: String, itemCount: Int): Component = when (this) {
    is CollectResult.Success -> translate(language, "seasonal-events.collect.success", "count" to itemCount)
    CollectResult.NotYours -> translate(language, NOT_YOURS)
    CollectResult.AlreadyCollected -> translate(language, ALREADY_COLLECTED)
    CollectResult.DailyLimitReached -> translate(language, DAILY_LIMIT_REACHED)
    CollectResult.NothingLeft -> translate(language, NOTHING_LEFT)
    CollectResult.NoActiveEvent -> translate(language, NO_ACTIVE_EVENT)
    CollectResult.PackageUnavailable -> translate(language, "seasonal-events.collect.package-unavailable")
}

fun inventoryFullMessage(language: String): Component = translate(language, "seasonal-events.collect.inventory-full")
