package net.donutcore.shards;

import net.donutcore.DonutCore;
import net.donutcore.gui.Menu;
import net.donutcore.spawner.SpawnerType;
import net.donutcore.util.ItemBuilder;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Top-level shard shop: shows configured categories. Operators edit categories,
 * items and prices in shards.yml.
 */
public final class ShardShopMenu extends Menu {

    private final DonutCore plugin;
    private final Map<Integer, String> categorySlots = new HashMap<>();

    public ShardShopMenu(DonutCore plugin, Player viewer) {
        super(viewer);
        this.plugin = plugin;
    }

    @Override
    protected Component title() {
        return mm(plugin.configs().shards().getString("shop.title", "Shard Shop"));
    }

    @Override
    protected int rows() {
        return Math.max(1, Math.min(6, plugin.configs().shards().getInt("shop.rows", 6)));
    }

    @Override
    protected void build() {
        categorySlots.clear();
        ConfigurationSection cats = plugin.configs().shards()
                .getConfigurationSection("shop.categories");
        if (cats != null) {
            for (String id : cats.getKeys(false)) {
                ConfigurationSection c = cats.getConfigurationSection(id);
                if (c == null) {
                    continue;
                }
                int slot = c.getInt("slot");
                Material icon = matOr(c.getString("icon"), Material.CHEST);
                set(slot, new ItemBuilder(icon)
                        .name(c.getString("display-name", id))
                        .loreLines("<gray>Click to browse")
                        .glow(true)
                        .build());
                categorySlots.put(slot, id);
            }
        }
        // Show the viewer's shard balance.
        set(rows() * 9 - 5, new ItemBuilder(Material.NETHER_STAR)
                .name("<light_purple>Your Shards: <white>"
                        + plugin.shards().getShards(viewer.getUniqueId()))
                .build());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        String cat = categorySlots.get(event.getSlot());
        if (cat != null) {
            new ShardCategoryMenu(plugin, viewer, cat).open();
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
