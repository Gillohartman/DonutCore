package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.spawner.SpawnerType;
import net.donutcore.util.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Administrative command:
 * <ul>
 *   <li>{@code /donutcore reload} - reload all configuration</li>
 *   <li>{@code /donutcore givespawner <player> <type> [amount] [stack]}</li>
 * </ul>
 */
public final class DonutCoreCommand extends BaseCommand {

    public DonutCoreCommand(DonutCore plugin) {
        super(plugin, "donutcore.admin", false);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        if (args.length == 0) {
            usage(sender, "/donutcore <reload|givespawner>");
            return;
        }
        switch (args[0].toLowerCase()) {
            case "reload" -> {
                plugin.reloadAll();
                plugin.configs().send(sender, "reload-success");
            }
            case "givespawner" -> giveSpawner(sender, args);
            default -> usage(sender, "/donutcore <reload|givespawner>");
        }
    }

    private void giveSpawner(CommandSender sender, String[] args) {
        if (args.length < 3) {
            usage(sender, "/donutcore givespawner <player> <type> [amount] [stack]");
            return;
        }
        Player target = plugin.getServer().getPlayerExact(args[1]);
        if (target == null) {
            plugin.configs().send(sender, "player-not-found", Text.ph("name", args[1]));
            return;
        }
        String typeId = args[2].toUpperCase();
        SpawnerType type = plugin.spawners().type(typeId);
        if (type == null) {
            sender.sendMessage(Text.parse("<red>Unknown spawner type. Valid: <yellow>"
                    + String.join(", ", plugin.spawners().types().keySet())));
            return;
        }
        int amount = args.length > 3 ? safeInt(args[3], 1) : 1;
        int stack = args.length > 4 ? safeInt(args[4], 1) : 1;

        ItemStack item = plugin.spawners().createSpawnerItem(typeId, stack);
        if (item == null) {
            return;
        }
        item.setAmount(Math.max(1, Math.min(64, amount)));
        target.getInventory().addItem(item).values()
                .forEach(s -> target.getWorld().dropItem(target.getLocation(), s));
        plugin.configs().send(sender, "spawner-given",
                Text.ph("amount", String.valueOf(amount)),
                Text.ph("type", Text.plain(Text.parse(type.displayName()))));
    }

    private int safeInt(String s, int def) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    @Override
    public List<String> onTabComplete(org.jetbrains.annotations.NotNull CommandSender sender,
                                      org.jetbrains.annotations.NotNull org.bukkit.command.Command command,
                                      org.jetbrains.annotations.NotNull String alias, String[] args) {
        if (args.length == 1) {
            return List.of("reload", "givespawner").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("givespawner")) {
            return plugin.getServer().getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase()))
                    .collect(Collectors.toList());
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("givespawner")) {
            return new ArrayList<>(plugin.spawners().types().keySet()).stream()
                    .filter(t -> t.toLowerCase().startsWith(args[2].toLowerCase()))
                    .collect(Collectors.toList());
        }
        return List.of();
    }
}
