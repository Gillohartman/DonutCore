package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.shop.MainShopMenu;
import org.bukkit.command.CommandSender;

/** {@code /shop} - opens the main shop menu. */
public final class ShopCommand extends BaseCommand {

    public ShopCommand(DonutCore plugin) {
        super(plugin, "donutcore.shop.use", true);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        new MainShopMenu(plugin, player(sender)).open();
    }
}
