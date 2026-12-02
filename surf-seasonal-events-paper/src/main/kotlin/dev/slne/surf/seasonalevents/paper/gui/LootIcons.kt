package dev.slne.surf.seasonalevents.paper.gui

import dev.slne.surf.api.paper.builder.buildItem
import dev.slne.surf.api.paper.builder.buildLore
import dev.slne.surf.api.paper.builder.displayName
import dev.slne.surf.api.paper.inventory.framework.view.icon.ViewIconColor
import dev.slne.surf.api.paper.inventory.framework.view.icon.ViewIconType
import dev.slne.surf.api.paper.inventory.framework.view.icon.viewIcon
import dev.slne.surf.seasonalevents.api.SeasonalTime
import dev.slne.surf.seasonalevents.api.event.EventMode
import dev.slne.surf.seasonalevents.api.event.SeasonalEvent
import dev.slne.surf.seasonalevents.api.loot.LootPackage
import dev.slne.surf.seasonalevents.api.loot.PackageCoverage
import dev.slne.surf.seasonalevents.api.marker.EventMarker
import dev.slne.surf.seasonalevents.paper.i18n.plain
import dev.slne.surf.seasonalevents.paper.i18n.translate
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import java.time.Instant

// Buttons and items of the loot GUIs, in the surf menu style, in the viewer's language. The icons need the
// surf resource pack.

private const val KEY = "seasonal-events.gui"

/** A hint line of the lore (small caps in the spacer colour, written in the text of [key]). */
private fun hint(language: String, key: String) = translate(language, key)

private fun icon(type: ViewIconType, color: ViewIconColor, language: String, name: String): ItemStack = viewIcon(type, color) {
    displayName { append(translate(language, "$KEY.$name.name")) }
    buildLore {
        emptyLine()
        line { append(hint(language, "$KEY.$name.description")) }
        emptyLine()
    }
}

fun closeIcon(language: String) = icon(ViewIconType.CROSS, ViewIconColor.RED, language, "close")

fun newPackageIcon(language: String) = icon(ViewIconType.PLUS, ViewIconColor.GREEN, language, "new-package")

fun backIcon(language: String) = icon(ViewIconType.ARROW_LEFT, ViewIconColor.WHITE, language, "back")

fun deleteIcon(language: String) = icon(ViewIconType.MINUS, ViewIconColor.RED, language, "delete")

fun fixedDayIcon(language: String, lootPackage: LootPackage): ItemStack = viewIcon(ViewIconType.BELL, ViewIconColor.YELLOW) {
    displayName { append(translate(language, "$KEY.fixed-day.name")) }
    buildLore {
        emptyLine()
        line { append(translate(language, "$KEY.current", "value" to lootPackage.distribution(language))) }
        line { append(hint(language, "$KEY.fixed-day.description-1")) }
        line { append(hint(language, "$KEY.fixed-day.description-2")) }
        emptyLine()
    }
}

/** An entry of the overview: name, content and how it is handed out. */
fun packageIcon(language: String, lootPackage: LootPackage): ItemStack = buildItem(Material.CHEST) {
    val stacks = LootItems.decode(lootPackage.items)
    displayName { primary(lootPackage.name) }
    buildLore {
        emptyLine()
        line {
            append(
                if (stacks.isEmpty()) {
                    translate(language, "$KEY.package.content-empty")
                } else {
                    translate(language, "$KEY.package.content", "count" to stacks.size)
                },
            )
        }
        line { append(translate(language, "$KEY.package.distribution", "value" to lootPackage.distribution(language))) }
        emptyLine()
        line { append(hint(language, "$KEY.package.click")) }
    }
}

/** "zufällig" for the random pool, otherwise the fixed day, or that the NPC hands it out. */
private fun LootPackage.distribution(language: String): String {
    val day = fixedDay?.let(LootItems::formatDay) ?: return plain(language, "$KEY.distribution.random")
    return plain(language, if (npcReward) "$KEY.distribution.npc" else "$KEY.distribution.fixed", "day" to day)
}

