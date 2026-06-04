package net.donutcore.listeners;

import net.donutcore.DonutCore;
import net.donutcore.model.PlayerData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;

/**
 * Awards shards and updates kill statistics. Player kills are handled via
 * {@link PlayerDeathEvent} (10 shards by default) and other mob deaths via
 * {@link EntityDeathEvent} (1 shard by default, configurable / excludable).
 */
public final class EntityListener implements Listener {

    private final DonutCore plugin;

    public EntityListener(DonutCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        // PlayerDeathEvent (a subclass) is handled separately to avoid double rewards.
        if (event instanceof PlayerDeathEvent) {
            return;
        }
        Player killer = event.getEntity().getKiller();
        if (killer == null) {
            return;
        }
        PlayerData data = plugin.players().getCached(killer.getUniqueId());
        if (data == null) {
            return;
        }
        data.incrementMobKills();
        int reward = plugin.shards().mobKillReward(event.getEntityType());
        if (reward > 0) {
            data.addShards(reward);
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) {
            return;
        }
        PlayerData data = plugin.players().getCached(killer.getUniqueId());
        if (data == null) {
            return;
        }
        data.incrementPlayerKills();
        int reward = plugin.shards().playerKillReward();
        if (reward > 0) {
            data.addShards(reward);
        }
    }
}
