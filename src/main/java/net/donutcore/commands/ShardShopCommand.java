package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.shards.ShardShopMenu;
import org.bukkit.command.CommandSender;

/** {@code /shardshop} - opens the shard shop GUI. */
public final class ShardShopCommand extends BaseCommand {

    public ShardShopCommand(DonutCore plugin) {
        super(plugin, "donutcore.shards.shop", true);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        new ShardShopMenu(plugin, player(sender)).open();
    }
}
