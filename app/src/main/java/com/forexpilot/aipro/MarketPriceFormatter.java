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
        if (value.isEmpty()) {
            return 5;
        }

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
        if (!isValidChange(percent)) {
            return "--";
        }

        double abs = Math.abs(percent);
        if (abs > 0.0 && abs < 0.01) {
            return String.format(
                    Locale.US,
                    "%+.3f%%",
                    percent
            );
        }

        return String.format(
                Locale.US,
                "%+.2f%%",
                percent
        );
    }

    public static String formatDelta(String symbol, double delta) {
        if (!isValidChange(delta)) {
            return "--";
        }

        return String.format(
                Locale.US,
                "%+." + decimalPlaces(symbol) + "f",
                delta
        );
    }

    public static boolean isValid(double value) {
        return isValidNumber(value) && value > 0.0;
    }

    public static boolean isValidChange(double value) {
        return isValidNumber(value);
    }

    private static boolean isValidNumber(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value);
    }
}
