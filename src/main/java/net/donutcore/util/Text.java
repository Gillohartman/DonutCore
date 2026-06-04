package net.donutcore.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * Central helper for turning configured strings into Adventure {@link Component}s.
 *
 * <p>Supports both MiniMessage tags (e.g. {@code <red>}, {@code <gradient:...>}) and
 * legacy ampersand codes (e.g. {@code &c}) so server owners can use whichever style
 * they're comfortable with.</p>
 */
public final class Text {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.legacyAmpersand();

    private Text() {
    }

    /**
     * Parse a string into a component. Legacy {@code &} codes are converted to
     * MiniMessage first so both syntaxes work in one string.
     */
    public static Component parse(String input, TagResolver... resolvers) {
        if (input == null) {
            return Component.empty();
        }
        String normalised = input.indexOf('&') >= 0
                ? MINI.serialize(LEGACY.deserialize(input))
                : input;
        return MINI.deserialize(normalised, resolvers).decorationIfAbsent(
                net.kyori.adventure.text.format.TextDecoration.ITALIC, false ?
                        net.kyori.adventure.text.format.TextDecoration.State.TRUE :
                        net.kyori.adventure.text.format.TextDecoration.State.FALSE);
    }

    /** Convenience for a {@code <name>} style string placeholder. */
    public static TagResolver ph(String key, String value) {
        return Placeholder.parsed(key, value == null ? "" : value);
    }

    /** Strip all formatting and return plain text (useful for inventory titles in logs). */
    public static String plain(Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }
}
