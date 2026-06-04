# DonutCore

A production-ready, modular Minecraft plugin for **Paper 1.21.11** combining economy, shards, custom resource spawners, an auction house, GUI shops, leaderboards, and player statistics into one cohesive package.

---

## Requirements

| Dependency | Type | Notes |
|---|---|---|
| Paper 1.21.11 | Server | Required |
| Java 21 | Runtime | Required |
| Vault | Soft | Enables cross-plugin economy |
| PlaceholderAPI | Soft | Exposes stats to TAB and other plugins |
| EconomyShopGUI | Soft | Uses DonutCore via Vault, no extra setup |

---

## Building

```bash
# Clone or extract the project folder
./gradlew shadowJar
# Output: build/libs/DonutCore-1.0.0-all.jar
```

Copy the `-all.jar` to your server's `plugins/` folder (do **not** use the thin jar).

---

## Configuration Files

All files are created in `plugins/DonutCore/` on first run with documented defaults.

| File | Purpose |
|---|---|
| `config.yml` | Storage backend, autosave interval, all messages |
| `economy.yml` | Starting balance, sell values, SellMulti tiers |
| `shards.yml` | Shard rewards, shard shop categories and prices |
| `shops.yml` | Main shop layout, category icons, item prices |
| `spawners.yml` | Spawner production rates, max storage, stack cap |
| `auctionhouse.yml` | Listing fees, expiry, max listings, sale tax |
| `leaderboards.yml` | Board definitions, refresh interval, GUI layout |

### Database

Default is **SQLite** (`donutcore.db` in the plugin folder) — zero configuration, works out of the box.

Switch to MySQL/MariaDB in `config.yml`:

```yaml
storage:
  type: MYSQL
  mysql:
    host: 127.0.0.1
    port: 3306
    database: donutcore
    username: root
    password: "yourpassword"
    pool-size: 12
```

All database access is fully asynchronous via HikariCP and a dedicated worker thread pool — no TPS impact even at 200+ players.

---

## Commands & Permissions

### Economy

| Command | Permission | Description |
|---|---|---|
| `/balance [player]` | `donutcore.economy.balance` | View balance |
| `/pay <player> <amount>` | `donutcore.economy.pay` | Send money |
| `/sell` | `donutcore.economy.sell` | Sell held item |
| `/sellall` | `donutcore.economy.sell` | Sell entire inventory |
| `/sellmulti` | `donutcore.economy.sellmulti` | Show active sell multiplier |

**Sell multiplier tiers** are configured in `economy.yml` and can be assigned per-player via the `donutcore.sellmulti.<level>` permission (e.g. `donutcore.sellmulti.2`).

### Shards

| Command | Permission | Description |
|---|---|---|
| `/shards [player]` | `donutcore.shards.balance` | View shard balance |
| `/shardshop` | `donutcore.shards.shop` | Open shard shop GUI |
| `/shardadmin give\|take\|set <player> <amount>` | `donutcore.shards.admin` | Manage shards |

Players earn **10 shards per player kill** and **1 shard per mob kill** by default (configurable, with an exclusion list).

### Auction House

| Command | Permission | Description |
|---|---|---|
| `/ah` or `/ah browse [search]` | `donutcore.auction.use` | Browse listings |
| `/ah sell <price>` | `donutcore.auction.sell` | List held item |
| `/ah expired` or `/ah collect` | `donutcore.auction.use` | Collect sold/expired items |

A listing fee (flat + percentage) is charged at list time. Expired listings return the item; sold listings have a configurable tax.

### Shop

| Command | Permission | Description |
|---|---|---|
| `/shop` | `donutcore.shop.use` | Open main shop GUI |

The main menu shows categories (Gear, Food, Nether, End, Shard Shop) configured in `shops.yml`. Operators control every slot, icon, price, and layout from YAML — no commands needed.

### Spawners

Spawners are placed by putting a DonutCore spawner item in hand and placing a vanilla spawner block. The vanilla spawner is immediately neutralised (no mob spawning ever occurs).

| Action | Result |
|---|---|
| Right-click spawner | Collect stored resources |
| Sneak + right-click (empty hand) | Toggle auto-drop |
| Sneak + right-click (matching spawner item) | Stack onto this spawner |
| Break spawner | Returns item with current stack count |

**Stacked spawners** multiply production proportionally (10 stacked = 10× output).
**Max storage**: 6912 items (2 double chests) by default — configurable.
**Auto-drop**: items drop at the spawner's location instead of buffering.

| Command | Permission | Description |
|---|---|---|
| `/donutcore givespawner <player> <type> [amount] [stack]` | `donutcore.admin` | Give spawner items |

Default spawner types: `SKELETON`, `IRON_GOLEM`, `BLAZE`, `ZOMBIFIED_PIGLIN`, `PIG`, `CREEPER`.

### Leaderboards

| Command | Permission | Description |
|---|---|---|
| `/leaderboard [board]` | `donutcore.leaderboard.use` | Open GUI or print a board |
| `/top` | `donutcore.leaderboard.use` | Alias |

Default boards: Balance, Shards, Mob Kills, Player Kills, Spawner Production. Fully configurable in `leaderboards.yml`.

### Statistics

| Command | Permission | Description |
|---|---|---|
| `/stats [player]` | `donutcore.stats.use` | View full stat block |

