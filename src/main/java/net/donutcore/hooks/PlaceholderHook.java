package net.donutcore.hooks;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.donutcore.DonutCore;
import net.donutcore.database.Database;
import net.donutcore.leaderboard.LeaderboardManager;
import net.donutcore.model.PlayerData;
import net.donutcore.util.NumberUtil;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Exposes DonutCore data to PlaceholderAPI. Because TAB reads PlaceholderAPI
 * placeholders, registering this expansion also provides TAB integration with
 * no extra code. All values are served from in-memory caches (no blocking).
 *
 * <p>Examples:
 * <pre>
 *   %donutcore_balance%             %donutcore_balance_formatted%
 *   %donutcore_shards%              %donutcore_mob_kills%
 *   %donutcore_player_kills%        %donutcore_items_sold%
 *   %donutcore_total_earnings%      %donutcore_spawners%
 *   %donutcore_resources_produced%
 *   %donutcore_top_balance_name_1%  %donutcore_top_balance_value_1%
 * </pre>
 */
public final class PlaceholderHook extends PlaceholderExpansion {

    private final DonutCore plugin;

    public PlaceholderHook(DonutCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "donutcore";
    }

    @Override
    public @NotNull String getAuthor() {
        return "DonutCore";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        // Leaderboard placeholders: top_<board>_<name|value>_<rank>
        if (params.startsWith("top_")) {
            return topPlaceholder(params);
        }

        if (player == null) {
            return "";
        }
        PlayerData data = plugin.players().getCached(player.getUniqueId());
        if (data == null) {
            return "";
        }
        return switch (params.toLowerCase()) {
            case "balance" -> String.valueOf(data.balance());
            case "balance_formatted" -> NumberUtil.money(data.balance());
            case "shards" -> String.valueOf(data.shards());
            case "shards_formatted" -> NumberUtil.integer(data.shards());
            case "mob_kills" -> String.valueOf(data.mobKills());
            case "player_kills" -> String.valueOf(data.playerKills());
            case "items_sold" -> String.valueOf(data.itemsSold());
            case "total_earnings" -> NumberUtil.money(data.totalEarnings());
            case "spawners" -> String.valueOf(plugin.spawners().countOwned(data.uuid()));
            case "resources_produced" -> String.valueOf(data.resourcesProduced());
            case "sellmulti_level" -> String.valueOf(data.sellMultiLevel());
            default -> null;
        };
    }

    private String topPlaceholder(String params) {
        // Format: top_<board>_<name|value>_<rank>
        String rest = params.substring("top_".length());
        int lastUnderscore = rest.lastIndexOf('_');
        if (lastUnderscore < 0) {
            return "";
        }
        String rankPart = rest.substring(lastUnderscore + 1);
        String head = rest.substring(0, lastUnderscore);
        int fieldUnderscore = head.lastIndexOf('_');
        if (fieldUnderscore < 0) {
            return "";
        }
        String field = head.substring(fieldUnderscore + 1); // name | value
        String boardId = head.substring(0, fieldUnderscore);

        int rank;
        try {
            rank = Integer.parseInt(rankPart);
        } catch (NumberFormatException ex) {
            return "";
        }
        LeaderboardManager.Board board = plugin.leaderboards().board(boardId);
        List<Database.TopEntry> entries = plugin.leaderboards().top(boardId);
        if (rank < 1 || rank > entries.size()) {
            return "";
        }
        Database.TopEntry entry = entries.get(rank - 1);
        if ("name".equalsIgnoreCase(field)) {
            return entry.name();
        }
        if ("value".equalsIgnoreCase(field)) {
            if (board != null && "money".equalsIgnoreCase(board.format())) {
                return NumberUtil.money(entry.value());
            }
            return NumberUtil.integer((long) entry.value());
        }
        return "";
    }
}
