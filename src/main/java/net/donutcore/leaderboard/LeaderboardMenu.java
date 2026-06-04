package net.donutcore.leaderboard;

import net.donutcore.DonutCore;
import net.donutcore.database.Database;
import net.donutcore.gui.Menu;
import net.donutcore.util.ItemBuilder;
import net.donutcore.util.NumberUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Displays every configured leaderboard as a single icon whose lore lists the
 * cached top entries. All data comes from {@link LeaderboardManager}'s cache so
 * the GUI never blocks.
 */
public final class LeaderboardMenu extends Menu {

    private final DonutCore plugin;

    public LeaderboardMenu(DonutCore plugin, Player viewer) {
        super(viewer);
        this.plugin = plugin;
    }

    @Override
    protected Component title() {
        return mm(plugin.configs().leaderboards().getString("gui.title", "<gold>Leaderboards"));
    }

    @Override
    protected int rows() {
        return Math.max(1, Math.min(6, plugin.configs().leaderboards().getInt("gui.rows", 3)));
    }

    @Override
    protected void build() {
        ItemStack filler = new ItemBuilder(Material.GRAY_STAINED_GLASS_PANE)
                .name("<reset>").build();
        for (LeaderboardManager.Board board : plugin.leaderboards().boards()) {
            ItemStack icon = render(board);
            int slot = board.slot();
            if (slot < 0 || slot >= rows() * 9) {
                continue;
            }
            set(slot, icon);
        }
        fill(filler);
    }

    private ItemStack render(LeaderboardManager.Board board) {
        List<Database.TopEntry> entries = plugin.leaderboards().top(board.id());
        List<String> lore = new ArrayList<>();
        lore.add(" ");
        int rank = 1;
        for (Database.TopEntry e : entries) {
            lore.add("<gray>" + rank + ". <white>" + e.name()
                    + " <dark_gray>- <yellow>" + format(board.format(), e.value()));
            rank++;
        }
        if (entries.isEmpty()) {
            lore.add("<gray>No data yet.");
        }
        Material material = matchIcon(board.icon());
        return new ItemBuilder(material)
                .name(board.displayName())
                .loreStrings(lore)
                .build();
    }

    private String format(String format, double value) {
        return "money".equalsIgnoreCase(format)
                ? NumberUtil.money(value)
                : NumberUtil.integer((long) value);
    }

    private Material matchIcon(String name) {
        Material m = Material.matchMaterial(name == null ? "" : name);
        return m == null ? Material.PAPER : m;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        // Display only - clicks are ignored (event already cancelled by listener).
    }
}
