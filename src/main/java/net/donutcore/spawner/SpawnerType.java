package net.donutcore.spawner;

import org.bukkit.Material;

/**
 * An immutable description of one configured spawner type, loaded from
 * spawners.yml.
 *
 * @param id            config key (e.g. SKELETON)
 * @param displayName   MiniMessage display name
 * @param icon          icon material used in the spawner item / shop
 * @param produces      the resource material it generates
 * @param amountPerTick items produced per production tick per single spawner
 */
public record SpawnerType(
        String id,
        String displayName,
        Material icon,
        Material produces,
        int amountPerTick) {
}
