package net.donutcore.spawner;

import net.donutcore.DonutCore;
import net.donutcore.model.PlayerData;
import net.donutcore.model.SpawnerData;
import net.donutcore.util.ItemBuilder;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages custom resource spawners.
 *
 * <p>Spawners never spawn mobs. Each placed spawner accumulates its configured
 * resource into an internal buffer on a fixed tick. Right-clicking collects the
 * buffer; sneak + right-click with a matching spawner item stacks it; stacking
 * multiplies production proportionally. Optionally a spawner can be switched to
 * auto-drop mode where produced items pop into the world instead of buffering.</p>
 */
public final class SpawnerManager {

    private final DonutCore plugin;
    private final Map<String, SpawnerType> types = new HashMap<>();
    private final Map<String, SpawnerData> spawners = new ConcurrentHashMap<>();

    private final NamespacedKey keyType;
    private final NamespacedKey keyStack;

    private int productionInterval;
    private long maxStored;
    private int maxStackSize;
    private boolean autoDropDefault;
    private double autoDropOffsetY;

    private BukkitTask productionTask;
    private BukkitTask saveTask;

    public SpawnerManager(DonutCore plugin) {
        this.plugin = plugin;
        this.keyType = new NamespacedKey(plugin, "spawner_type");
        this.keyStack = new NamespacedKey(plugin, "spawner_stack");
        reload();
    }

    public void reload() {
        types.clear();
        ConfigurationSection cfg = plugin.configs().spawners();
        productionInterval = cfg.getInt("production-interval-ticks", 100);
        maxStored = cfg.getLong("max-stored-items", 6912);
        maxStackSize = cfg.getInt("max-stack-size", 100);
        autoDropDefault = cfg.getBoolean("auto-drop-default", false);
        autoDropOffsetY = cfg.getDouble("auto-drop-offset-y", 1.0);

        ConfigurationSection typesSec = cfg.getConfigurationSection("types");
        if (typesSec != null) {
            for (String id : typesSec.getKeys(false)) {
                ConfigurationSection t = typesSec.getConfigurationSection(id);
                if (t == null) {
                    continue;
                }
                Material icon = materialOr(t.getString("icon"), Material.SPAWNER);
                Material produces = materialOr(t.getString("produces"), Material.STONE);
                types.put(id.toUpperCase(), new SpawnerType(
                        id.toUpperCase(),
                        t.getString("display-name", id),
                        icon,
                        produces,
                        Math.max(1, t.getInt("amount-per-tick", 1))));
            }
        }
    }

    private Material materialOr(String name, Material fallback) {
        if (name == null) {
            return fallback;
        }
        Material m = Material.matchMaterial(name);
        return m == null ? fallback : m;
    }

    // ---- Lifecycle ------------------------------------------------------

    public void loadFromDatabase() {
        plugin.database().loadAllSpawners().thenAccept(list -> {
            for (SpawnerData s : list) {
                spawners.put(s.key(), s);
            }
            plugin.getLogger().info("Loaded " + list.size() + " custom spawners.");
        });
    }

