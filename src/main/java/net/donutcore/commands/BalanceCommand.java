package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.Collectors;

/** {@code /balance [player]} - shows a money balance. */
public final class BalanceCommand extends BaseCommand {

    public BalanceCommand(DonutCore plugin) {
        super(plugin, "donutcore.economy.balance", false);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player p)) {
                plugin.configs().send(sender, "player-only");
                return;
            }
            double bal = plugin.economy().getBalance(p.getUniqueId());
            plugin.configs().send(sender, "balance-self",
                    Text.ph("amount", NumberUtil.money(bal)));
            return;
        }
        if (!sender.hasPermission("donutcore.economy.balance.others")) {
            plugin.configs().send(sender, "no-permission");
            return;
        }
        String name = args[0];
        plugin.players().resolve(name).ifPresentOrElse(off -> {
            plugin.database().loadPlayer(off.getUniqueId(),
                    name, plugin.configs().economy().getDouble("starting-balance", 100))
                    .thenAccept(data -> plugin.getServer().getScheduler().runTask(plugin, () ->
                            plugin.configs().send(sender, "balance-other",
                                    Text.ph("name", data.name()),
                                    Text.ph("amount", NumberUtil.money(data.balance())))));
        }, () -> plugin.configs().send(sender, "player-not-found", Text.ph("name", name)));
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
