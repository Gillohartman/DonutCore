package net.donutcore.listeners;

import net.donutcore.DonutCore;
import net.donutcore.gui.Menu;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;

/**
 * Single entry point for all DonutCore GUIs. Because every menu implements
 * {@link Menu} (an {@link InventoryHolder}), clicks are routed by identity
 * rather than fragile title matching, and the top inventory is always
 * protected from item theft.
 */
public final class InventoryListener implements Listener {

    @SuppressWarnings("unused")
    private final DonutCore plugin;

    public InventoryListener(DonutCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof Menu menu)) {
            return;
        }
        // Always cancel so players can't pull items out of a GUI.
        event.setCancelled(true);
        // Ignore clicks in the player's own inventory portion.
        if (event.getClickedInventory() == null
                || event.getClickedInventory().getHolder() instanceof Menu) {
            menu.onClick(event);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Menu) {
            event.setCancelled(true);
        }
    }
}
