package net.donutcore.economy;

import net.donutcore.DonutCore;
import net.donutcore.model.PlayerData;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * High-level economy operations. Reads sell values & multipliers from
 * economy.yml. Balances are stored on {@link PlayerData} and surfaced to other
 * plugins through {@link VaultEconomyProvider}.
 */
public final class EconomyManager {

    private final DonutCore plugin;

    public EconomyManager(DonutCore plugin) {
        this.plugin = plugin;
    }

    public double getBalance(UUID uuid) {
        PlayerData data = plugin.players().getCached(uuid);
        return data == null ? 0 : data.balance();
    }

    public boolean has(UUID uuid, double amount) {
        return getBalance(uuid) >= amount;
    }

    public boolean withdraw(UUID uuid, double amount) {
        PlayerData data = plugin.players().getCached(uuid);
        if (data == null || data.balance() < amount) {
            return false;
        }
        data.balance(data.balance() - amount);
        return true;
    }

    public void deposit(UUID uuid, double amount) {
        PlayerData data = plugin.players().getCached(uuid);
        if (data != null) {
            data.balance(data.balance() + amount);
        }
    }

    public void setBalance(UUID uuid, double amount) {
        PlayerData data = plugin.players().getCached(uuid);
        if (data != null) {
            data.balance(amount);
        }
    }

    /**
     * Transfer money between two players applying the configured tax.
     *
     * @return null on success, or an error message key on failure.
     */
    public String pay(Player from, UUID toUuid, double amount) {
        var eco = plugin.configs().economy();
        if (!eco.getBoolean("pay.enabled", true)) {
            return "pay-disabled";
        }
        double min = eco.getDouble("pay.minimum-amount", 1.0);
        if (amount < min) {
            return "pay-too-small";
        }
        if (!has(from.getUniqueId(), amount)) {
            return "insufficient-funds";
        }
        double taxPercent = eco.getDouble("pay.tax-percent", 0.0);
        double tax = amount * (taxPercent / 100.0);
        double received = amount - tax;

        withdraw(from.getUniqueId(), amount);
        deposit(toUuid, received);
        return null;
    }

    // ---- Selling --------------------------------------------------------

    /** Base sell value for one of the given material, or 0 if unsellable. */
    public double baseSellValue(Material material) {
        ConfigurationSection sec = plugin.configs().economy()
                .getConfigurationSection("sell-values");
        if (sec == null) {
            return 0;
        }
        return sec.getDouble(material.name(), 0);
    }

    public boolean isSellable(Material material) {
        return baseSellValue(material) > 0;
    }

    /** Resolve a player's active sell multiplier from stored level + permissions. */
    public double sellMultiplier(Player player) {
        int level = effectiveSellLevel(player);
        ConfigurationSection levels = plugin.configs().economy()
                .getConfigurationSection("sellmulti.levels");
        if (levels == null) {
            return 1.0;
        }
        return levels.getDouble(level + ".multiplier", 1.0);
    }

    public int effectiveSellLevel(Player player) {
        PlayerData data = plugin.players().getCached(player.getUniqueId());
        int stored = data == null
                ? plugin.configs().economy().getInt("sellmulti.default-level", 0)
                : data.sellMultiLevel();
        // A permission can grant a higher tier than the stored level.
        ConfigurationSection levels = plugin.configs().economy()
                .getConfigurationSection("sellmulti.levels");
        if (levels != null) {
            for (String key : levels.getKeys(false)) {
                try {
                    int lvl = Integer.parseInt(key);
                    if (lvl > stored && player.hasPermission("donutcore.sellmulti." + lvl)) {
                        stored = lvl;
                    }
                } catch (NumberFormatException ignored) {
                    // skip malformed key
                }
            }
        }
        return stored;
    }

    /**
     * Compute the total payout for selling the given stack for this player,
     * applying their multiplier. Does not modify anything.
     */
    public double computeSale(Player player, ItemStack stack) {
        double base = baseSellValue(stack.getType());
        if (base <= 0) {
            return 0;
        }
        return base * stack.getAmount() * sellMultiplier(player);
    }
}
