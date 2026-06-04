package net.donutcore.economy;

import net.donutcore.DonutCore;
import net.donutcore.model.PlayerData;
import net.donutcore.util.NumberUtil;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.util.List;
import java.util.UUID;

/**
 * Bridges DonutCore's economy into Vault so EconomyShopGUI, shops, and any
 * other Vault-aware plugin transact against the same balances.
 *
 * <p>Offline balance changes are only supported for cached players; uncached
 * offline writes are loaded on demand through the data manager.</p>
 */
public final class VaultEconomyProvider implements Economy {

    private final DonutCore plugin;
    private final EconomyManager economy;

    public VaultEconomyProvider(DonutCore plugin) {
        this.plugin = plugin;
        this.economy = plugin.economy();
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String getName() {
        return "DonutCore";
    }

    @Override
    public boolean hasBankSupport() {
        return false;
    }

    @Override
    public int fractionalDigits() {
        return plugin.configs().config().getInt("formatting.decimal-places", 2);
    }

    @Override
    public String format(double amount) {
        return NumberUtil.money(amount);
    }

    @Override
    public String currencyNamePlural() {
        return "dollars";
    }

    @Override
    public String currencyNameSingular() {
        return "dollar";
    }

    // ---- Balance reads --------------------------------------------------

    private PlayerData resolve(OfflinePlayer player) {
        if (player == null) {
            return null;
        }
        UUID uuid = player.getUniqueId();
        PlayerData cached = plugin.players().getCached(uuid);
        if (cached != null) {
            return cached;
        }
        // Load synchronously for the (rare) offline access path.
        try {
            return plugin.players().getOrLoad(uuid, player.getName()).join();
        } catch (Exception ex) {
            return null;
        }
    }

    @Override
    public boolean hasAccount(OfflinePlayer player) {
        return true;
    }

    @Override
    public boolean hasAccount(OfflinePlayer player, String worldName) {
        return true;
    }

    @Override
    public double getBalance(OfflinePlayer player) {
        PlayerData d = resolve(player);
        return d == null ? 0 : d.balance();
    }

    @Override
    public double getBalance(OfflinePlayer player, String world) {
        return getBalance(player);
    }

    @Override
    public boolean has(OfflinePlayer player, double amount) {
        return getBalance(player) >= amount;
    }

    @Override
    public boolean has(OfflinePlayer player, String worldName, double amount) {
        return has(player, amount);
    }

    // ---- Balance writes -------------------------------------------------

    @Override
    public EconomyResponse withdrawPlayer(OfflinePlayer player, double amount) {
        if (amount < 0) {
            return fail("Cannot withdraw negative funds");
        }
        PlayerData d = resolve(player);
        if (d == null) {
            return fail("No account");
        }
        if (d.balance() < amount) {
            return fail("Insufficient funds");
        }
        d.balance(d.balance() - amount);
        persistIfOffline(player, d);
        return ok(d.balance());
    }

    @Override
    public EconomyResponse withdrawPlayer(OfflinePlayer player, String world, double amount) {
        return withdrawPlayer(player, amount);
    }

    @Override
    public EconomyResponse depositPlayer(OfflinePlayer player, double amount) {
        if (amount < 0) {
            return fail("Cannot deposit negative funds");
        }
        PlayerData d = resolve(player);
        if (d == null) {
            return fail("No account");
        }
        d.balance(d.balance() + amount);
        persistIfOffline(player, d);
        return ok(d.balance());
    }

    @Override
    public EconomyResponse depositPlayer(OfflinePlayer player, String world, double amount) {
        return depositPlayer(player, amount);
    }

    private void persistIfOffline(OfflinePlayer player, PlayerData d) {
        if (!player.isOnline()) {
            plugin.database().savePlayer(d);
        }
    }

    private EconomyResponse ok(double balance) {
        return new EconomyResponse(0, balance, EconomyResponse.ResponseType.SUCCESS, "");
    }

    private EconomyResponse fail(String reason) {
        return new EconomyResponse(0, 0, EconomyResponse.ResponseType.FAILURE, reason);
    }

    // ---- Account creation (no-ops; accounts are implicit) ---------------

    @Override
    public boolean createPlayerAccount(OfflinePlayer player) {
        return true;
    }

    @Override
    public boolean createPlayerAccount(OfflinePlayer player, String worldName) {
        return true;
    }

    // ---- Legacy String-name methods (deprecated in Vault) ---------------

    @Override
    public boolean hasAccount(String playerName) {
        return true;
    }

    @Override
    public boolean hasAccount(String playerName, String worldName) {
        return true;
    }

    @Override
    public double getBalance(String playerName) {
        return getBalance(Bukkit.getOfflinePlayer(playerName));
    }

    @Override
    public double getBalance(String playerName, String world) {
        return getBalance(playerName);
    }

    @Override
    public boolean has(String playerName, double amount) {
        return getBalance(playerName) >= amount;
    }

    @Override
    public boolean has(String playerName, String worldName, double amount) {
        return has(playerName, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(String playerName, double amount) {
        return withdrawPlayer(Bukkit.getOfflinePlayer(playerName), amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(String playerName, String worldName, double amount) {
        return withdrawPlayer(playerName, amount);
    }

    @Override
    public EconomyResponse depositPlayer(String playerName, double amount) {
        return depositPlayer(Bukkit.getOfflinePlayer(playerName), amount);
    }

    @Override
    public EconomyResponse depositPlayer(String playerName, String worldName, double amount) {
        return depositPlayer(playerName, amount);
    }

    @Override
    public boolean createPlayerAccount(String playerName) {
        return true;
    }

    @Override
    public boolean createPlayerAccount(String playerName, String worldName) {
        return true;
    }

    // ---- Banks (unsupported) -------------------------------------------

    @Override
    public EconomyResponse createBank(String name, String player) {
        return bankUnsupported();
    }

    @Override
    public EconomyResponse createBank(String name, OfflinePlayer player) {
        return bankUnsupported();
    }

    @Override
    public EconomyResponse deleteBank(String name) {
        return bankUnsupported();
    }

    @Override
    public EconomyResponse bankBalance(String name) {
        return bankUnsupported();
    }

    @Override
    public EconomyResponse bankHas(String name, double amount) {
        return bankUnsupported();
    }

    @Override
    public EconomyResponse bankWithdraw(String name, double amount) {
        return bankUnsupported();
    }

    @Override
    public EconomyResponse bankDeposit(String name, double amount) {
        return bankUnsupported();
    }

    @Override
    public EconomyResponse isBankOwner(String name, String playerName) {
        return bankUnsupported();
    }

    @Override
    public EconomyResponse isBankOwner(String name, OfflinePlayer player) {
        return bankUnsupported();
    }

    @Override
    public EconomyResponse isBankMember(String name, String playerName) {
        return bankUnsupported();
    }

    @Override
    public EconomyResponse isBankMember(String name, OfflinePlayer player) {
        return bankUnsupported();
    }

    @Override
    public List<String> getBanks() {
        return List.of();
    }

    private EconomyResponse bankUnsupported() {
        return new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED,
                "DonutCore does not support banks");
    }
}
