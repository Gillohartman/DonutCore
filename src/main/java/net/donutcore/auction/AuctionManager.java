package net.donutcore.auction;

import net.donutcore.DonutCore;
import net.donutcore.model.AuctionListing;
import net.donutcore.model.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * DonutSMP-style auction house. Active listings are cached in memory for fast
 * browsing; all mutations are written through to the database. Buying is made
 * race-safe by an atomic conditional UPDATE on the database row.
 */
public final class AuctionManager {

    private final DonutCore plugin;
    // id -> listing (active only)
    private final ConcurrentHashMap<Long, AuctionListing> active = new ConcurrentHashMap<>();
    private BukkitTask expiryTask;

    public AuctionManager(DonutCore plugin) {
        this.plugin = plugin;
    }

    public void loadFromDatabase() {
        plugin.database().loadActiveAuctions().thenAccept(list -> {
            for (AuctionListing l : list) {
                if (!l.expired()) {
                    active.put(l.id(), l);
                }
            }
            plugin.getLogger().info("Loaded " + active.size() + " active auction listings.");
        });
    }

    public void startTasks() {
        // Sweep expired listings out of the cache every minute.
        expiryTask = Bukkit.getScheduler().runTaskTimer(plugin, () ->
                active.values().removeIf(AuctionListing::expired), 1200L, 1200L);
    }

    public void stop() {
        if (expiryTask != null) {
            expiryTask.cancel();
        }
    }

    // ---- Listing --------------------------------------------------------

    public double listingFee(double price) {
        var cfg = plugin.configs().auctionHouse();
        double flat = cfg.getDouble("listing-fee.flat", 0);
        double percent = cfg.getDouble("listing-fee.percent", 0);
        return flat + price * (percent / 100.0);
    }

    /**
     * List the item in the player's hand. Validates limits, charges the fee,
     * persists the listing and adds it to the active cache.
     *
     * @param result called on the main thread with null on success or an error key
     */
    public void list(Player seller, ItemStack item, double price, Consumer<String> result) {
        var cfg = plugin.configs().auctionHouse();
        double min = cfg.getDouble("minimum-price", 1.0);
        double max = cfg.getDouble("maximum-price", 1e9);
        int maxListings = cfg.getInt("max-listings-per-player", 7);

        if (item == null || item.getType() == Material.AIR) {
            result.accept("ah-no-item");
            return;
        }
        if (price < min || price > max) {
            result.accept("ah-price-range");
            return;
        }
        double fee = listingFee(price);
        if (!plugin.economy().has(seller.getUniqueId(), fee)) {
            result.accept("ah-cant-afford-fee");
            return;
        }

        plugin.database().countActiveListings(seller.getUniqueId()).thenAccept(count -> {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (count >= maxListings) {
                    result.accept("ah-too-many-listings");
                    return;
                }
                // Re-validate the item is still present and charge the fee.
                ItemStack inHand = seller.getInventory().getItemInMainHand();
                if (inHand == null || !inHand.isSimilar(item)) {
                    result.accept("ah-item-moved");
                    return;
                }
                plugin.economy().withdraw(seller.getUniqueId(), fee);
                ItemStack listed = inHand.clone();
                seller.getInventory().setItemInMainHand(null);

                long now = System.currentTimeMillis();
                long expires = now + cfg.getLong("expiration-minutes", 4320) * 60_000L;
                String category = categoryFor(listed.getType());
                AuctionListing listing = new AuctionListing(-1, seller.getUniqueId(),
                        seller.getName(), listed, price, category, now, expires, false, false);

                plugin.database().insertAuction(listing).thenAccept(id ->
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            AuctionListing stored = new AuctionListing(id, seller.getUniqueId(),
                                    seller.getName(), listed, price, category, now, expires, false, false);
                            active.put(id, stored);
                            result.accept(null);
                        }));
            });
        });
    }

    // ---- Buying ---------------------------------------------------------

    /**
     * Buy a listing. The DB enforces single-sale via a conditional update so two
     * players can't buy the same item.
     */
    public void buy(Player buyer, long listingId, Consumer<String> result) {
        AuctionListing listing = active.get(listingId);
        if (listing == null) {
            result.accept("ah-listing-gone");
            return;
        }
        if (listing.seller().equals(buyer.getUniqueId())) {
            result.accept("ah-own-listing");
            return;
        }
        if (!plugin.economy().has(buyer.getUniqueId(), listing.price())) {
            result.accept("insufficient-funds");
            return;
        }
        plugin.database().markSold(listingId, buyer.getUniqueId()).thenAccept(success ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (!success) {
                        active.remove(listingId);
                        result.accept("ah-listing-gone");
                        return;
                    }
                    // Charge buyer, pay seller (minus tax), give item.
                    double price = listing.price();
                    double tax = price * (plugin.configs().auctionHouse()
                            .getDouble("sale-tax-percent", 0) / 100.0);
                    plugin.economy().withdraw(buyer.getUniqueId(), price);
                    plugin.economy().deposit(listing.seller(), price - tax);

                    var leftover = buyer.getInventory().addItem(listing.item());
                    leftover.values().forEach(s ->
                            buyer.getWorld().dropItem(buyer.getLocation(), s));

                    active.remove(listingId);
                    listing.sold(true);
                    result.accept(null);
                }));
    }

    // ---- Collection of sold/expired listings ---------------------------

    public CompletableFuture<List<AuctionListing>> collectibles(UUID seller) {
        return plugin.database().loadCollectible(seller);
    }

    /** Give back / pay out a collectible listing and mark it collected. */
    public void collect(Player player, AuctionListing listing, Consumer<String> result) {
        if (listing.sold()) {
            // Already paid at sale time in this implementation; just mark collected.
            plugin.database().markCollected(listing.id()).thenRun(() ->
                    Bukkit.getScheduler().runTask(plugin, () -> result.accept(null)));
            return;
        }
        // Expired & unsold: return the item to the seller.
        Bukkit.getScheduler().runTask(plugin, () -> {
            var leftover = player.getInventory().addItem(listing.item());
            if (!leftover.isEmpty()) {
                result.accept("inventory-full");
                return;
            }
            plugin.database().markCollected(listing.id());
            active.remove(listing.id());
            result.accept(null);
        });
    }

    // ---- Helpers --------------------------------------------------------

    public List<AuctionListing> activeListings() {
        List<AuctionListing> out = new ArrayList<>(active.values());
        out.removeIf(AuctionListing::expired);
        out.sort((a, b) -> Long.compare(b.listedAt(), a.listedAt()));
        return out;
    }

    /** Map a material to one of the configured auction categories. */
    public String categoryFor(Material m) {
        String name = m.name();
        if (m == Material.SPAWNER) {
            return "SPAWNERS";
        }
        if (name.endsWith("_SWORD") || name.endsWith("_AXE") || name.endsWith("HELMET")
                || name.endsWith("CHESTPLATE") || name.endsWith("LEGGINGS")
                || name.endsWith("BOOTS") || name.equals("BOW") || name.equals("CROSSBOW")
                || name.equals("SHIELD") || name.equals("ARROW")) {
            return "COMBAT";
        }
        if (name.endsWith("_PICKAXE") || name.endsWith("_SHOVEL") || name.endsWith("_HOE")
                || name.contains("FISHING") || name.contains("SHEARS")) {
            return "TOOLS";
        }
        if (m.isEdible()) {
            return "FOOD";
        }
        if (m.isBlock()) {
            return "BLOCKS";
        }
        return "MISC";
    }
}
