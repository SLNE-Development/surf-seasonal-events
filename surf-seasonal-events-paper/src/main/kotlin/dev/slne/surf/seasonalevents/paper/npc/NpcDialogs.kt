@file:Suppress("UnstableApiUsage")

package dev.slne.surf.seasonalevents.paper.npc

import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.api.paper.dialog.base
import dev.slne.surf.api.paper.dialog.builder.DialogActionButtonBuilder
import dev.slne.surf.api.paper.dialog.dialog
import dev.slne.surf.api.paper.dialog.type
import dev.slne.surf.seasonalevents.api.progress.NpcReward
import dev.slne.surf.seasonalevents.api.progress.NpcStatus
import dev.slne.surf.seasonalevents.api.progress.NpcToday
import dev.slne.surf.seasonalevents.paper.i18n.translate
import dev.slne.surf.seasonalevents.paper.plugin
import io.papermc.paper.dialog.Dialog
import net.kyori.adventure.text.Component
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * What the event NPC says, as dialogs titled with the NPC's name, in the player's language. Which one is
 * shown depends on the date and the player's progress. Built per show, because their click callbacks work once.
 */
internal object NpcDialogs {

    private const val WIDTH = 300
    private const val KEY = "seasonal-events.npc.dialog"

    private val shortDay = DateTimeFormatter.ofPattern("dd.MM.")

    /** First talk: the NPC lost its gifts and asks for help; the button continues with [progress]. */
    fun intro(language: String, speaker: Component, status: NpcStatus.Active, today: LocalDate): Dialog = speech(
        speaker,
        (1..4).map { say(language, "intro-$it") },
    ) {
        label { append(translate(language, "$KEY.intro-button")) }
        action { playerCallback { player -> player.showDialog(progress(language, speaker, status, today)) } }
    }

    /** Every later talk: the reward if it is ready, the thanks if it was given, otherwise the search. */
    fun progress(language: String, speaker: Component, status: NpcStatus.Active, today: LocalDate): Dialog =
        when (status.reward) {
            NpcReward.Ready -> speech(speaker, listOf(say(language, "reward-ready"))) {
                label { append(translate(language, "$KEY.reward-button")) }
                action { playerCallback { player -> plugin.launch { NpcConversation.claimReward(player, status.event.id, speaker) } } }
            }

            NpcReward.Claimed -> farewell(language, speaker)
            else -> search(language, speaker, status, today)
        }

    /** After the reward was handed over. */
    fun thanks(language: String, speaker: Component): Dialog = speech(
        speaker,
        listOf(say(language, "thanks-1"), say(language, "thanks-2"), say(language, "wishes")),
    ) { label { append(translate(language, "$KEY.wishes-button")) } }

    /** When the player already received the reward. */
    private fun farewell(language: String, speaker: Component): Dialog = speech(
        speaker,
        listOf(say(language, "farewell"), say(language, "wishes")),
    ) { label { append(translate(language, "$KEY.wishes-button")) } }

    /** When no event of this NPC is running. */
    fun resting(language: String, speaker: Component): Dialog = speech(
        speaker,
        listOf(say(language, "resting")),
    ) { label { append(translate(language, "$KEY.bye-button")) } }

    /** While the gifts are still being searched: today's gift, older gifts to catch up and the progress. */
    private fun search(language: String, speaker: Component, status: NpcStatus.Active, today: LocalDate): Dialog {
        val reward = status.reward as? NpcReward.Waiting
        val allFound = status.total > 0 && status.found >= status.total
        /** The reward while gifts are still missing for it on or after its day. */
        val rewardMissing = reward?.takeIf { it.missing > 0 && !today.isBefore(it.day) }
        val lines = buildList {
            when {
                // On or after the reward day: tell how many gifts are still missing for it.
                rewardMissing != null -> add(say(language, "reward-missing", "count" to rewardMissing.missing))

                // Everything found, only the reward day has not come yet.
                reward != null && reward.missing == 0 && allFound ->
                    add(say(language, "all-found", "day" to shortDay.format(reward.day)))

                status.today == NpcToday.GIFT_HIDDEN -> add(say(language, "today-hidden"))
                status.today == NpcToday.GIFT_FOUND && status.openEarlier == 0 -> add(say(language, "today-found-rest"))
                status.today == NpcToday.GIFT_FOUND -> add(say(language, "today-found"))
                else -> add(say(language, "today-none"))
            }
            if (status.openEarlier > 0 && rewardMissing == null) add(say(language, "open-earlier", "count" to status.openEarlier))
            if (status.total > 0) {
                add(translate(language, "$KEY.found-count", "count" to "${status.found}/${status.total}"))
            }
        }
        return speech(speaker, lines) { label { append(translate(language, "$KEY.bye-button")) } }
    }

    private fun say(language: String, name: String, vararg placeholders: Pair<String, Any?>): Component =
        translate(language, "$KEY.$name", *placeholders)

    /** A dialog titled [speaker] with one paragraph per line and a single [button]. */
    private fun speech(speaker: Component, lines: List<Component>, button: DialogActionButtonBuilder.() -> Unit): Dialog =
        dialog {
            base {
                title(speaker)
                body { lines.forEach { plainMessage(it, WIDTH) } }
            }
            type { notice(button) }
        }
}
