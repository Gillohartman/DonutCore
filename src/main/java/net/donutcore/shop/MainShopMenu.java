package net.donutcore.shop;

import net.donutcore.DonutCore;
import net.donutcore.gui.Menu;
import net.donutcore.util.ItemBuilder;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * The main shop menu. Categories, slots, and icons all come from shops.yml.
 * A Totem of Undying represents the shop.
 */
public final class MainShopMenu extends Menu {

    private final DonutCore plugin;
    // slot -> action (either a category id, or a command to run)
    private final Map<Integer, ButtonAction> actions = new HashMap<>();

    public MainShopMenu(DonutCore plugin, Player viewer) {
        super(viewer);
        this.plugin = plugin;
    }

    private record ButtonAction(String category, String command) {
    }

    @Override
    protected Component title() {
        return mm(plugin.shops().mainMenu().getString("title", "Shop"));
    }

    @Override
    protected int rows() {
        return Math.max(1, Math.min(6, plugin.shops().mainMenu().getInt("rows", 3)));
    }

    @Override
    protected void build() {
        actions.clear();
        ConfigurationSection menu = plugin.shops().mainMenu();

        ConfigurationSection buttons = menu.getConfigurationSection("buttons");
        if (buttons != null) {
            for (String key : buttons.getKeys(false)) {
                ConfigurationSection b = buttons.getConfigurationSection(key);
                if (b == null) {
                    continue;
                }
                int slot = b.getInt("slot");
                Material icon = matOr(b.getString("icon"), Material.PAPER);
                ItemStack item = new ItemBuilder(icon)
                        .name(b.getString("name", key))
                        .loreStrings(b.getStringList("lore"))
                        .glow(true)
                        .build();
                set(slot, item);
                actions.put(slot, new ButtonAction(
                        b.getString("category"), b.getString("command")));
            }
        }

        // Decorative Totem somewhere central if a free centre slot exists.
        // (Server owners can also add it as a button explicitly.)

        // Filler.
        ConfigurationSection filler = menu.getConfigurationSection("filler");
        if (filler != null) {
            Material fm = matOr(filler.getString("material"), Material.AIR);
            if (fm != Material.AIR) {
                fill(new ItemBuilder(fm).name(filler.getString("name", " ")).build());
            }
        }
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        ButtonAction action = actions.get(event.getSlot());
        if (action == null) {
            return;
        }
        if (action.command() != null && !action.command().isBlank()) {
            viewer.closeInventory();
            viewer.performCommand(action.command());
            return;
        }
        if (action.category() != null) {
            new CategoryShopMenu(plugin, viewer, action.category()).open();
        }
    }

    private Material matOr(String name, Material fallback) {
        if (name == null) {
            return fallback;
        }
        Material m = Material.matchMaterial(name);
        return m == null ? fallback : m;
    }
}
