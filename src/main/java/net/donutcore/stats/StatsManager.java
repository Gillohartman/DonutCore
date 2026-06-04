package net.donutcore.stats;

import net.donutcore.DonutCore;
import net.donutcore.model.PlayerData;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

import java.util.UUID;

/**
 * Builds and sends the per-player statistics summary shown by {@code /stats}.
 * Reads exclusively from cached {@link PlayerData} plus the live spawner count,
 * so it performs no blocking work.
 */
public final class StatsManager {

    private final DonutCore plugin;

    public StatsManager(DonutCore plugin) {
        this.plugin = plugin;
    }

    /** Send a formatted statistics block for {@code data} to {@code sender}. */
    public void send(CommandSender sender, PlayerData data) {
        int spawners = plugin.spawners().countOwned(data.uuid());

        sender.sendMessage(plugin.configs().message("stats-header",
                Text.ph("name", data.name())));
        line(sender, "Balance", NumberUtil.money(data.balance()), "<green>");
        line(sender, "Shards", NumberUtil.integer(data.shards()), "<light_purple>");
        line(sender, "Mob Kills", NumberUtil.integer(data.mobKills()), "<red>");
        line(sender, "Player Kills", NumberUtil.integer(data.playerKills()), "<dark_red>");
        line(sender, "Items Sold", NumberUtil.integer(data.itemsSold()), "<yellow>");
        line(sender, "Total Earnings", NumberUtil.money(data.totalEarnings()), "<green>");
        line(sender, "Spawners Owned", NumberUtil.integer(spawners), "<aqua>");
        line(sender, "Resources Produced", NumberUtil.integer(data.resourcesProduced()), "<aqua>");
    }

    private void line(CommandSender sender, String label, String value, String colour) {
        Component c = Text.parse("<gray>" + label + ": " + colour + "<value>",
                Text.ph("value", value));
        sender.sendMessage(c);
    }
}
