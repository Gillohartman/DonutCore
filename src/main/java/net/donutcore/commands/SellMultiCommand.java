package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.util.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** {@code /sellmulti} - shows the player's active sell multiplier tier. */
public final class SellMultiCommand extends BaseCommand {

    public SellMultiCommand(DonutCore plugin) {
        super(plugin, "donutcore.economy.sellmulti", true);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        Player player = player(sender);
        int level = plugin.economy().effectiveSellLevel(player);
        double multiplier = plugin.economy().sellMultiplier(player);
        plugin.configs().send(sender, "sellmulti-current",
                Text.ph("level", String.valueOf(level)),
                Text.ph("multiplier", String.valueOf(multiplier)));
    }
}
