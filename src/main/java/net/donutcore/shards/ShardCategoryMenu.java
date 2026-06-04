package net.donutcore.shards;

import net.donutcore.DonutCore;
import net.donutcore.gui.Menu;
import net.donutcore.spawner.SpawnerType;
import net.donutcore.util.ItemBuilder;
import net.donutcore.util.Text;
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
 * Items within a shard-shop category. Each item is either a spawner (links to a
 * spawners.yml type) or a plain material stack. Clicking buys it for shards.
 */
public final class ShardCategoryMenu extends Menu {

    private final DonutCore plugin;
    private final String categoryId;
    private final Map<Integer, ShardItem> items = new HashMap<>();
    private int nextSlot;

    public ShardCategoryMenu(DonutCore plugin, Player viewer, String categoryId) {
        super(viewer);
        this.plugin = plugin;
        this.categoryId = categoryId;
    }

    private record ShardItem(String spawnerType, Material material, int amount, long price) {
    }

    private ConfigurationSection section() {
        return plugin.configs().shards()
                .getConfigurationSection("shop.categories." + categoryId);
    }

    @Override
    protected Component title() {
        ConfigurationSection s = section();
        return mm(s == null ? "Shard Shop" : s.getString("display-name", "Shard Shop"));
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected void build() {
        items.clear();
        nextSlot = 0;
        ConfigurationSection sec = section();
        long defaultSpawnerPrice = plugin.configs().shards()
                .getLong("shop.default-spawner-price", 500);
        if (sec != null) {
            ConfigurationSection itemsSec = sec.getConfigurationSection("items");
            if (itemsSec != null) {
                for (String key : itemsSec.getKeys(false)) {
                    ConfigurationSection i = itemsSec.getConfigurationSection(key);
                    if (i == null) {
                        continue;
                    }
                    String spawnerType = i.getString("spawner-type");
                    long price = i.getLong("price", spawnerType != null ? defaultSpawnerPrice : 0);
                    if (spawnerType != null) {
                        SpawnerType type = plugin.spawners().type(spawnerType);
                        if (type == null) {
                            continue;
                        }
                        addItem(new ShardItem(type.id(), null, 1, price),
                                renderSpawner(type, price));
                    } else {
                        Material mat = Material.matchMaterial(i.getString("material", "STONE"));
                        if (mat == null) {
                            continue;
                        }
                        int amount = i.getInt("amount", 1);
                        addItem(new ShardItem(null, mat, amount, price),
                                renderMaterial(mat, amount, price));
                    }
                }
            }
        }
        set(rows() * 9 - 1, new ItemBuilder(Material.BARRIER).name("<red>Back").build());
    }

    private void addItem(ShardItem item, ItemStack icon) {
        // Auto-place items left to right, skipping the last row's back button.
        while (nextSlot < rows() * 9 - 9 && inventory.getItem(nextSlot) != null) {
            nextSlot++;
        }
        if (nextSlot >= rows() * 9 - 9) {
            return;
        }
        set(nextSlot, icon);
        items.put(nextSlot, item);
        nextSlot++;
    }

    private ItemStack renderSpawner(SpawnerType type, long price) {
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Produces: <white>" + pretty(type.produces()));
        lore.add(" ");
        lore.add("<light_purple>Cost: <white>" + price + " Shards");
        lore.add("<yellow>Click to purchase.");
        return new ItemBuilder(Material.SPAWNER)
                .name(type.displayName())
                .loreStrings(lore)
                .glow(true)
                .build();
    }

    private ItemStack renderMaterial(Material mat, int amount, long price) {
        return new ItemBuilder(mat, amount)
                .name("<white>" + pretty(mat))
                .loreLines(" ", "<light_purple>Cost: <white>" + price + " Shards",
                        "<yellow>Click to purchase.")
                .build();
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        if (event.getSlot() == rows() * 9 - 1) {
            new ShardShopMenu(plugin, viewer).open();
            return;
        }
        ShardItem item = items.get(event.getSlot());
        if (item == null) {
            return;
        }
        if (!plugin.shards().has(viewer.getUniqueId(), item.price())) {
            viewer.sendMessage(plugin.configs().prefixed("shards-insufficient"));
            return;
        }
        ItemStack give;
        if (item.spawnerType() != null) {
            give = plugin.spawners().createSpawnerItem(item.spawnerType(), 1);
        } else {
            give = new ItemStack(item.material(), item.amount());
        }
        if (give == null) {
            return;
        }
        var leftover = viewer.getInventory().addItem(give);
        if (!leftover.isEmpty()) {
            leftover.values().forEach(s -> viewer.getInventory().removeItem(s));
            viewer.sendMessage(plugin.configs().prefixed("inventory-full"));
            return;
        }
        plugin.shards().take(viewer.getUniqueId(), item.price());
        viewer.sendMessage(plugin.configs().prefixed("shards-bought",
                Text.ph("price", String.valueOf(item.price()))));
        refresh();
    }

    private String pretty(Material m) {
        String n = m.name().toLowerCase().replace('_', ' ');
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
}