Shows: Balance, Shards, Mob Kills, Player Kills, Items Sold, Total Earnings, Spawners Owned, Resources Produced.

### Admin

| Command | Permission | Description |
|---|---|---|
| `/donutcore reload` | `donutcore.admin` | Reload all config files |
| `/donutcore givespawner ...` | `donutcore.admin` | See Spawners section |

---

## PlaceholderAPI / TAB Integration

DonutCore registers a PlaceholderAPI expansion with the identifier `donutcore`. **TAB reads PlaceholderAPI automatically** — no extra setup is needed for TAB integration.

### Available Placeholders

```
%donutcore_balance%                  Current balance (raw)
%donutcore_balance_formatted%        Formatted with currency symbol
%donutcore_shards%                   Shard count (raw)
%donutcore_shards_formatted%         Formatted integer
%donutcore_mob_kills%
%donutcore_player_kills%
%donutcore_items_sold%
%donutcore_total_earnings%
%donutcore_resources_produced%
%donutcore_spawners%                 Number of spawners owned
%donutcore_sellmulti_level%

%donutcore_top_balance_name_1%       #1 richest player name
%donutcore_top_balance_value_1%      #1 richest player balance
%donutcore_top_shards_name_3%        #3 most shards — player name
%donutcore_top_mob_kills_value_5%    etc.
```

Leaderboard placeholders work for any configured board ID.

---

## EconomyShopGUI Integration

DonutCore registers itself as a **Vault economy provider** at `ServicePriority.HIGH`. EconomyShopGUI (and any other Vault-compatible plugin) will automatically use DonutCore's economy. No extra configuration is required beyond having Vault installed.

---

## Vault Economy

DonutCore registers a full `Economy` implementation with Vault. Other economy-aware plugins (jobs, auction houses, casino plugins, etc.) will use DonutCore's balances automatically.

---

## Performance Notes

- All database reads/writes run on a dedicated async thread pool. The main thread is never blocked.
- Spawner production runs on the main thread only for loaded chunks; unloaded chunk spawners are skipped silently.
- Leaderboard data is refreshed asynchronously on a configurable interval (default 120 s) and served from an in-memory cache.
- Player data is cached in-memory on join and flushed asynchronously on quit and every 300 s.
- HikariCP is used for both SQLite and MySQL with tuned pool sizes for 200+ concurrent players.

---

## Permissions Reference

```
donutcore.*                 All permissions
  donutcore.economy.*
    donutcore.economy.balance
    donutcore.economy.balance.others
    donutcore.economy.pay
    donutcore.economy.sell
    donutcore.economy.sellmulti
    donutcore.sellmulti.1
    donutcore.sellmulti.2
    donutcore.sellmulti.3
  donutcore.shards.*
    donutcore.shards.balance
    donutcore.shards.balance.others
    donutcore.shards.shop
    donutcore.shards.admin
  donutcore.auction.*
    donutcore.auction.use
    donutcore.auction.sell
  donutcore.shop.*
    donutcore.shop.use
  donutcore.spawner.*
    donutcore.spawner.place
    donutcore.spawner.stack
    donutcore.spawner.autodrop
    donutcore.spawner.admin
  donutcore.leaderboard.use
  donutcore.stats.use
  donutcore.stats.others
  donutcore.admin
```

---

## Directory Structure

```
DonutCore/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── src/main/
    ├── resources/
    │   ├── plugin.yml
    │   ├── config.yml
    │   ├── economy.yml
    │   ├── shards.yml
    │   ├── shops.yml
    │   ├── spawners.yml
    │   ├── auctionhouse.yml
    │   └── leaderboards.yml
    └── java/net/donutcore/
        ├── DonutCore.java          (main class)
        ├── auction/                (AuctionManager, GUIs)
        ├── commands/               (all command classes)
        ├── config/                 (ConfigManager)
        ├── database/               (Database, HikariCP)
        ├── economy/                (EconomyManager, VaultProvider)
        ├── gui/                    (Menu base class)
        ├── hooks/                  (PlaceholderHook)
        ├── leaderboard/            (LeaderboardManager, GUI)
        ├── listeners/              (all event listeners)
        ├── model/                  (PlayerData, SpawnerData, AuctionListing, PlayerDataManager)
        ├── shards/                 (ShardManager, GUIs)
        ├── shop/                   (ShopManager, GUIs)
        ├── spawner/                (SpawnerManager, SpawnerType)
        ├── stats/                  (StatsManager)
        └── util/                   (Text, NumberUtil, ItemBuilder, ItemSerialization)
```

---

## FAQ

**Can I use a different economy plugin alongside DonutCore?**
DonutCore registers at `ServicePriority.HIGH`. To use a different plugin's economy, set `register-vault-provider: false` in `economy.yml`.

**Why does my spawner say "Mob: ???" in vanilla?**
DonutCore sets the spawned type to `AREA_EFFECT_CLOUD` and disables the range/count so it can never activate — this is intentional and harmless.

**Does stacking spawners work across server restarts?**
Yes. Stack size is persisted to the database when a spawner is stacked or broken, and reloaded on startup.

**My custom sell values aren't working.**
Ensure the material name in `economy.yml → sell-values` matches Bukkit's `Material` enum exactly (e.g. `DIAMOND`, `IRON_INGOT`).
