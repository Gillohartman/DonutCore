package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.stream.Collectors;

/** {@code /shardadmin <give|take|set> <player> <amount>}. */
public final class ShardAdminCommand extends BaseCommand {

    public ShardAdminCommand(DonutCore plugin) {
        super(plugin, "donutcore.shards.admin", false);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        if (args.length < 3) {
            usage(sender, "/shardadmin <give|take|set> <player> <amount>");
            return;
        }
        String action = args[0].toLowerCase();
        String name = args[1];
        Double amountD = parseAmount(sender, args[2]);
        if (amountD == null) {
            return;
        }
        long amount = (long) Math.floor(amountD);

        OfflinePlayer target = plugin.players().resolve(name).orElse(null);
        if (target == null) {
            plugin.configs().send(sender, "player-not-found", Text.ph("name", name));
            return;
        }
        plugin.players().getOrLoad(target.getUniqueId(),
                target.getName() == null ? name : target.getName()).thenRun(() ->
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    switch (action) {
                        case "give" -> {
                            plugin.shards().give(target.getUniqueId(), amount);
                            plugin.configs().send(sender, "shards-given",
                                    Text.ph("amount", NumberUtil.integer(amount)),
                                    Text.ph("name", name));
                        }
                        case "take" -> {
                            plugin.shards().take(target.getUniqueId(), amount);
                            plugin.configs().send(sender, "shards-taken",
                                    Text.ph("amount", NumberUtil.integer(amount)),
                                    Text.ph("name", name));
                        }
                        case "set" -> {
                            plugin.shards().set(target.getUniqueId(), amount);
                            plugin.configs().send(sender, "shards-set",
                                    Text.ph("amount", NumberUtil.integer(amount)),
                                    Text.ph("name", name));
                        }
                        default -> usage(sender, "/shardadmin <give|take|set> <player> <amount>");
                    }
                }));
    }

    @Override
    public List<String> onTabComplete(org.jetbrains.annotations.NotNull CommandSender sender,
                                      org.jetbrains.annotations.NotNull org.bukkit.command.Command command,
                                      org.jetbrains.annotations.NotNull String alias, String[] args) {
        if (args.length == 1) {
            return List.of("give", "take", "set").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }
        if (args.length == 2) {
            return plugin.getServer().getOnlinePlayers().stream()
                    .map(org.bukkit.entity.Player::getName)
                    .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase()))
                    .collect(Collectors.toList());
        }
        return List.of();
    }
}
