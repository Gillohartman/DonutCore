package net.donutcore.shop;

import net.donutcore.DonutCore;
import net.donutcore.gui.Menu;
import net.donutcore.util.ItemBuilder;
import net.donutcore.util.NumberUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders a single shop category. Left-click buys, right-click sells, shift
 * multiplies the quantity by the stack amount where applicable.
 */
public final class CategoryShopMenu extends Menu {

    private final DonutCore plugin;
    private final String categoryId;
    private final Map<Integer, Entry> entries = new HashMap<>();

    public CategoryShopMenu(DonutCore plugin, Player viewer, String categoryId) {
        super(viewer);
        this.plugin = plugin;
        this.categoryId = categoryId;
    }

    private record Entry(Material material, int amount, double buy, double sell) {
    }

    private ConfigurationSection section() {
        return plugin.shop().category(categoryId);
    }

    @Override
    protected Component title() {
        ConfigurationSection sec = section();
        return mm(sec == null ? "Shop" : sec.getString("title", "Shop"));
    }

    @Override
    protected int rows() {
        ConfigurationSection sec = section();
        return sec == null ? 3 : Math.max(1, Math.min(6, sec.getInt("rows", 6)));
    }

    @Override
    protected void build() {
        entries.clear();
        ConfigurationSection sec = section();
        if (sec == null) {
            return;
        }
        ConfigurationSection items = sec.getConfigurationSection("items");
        if (items != null) {
            for (String key : items.getKeys(false)) {
                ConfigurationSection i = items.getConfigurationSection(key);
                if (i == null) {
                    continue;
                }
                Material mat = Material.matchMaterial(i.getString("material", "STONE"));
                if (mat == null) {
                    continue;
                }
                int slot = i.getInt("slot");
                int amount = i.getInt("amount", 1);
                double buy = i.getDouble("buy", -1);
                double sell = i.getDouble("sell", -1);
                entries.put(slot, new Entry(mat, amount, buy, sell));
                set(slot, render(mat, amount, buy, sell));
            }
        }
        // Back button.
        set(rows() * 9 - 1, new ItemBuilder(Material.BARRIER).name("<red>Back").build());
    }

    private ItemStack render(Material mat, int amount, double buy, double sell) {
        List<String> lore = new ArrayList<>();
        lore.add(" ");
        if (buy >= 0) {
            lore.add("<green>Left-click to buy <white>x" + amount
                    + " <gray>for <white>" + NumberUtil.money(buy));
        } else {
            lore.add("<dark_gray>Not for sale");
        }
        if (sell >= 0) {
            lore.add("<gold>Right-click to sell <white>x" + amount
                    + " <gray>for <white>" + NumberUtil.money(sell));
        }
        return new ItemBuilder(mat, amount)
                .name("<white>" + pretty(mat))
                .loreStrings(lore)
                .build();
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        if (event.getSlot() == rows() * 9 - 1) {
            new MainShopMenu(plugin, viewer).open();
            return;
        }
        Entry entry = entries.get(event.getSlot());
        if (entry == null) {
            return;
        }
        if (event.getClick() == ClickType.LEFT || event.getClick() == ClickType.SHIFT_LEFT) {
            String err = plugin.shop().buy(viewer, entry.material(), entry.amount(), entry.buy());
            if (err != null) {
                feedback(err);
            } else {
                viewer.sendMessage(plugin.configs().prefixed("shop-bought",
                        net.donutcore.util.Text.ph("item", pretty(entry.material())),
                        net.donutcore.util.Text.ph("amount", String.valueOf(entry.amount())),
                        net.donutcore.util.Text.ph("price", NumberUtil.money(entry.buy()))));
            }
        } else if (event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT) {
            String err = plugin.shop().sell(viewer, entry.material(), entry.amount(), entry.sell());
            if (err != null) {
                feedback(err);
            } else {
                viewer.sendMessage(plugin.configs().prefixed("shop-sold",
                        net.donutcore.util.Text.ph("item", pretty(entry.material())),
                        net.donutcore.util.Text.ph("amount", String.valueOf(entry.amount())),
                        net.donutcore.util.Text.ph("price", NumberUtil.money(entry.sell()))));
            }
        }
    }

    private void feedback(String key) {
        viewer.sendMessage(plugin.configs().prefixed(key));
    }

    private String pretty(Material m) {
        String n = m.name().toLowerCase().replace('_', ' ');
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
}
