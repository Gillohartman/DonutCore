package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.util.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.Collectors;

/** {@code /stats [player]} - shows a player's statistics. */
public final class StatsCommand extends BaseCommand {

    public StatsCommand(DonutCore plugin) {
        super(plugin, "donutcore.stats.use", false);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player p)) {
                plugin.configs().send(sender, "player-only");
                return;
            }
            var data = plugin.players().getCached(p.getUniqueId());
            if (data != null) {
                plugin.stats().send(sender, data);
            }
            return;
        }
        if (!sender.hasPermission("donutcore.stats.others")) {
            plugin.configs().send(sender, "no-permission");
            return;
        }
        String name = args[0];
        plugin.players().resolve(name).ifPresentOrElse(off ->
                plugin.database().loadPlayer(off.getUniqueId(), name,
                                plugin.configs().economy().getDouble("starting-balance", 100))
                        .thenAccept(data -> plugin.getServer().getScheduler().runTask(plugin,
                                () -> plugin.stats().send(sender, data))),
                () -> plugin.configs().send(sender, "player-not-found", Text.ph("name", name)));
    }

    @Override
    public List<String> onTabComplete(org.jetbrains.annotations.NotNull CommandSender sender,
                                      org.jetbrains.annotations.NotNull org.bukkit.command.Command command,
                                      org.jetbrains.annotations.NotNull String alias, String[] args) {
        if (args.length == 1) {
            return plugin.getServer().getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(n -> n.toLowerCase().startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }
        return List.of();
    }
}
