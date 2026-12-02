package dev.slne.surf.seasonalevents.paper.command

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import dev.slne.surf.seasonalevents.api.event.SeasonalEvent
import dev.slne.surf.seasonalevents.api.result.RestoreResult
import dev.slne.surf.seasonalevents.core.client.rpc.RpcOutcome
import dev.slne.surf.seasonalevents.core.client.rpc.markerRpc
import dev.slne.surf.seasonalevents.core.client.rpc.rpcCall
import dev.slne.surf.seasonalevents.paper.i18n.language
import dev.slne.surf.seasonalevents.paper.i18n.sendTranslated
import dev.slne.surf.seasonalevents.paper.plugin
import dev.slne.surf.seasonalevents.paper.render.ViewService
import dev.slne.surf.seasonalevents.paper.tool.MarkerActions
import dev.slne.surf.seasonalevents.paper.tool.MarkerTool
import dev.slne.surf.seasonalevents.paper.util.permission.SeasonalEventsPermissions
import kotlinx.coroutines.withContext
import net.kyori.adventure.audience.Audience
import org.bukkit.entity.Player

// Logic of `edit` and `restore`; the command tree is in SeasonalEventsCommand.kt.

/** Enters edit mode for [event] and gives the tool, or leaves it and takes all marker tools away. */
internal suspend fun Player.toggleEditMode(event: SeasonalEvent) {
    val leaving = ViewService.editingEventId(uniqueId) == event.id

    withContext(plugin.entityDispatcher(this@toggleEditMode)) {
        if (leaving) {
            ViewService.leaveEditMode(this@toggleEditMode)
            inventory.contents.forEachIndexed { slot, item ->
                if (MarkerTool.eventIdOf(item) != null) inventory.setItem(slot, null)
            }
        } else {
            ViewService.enterEditMode(this@toggleEditMode, event.id)
            inventory.addItem(MarkerTool.create(language(), event))
        }
    }

    if (leaving) {
        sendTranslated("seasonal-events.edit.left")
    } else {
        sendTranslated("seasonal-events.edit.entered", "event" to event.name)
    }
    ViewService.reload(this)
}

/** Asks for confirmation, then deletes all markers of [event] and puts the real blocks back. */
internal fun Audience.confirmRestore(event: SeasonalEvent) =
    confirm("seasonal-events.restore.confirm", SeasonalEventsPermissions.COMMAND_RESTORE, "event" to event.name) {
        val language = language()
        val outcome = rpcCall { markerRpc.restore(event.id) }
        if (outcome !is RpcOutcome.Ok) return@confirm sendMessage(unavailableMessage(language))

        val result = outcome.value
        if (result is RestoreResult.Success) {
            // Views first, so nobody keeps a fake on top of the restored block.
            ViewService.reloadAll()
            result.markers.forEach { MarkerActions.restoreBlock(it) }
        }
        sendMessage(result.message(language, event.name))
    }
