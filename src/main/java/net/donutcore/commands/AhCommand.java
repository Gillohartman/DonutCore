package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.auction.AuctionBrowseMenu;
import net.donutcore.auction.AuctionExpiredMenu;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Auction house command:
 * <ul>
 *   <li>{@code /ah} or {@code /ah browse [search]} - open the browse GUI</li>
 *   <li>{@code /ah sell <price>} - list the held item</li>
 *   <li>{@code /ah expired} / {@code /ah collect} - open the collect GUI</li>
 * </ul>
 */
public final class AhCommand extends BaseCommand {

    public AhCommand(DonutCore plugin) {
        super(plugin, "donutcore.auction.use", true);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        Player player = player(sender);
        if (args.length == 0 || args[0].equalsIgnoreCase("browse")) {
            String search = args.length > 1 ? args[1] : null;
            new AuctionBrowseMenu(plugin, player, "ALL", search).open();
            return;
        }
        switch (args[0].toLowerCase()) {
            case "sell" -> sell(player, args);
            case "expired", "collect" -> openCollect(player);
            default -> usage(sender, "/ah [browse|sell <price>|expired|collect]");
        }
    }

    private void sell(Player player, String[] args) {
        if (!player.hasPermission("donutcore.auction.sell")) {
            plugin.configs().send(player, "no-permission");
            return;
        }
        if (args.length < 2) {
            usage(player, "/ah sell <price>");
            return;
        }
        Double price = parseAmount(player, args[1]);
        if (price == null) {
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        double fee = plugin.auctions().listingFee(price);
        plugin.auctions().list(player, hand, price, key -> {
            if (key != null) {
                plugin.configs().send(player, key);
            } else {
                plugin.configs().send(player, "ah-listed",
                        Text.ph("price", NumberUtil.money(price)),
                        Text.ph("fee", NumberUtil.money(fee)));
            }
        });
    }

    private void openCollect(Player player) {
        plugin.auctions().collectibles(player.getUniqueId()).thenAccept(list ->
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (list.isEmpty()) {
                        plugin.configs().send(player, "ah-nothing-to-collect");
                        return;
                    }
                    new AuctionExpiredMenu(plugin, player, list).open();
                }));
    }

    @Override
    public List<String> onTabComplete(org.jetbrains.annotations.NotNull CommandSender sender,
                                      org.jetbrains.annotations.NotNull org.bukkit.command.Command command,
                                      org.jetbrains.annotations.NotNull String alias, String[] args) {
        if (args.length == 1) {
            return List.of("browse", "sell", "expired", "collect").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }
        return List.of();
    }
}
