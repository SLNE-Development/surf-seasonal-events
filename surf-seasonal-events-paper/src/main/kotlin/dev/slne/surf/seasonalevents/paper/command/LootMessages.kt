package dev.slne.surf.seasonalevents.paper.command

import dev.slne.surf.seasonalevents.api.result.DeleteLootResult
import dev.slne.surf.seasonalevents.api.result.UpdateLootResult
import dev.slne.surf.seasonalevents.paper.i18n.translate
import net.kyori.adventure.text.Component

// Chat messages of the loot GUIs.

private const val EVENT_ENDED = "seasonal-events.loot.event-ended"
private const val PACKAGE_NOT_FOUND = "seasonal-events.loot.not-found"

fun UpdateLootResult.message(language: String): Component = when (this) {
    is UpdateLootResult.Success -> translate(language, "seasonal-events.loot.saved", "package" to lootPackage.name)
    UpdateLootResult.NotFound -> translate(language, PACKAGE_NOT_FOUND)
    UpdateLootResult.FixedDayTaken -> translate(language, "seasonal-events.loot.fixed-day-taken")
    UpdateLootResult.NotDailyEvent -> translate(language, "seasonal-events.loot.not-daily-event")
    UpdateLootResult.EventEnded -> translate(language, EVENT_ENDED)
    // Also refused for a fixed day or NPC reward that leaves a block day without a package.
    is UpdateLootResult.NotEnoughPackages ->
        packageShortageMessage(language, "seasonal-events.loot.not-enough-packages-change", filled, needed, mode = null)
    UpdateLootResult.AlreadyHandedOut -> translate(language, "seasonal-events.loot.already-handed-out")
    UpdateLootResult.NpcRewardNeedsFixedDay -> translate(language, "seasonal-events.loot.npc-reward-needs-fixed-day")
    UpdateLootResult.NpcRewardTaken -> translate(language, "seasonal-events.loot.npc-reward-taken")
    UpdateLootResult.Conflict -> translate(language, "seasonal-events.loot.conflict")
}

fun DeleteLootResult.message(language: String): Component = when (this) {
    DeleteLootResult.Success -> translate(language, "seasonal-events.loot.deleted")
    DeleteLootResult.NotFound -> translate(language, PACKAGE_NOT_FOUND)
    DeleteLootResult.EventEnded -> translate(language, EVENT_ENDED)
    // The running event would lack packages after deleting this one.
    is DeleteLootResult.NotEnoughPackages ->
        packageShortageMessage(language, "seasonal-events.loot.not-enough-packages-delete", filled, needed, mode = null)
}

/** Shown instead of the loot GUI, because nothing in an ended event can change anymore. */
fun lootOfEndedEventMessage(language: String, eventName: String): Component =
    translate(language, "seasonal-events.loot.of-ended-event", "event" to eventName)

/** Shown when the editor content is handed back after a failed save. */
fun itemsReturnedMessage(language: String): Component = translate(language, "seasonal-events.loot.items-returned")
