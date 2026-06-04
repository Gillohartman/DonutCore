package net.donutcore.shards;

import net.donutcore.DonutCore;
import net.donutcore.model.PlayerData;
import org.bukkit.entity.EntityType;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Manages the shard currency: kill rewards and shop spending.
 */
public final class ShardManager {

    private final DonutCore plugin;
    private final Set<EntityType> excludedMobs = new HashSet<>();
    private int perPlayerKill;
    private int perMobKill;

    public ShardManager(DonutCore plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        var cfg = plugin.configs().shards();
        perPlayerKill = cfg.getInt("rewards.per-player-kill", 10);
        perMobKill = cfg.getInt("rewards.per-mob-kill", 1);
        excludedMobs.clear();
        for (String name : cfg.getStringList("rewards.excluded-mobs")) {
            try {
                excludedMobs.add(EntityType.valueOf(name.toUpperCase()));
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Unknown excluded-mob entity type: " + name);
            }
        }
    }

    public long getShards(UUID uuid) {
        PlayerData d = plugin.players().getCached(uuid);
        return d == null ? 0 : d.shards();
    }

    public void give(UUID uuid, long amount) {
        PlayerData d = plugin.players().getCached(uuid);
        if (d != null) {
            d.addShards(amount);
        }
    }

    public boolean take(UUID uuid, long amount) {
        PlayerData d = plugin.players().getCached(uuid);
        if (d == null || d.shards() < amount) {
            return false;
        }
        d.addShards(-amount);
        return true;
    }

    public boolean has(UUID uuid, long amount) {
        return getShards(uuid) >= amount;
    }

    public void set(UUID uuid, long amount) {
        PlayerData d = plugin.players().getCached(uuid);
        if (d != null) {
            d.shards(amount);
        }
    }

    // ---- Kill reward hooks ---------------------------------------------

    public int playerKillReward() {
        return perPlayerKill;
    }

    public int mobKillReward(EntityType type) {
        return excludedMobs.contains(type) ? 0 : perMobKill;
    }
}
