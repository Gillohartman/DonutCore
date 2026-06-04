package net.donutcore.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import net.donutcore.DonutCore;
import net.donutcore.model.AuctionListing;
import net.donutcore.model.PlayerData;
import net.donutcore.model.SpawnerData;
import net.donutcore.util.ItemSerialization;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The single point of contact with the underlying database.
 *
 * <p>All public read/write methods run on a dedicated worker pool and return
 * {@link CompletableFuture}s so the main server thread is never blocked. The
 * pool is sized small on purpose; HikariCP queues efficiently and SQLite is
 * single-writer.</p>
 */
public final class Database {

    private final DonutCore plugin;
    private HikariDataSource dataSource;
    private ExecutorService executor;
    private boolean mysql;

    public Database(DonutCore plugin) {
        this.plugin = plugin;
    }

    // ---- Lifecycle ------------------------------------------------------

    public void connect() throws SQLException {
        FileConfiguration cfg = plugin.configs().config();
        String type = cfg.getString("storage.type", "SQLITE").toUpperCase();
        this.mysql = type.equals("MYSQL");

        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("DonutCore-Pool");

        if (mysql) {
            String host = cfg.getString("storage.mysql.host", "127.0.0.1");
            int port = cfg.getInt("storage.mysql.port", 3306);
            String db = cfg.getString("storage.mysql.database", "donutcore");
            boolean ssl = cfg.getBoolean("storage.mysql.use-ssl", false);
            hikari.setJdbcUrl("jdbc:mysql://" + host + ':' + port + '/' + db
                    + "?useSSL=" + ssl + "&useUnicode=true&characterEncoding=UTF-8"
                    + "&allowPublicKeyRetrieval=true");
            hikari.setUsername(cfg.getString("storage.mysql.username", "root"));
            hikari.setPassword(cfg.getString("storage.mysql.password", ""));
            hikari.setMaximumPoolSize(cfg.getInt("storage.mysql.pool-size", 12));
            hikari.setMinimumIdle(cfg.getInt("storage.mysql.minimum-idle", 4));
            hikari.setConnectionTimeout(cfg.getLong("storage.mysql.connection-timeout-ms", 8000));
        } else {
            String file = cfg.getString("storage.sqlite-file", "donutcore.db");
            java.io.File dbFile = new java.io.File(plugin.getDataFolder(), file);
            hikari.setDriverClassName("org.sqlite.JDBC");
            hikari.setJdbcUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
            // SQLite is single-writer: a single pooled connection avoids lock contention.
            hikari.setMaximumPoolSize(1);
            hikari.addDataSourceProperty("foreign_keys", "true");
        }

        this.dataSource = new HikariDataSource(hikari);

        // Worker pool. SQLite -> 1 thread; MySQL -> small pool.
        int threads = mysql ? 4 : 1;
        this.executor = Executors.newFixedThreadPool(threads, new ThreadFactory() {
            private final AtomicInteger counter = new AtomicInteger();

            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "DonutCore-DB-" + counter.incrementAndGet());
                t.setDaemon(true);
                return t;
            }
        });

        createSchema();
    }

    public void shutdown() {
        if (executor != null) {
            executor.shutdown();
        }
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }

    private void createSchema() throws SQLException {
        String autoInc = mysql ? "BIGINT AUTO_INCREMENT PRIMARY KEY" : "INTEGER PRIMARY KEY AUTOINCREMENT";
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS dc_players (
                    uuid VARCHAR(36) PRIMARY KEY,
                    name VARCHAR(16),
                    balance DOUBLE NOT NULL DEFAULT 0,
                    shards BIGINT NOT NULL DEFAULT 0,
                    mob_kills BIGINT NOT NULL DEFAULT 0,
                    player_kills BIGINT NOT NULL DEFAULT 0,
                    items_sold BIGINT NOT NULL DEFAULT 0,
                    total_earnings DOUBLE NOT NULL DEFAULT 0,
                    resources_produced BIGINT NOT NULL DEFAULT 0,
                    sellmulti_level INT NOT NULL DEFAULT 0
                )
                """);
            st.executeUpdate("""
                CREATE TABLE IF NOT EXISTS dc_spawners (
                    loc_key VARCHAR(128) PRIMARY KEY,
                    world VARCHAR(64) NOT NULL,
                    x INT NOT NULL, y INT NOT NULL, z INT NOT NULL,
                    type VARCHAR(48) NOT NULL,
                    owner VARCHAR(36),
                    stack_size INT NOT NULL DEFAULT 1,
                    stored BIGINT NOT NULL DEFAULT 0,
                    auto_drop BOOLEAN NOT NULL DEFAULT 0
                )
                """);
            st.executeUpdate("CREATE TABLE IF NOT EXISTS dc_auctions ("
                    + "id " + autoInc + ", "
                    + "seller VARCHAR(36) NOT NULL, "
                    + "seller_name VARCHAR(16), "
                    + "item TEXT NOT NULL, "
                    + "price DOUBLE NOT NULL, "
                    + "category VARCHAR(24) NOT NULL DEFAULT 'MISC', "
                    + "listed_at BIGINT NOT NULL, "
                    + "expires_at BIGINT NOT NULL, "
                    + "sold BOOLEAN NOT NULL DEFAULT 0, "
                    + "collected BOOLEAN NOT NULL DEFAULT 0, "
                    + "buyer VARCHAR(36))");
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_auctions_seller ON dc_auctions(seller)");
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_auctions_active ON dc_auctions(sold, expires_at)");
        }
    }

    // ---- Generic async helper ------------------------------------------

    private <T> CompletableFuture<T> supply(SqlFunction<T> fn) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection c = dataSource.getConnection()) {
                return fn.apply(c);
            } catch (SQLException ex) {
                plugin.getLogger().severe("Database error: " + ex.getMessage());
                throw new RuntimeException(ex);
            }
        }, executor);
    }

    @FunctionalInterface
    private interface SqlFunction<T> {
        T apply(Connection c) throws SQLException;
    }

    // ---- Players --------------------------------------------------------

    public CompletableFuture<PlayerData> loadPlayer(UUID uuid, String name, double startingBalance) {
        return supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT * FROM dc_players WHERE uuid = ?")) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return readPlayer(rs, uuid);
                    }
                }
            }
            // New player: insert defaults.
            try (PreparedStatement ins = c.prepareStatement(
                    "INSERT INTO dc_players (uuid, name, balance) VALUES (?, ?, ?)")) {
                ins.setString(1, uuid.toString());
                ins.setString(2, name);
                ins.setDouble(3, startingBalance);
                ins.executeUpdate();
            }
            PlayerData data = new PlayerData(uuid, name);
            data.balance(startingBalance);
            data.clearDirty();
            return data;
        });
    }

    private PlayerData readPlayer(ResultSet rs, UUID uuid) throws SQLException {
        PlayerData data = new PlayerData(uuid, rs.getString("name"));
        data.balance(rs.getDouble("balance"));
        data.shards(rs.getLong("shards"));
        data.mobKills(rs.getLong("mob_kills"));
        data.playerKills(rs.getLong("player_kills"));
        data.addItemsSold(rs.getLong("items_sold"));
        data.addEarnings(rs.getDouble("total_earnings"));
        data.addResourcesProduced(rs.getLong("resources_produced"));
        data.sellMultiLevel(rs.getInt("sellmulti_level"));
        data.clearDirty();
        return data;
    }

    public CompletableFuture<Void> savePlayer(PlayerData d) {
        return supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE dc_players SET name=?, balance=?, shards=?, mob_kills=?, "
                            + "player_kills=?, items_sold=?, total_earnings=?, "
                            + "resources_produced=?, sellmulti_level=? WHERE uuid=?")) {
                ps.setString(1, d.name());
                ps.setDouble(2, d.balance());
                ps.setLong(3, d.shards());
                ps.setLong(4, d.mobKills());
                ps.setLong(5, d.playerKills());
                ps.setLong(6, d.itemsSold());
                ps.setDouble(7, d.totalEarnings());
                ps.setLong(8, d.resourcesProduced());
                ps.setInt(9, d.sellMultiLevel());
                ps.setString(10, d.uuid().toString());
                ps.executeUpdate();
            }
            d.clearDirty();
            return null;
        });
    }

    /** Top N players for a numeric column. Returns name + value pairs. */
    public CompletableFuture<List<TopEntry>> topPlayers(String column, int limit) {
        // column is validated against a whitelist by the caller (leaderboards.yml).
        String sql = "SELECT name, " + column + " AS v FROM dc_players "
                + "ORDER BY " + column + " DESC LIMIT ?";
        return supply(c -> {
            List<TopEntry> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(new TopEntry(rs.getString("name"), rs.getDouble("v")));
                    }
                }
            }
            return out;
        });
    }

    public record TopEntry(String name, double value) {
    }

    // ---- Spawners -------------------------------------------------------

    public CompletableFuture<List<SpawnerData>> loadAllSpawners() {
        return supply(c -> {
            List<SpawnerData> list = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT * FROM dc_spawners");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    World world = Bukkit.getWorld(rs.getString("world"));
                    if (world == null) {
                        continue; // world not loaded; skip
                    }
                    Location loc = new Location(world, rs.getInt("x"), rs.getInt("y"), rs.getInt("z"));
                    String ownerStr = rs.getString("owner");
                    UUID owner = ownerStr == null ? null : UUID.fromString(ownerStr);
                    list.add(new SpawnerData(loc, rs.getString("type"), owner,
                            rs.getInt("stack_size"), rs.getLong("stored"),
                            rs.getBoolean("auto_drop")));
                }
            }
            return list;
        });
    }

    public CompletableFuture<Void> saveSpawner(SpawnerData s) {
        String upsert = mysql
                ? "INSERT INTO dc_spawners (loc_key, world, x, y, z, type, owner, stack_size, stored, auto_drop) "
                  + "VALUES (?,?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE "
                  + "stack_size=VALUES(stack_size), stored=VALUES(stored), auto_drop=VALUES(auto_drop)"
                : "INSERT INTO dc_spawners (loc_key, world, x, y, z, type, owner, stack_size, stored, auto_drop) "
                  + "VALUES (?,?,?,?,?,?,?,?,?,?) ON CONFLICT(loc_key) DO UPDATE SET "
                  + "stack_size=excluded.stack_size, stored=excluded.stored, auto_drop=excluded.auto_drop";
        return supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(upsert)) {
                Location l = s.location();
                ps.setString(1, s.key());
                ps.setString(2, l.getWorld().getName());
                ps.setInt(3, l.getBlockX());
                ps.setInt(4, l.getBlockY());
                ps.setInt(5, l.getBlockZ());
                ps.setString(6, s.typeId());
                ps.setString(7, s.owner() == null ? null : s.owner().toString());
                ps.setInt(8, s.stackSize());
                ps.setLong(9, s.stored());
                ps.setBoolean(10, s.autoDrop());
                ps.executeUpdate();
            }
            s.clearDirty();
            return null;
        });
    }

    public CompletableFuture<Void> deleteSpawner(String locKey) {
        return supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "DELETE FROM dc_spawners WHERE loc_key = ?")) {
                ps.setString(1, locKey);
                ps.executeUpdate();
            }
            return null;
        });
    }

    // ---- Auctions -------------------------------------------------------

    public CompletableFuture<Long> insertAuction(AuctionListing listing) {
        return supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO dc_auctions (seller, seller_name, item, price, category, listed_at, expires_at) "
                            + "VALUES (?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, listing.seller().toString());
                ps.setString(2, listing.sellerName());
                ps.setString(3, ItemSerialization.toBase64(listing.item()));
                ps.setDouble(4, listing.price());
                ps.setString(5, listing.category());
                ps.setLong(6, listing.listedAt());
                ps.setLong(7, listing.expiresAt());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    return keys.next() ? keys.getLong(1) : -1L;
                }
            }
        });
    }

    public CompletableFuture<List<AuctionListing>> loadActiveAuctions() {
        return supply(c -> {
            List<AuctionListing> list = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT * FROM dc_auctions WHERE sold = 0 AND collected = 0 ORDER BY listed_at DESC");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(readAuction(rs));
                }
            }
            return list;
        });
    }

    /** Listings belonging to a seller that are sold or expired and not yet collected. */
    public CompletableFuture<List<AuctionListing>> loadCollectible(UUID seller) {
        return supply(c -> {
            List<AuctionListing> list = new ArrayList<>();
            long now = System.currentTimeMillis();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT * FROM dc_auctions WHERE seller = ? AND collected = 0 "
                            + "AND (sold = 1 OR expires_at <= ?)")) {
                ps.setString(1, seller.toString());
                ps.setLong(2, now);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(readAuction(rs));
                    }
                }
            }
            return list;
        });
    }

    private AuctionListing readAuction(ResultSet rs) throws SQLException {
        ItemStack item = ItemSerialization.fromBase64(rs.getString("item"));
        return new AuctionListing(
                rs.getLong("id"),
                UUID.fromString(rs.getString("seller")),
                rs.getString("seller_name"),
                item,
                rs.getDouble("price"),
                rs.getString("category"),
                rs.getLong("listed_at"),
                rs.getLong("expires_at"),
                rs.getBoolean("sold"),
                rs.getBoolean("collected"));
    }

    /** Atomically mark a listing sold if it is still active. Returns true on success. */
    public CompletableFuture<Boolean> markSold(long id, UUID buyer) {
        return supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE dc_auctions SET sold = 1, buyer = ? WHERE id = ? AND sold = 0 "
                            + "AND collected = 0 AND expires_at > ?")) {
                ps.setString(1, buyer.toString());
                ps.setLong(2, id);
                ps.setLong(3, System.currentTimeMillis());
                return ps.executeUpdate() > 0;
            }
        });
    }

    public CompletableFuture<Void> markCollected(long id) {
        return supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE dc_auctions SET collected = 1 WHERE id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<Integer> countActiveListings(UUID seller) {
        return supply(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT COUNT(*) FROM dc_auctions WHERE seller = ? AND sold = 0 "
                            + "AND collected = 0 AND expires_at > ?")) {
                ps.setString(1, seller.toString());
                ps.setLong(2, System.currentTimeMillis());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        });
    }
}
