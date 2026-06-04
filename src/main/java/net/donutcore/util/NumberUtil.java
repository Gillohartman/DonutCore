package net.donutcore.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Formats currency and large numbers. Configurable via config.yml.
 */
public final class NumberUtil {

    private static final NavigableMap<Long, String> SUFFIXES = new TreeMap<>();

    static {
        SUFFIXES.put(1_000L, "K");
        SUFFIXES.put(1_000_000L, "M");
        SUFFIXES.put(1_000_000_000L, "B");
        SUFFIXES.put(1_000_000_000_000L, "T");
    }

    private static String currencySymbol = "$";
    private static boolean compact = true;
    private static int decimals = 2;
    private static DecimalFormat moneyFormat = new DecimalFormat("#,##0.00");

    private NumberUtil() {
    }

    public static void configure(String symbol, boolean useCompact, int decimalPlaces) {
        currencySymbol = symbol;
        compact = useCompact;
        decimals = Math.max(0, decimalPlaces);
        StringBuilder pattern = new StringBuilder("#,##0");
        if (decimals > 0) {
            pattern.append('.');
            pattern.append("0".repeat(decimals));
        }
        moneyFormat = new DecimalFormat(pattern.toString());
    }

    /** Format a monetary amount, e.g. {@code $1,234.50} or {@code $1.2K}. */
    public static String money(double amount) {
        return currencySymbol + (compact ? compact(amount) : moneyFormat.format(amount));
    }

    /** Format a plain integer count, optionally compacted (e.g. 12,345 or 12.3K). */
    public static String integer(long value) {
        if (compact) {
            return compact(value);
        }
        return NumberFormat.getIntegerInstance(Locale.US).format(value);
    }

    /** Compact a number using K/M/B/T suffixes. */
    public static String compact(double value) {
        if (value < 0) {
            return "-" + compact(-value);
        }
        if (value < 1000) {
            // Show small values with the configured precision but trim trailing zeros.
            BigDecimal bd = BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP);
            return bd.stripTrailingZeros().toPlainString();
        }
        long longValue = (long) value;
        var entry = SUFFIXES.floorEntry(longValue);
        if (entry == null) {
            return Long.toString(longValue);
        }
        long divideBy = entry.getKey();
        String suffix = entry.getValue();
        double truncated = value / (double) divideBy;
        BigDecimal bd = BigDecimal.valueOf(truncated).setScale(1, RoundingMode.HALF_UP);
        return bd.stripTrailingZeros().toPlainString() + suffix;
    }

    /** Parse a user-supplied amount that may use a suffix (e.g. "5k", "1.5m"). */
    public static Double parseAmount(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String s = input.trim().toLowerCase(Locale.ROOT).replace(",", "");
        double multiplier = 1;
        char last = s.charAt(s.length() - 1);
        switch (last) {
            case 'k' -> multiplier = 1_000d;
            case 'm' -> multiplier = 1_000_000d;
            case 'b' -> multiplier = 1_000_000_000d;
            case 't' -> multiplier = 1_000_000_000_000d;
            default -> { /* no suffix */ }
        }
        if (multiplier != 1) {
            s = s.substring(0, s.length() - 1);
        }
        try {
            return Double.parseDouble(s) * multiplier;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
