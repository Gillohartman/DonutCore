package net.donutcore.util;

import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.yaml.snakeyaml.external.biz.base64Coder.Base64Coder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/**
 * Serializes {@link ItemStack}s to a Base64 string for database storage.
 * Uses Bukkit's own object streams so NBT, enchantments and components survive.
 */
public final class ItemSerialization {

    private ItemSerialization() {
    }

    public static String toBase64(ItemStack item) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             BukkitObjectOutputStream data = new BukkitObjectOutputStream(out)) {
            data.writeObject(item);
            return Base64Coder.encodeLines(out.toByteArray());
        } catch (Exception ex) {
            throw new IllegalStateException("Could not serialize item", ex);
        }
    }

    public static ItemStack fromBase64(String base64) {
        try (ByteArrayInputStream in = new ByteArrayInputStream(Base64Coder.decodeLines(base64));
             BukkitObjectInputStream data = new BukkitObjectInputStream(in)) {
            return (ItemStack) data.readObject();
        } catch (Exception ex) {
            throw new IllegalStateException("Could not deserialize item", ex);
        }
    }
}
