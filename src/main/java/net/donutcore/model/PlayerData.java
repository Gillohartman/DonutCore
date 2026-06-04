package net.donutcore.model;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * In-memory representation of a single player's persistent state.
 *
 * <p>Money and shards use simple primitives guarded by the owning manager which
 * always mutates them on the main thread; the {@link #dirty} flag lets the
 * autosave task know which records need flushing.</p>
 */
public final class PlayerData {

    private final UUID uuid;
    private volatile String name;

    private double balance;
    private long shards;
    private long mobKills;
    private long playerKills;
    private long itemsSold;
    private double totalEarnings;
    private long resourcesProduced;
    private int sellMultiLevel;

    private final AtomicBoolean dirty = new AtomicBoolean(false);

    public PlayerData(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }

    public UUID uuid() {
        return uuid;
    }

    public String name() {
        return name;
    }

    public void name(String name) {
        if (name != null && !name.equals(this.name)) {
            this.name = name;
            markDirty();
        }
    }

    public double balance() {
        return balance;
    }

    public void balance(double value) {
        this.balance = Math.max(0, value);
        markDirty();
    }

    public long shards() {
        return shards;
    }

    public void shards(long value) {
        this.shards = Math.max(0, value);
        markDirty();
    }

    public void addShards(long delta) {
        shards(this.shards + delta);
    }

    public long mobKills() {
        return mobKills;
    }

    public void mobKills(long value) {
        this.mobKills = value;
        markDirty();
    }

    public void incrementMobKills() {
        mobKills(this.mobKills + 1);
    }

    public long playerKills() {
        return playerKills;
    }

    public void playerKills(long value) {
        this.playerKills = value;
        markDirty();
    }

    public void incrementPlayerKills() {
        playerKills(this.playerKills + 1);
    }

    public long itemsSold() {
        return itemsSold;
    }

    public void addItemsSold(long delta) {
        this.itemsSold += delta;
        markDirty();
    }

    public double totalEarnings() {
        return totalEarnings;
    }

    public void addEarnings(double delta) {
        this.totalEarnings += delta;
        markDirty();
    }

    public long resourcesProduced() {
        return resourcesProduced;
    }

    public void addResourcesProduced(long delta) {
        this.resourcesProduced += delta;
        markDirty();
    }

    public int sellMultiLevel() {
        return sellMultiLevel;
    }

    public void sellMultiLevel(int level) {
        this.sellMultiLevel = Math.max(0, level);
        markDirty();
    }

    public boolean isDirty() {
        return dirty.get();
    }

    public void markDirty() {
        dirty.set(true);
    }

    public void clearDirty() {
        dirty.set(false);
    }
}
