package net.donutcore.auction;

import net.donutcore.DonutCore;
import net.donutcore.gui.Menu;
import net.donutcore.model.AuctionListing;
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
 * Shows a player's collectible listings: items that expired unsold (returned on
 * click) and sold listings (acknowledged on click). Data is fetched once by the
 * command and handed in, so the GUI itself never blocks.
 */
public final class AuctionExpiredMenu extends Menu {

    private final DonutCore plugin;
    private final List<AuctionListing> collectibles;
    private final List<Long> slotToId = new ArrayList<>();

    public AuctionExpiredMenu(DonutCore plugin, Player viewer, List<AuctionListing> collectibles) {
        super(viewer);
        this.plugin = plugin;
        this.collectibles = new ArrayList<>(collectibles);
    }

    @Override
    protected Component title() {
        return mm(plugin.configs().auctionHouse().getString("gui.expired-title",
                "<gold>Your Auctions"));
    }

    @Override
    protected int rows() {
        return Math.max(1, Math.min(6, plugin.configs().auctionHouse().getInt("gui.expired-rows", 6)));
    }

    @Override
    protected void build() {
        slotToId.clear();
        for (int i = 0; i < rows() * 9; i++) {
            slotToId.add(-1L);
        }
        int slot = 0;
        int max = rows() * 9;
        for (AuctionListing listing : collectibles) {
            if (slot >= max) {
                break;
            }
            List<String> lore = new ArrayList<>();
            lore.add(" ");
            if (listing.sold()) {
                lore.add("<green>SOLD for " + NumberUtil.money(listing.price()));
                lore.add("<gray>Click to acknowledge.");
            } else {
                lore.add("<red>EXPIRED - unsold");
                lore.add("<gray>Click to reclaim your item.");
            }
            set(slot, new ItemBuilder(listing.item().clone()).loreStrings(lore).build());
            slotToId.set(slot, listing.id());
            slot++;
        }
        if (collectibles.isEmpty()) {
            set(rows() * 9 / 2, new ItemBuilder(Material.BARRIER)
                    .name("<gray>Nothing to collect.").build());
        }
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= slotToId.size()) {
            return;
        }
        long id = slotToId.get(slot);
        if (id < 0) {
            return;
        }
        AuctionListing listing = collectibles.stream()
                .filter(l -> l.id() == id)
                .findFirst().orElse(null);
        if (listing == null) {
            return;
        }
        plugin.auctions().collect(viewer, listing, key -> {
            if (key != null) {
                plugin.configs().send(viewer, key);
                return;
            }
            collectibles.remove(listing);
            plugin.configs().send(viewer, "ah-collected");
            refresh();
        });
    }
}
