package net.donutcore.gui;

import net.donutcore.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Base class for all DonutCore GUIs. Implementing {@link InventoryHolder} lets a
 * single listener identify our menus reliably (no title-string matching) and
 * route clicks back to the owning menu instance.
 */
public abstract class Menu implements InventoryHolder {

    protected final Player viewer;
    protected Inventory inventory;

    protected Menu(Player viewer) {
        this.viewer = viewer;
    }

    /** Title shown in the inventory. */
    protected abstract Component title();

    /** Number of rows (1-6). */
    protected abstract int rows();

    /** Populate the inventory contents. Called on open and on {@link #refresh()}. */
    protected abstract void build();

    /** Handle a click in this menu. The event is already cancelled by the listener. */
    public abstract void onClick(InventoryClickEvent event);

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void open() {
        this.inventory = Bukkit.createInventory(this, rows() * 9, title());
        build();
        viewer.openInventory(inventory);
    }

    public void refresh() {
        if (inventory == null) {
            open();
            return;
        }
        inventory.clear();
        build();
    }

    protected void set(int slot, ItemStack item) {
        if (slot >= 0 && slot < inventory.getSize()) {
            inventory.setItem(slot, item);
        }
    }

    protected void fill(ItemStack filler) {
        if (filler == null) {
            return;
        }
        for (int i = 0; i < inventory.getSize(); i++) {
            if (inventory.getItem(i) == null) {
                inventory.setItem(i, filler);
            }
        }
    }

    protected Component mm(String s) {
        return Text.parse(s);
    }
}
