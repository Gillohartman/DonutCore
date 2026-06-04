package net.donutcore.listeners;

import net.donutcore.DonutCore;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Loads player data asynchronously on join and flushes it on quit. */
public final class PlayerConnectionListener implements Listener {

    private final DonutCore plugin;

    public PlayerConnectionListener(DonutCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        plugin.players().load(
                event.getPlayer().getUniqueId(),
                event.getPlayer().getName());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        plugin.players().unload(event.getPlayer().getUniqueId());
    }
}
