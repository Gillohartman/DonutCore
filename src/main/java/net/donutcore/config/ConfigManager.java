package net.donutcore.config;

import net.donutcore.DonutCore;
import net.donutcore.util.NumberUtil;
import net.donutcore.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads and exposes every configuration file. Defaults are bundled in the jar
 * and copied to the data folder on first run. Call {@link #reload()} to re-read.
 */
public final class ConfigManager {

    private final DonutCore plugin;
    private final Map<String, FileConfiguration> files = new HashMap<>();

    private static final String[] CONFIG_FILES = {
            "config.yml", "shops.yml", "shards.yml", "spawners.yml",
            "economy.yml", "auctionhouse.yml", "leaderboards.yml"
    };

    public ConfigManager(DonutCore plugin) {
        this.plugin = plugin;
    }

    public void load() {
        files.clear();
        for (String name : CONFIG_FILES) {
            File file = new File(plugin.getDataFolder(), name);
            if (!file.exists()) {
                plugin.saveResource(name, false);
            }
            files.put(name, YamlConfiguration.loadConfiguration(file));
        }
        // Apply number formatting from config.
        FileConfiguration c = config();
        NumberUtil.configure(
                c.getString("formatting.currency-symbol", "$"),
                c.getBoolean("formatting.use-compact-numbers", true),
                c.getInt("formatting.decimal-places", 2));
    }

    public void reload() {
        load();
    }

    public FileConfiguration get(String fileName) {
        return files.get(fileName);
    }

    public FileConfiguration config() {
        return files.get("config.yml");
    }

    public FileConfiguration shops() {
        return files.get("shops.yml");
    }

    public FileConfiguration shards() {
        return files.get("shards.yml");
    }

    public FileConfiguration spawners() {
        return files.get("spawners.yml");
    }

    public FileConfiguration economy() {
        return files.get("economy.yml");
    }

    public FileConfiguration auctionHouse() {
        return files.get("auctionhouse.yml");
    }

    public FileConfiguration leaderboards() {
        return files.get("leaderboards.yml");
    }

    // ---- Messages -------------------------------------------------------

    public Component message(String path, TagResolver... resolvers) {
        String raw = config().getString("messages." + path, "<red>Missing message: " + path);
        return Text.parse(raw, resolvers);
    }

    public Component prefixed(String path, TagResolver... resolvers) {
        String prefix = config().getString("messages.prefix", "");
        String raw = config().getString("messages." + path, "<red>Missing message: " + path);
        return Text.parse(prefix + raw, resolvers);
    }

    public void send(CommandSender to, String path, TagResolver... resolvers) {
        to.sendMessage(prefixed(path, resolvers));
    }
}
