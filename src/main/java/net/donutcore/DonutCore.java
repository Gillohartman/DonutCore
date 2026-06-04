package net.donutcore;

import net.donutcore.auction.AuctionManager;
import net.donutcore.commands.AhCommand;
import net.donutcore.commands.BalanceCommand;
import net.donutcore.commands.DonutCoreCommand;
import net.donutcore.commands.LeaderboardCommand;
import net.donutcore.commands.PayCommand;
import net.donutcore.commands.SellCommand;
import net.donutcore.commands.SellMultiCommand;
import net.donutcore.commands.ShardAdminCommand;
import net.donutcore.commands.ShardShopCommand;
import net.donutcore.commands.ShardsCommand;
import net.donutcore.commands.ShopCommand;
import net.donutcore.commands.StatsCommand;
import net.donutcore.config.ConfigManager;
import net.donutcore.database.Database;
import net.donutcore.economy.EconomyManager;
import net.donutcore.economy.VaultEconomyProvider;
import net.donutcore.hooks.PlaceholderHook;
import net.donutcore.leaderboard.LeaderboardManager;
import net.donutcore.listeners.EntityListener;
import net.donutcore.listeners.InventoryListener;
import net.donutcore.listeners.PlayerConnectionListener;
import net.donutcore.listeners.SpawnerListener;
import net.donutcore.model.PlayerDataManager;
import net.donutcore.shards.ShardManager;
import net.donutcore.shop.ShopManager;
import net.donutcore.spawner.SpawnerManager;
import net.donutcore.stats.StatsManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.Listener;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;

/**
 * DonutCore - a modular economy / shards / spawners / auction / shop /
 * leaderboard / statistics plugin for Paper 1.21.11.
 *
 * <p>This class is the composition root: it constructs every manager, wires
 * them together, registers Bukkit listeners and commands, and exposes typed
 * accessors used throughout the codebase. All heavy I/O is delegated to the
 * managers, which run database work asynchronously.
 */
public final class DonutCore extends JavaPlugin {

    private ConfigManager configManager;
    private Database database;
    private PlayerDataManager playerDataManager;
    private EconomyManager economyManager;
    private ShardManager shardManager;
    private SpawnerManager spawnerManager;
    private ShopManager shopManager;
    private AuctionManager auctionManager;
    private LeaderboardManager leaderboardManager;
    private StatsManager statsManager;

    private VaultEconomyProvider vaultProvider;
    private boolean vaultRegistered;

    @Override
    public void onEnable() {
        long start = System.currentTimeMillis();

        // 1) Configuration ------------------------------------------------
        this.configManager = new ConfigManager(this);
        configManager.load();

        // 2) Database -----------------------------------------------------
        this.database = new Database(this);
        try {
            database.connect();
        } catch (SQLException ex) {
            getLogger().severe("Failed to initialise the database - disabling DonutCore.");
            ex.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 3) Core managers ------------------------------------------------
        this.playerDataManager = new PlayerDataManager(this);
        this.economyManager = new EconomyManager(this);
        this.shardManager = new ShardManager(this);
        this.shardManager.reload();
        this.spawnerManager = new SpawnerManager(this);
        this.spawnerManager.reload();
        this.shopManager = new ShopManager(this);
        this.auctionManager = new AuctionManager(this);
        this.leaderboardManager = new LeaderboardManager(this);
        this.statsManager = new StatsManager(this);

        // 4) Vault economy provider --------------------------------------
        registerVault();

        // 5) Listeners ----------------------------------------------------
        registerListeners(
                new PlayerConnectionListener(this),
                new EntityListener(this),
                new SpawnerListener(this),
                new InventoryListener(this));

        // 6) Commands -----------------------------------------------------
        registerCommands();

        // 7) PlaceholderAPI (also powers TAB) ----------------------------
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new PlaceholderHook(this).register();
            getLogger().info("Hooked into PlaceholderAPI (TAB will read these placeholders too).");
        }

