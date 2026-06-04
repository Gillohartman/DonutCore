package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.Collectors;

/** {@code /shards [player]} - shows a shard balance. */
public final class ShardsCommand extends BaseCommand {

    public ShardsCommand(DonutCore plugin) {
        super(plugin, "donutcore.shards.balance", false);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player p)) {
                plugin.configs().send(sender, "player-only");
                return;
            }
            plugin.configs().send(sender, "shards-balance",
                    Text.ph("amount", NumberUtil.integer(plugin.shards().getShards(p.getUniqueId()))));
            return;
        }
        if (!sender.hasPermission("donutcore.shards.balance.others")) {
            plugin.configs().send(sender, "no-permission");
            return;
        }
        String name = args[0];
        plugin.players().resolve(name).ifPresentOrElse(off ->
                plugin.database().loadPlayer(off.getUniqueId(), name,
                                plugin.configs().economy().getDouble("starting-balance", 100))
                        .thenAccept(data -> plugin.getServer().getScheduler().runTask(plugin, () ->
                                plugin.configs().send(sender, "shards-balance-other",
                                        Text.ph("name", data.name()),
                                        Text.ph("amount", NumberUtil.integer(data.shards()))))),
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
