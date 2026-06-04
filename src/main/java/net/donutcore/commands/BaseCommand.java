package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;

/**
 * Shared behaviour for DonutCore commands: permission checks, player-only
 * guards, and consistent messaging. Subclasses implement {@link #run}.
 */
public abstract class BaseCommand implements CommandExecutor, TabCompleter {

    protected final DonutCore plugin;
    private final String permission;
    private final boolean playerOnly;

    protected BaseCommand(DonutCore plugin, String permission, boolean playerOnly) {
        this.plugin = plugin;
        this.permission = permission;
        this.playerOnly = playerOnly;
    }

    @Override
    public final boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                                   @NotNull String label, @NotNull String[] args) {
        if (permission != null && !sender.hasPermission(permission)) {
            plugin.configs().send(sender, "no-permission");
            return true;
        }
        if (playerOnly && !(sender instanceof Player)) {
            plugin.configs().send(sender, "player-only");
            return true;
        }
        run(sender, label, args);
        return true;
    }

    protected abstract void run(CommandSender sender, String label, String[] args);

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        return Collections.emptyList();
    }

    // ---- Helpers ------------------------------------------------------------

    protected Player player(CommandSender sender) {
        return (Player) sender;
    }

    protected Double parseAmount(CommandSender sender, String input) {
        Double value = NumberUtil.parseAmount(input);
        if (value == null) {
            plugin.configs().send(sender, "invalid-number", Text.ph("input", input));
        }
        return value;
    }

    protected void usage(CommandSender sender, String usage) {
        plugin.configs().send(sender, "usage", Text.ph("usage", usage));
    }
}
