package net.donutcore.commands;

import net.donutcore.DonutCore;
import net.donutcore.database.Database;
import net.donutcore.leaderboard.LeaderboardManager;
import net.donutcore.leaderboard.LeaderboardMenu;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.Collectors;

/** {@code /leaderboard [board]} - opens the GUI, or prints one board in chat. */
public final class LeaderboardCommand extends BaseCommand {

    public LeaderboardCommand(DonutCore plugin) {
        super(plugin, "donutcore.leaderboard.use", false);
    }

    @Override
    protected void run(CommandSender sender, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p) {
                new LeaderboardMenu(plugin, p).open();
            } else {
                plugin.leaderboards().boards().forEach(b -> printBoard(sender, b));
            }
            return;
        }
        LeaderboardManager.Board board = plugin.leaderboards().board(args[0].toLowerCase());
        if (board == null) {
            plugin.configs().send(sender, "usage", Text.ph("usage",
                    "/leaderboard [" + plugin.leaderboards().boards().stream()
                            .map(LeaderboardManager.Board::id)
                            .collect(Collectors.joining("|")) + "]"));
            return;
        }
        printBoard(sender, board);
    }

    private void printBoard(CommandSender sender, LeaderboardManager.Board board) {
        sender.sendMessage(plugin.configs().message("leaderboard-header",
                Text.ph("board", Text.plain(Text.parse(board.displayName())))));
        List<Database.TopEntry> entries = plugin.leaderboards().top(board.id());
        if (entries.isEmpty()) {
            sender.sendMessage(Text.parse("<gray>No data yet."));
            return;
        }
        int rank = 1;
        for (Database.TopEntry e : entries) {
            String value = "money".equalsIgnoreCase(board.format())
                    ? NumberUtil.money(e.value())
                    : NumberUtil.integer((long) e.value());
            sender.sendMessage(Text.parse("<gray>" + rank + ". <white>" + e.name()
                    + " <dark_gray>- <yellow>" + value));
            rank++;
        }
    }

    @Override
    public List<String> onTabComplete(org.jetbrains.annotations.NotNull CommandSender sender,
                                      org.jetbrains.annotations.NotNull org.bukkit.command.Command command,
                                      org.jetbrains.annotations.NotNull String alias, String[] args) {
        if (args.length == 1) {
            return plugin.leaderboards().boards().stream()
                    .map(LeaderboardManager.Board::id)
                    .filter(id -> id.startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }
        return List.of();
    }
}
