
package com.forexpilot.aipro;

import java.util.Locale;

public final class MarketPriceFormatter {

    private MarketPriceFormatter() {
    }

    public static int decimalPlaces(String symbol) {
        if (symbol == null) {
            return 5;
        }

        String value = symbol.trim().toUpperCase(Locale.US);

        if (value.contains("XAU")) {
            return 2;
        }

        if (value.contains("JPY")) {
            return 3;
        }

        return 5;
    }

    public static String format(String symbol, double price) {
        if (!isValid(price)) {
            return "--";
        }

        return String.format(
                Locale.US,
                "%." + decimalPlaces(symbol) + "f",
                price
        );
    }

    public static String formatChange(double percent) {
        if (!isValid(percent)) {
            return "--";
        }

        return String.format(Locale.US, "%+.2f%%", percent);
    }

    public static boolean isValid(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value)
                && value > 0;
    }
}