    public void startTasks() {
        productionTask = Bukkit.getScheduler().runTaskTimer(
                plugin, this::produce, productionInterval, productionInterval);
        // Flush dirty spawners every 60s asynchronously.
        saveTask = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin, this::flushDirty, 1200L, 1200L);
    }

    public void stop() {
        if (productionTask != null) {
            productionTask.cancel();
        }
        if (saveTask != null) {
            saveTask.cancel();
        }
        // Persist everything best-effort.
        for (SpawnerData s : spawners.values()) {
            plugin.database().saveSpawner(s);
        }
    }

    // ---- Production (main thread) --------------------------------------

    private void produce() {
        for (SpawnerData s : spawners.values()) {
            Location loc = s.location();
            // Skip work for unloaded chunks: zero TPS impact when nobody's around.
            if (loc.getWorld() == null || !loc.getChunk().isLoaded()) {
                continue;
            }
            SpawnerType type = types.get(s.typeId());
            if (type == null) {
                continue;
            }
            long produced = (long) type.amountPerTick() * s.stackSize();
            if (produced <= 0) {
                continue;
            }

            // Track lifetime production for stats / leaderboards.
            if (s.owner() != null) {
                PlayerData owner = plugin.players().getCached(s.owner());
                if (owner != null) {
                    owner.addResourcesProduced(produced);
                }
            }

            if (s.autoDrop()) {
                dropItems(loc, type.produces(), produced);
            } else {
                long space = maxStored - s.stored();
                if (space > 0) {
                    s.addStored(Math.min(space, produced));
                }
            }
        }
    }

    private void dropItems(Location loc, Material material, long amount) {
        Location drop = loc.clone().add(0.5, autoDropOffsetY, 0.5);
        long remaining = amount;
        int maxStack = material.getMaxStackSize();
        while (remaining > 0) {
            int give = (int) Math.min(maxStack, remaining);
            loc.getWorld().dropItem(drop, new ItemStack(material, give));
            remaining -= give;
        }
    }

    // ---- Collection -----------------------------------------------------

    /**
     * Collect a spawner's buffer into the player's inventory. Items that don't
     * fit remain in the buffer.
     *
     * @return the number of items actually given
     */
    public long collect(Player player, SpawnerData s) {
        SpawnerType type = types.get(s.typeId());
        if (type == null || s.stored() <= 0) {
            return 0;
        }
        long toGive = s.stored();
        long given = giveItems(player, type.produces(), toGive);
        if (given > 0) {
            s.stored(s.stored() - given);
            plugin.database().saveSpawner(s);
        }
        return given;
    }

    /** Give up to {@code amount} of a material to a player, returns amount given. */
    private long giveItems(Player player, Material material, long amount) {
        long remaining = amount;
        int maxStack = material.getMaxStackSize();
        long given = 0;
        while (remaining > 0) {
            int stackSize = (int) Math.min(maxStack, remaining);
            ItemStack stack = new ItemStack(material, stackSize);
            Map<Integer, ItemStack> leftover = player.getInventory().addItem(stack);
            int notAdded = leftover.values().stream().mapToInt(ItemStack::getAmount).sum();
            int added = stackSize - notAdded;
            given += added;
            remaining -= added;
            if (added == 0) {
                break; // inventory full
            }
        }
        return given;
    }

    // ---- Placement / break / stack -------------------------------------

    /** Register a newly placed spawner (called from the place listener). */
    public SpawnerData place(Location loc, String typeId, UUID owner) {
        SpawnerData data = new SpawnerData(loc, typeId, owner, 1, 0, autoDropDefault);
        spawners.put(data.key(), data);
        // Neutralise the vanilla spawner so it never spawns mobs.
        neutralise(loc.getBlock());
        // Track spawner count on the owner.
        if (owner != null) {
            PlayerData od = plugin.players().getCached(owner);
            // (spawner count is computed live from the map for the owner in stats)
        }
        plugin.database().saveSpawner(data);
        return data;
    }

    /** Disable a vanilla spawner block so it produces no entities. */
    private void neutralise(Block block) {
        if (block.getState() instanceof CreatureSpawner cs) {
            cs.setSpawnedType(EntityType.AREA_EFFECT_CLOUD); // harmless placeholder
            cs.setRequiredPlayerRange(0);   // never activates
            cs.setSpawnCount(0);
            cs.setMaxNearbyEntities(0);
            cs.setDelay(Integer.MAX_VALUE);
            cs.setMinSpawnDelay(Integer.MAX_VALUE);
            cs.setMaxSpawnDelay(Integer.MAX_VALUE);
            cs.update(true, false);
        }
    }

    /** Add to a spawner's stack. Returns the new size, or -1 if over the cap. */
    public int stack(SpawnerData s, int amount) {
        if (s.stackSize() + amount > maxStackSize) {
            return -1;
        }
        s.addStack(amount);
        plugin.database().saveSpawner(s);
        return s.stackSize();
    }

    /** Remove a spawner (on break). Returns its data, or null if untracked. */
    public SpawnerData remove(Location loc) {
        SpawnerData data = spawners.remove(SpawnerData.key(loc));
        if (data != null) {
            plugin.database().deleteSpawner(data.key());
        }
        return data;
    }

    public SpawnerData get(Location loc) {
        return spawners.get(SpawnerData.key(loc));
    }

    public boolean isSpawner(Location loc) {
        return spawners.containsKey(SpawnerData.key(loc));
    }

    public int countOwned(UUID owner) {
        int total = 0;
        for (SpawnerData s : spawners.values()) {
            if (owner.equals(s.owner())) {
                total += s.stackSize();
            }
        }
        return total;
    }

    private void flushDirty() {
        for (SpawnerData s : spawners.values()) {
            if (s.isDirty()) {
                plugin.database().saveSpawner(s);
            }
        }
    }

    // ---- Spawner items --------------------------------------------------

    /** Build a spawner item carrying the type id and stack amount in its PDC. */
    public ItemStack createSpawnerItem(String typeId, int stackAmount) {
        SpawnerType type = types.get(typeId.toUpperCase());
        if (type == null) {
            return null;
        }
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Produces: <white>" + prettyMaterial(type.produces()));
        lore.add("<gray>Stack: <white>x" + stackAmount);
        lore.add(" ");
        lore.add("<yellow>Place to start producing resources.");
        lore.add("<yellow>Right-click to collect, sneak+right-click to stack.");
        return new ItemBuilder(Material.SPAWNER, 1)
                .name(type.displayName())
                .loreStrings(lore)
                .glow(true)
                .pdc(keyType, PersistentDataType.STRING, type.id())
                .pdc(keyStack, PersistentDataType.INTEGER, Math.max(1, stackAmount))
                .build();
    }

    private String prettyMaterial(Material m) {
        String n = m.name().toLowerCase().replace('_', ' ');
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    /** Read the spawner type id from an item, or null if it isn't a spawner item. */
    public String readType(ItemStack item) {
        if (item == null || item.getType() != Material.SPAWNER || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer()
                .get(keyType, PersistentDataType.STRING);
    }

    public int readStack(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return 1;
        }
        Integer v = item.getItemMeta().getPersistentDataContainer()
                .get(keyStack, PersistentDataType.INTEGER);
        return v == null ? 1 : v;
    }

    // ---- Accessors ------------------------------------------------------

    public SpawnerType type(String id) {
        return id == null ? null : types.get(id.toUpperCase());
    }

    public Map<String, SpawnerType> types() {
        return types;
    }

    public long maxStored() {
        return maxStored;
    }

    public int maxStackSize() {
        return maxStackSize;
    }
}
