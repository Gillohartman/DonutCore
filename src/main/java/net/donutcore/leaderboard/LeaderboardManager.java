package net.donutcore.leaderboard;

import net.donutcore.DonutCore;
import net.donutcore.database.Database;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Periodically recomputes leaderboard standings from the database and caches
 * them in memory so that lookups (commands, GUIs, placeholders) are instant
 * and never touch the database on the main thread.
 */
public final class LeaderboardManager {

    /** Columns that are safe to interpolate into SQL (defence in depth). */
    private static final Set<String> ALLOWED_COLUMNS = Set.of(
            "balance", "shards", "mob_kills", "player_kills",
            "items_sold", "total_earnings", "resources_produced");

    private final DonutCore plugin;
    private final Map<String, List<Database.TopEntry>> cache = new ConcurrentHashMap<>();

    /** Ordered board definitions read from leaderboards.yml. */
    private final Map<String, Board> boards = new LinkedHashMap<>();
    private int topSize = 10;
    private long refreshTicks = 120 * 20L;
    private BukkitTask task;

    public LeaderboardManager(DonutCore plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        boards.clear();
        var cfg = plugin.configs().leaderboards();
        this.topSize = Math.max(1, cfg.getInt("top-size", 10));
        this.refreshTicks = Math.max(20L, cfg.getLong("refresh-interval-seconds", 120) * 20L);

        ConfigurationSection section = cfg.getConfigurationSection("boards");
        if (section != null) {
            for (String id : section.getKeys(false)) {
                ConfigurationSection b = section.getConfigurationSection(id);
                if (b == null) {
                    continue;
                }
                String column = b.getString("column", "balance").toLowerCase(Locale.ROOT);
                if (!ALLOWED_COLUMNS.contains(column)) {
                    plugin.getLogger().warning("Leaderboard '" + id + "' uses unknown column '"
                            + column + "' - skipping.");
                    continue;
                }
                boards.put(id, new Board(
                        id,
                        b.getString("display-name", id),
                        b.getString("icon", "PAPER"),
                        b.getInt("slot", -1),
                        column,
                        b.getString("format", "integer")));
            }
        }
    }

    public void startTasks() {
        // Initial async population, then schedule periodic refresh.
        refresh();
        this.task = plugin.getServer().getScheduler().runTaskTimerAsynchronously(
                plugin, this::refresh, refreshTicks, refreshTicks);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** Recompute every board from the database (async-friendly). */
    public void refresh() {
        for (Board board : boards.values()) {
            plugin.database().topPlayers(board.column(), topSize)
                    .thenAccept(list -> cache.put(board.id(), list))
                    .exceptionally(ex -> {
                        plugin.getLogger().warning("Failed to refresh leaderboard "
                                + board.id() + ": " + ex.getMessage());
                        return null;
                    });
        }
    }

    public List<Database.TopEntry> top(String boardId) {
        return cache.getOrDefault(boardId, Collections.emptyList());
    }

    public Board board(String id) {
        return boards.get(id);
    }

    public List<Board> boards() {
        return new ArrayList<>(boards.values());
    }

    public int topSize() {
        return topSize;
    }

    /** Immutable board definition. */
    public record Board(String id, String displayName, String icon,
                        int slot, String column, String format) {
    }
}