        // 8) Load persistent state + start background tasks --------------
        spawnerManager.loadFromDatabase();
        spawnerManager.startTasks();
        auctionManager.loadFromDatabase();
        auctionManager.startTasks();
        leaderboardManager.startTasks();
        playerDataManager.startAutosave();

        // Load data for anyone already online (e.g. after /reload).
        Bukkit.getOnlinePlayers().forEach(p ->
                playerDataManager.load(p.getUniqueId(), p.getName()));

        getLogger().info("DonutCore enabled in " + (System.currentTimeMillis() - start) + "ms.");
    }

    @Override
    public void onDisable() {
        if (spawnerManager != null) {
            spawnerManager.stop();
        }
        if (auctionManager != null) {
            auctionManager.stop();
        }
        if (leaderboardManager != null) {
            leaderboardManager.stop();
        }
        if (playerDataManager != null) {
            playerDataManager.stop();
            playerDataManager.saveAllBlocking();
        }
        if (vaultRegistered && vaultProvider != null) {
            getServer().getServicesManager().unregister(Economy.class, vaultProvider);
        }
        if (database != null) {
            database.shutdown();
        }
        getLogger().info("DonutCore disabled.");
    }

    // ---- Setup helpers ------------------------------------------------------

    private void registerVault() {
        if (!configManager.economy().getBoolean("register-vault-provider", true)) {
            return;
        }
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            getLogger().warning("Vault not found - economy will work internally but other "
                    + "plugins (EconomyShopGUI, shops, etc.) won't see DonutCore's economy.");
            return;
        }
        this.vaultProvider = new VaultEconomyProvider(this);
        getServer().getServicesManager().register(
                Economy.class, vaultProvider, this, ServicePriority.High);
        this.vaultRegistered = true;
        getLogger().info("Registered DonutCore as the Vault economy provider.");
    }

    private void registerListeners(Listener... listeners) {
        for (Listener listener : listeners) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
    }

    private void registerCommands() {
        bind("balance", new BalanceCommand(this));
        bind("pay", new PayCommand(this));
        SellCommand sell = new SellCommand(this);
        bind("sell", sell);
        bind("sellall", sell);
        bind("sellmulti", new SellMultiCommand(this));
        bind("shards", new ShardsCommand(this));
        bind("shardshop", new ShardShopCommand(this));
        bind("shardadmin", new ShardAdminCommand(this));
        bind("ah", new AhCommand(this));
        bind("shop", new ShopCommand(this));
        bind("leaderboard", new LeaderboardCommand(this));
        bind("stats", new StatsCommand(this));
        bind("donutcore", new DonutCoreCommand(this));
    }

    @SuppressWarnings("unchecked")
    private void bind(String name, Object executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().warning("Command '" + name + "' is missing from plugin.yml.");
            return;
        }
        command.setExecutor((org.bukkit.command.CommandExecutor) executor);
        if (executor instanceof org.bukkit.command.TabCompleter tc) {
            command.setTabCompleter(tc);
        }
    }

    /** Reload all configuration-backed managers. */
    public void reloadAll() {
        configManager.reload();
        shardManager.reload();
        spawnerManager.reload();
        leaderboardManager.reload();
    }

    // ---- Accessors ----------------------------------------------------------

    public ConfigManager configs() {
        return configManager;
    }

    public Database database() {
        return database;
    }

    public PlayerDataManager players() {
        return playerDataManager;
    }

    public EconomyManager economy() {
        return economyManager;
    }

    public ShardManager shards() {
        return shardManager;
    }

    public SpawnerManager spawners() {
        return spawnerManager;
    }

    /** ShopManager accessor (alias of {@link #shops()}). */
    public ShopManager shop() {
        return shopManager;
    }

    /** ShopManager accessor (alias of {@link #shop()}). */
    public ShopManager shops() {
        return shopManager;
    }

    public AuctionManager auctions() {
        return auctionManager;
    }

    public LeaderboardManager leaderboards() {
        return leaderboardManager;
    }

    public StatsManager stats() {
        return statsManager;
    }
}
