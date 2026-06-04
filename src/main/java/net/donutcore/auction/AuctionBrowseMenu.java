package net.donutcore.auction;

import net.donutcore.DonutCore;
import net.donutcore.gui.Menu;
import net.donutcore.model.AuctionListing;
import net.donutcore.util.ItemBuilder;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Browsable, paginated auction house view. Left-click buys a listing instantly
 * (with a confirmation via shift-click protection handled by the buy flow).
 * Supports category filtering and a free-text item search.
 */
public final class AuctionBrowseMenu extends Menu {

    private static final int PAGE_SIZE = 45; // top 5 rows; bottom row = controls

    private final DonutCore plugin;
    private final List<Long> slotToListing = new ArrayList<>();
    private String category;
    private final String search;
    private int page;

    public AuctionBrowseMenu(DonutCore plugin, Player viewer, String category, String search) {
        super(viewer);
        this.plugin = plugin;
        this.category = category == null ? "ALL" : category.toUpperCase(Locale.ROOT);
        this.search = search == null ? null : search.toLowerCase(Locale.ROOT);
    }

    @Override
    protected Component title() {
        return mm(plugin.configs().auctionHouse().getString("gui.browse-title",
                "<gold>Auction House"));
    }

    @Override
    protected int rows() {
        return 6;
    }

    @Override
    protected void build() {
        slotToListing.clear();

        List<AuctionListing> listings = filtered();
        int from = page * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, listings.size());

        // Pre-fill index map with -1 so slot lookups are safe.
        for (int i = 0; i < 54; i++) {
            slotToListing.add(-1L);
        }

        int slot = 0;
        for (int i = from; i < to; i++) {
            AuctionListing listing = listings.get(i);
            set(slot, render(listing));
            slotToListing.set(slot, listing.id());
            slot++;
        }

        // Controls on the bottom row.
        if (page > 0) {
            set(45, new ItemBuilder(Material.ARROW).name("<yellow>Previous Page").build());
        }
        set(49, new ItemBuilder(Material.NETHER_STAR)
                .name("<gold>Category: <yellow>" + category)
                .loreLines("<gray>Click to cycle categories.").build());
        if (to < listings.size()) {
            set(53, new ItemBuilder(Material.ARROW).name("<yellow>Next Page").build());
        }
        ItemStack filler = new ItemBuilder(Material.BLACK_STAINED_GLASS_PANE)
                .name("<reset>").build();
        for (int i = 45; i < 54; i++) {
            if (inventory.getItem(i) == null) {
                set(i, filler);
            }
        }
    }

    private ItemStack render(AuctionListing listing) {
        List<String> lore = new ArrayList<>();
        lore.add(" ");
        lore.add("<gray>Price: <green>" + NumberUtil.money(listing.price()));
        lore.add("<gray>Seller: <white>" + listing.sellerName());
        lore.add("<gray>Time left: <white>" + formatRemaining(listing.remainingMillis()));
        lore.add(" ");
        lore.add("<yellow>Click to buy.");
        return new ItemBuilder(listing.item().clone())
                .loreStrings(lore)
                .build();
    }

    private String formatRemaining(long millis) {
        if (millis <= 0) {
            return "expired";
        }
        long minutes = millis / 60_000L;
        long hours = minutes / 60;
        minutes %= 60;
        if (hours > 0) {
            return hours + "h " + minutes + "m";
        }
        return minutes + "m";
    }

    private List<AuctionListing> filtered() {
        List<AuctionListing> all = plugin.auctions().activeListings();
        List<AuctionListing> out = new ArrayList<>();
        for (AuctionListing l : all) {
            if (!"ALL".equals(category) && !category.equalsIgnoreCase(l.category())) {
                continue;
            }
            if (search != null) {
                String type = l.item().getType().name().toLowerCase(Locale.ROOT);
                if (!type.contains(search)) {
                    continue;
                }
            }
            out.add(l);
        }
        return out;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        int slot = event.getRawSlot();
        if (slot == 45) {
            if (page > 0) {
                page--;
                refresh();
            }
            return;
        }
        if (slot == 53) {
            page++;
            refresh();
            return;
        }
        if (slot == 49) {
            cycleCategory();
            page = 0;
            refresh();
            return;
        }
        if (slot < 0 || slot >= slotToListing.size()) {
            return;
        }
        long listingId = slotToListing.get(slot);
        if (listingId < 0) {
            return;
        }
        if (event.getClick() == ClickType.LEFT || event.getClick() == ClickType.RIGHT) {
            double price = plugin.auctions().activeListings().stream()
                    .filter(l -> l.id() == listingId)
                    .findFirst()
                    .map(AuctionListing::price)
                    .orElse(0.0);
            plugin.auctions().buy(viewer, listingId, key -> {
                if (key != null) {
                    plugin.configs().send(viewer, key);
                } else {
                    plugin.configs().send(viewer, "ah-bought",
                            Text.ph("price", NumberUtil.money(price)));
                }
                refresh();
            });
        }
    }

    private void cycleCategory() {
        List<String> cats = plugin.configs().auctionHouse().getStringList("categories");
        if (cats.isEmpty()) {
            cats = List.of("ALL");
        }
        int idx = cats.indexOf(category);
        category = cats.get((idx + 1) % cats.size());
    }
}
