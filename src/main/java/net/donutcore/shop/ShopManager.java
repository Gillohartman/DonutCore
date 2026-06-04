package net.donutcore.shop;

import net.donutcore.DonutCore;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

/**
 * Backing logic for the configurable GUI shop (/shop). The actual inventories
 * are rendered by {@link MainShopMenu} and {@link CategoryShopMenu}; this class
 * holds shared helpers and transaction logic.
 */
public final class ShopManager {

    private final DonutCore plugin;

    public ShopManager(DonutCore plugin) {
        this.plugin = plugin;
    }

    public ConfigurationSection mainMenu() {
        return plugin.configs().shops().getConfigurationSection("main-menu");
    }

    public ConfigurationSection category(String id) {
        return plugin.configs().shops()
                .getConfigurationSection("categories." + id);
    }

    /**
     * Attempt to buy a shop entry for the player.
     *
     * @return null on success or an error key.
     */
    public String buy(Player player, Material material, int amount, double price) {
        if (price < 0) {
            return "shop-not-buyable";
        }
        if (!plugin.economy().has(player.getUniqueId(), price)) {
            return "insufficient-funds";
        }
        // Ensure there's room.
        var leftover = player.getInventory().addItem(new org.bukkit.inventory.ItemStack(material, amount));
        if (!leftover.isEmpty()) {
            // Roll back partial add.
            leftover.values().forEach(stack ->
                    player.getInventory().removeItem(stack));
            return "inventory-full";
        }
        plugin.economy().withdraw(player.getUniqueId(), price);
        return null;
    }

    /**
     * Sell {@code amount} of {@code material} from the player's inventory at the
     * given per-stack price.
     *
     * @return null on success or an error key.
     */
    public String sell(Player player, Material material, int amount, double pricePer) {
        if (pricePer < 0) {
            return "shop-not-sellable";
        }
        int have = countMaterial(player, material);
        if (have < amount) {
            return "not-enough-items";
        }
        player.getInventory().removeItem(new org.bukkit.inventory.ItemStack(material, amount));
        double total = pricePer * amount;
        plugin.economy().deposit(player.getUniqueId(), total);
        var data = plugin.players().getCached(player.getUniqueId());
        if (data != null) {
            data.addItemsSold(amount);
            data.addEarnings(total);
        }
        return null;
    }

    private int countMaterial(Player player, Material material) {
        int count = 0;
        for (var item : player.getInventory().getContents()) {
            if (item != null && item.getType() == material) {
                count += item.getAmount();
            }
        }
        return count;
    }
}
