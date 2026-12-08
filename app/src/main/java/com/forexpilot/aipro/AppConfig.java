package com.forexpilot.aipro;

public final class AppConfig {

    private AppConfig() {
        // Prevent creating this class
    }

    public static String getTwelveDataApiKey() {
        String key = BuildConfig.TWELVE_DATA_API_KEY;
        return key == null ? "" : key.trim();
    }

    public static boolean hasTwelveDataApiKey() {
        return !getTwelveDataApiKey().isEmpty();
    }
}