/** Toggles whether the event's NPC hands the package out instead of a block on the map. */
fun npcRewardIcon(language: String, lootPackage: LootPackage): ItemStack =
    viewIcon(ViewIconType.USERS, if (lootPackage.npcReward) ViewIconColor.GREEN else ViewIconColor.WHITE) {
        displayName { append(translate(language, "$KEY.npc-reward.name")) }
        buildLore {
            emptyLine()
            line {
                append(
                    translate(
                        language,
                        "$KEY.current",
                        "value" to plain(language, if (lootPackage.npcReward) "$KEY.npc-reward.on" else "$KEY.npc-reward.off"),
                    ),
                )
            }
            line { append(hint(language, "$KEY.npc-reward.description-1")) }
            line { append(hint(language, "$KEY.npc-reward.description-2")) }
            line { append(hint(language, "$KEY.npc-reward.description-3")) }
            emptyLine()
            line { append(hint(language, "$KEY.npc-reward.click")) }
        }
    }

/**
 * Explains how packages are handed out in the event's mode and whether there are enough of them:
 * one package per day in `DAILY`, one per found block in `COLLECT`, each at most once per player.
 */
fun lootInfoIcon(language: String, event: SeasonalEvent, packages: List<LootPackage>, markers: List<EventMarker>): ItemStack {
    val coverage = coverage(event, packages, markers)
    val filled = coverage?.covered ?: packages.count { it.items.isNotEmpty() && !it.npcReward }
    val needed = coverage?.needed
    /** Packages still to fill; null if there are enough. */
    val missing = needed?.minus(filled)?.takeIf { it > 0 }

    fun info(key: String) = translate(language, "$KEY.info.$key")

    return viewIcon(ViewIconType.QUESTION_MARK, if (missing == null) ViewIconColor.BLUE else ViewIconColor.YELLOW) {
        displayName { append(info("name")) }
        buildLore {
            emptyLine()
            val explanation = when (event.mode) {
                EventMode.DAILY -> (1..7).map { "daily-$it" }
                EventMode.COLLECT -> listOf("collect-1", "collect-2")
            }
            explanation.forEach { key -> line { append(info(key)) } }
            line { append(info("once-per-player")) }
            emptyLine()
            line { append(translate(language, "$KEY.info.usable", "count" to filled.toString())) }
            if (event.mode == EventMode.DAILY) {
                line { append(hint(language, "$KEY.info.fixed-days-hint")) }
            }
            line {
                append(
                    when {
                        needed == null -> info("needed-no-end")
                        event.mode == EventMode.DAILY ->
                            translate(language, "$KEY.info.needed-daily", "count" to needed.toString())
                        else -> translate(language, "$KEY.info.needed-collect", "count" to needed.toString())
                    },
                )
            }
            if (missing != null) {
                emptyLine()
                line { append(info("too-few")) }
                line {
                    append(
                        translate(
                            language,
                            when (event.mode) {
                                EventMode.DAILY -> "$KEY.info.fix-daily"
                                EventMode.COLLECT -> "$KEY.info.fix-collect"
                            },
                            "count" to missing.toString(),
                        ),
                    )
                }
            }
            emptyLine()
        }
    }
}

/**
 * The same [PackageCoverage] the microservice checks, for the start (or today) of [event]; null if a `DAILY`
 * event with a random pool has no end date yet. The NPC reward is handed out by the NPC, not for a block.
 */
private fun coverage(event: SeasonalEvent, packages: List<LootPackage>, markers: List<EventMarker>): PackageCoverage.Result? {
    val forBlocks = packages.filter { it.items.isNotEmpty() && !it.npcReward }
    return when (event.mode) {
        EventMode.COLLECT -> PackageCoverage.collect(markers.size, forBlocks.size)
        EventMode.DAILY -> PackageCoverage.daily(
            startDay = (event.startedAt ?: Instant.now()).atZone(SeasonalTime.ZONE).toLocalDate(),
            endDay = event.endsAt?.atZone(SeasonalTime.ZONE)?.toLocalDate(),
            markerCount = markers.size,
            pinnedDays = markers.mapNotNullTo(HashSet()) { it.day },
            fixedDays = forBlocks.mapNotNull { it.fixedDay },
            randomPackages = forBlocks.count { it.fixedDay == null },
        )
    }
}
