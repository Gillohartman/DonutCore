package net.donutcore.listeners;

import net.donutcore.DonutCore;
import net.donutcore.model.SpawnerData;
import net.donutcore.spawner.SpawnerType;
import net.donutcore.util.Text;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Drives the custom spawner lifecycle: placing a tagged spawner item registers
 * a resource spawner, breaking it returns the item (with stack count), and
 * right-clicking collects resources / stacks / toggles auto-drop.
 */
public final class SpawnerListener implements Listener {

    private final DonutCore plugin;

    public SpawnerListener(DonutCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        ItemStack hand = event.getItemInHand();
        String typeId = plugin.spawners().readType(hand);
        if (typeId == null) {
            return;
        }
        if (!player.hasPermission("donutcore.spawner.place")) {
            event.setCancelled(true);
            plugin.configs().send(player, "no-permission");
            return;
        }
        int stackAmount = plugin.spawners().readStack(hand);
        Location loc = event.getBlock().getLocation();
        SpawnerData data = plugin.spawners().place(loc, typeId, player.getUniqueId());
        if (data != null && stackAmount > 1) {
            plugin.spawners().stack(data, stackAmount - 1);
        }
        SpawnerType type = plugin.spawners().type(typeId);
        plugin.configs().send(player, "spawner-placed",
                Text.ph("type", type != null ? Text.plain(Text.parse(type.displayName())) : typeId));
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Location loc = event.getBlock().getLocation();
        if (!plugin.spawners().isSpawner(loc)) {
            return;
        }
        Player player = event.getPlayer();
        SpawnerData data = plugin.spawners().get(loc);
        boolean owner = data != null && player.getUniqueId().equals(data.owner());
        if (!owner && !player.hasPermission("donutcore.spawner.admin")) {
            event.setCancelled(true);
            plugin.configs().send(player, "spawner-not-owner");
            return;
        }
        SpawnerData removed = plugin.spawners().remove(loc);
        event.setDropItems(false);
        event.setExpToDrop(0);
        if (removed != null) {
            ItemStack drop = plugin.spawners().createSpawnerItem(
                    removed.typeId(), removed.stackSize());
            if (drop != null) {
                loc.getWorld().dropItemNaturally(loc.add(0.5, 0.5, 0.5), drop);
            }
        }
        plugin.configs().send(player, "spawner-removed");
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getHand() != EquipmentSlot.HAND
                || event.getClickedBlock() == null) {
            return;
        }
        Block block = event.getClickedBlock();
        Location loc = block.getLocation();
        if (!plugin.spawners().isSpawner(loc)) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        SpawnerData data = plugin.spawners().get(loc);
        if (data == null) {
            return;
        }

        ItemStack hand = player.getInventory().getItemInMainHand();
        String handType = plugin.spawners().readType(hand);

        // Sneak + holding a matching spawner item -> stack it onto this one.
        if (player.isSneaking() && handType != null) {
            if (!handType.equalsIgnoreCase(data.typeId())) {
                return;
            }
            if (!player.hasPermission("donutcore.spawner.stack")) {
                plugin.configs().send(player, "no-permission");
                return;
            }
            int add = plugin.spawners().readStack(hand);
            int result = plugin.spawners().stack(data, add);
            if (result < 0) {
                plugin.configs().send(player, "spawner-stacked",
                        Text.ph("size", String.valueOf(data.stackSize())));
                return;
            }
            hand.setAmount(hand.getAmount() - 1);
            plugin.configs().send(player, "spawner-stacked",
                    Text.ph("size", String.valueOf(result)));
            return;
        }

        // Sneak + empty/other hand -> toggle auto-drop.
        if (player.isSneaking()) {
            if (!player.hasPermission("donutcore.spawner.autodrop")) {
                plugin.configs().send(player, "no-permission");
                return;
            }
            data.autoDrop(!data.autoDrop());
            plugin.database().saveSpawner(data);
            plugin.configs().send(player,
                    data.autoDrop() ? "spawner-autodrop-on" : "spawner-autodrop-off");
            return;
        }

        // Plain right-click -> collect stored resources.
        long given = plugin.spawners().collect(player, data);
        if (given <= 0) {
            plugin.configs().send(player, "spawner-empty");
        } else {
            plugin.configs().send(player, "spawner-collected",
                    Text.ph("amount", String.valueOf(given)));
        }
    }
}
