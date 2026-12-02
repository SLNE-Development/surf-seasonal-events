package dev.slne.surf.seasonalevents.paper.collect

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import dev.slne.surf.api.core.messages.adventure.playSound
import dev.slne.surf.seasonalevents.api.marker.EventMarker
import dev.slne.surf.seasonalevents.api.result.CollectResult
import dev.slne.surf.seasonalevents.api.result.PreviewResult
import dev.slne.surf.seasonalevents.core.client.rpc.RpcOutcome
import dev.slne.surf.seasonalevents.core.client.rpc.progressRpc
import dev.slne.surf.seasonalevents.core.client.rpc.rpcCall
import dev.slne.surf.seasonalevents.paper.command.denialMessage
import dev.slne.surf.seasonalevents.paper.command.inventoryFullMessage
import dev.slne.surf.seasonalevents.paper.command.message
import dev.slne.surf.seasonalevents.paper.command.unavailableMessage
import dev.slne.surf.seasonalevents.paper.gui.LootItems
import dev.slne.surf.seasonalevents.paper.hud.GiftHud
import dev.slne.surf.seasonalevents.paper.i18n.language
import dev.slne.surf.seasonalevents.paper.plugin
import dev.slne.surf.seasonalevents.paper.render.FakeBlockRenderer.toLocation
import dev.slne.surf.seasonalevents.paper.render.ViewService
import kotlinx.coroutines.withContext
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/**
 * Collecting a marker: preview the package, check the inventory, book it, then hand out the items.
 * Items are only given after the microservice booked the collection.
 */
object CollectService {

    /** Throttles clicks that would be answered right away, e.g. "not yours" or "already collected". */
    private val cooldown = ClickCooldown()

    /** Handles a click on [marker]; can be called from any thread. */
    suspend fun handleClick(player: Player, marker: EventMarker) {
        if (!cooldown.tryAcquire(player.uniqueId)) return
        PlayerClaims.exclusive(player.uniqueId) { collect(player, marker) }
    }

    private suspend fun collect(player: Player, marker: EventMarker) {
        val language = player.language()
        val preview = when (val outcome = rpcCall { progressRpc.previewCollect(player.uniqueId, marker.id) }) {
            is RpcOutcome.Unavailable -> return player.sendMessage(unavailableMessage(language))
            is RpcOutcome.Ok -> outcome.value as? PreviewResult.Preview
                ?: return outcome.value.denialMessage(language)?.let(player::sendMessage) ?: Unit
        }

        // Nothing is booked yet, so a full inventory just stops here.
        val items = LootItems.decode(preview.items)
        val fits = withContext(plugin.entityDispatcher(player)) {
            InventorySpace.fits(player.inventory.storageContents, items)
        }
        if (!fits) return player.sendMessage(inventoryFullMessage(language))

        val result = when (val outcome = rpcCall { progressRpc.collect(player.uniqueId, marker.id, preview.packageId) }) {
            is RpcOutcome.Unavailable -> return player.sendMessage(unavailableMessage(language))
            is RpcOutcome.Ok -> outcome.value
        }

        if (result is CollectResult.Success) {
            val given = LootItems.decode(result.lootPackage.items)
            withContext(plugin.entityDispatcher(player)) {
                give(player, given)
                celebrate(player, marker)
            }
            ViewService.reload(player)
        }
        player.sendMessage(result.message(language, itemCount = items.sumOf { it.amount }))
        if (result is CollectResult.Success) GiftHud.showProgress(player)
    }

    /**
     * Gives [items]; whatever no longer fits (the inventory changed since the check) is dropped. Only the
     * player can pick it up, and it never despawns. Must run on the player's thread.
     */
    fun give(player: Player, items: List<ItemStack>) {
        player.inventory.addItem(*items.toTypedArray()).values.forEach { leftover ->
            player.world.dropItem(player.location, leftover) {
                it.owner = player.uniqueId
                it.isUnlimitedLifetime = true
            }
        }
    }

    private fun celebrate(player: Player, marker: EventMarker) {
        player.playSound(true) { type(Sound.ENTITY_PLAYER_LEVELUP) }
        val location = marker.position.toLocation()?.add(0.5, 0.5, 0.5) ?: return
        player.spawnParticle(Particle.HAPPY_VILLAGER, location, 25, 0.4, 0.4, 0.4)
    }
}
