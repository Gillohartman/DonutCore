package net.donutcore.model;

import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * A single auction-house listing.
 */
public final class AuctionListing {

    private final long id;
    private final UUID seller;
    private final String sellerName;
    private final ItemStack item;
    private final double price;
    private final String category;
    private final long listedAt;
    private final long expiresAt;

    private volatile boolean sold;
    private volatile boolean collected;

    public AuctionListing(long id, UUID seller, String sellerName, ItemStack item,
                          double price, String category, long listedAt, long expiresAt,
                          boolean sold, boolean collected) {
        this.id = id;
        this.seller = seller;
        this.sellerName = sellerName;
        this.item = item;
        this.price = price;
        this.category = category;
        this.listedAt = listedAt;
        this.expiresAt = expiresAt;
        this.sold = sold;
        this.collected = collected;
    }

    public long id() {
        return id;
    }

    public UUID seller() {
        return seller;
    }

    public String sellerName() {
        return sellerName;
    }

    /** Returns a clone so callers can't mutate the stored stack. */
    public ItemStack item() {
        return item.clone();
    }

    public double price() {
        return price;
    }

    public String category() {
        return category;
    }

    public long listedAt() {
        return listedAt;
    }

    public long expiresAt() {
        return expiresAt;
    }

    public boolean expired() {
        return !sold && System.currentTimeMillis() >= expiresAt;
    }

    public boolean sold() {
        return sold;
    }

    public void sold(boolean sold) {
        this.sold = sold;
    }

    public boolean collected() {
        return collected;
    }

    public void collected(boolean collected) {
        this.collected = collected;
    }

    public long remainingMillis() {
        return Math.max(0, expiresAt - System.currentTimeMillis());
    }
}
