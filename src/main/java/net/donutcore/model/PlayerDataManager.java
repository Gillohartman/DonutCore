package net.donutcore.model;

import net.donutcore.DonutCore;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;

/**
 * Owns the live {@link PlayerData} cache. Data is loaded asynchronously when a
 * player joins, kept in memory while online, and persisted on quit and on a
 * periodic autosave. All mutations happen on the main thread.
 */
public final class PlayerDataManager {

    private final DonutCore plugin;
    private final Map<UUID, PlayerData> cache = new ConcurrentHashMap<>();
    private BukkitTask autosaveTask;

    public PlayerDataManager(DonutCore plugin) {
        this.plugin = plugin;
    }

    public void startAutosave() {
        long interval = plugin.configs().config().getLong("autosave-interval-seconds", 300) * 20L;
        autosaveTask = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin, this::saveDirty, interval, interval);
    }

    public void stop() {
        if (autosaveTask != null) {
            autosaveTask.cancel();
        }
    }

    /** Load a player's data into the cache (called on join). */
    public CompletableFuture<PlayerData> load(UUID uuid, String name) {
        PlayerData existing = cache.get(uuid);
        if (existing != null) {
            existing.name(name);
            return CompletableFuture.completedFuture(existing);
        }
        double start = plugin.configs().economy().getDouble("starting-balance", 100.0);
        return plugin.database().loadPlayer(uuid, name, start).thenApply(data -> {
            cache.put(uuid, data);
            return data;
        });
    }

    /** Save and remove from cache (called on quit). */
    public void unload(UUID uuid) {
        PlayerData data = cache.remove(uuid);
        if (data != null) {
            plugin.database().savePlayer(data);
        }
    }

    /** Get cached data for an online player, or null if not loaded. */
    public PlayerData getCached(UUID uuid) {
        return cache.get(uuid);
    }

    /** Get cached data or load it from disk if absent (for offline lookups). */
    public CompletableFuture<PlayerData> getOrLoad(UUID uuid, String name) {
        PlayerData cached = cache.get(uuid);
        if (cached != null) {
            return CompletableFuture.completedFuture(cached);
        }
        double start = plugin.configs().economy().getDouble("starting-balance", 100.0);
        return plugin.database().loadPlayer(uuid, name, start);
    }

    /** Resolve an offline player by name to their UUID (may block on Mojang lookup). */
    public Optional<OfflinePlayer> resolve(String name) {
        OfflinePlayer player = Bukkit.getOfflinePlayerIfCached(name);
        if (player != null) {
            return Optional.of(player);
        }
        return Optional.empty();
    }

    private void saveDirty() {
        for (PlayerData data : cache.values()) {
            if (data.isDirty()) {
                plugin.database().savePlayer(data);
            }
        }
    }

    /** Force a synchronous-style save of everything (used on shutdown). */
    public void saveAllBlocking() {
        for (PlayerData data : cache.values()) {
            try {
                plugin.database().savePlayer(data).join();
            } catch (Exception ignored) {
                // best-effort on shutdown
            }
        }
    }
}
