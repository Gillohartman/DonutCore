package net.donutcore.model;

import org.bukkit.Location;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A placed custom spawner. Authoritative state lives in the database; this
 * object is the loaded representation used by the production task.
 */
public final class SpawnerData {

    private final Location location;
    private final String typeId;
    private final UUID owner;

    private int stackSize;
    private long stored;
    private boolean autoDrop;

    private final AtomicBoolean dirty = new AtomicBoolean(false);

    public SpawnerData(Location location, String typeId, UUID owner,
                       int stackSize, long stored, boolean autoDrop) {
        this.location = location;
        this.typeId = typeId;
        this.owner = owner;
        this.stackSize = Math.max(1, stackSize);
        this.stored = Math.max(0, stored);
        this.autoDrop = autoDrop;
    }

    public Location location() {
        return location;
    }

    public String typeId() {
        return typeId;
    }

    public UUID owner() {
        return owner;
    }

    public int stackSize() {
        return stackSize;
    }

    public void stackSize(int stackSize) {
        this.stackSize = Math.max(1, stackSize);
        markDirty();
    }

    public void addStack(int delta) {
        stackSize(this.stackSize + delta);
    }

    public long stored() {
        return stored;
    }

    public void stored(long stored) {
        this.stored = Math.max(0, stored);
        markDirty();
    }

    public void addStored(long delta) {
        stored(this.stored + delta);
    }

    public boolean autoDrop() {
        return autoDrop;
    }

    public void autoDrop(boolean autoDrop) {
        this.autoDrop = autoDrop;
        markDirty();
    }

    public boolean isDirty() {
        return dirty.get();
    }

    public void clearDirty() {
        dirty.set(false);
    }

    private void markDirty() {
        dirty.set(true);
    }

    /** Stable database key for a block location: world:x:y:z. */
    public static String key(Location loc) {
        return loc.getWorld().getName() + ':'
                + loc.getBlockX() + ':'
                + loc.getBlockY() + ':'
                + loc.getBlockZ();
    }

    public String key() {
        return key(location);
    }
}
