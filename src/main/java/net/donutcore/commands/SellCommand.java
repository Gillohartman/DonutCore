package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.model.PlayerData;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Handles both {@code /sell} (sell the held stack) and {@code /sellall}
 * (sell every sellable item in the inventory). The bound alias decides which.
 */
public final class SellCommand extends BaseCommand {

    public SellCommand(DonutCore plugin) {
        super(plugin, "donutcore.economy.sell", true);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        Player player = player(sender);
        boolean all = label.equalsIgnoreCase("sellall");

        double total = 0;
        long count = 0;

        if (all) {
            ItemStack[] contents = player.getInventory().getStorageContents();
            for (int i = 0; i < contents.length; i++) {
                ItemStack stack = contents[i];
                if (stack == null || !plugin.economy().isSellable(stack.getType())) {
                    continue;
                }
                total += plugin.economy().computeSale(player, stack);
                count += stack.getAmount();
                contents[i] = null;
            }
            player.getInventory().setStorageContents(contents);
        } else {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand == null || hand.getType().isAir()) {
                plugin.configs().send(sender, "nothing-to-sell");
                return;
            }
            if (!plugin.economy().isSellable(hand.getType())) {
                plugin.configs().send(sender, "not-sellable");
                return;
            }
            total = plugin.economy().computeSale(player, hand);
            count = hand.getAmount();
            player.getInventory().setItemInMainHand(null);
        }

        if (count <= 0 || total <= 0) {
            plugin.configs().send(sender, "nothing-to-sell");
            return;
        }

        plugin.economy().deposit(player.getUniqueId(), total);
        PlayerData data = plugin.players().getCached(player.getUniqueId());
        if (data != null) {
            data.addItemsSold(count);
            data.addEarnings(total);
        }
        plugin.configs().send(sender, "sold-items",
                Text.ph("count", NumberUtil.integer(count)),
                Text.ph("amount", NumberUtil.money(total)));
    }
}
