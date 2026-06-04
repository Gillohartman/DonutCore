package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.Collectors;

/** {@code /pay <player> <amount>} - send money to another player. */
public final class PayCommand extends BaseCommand {

    public PayCommand(DonutCore plugin) {
        super(plugin, "donutcore.economy.pay", true);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        Player from = player(sender);
        if (args.length < 2) {
            usage(sender, "/pay <player> <amount>");
            return;
        }
        Double amount = parseAmount(sender, args[1]);
        if (amount == null) {
            return;
        }
        OfflinePlayer target = plugin.players().resolve(args[0]).orElse(null);
        if (target == null || target.getUniqueId().equals(from.getUniqueId())) {
            if (target != null) {
                plugin.configs().send(sender, "pay-self");
            } else {
                plugin.configs().send(sender, "player-not-found", Text.ph("name", args[0]));
            }
            return;
        }
        // Ensure the recipient's data is cached so the deposit is not lost.
        plugin.players().getOrLoad(target.getUniqueId(),
                target.getName() == null ? args[0] : target.getName()).thenRun(() ->
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    String error = plugin.economy().pay(from, target.getUniqueId(), amount);
                    if (error != null) {
                        plugin.configs().send(sender, error);
                        return;
                    }
                    String money = NumberUtil.money(amount);
                    plugin.configs().send(from, "pay-sent",
                            Text.ph("amount", money),
                            Text.ph("name", target.getName() == null ? args[0] : target.getName()));
                    if (target.isOnline()) {
                        plugin.configs().send(target.getPlayer(), "pay-received",
                                Text.ph("amount", money),
                                Text.ph("name", from.getName()));
                    }
                }));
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
