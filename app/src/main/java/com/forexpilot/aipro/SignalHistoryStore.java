package com.forexpilot.aipro;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SignalHistoryStore {

    private static final String PREFS = "forexpilot_signal_history";
    private static final String KEY = "signals";
    private static final int MAX_RECORDS = 200;

    private static final ThreadLocal<SimpleDateFormat> TIMESTAMP_FORMAT =
            ThreadLocal.withInitial(() ->
                    new SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.getDefault())
            );

    private final SharedPreferences preferences;

    public SignalHistoryStore(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("Context cannot be null");
        }

        Context appContext = context.getApplicationContext();

        if (appContext == null) {
            appContext = context;
        }

        preferences = appContext.getSharedPreferences(
                PREFS,
                Context.MODE_PRIVATE
        );
    }

    public synchronized void save(Signal signal) {
        if (signal == null) {
            return;
        }

        JSONArray records = readRecords();
        JSONObject item = new JSONObject();

        try {
            String symbol = cleanUpperText(signal.getSymbol(), "UNKNOWN");
            String timeframe = cleanUpperText(signal.getTimeframe(), "UNKNOWN");
            String trend = cleanText(signal.getTrend(), "UNKNOWN");

            Signal.Direction direction = signal.getDirection();

            item.put("symbol", symbol);
            item.put("timeframe", timeframe);
            item.put(
                    "direction",
                    direction == null ? "WAIT" : direction.name()
            );

            putSafeNumber(item, "entry", signal.getEntry());
            putSafeNumber(item, "stopLoss", signal.getStopLoss());
            putSafeNumber(item, "takeProfit1", signal.getTakeProfit1());
            putSafeNumber(item, "takeProfit2", signal.getTakeProfit2());
            putSafeNumber(item, "takeProfit3", signal.getTakeProfit3());

            putSafeNumber(item, "rsi", signal.getRsi());
            putSafeNumber(item, "atr", signal.getAtr());

            item.put("trend", trend);

            long timestamp = signal.getTimestamp();
            if (timestamp <= 0L) {
                timestamp = System.currentTimeMillis();
            }

            item.put("timestamp", timestamp);

            JSONArray updated = new JSONArray();
            updated.put(item);

            int kept = 0;
            for (int i = 0;
                 i < records.length() && kept < MAX_RECORDS - 1;
                 i++) {

                JSONObject oldRecord = records.optJSONObject(i);

                if (oldRecord != null) {
                    updated.put(oldRecord);
                    kept++;
                }
            }

            preferences.edit()
                    .putString(KEY, updated.toString())
                    .apply();

        } catch (Exception ignored) {
            // A failed record must not crash the application.
        }
    }

    public synchronized List<JSONObject> getAll() {
        JSONArray records = readRecords();
        List<JSONObject> result = new ArrayList<>();

        for (int i = 0; i < records.length(); i++) {
            JSONObject item = records.optJSONObject(i);

            if (item != null) {
                result.add(item);
            }
        }

        return result;
    }

    public synchronized void clear() {
        preferences.edit()
                .remove(KEY)
                .apply();
    }

    public synchronized int size() {
        return getAll().size();
    }

    public static String formatTimestamp(long timestamp) {
        if (timestamp <= 0L) {
            return "--";
        }

        SimpleDateFormat format = TIMESTAMP_FORMAT.get();
        return format.format(new Date(timestamp));
    }

    private JSONArray readRecords() {
        String saved;

        try {
            saved = preferences.getString(KEY, "[]");
        } catch (Exception e) {
            return new JSONArray();
        }

        if (saved == null || saved.trim().isEmpty()) {
            return new JSONArray();
        }

        try {
            return new JSONArray(saved);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void putSafeNumber(
            JSONObject object,
            String key,
            double value
    ) throws Exception {

        if (Double.isNaN(value) || Double.isInfinite(value)) {
            object.put(key, JSONObject.NULL);
        } else {
            object.put(key, value);
        }
    }

    private String cleanText(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }

        return value.trim();
    }

    private String cleanUpperText(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }

        return value.trim().toUpperCase(Locale.US);
    }
}
