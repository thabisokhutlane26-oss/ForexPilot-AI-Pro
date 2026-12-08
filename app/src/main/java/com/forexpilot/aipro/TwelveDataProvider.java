package com.forexpilot.aipro;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class TwelveDataProvider
        implements MarketDataProvider, MarketQuoteProvider {

    private static final String BASE_URL =
            "https://api.twelvedata.com/time_series";

    private static final String QUOTE_URL =
            "https://api.twelvedata.com/quote";

    private static final long CACHE_DURATION_MS = 60_000L;

    private static final int CONNECTION_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 15_000;
    private static final int OUTPUT_SIZE = 200;

    private volatile boolean stopped = false;

    private final String apiKey;

    private final ExecutorService networkExecutor =
            Executors.newFixedThreadPool(3);

    private final ConcurrentHashMap<String, CacheEntry> cache =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String,
            CopyOnWriteArrayList<MarketDataManager.MarketDataCallback>>
            inFlight = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String, QuoteCacheEntry>
            quoteCache = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String,
            CopyOnWriteArrayList<MarketQuoteProvider.QuoteCallback>>
            quoteInFlight = new ConcurrentHashMap<>();

    private static final ThreadLocal<SimpleDateFormat[]> DATE_FORMATS =
            ThreadLocal.withInitial(() -> {
                TimeZone utc = TimeZone.getTimeZone("UTC");
                SimpleDateFormat dateTime = new SimpleDateFormat(
                        "yyyy-MM-dd HH:mm:ss", Locale.US);
                dateTime.setLenient(false);
                dateTime.setTimeZone(utc);

                SimpleDateFormat dateOnly = new SimpleDateFormat(
                        "yyyy-MM-dd", Locale.US);
                dateOnly.setLenient(false);
                dateOnly.setTimeZone(utc);

                return new SimpleDateFormat[]{dateTime, dateOnly};
            });

    private static class CacheEntry {
        final List<Candle> candles;
        final long savedAt;

        CacheEntry(List<Candle> candles, long savedAt) {
            this.candles = new ArrayList<>(candles);
            this.savedAt = savedAt;
        }
    }

    private static class QuoteCacheEntry {
        final double price;
        final double percentChange;
        final long quoteTimestamp;
        final long savedAt;

        QuoteCacheEntry(
                double price,
                double percentChange,
                long quoteTimestamp,
                long savedAt
        ) {
            this.price = price;
            this.percentChange = percentChange;
            this.quoteTimestamp = quoteTimestamp;
            this.savedAt = savedAt;
        }
    }

    public TwelveDataProvider(String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    @Override
    public void requestCandles(
            String symbol,
            String timeframe,
            MarketDataManager.MarketDataCallback callback
    ) {
        if (callback == null) return;

        if (stopped) {
            safeError(callback, "MARKET DATA PROVIDER STOPPED.");
            return;
        }

        final String normalizedSymbol = normalizeSymbol(symbol);
        final String interval = convertTimeframe(timeframe);

        if (normalizedSymbol == null || interval == null) {
            safeError(callback, "UNSUPPORTED SYMBOL OR TIMEFRAME.");
            return;
        }

        if (apiKey.isEmpty()) {
            safeError(callback,
                    "API KEY NOT CONFIGURED. CHECK TWELVE DATA SETTINGS.");
            return;
        }

        final String cacheKey = normalizedSymbol + "|" + interval;
        final CopyOnWriteArrayList<MarketDataManager.MarketDataCallback>
                callbacks;

        synchronized (inFlight) {
            if (stopped) {
                safeError(callback, "MARKET DATA PROVIDER STOPPED.");
                return;
            }

            CacheEntry cached = cache.get(cacheKey);
            long now = System.currentTimeMillis();

            if (cached != null
                    && now >= cached.savedAt
                    && now - cached.savedAt < CACHE_DURATION_MS
                    && !cached.candles.isEmpty()) {

                deliverCandles(
                        cached.candles,
                        singletonCallback(callback)
                );
                return;
            }

            CopyOnWriteArrayList<MarketDataManager.MarketDataCallback>
                    existing = inFlight.get(cacheKey);

            if (existing != null) {
                existing.add(callback);
                return;
            }

            callbacks = new CopyOnWriteArrayList<>();
            callbacks.add(callback);
            inFlight.put(cacheKey, callbacks);
        }

        try {
            networkExecutor.execute(() ->
                    fetchCandles(
                            cacheKey,
                            normalizedSymbol,
                            interval,
                            callbacks
                    )
            );
        } catch (RejectedExecutionException exception) {
            synchronized (inFlight) {
                inFlight.remove(cacheKey, callbacks);
            }

            notifyError(
                    callbacks,
                    "MARKET DATA QUEUE IS BUSY. PLEASE TRY AGAIN."
            );
        }
    }

    @Override
    public void requestQuote(
            String symbol,
            MarketQuoteProvider.QuoteCallback callback
    ) {
        if (callback == null) return;

        if (stopped) {
            safeQuoteError(symbol, callback,
                    "MARKET DATA PROVIDER STOPPED.");
            return;
        }

        final String normalizedSymbol = normalizeSymbol(symbol);

        if (normalizedSymbol == null) {
            safeQuoteError(symbol, callback,
                    "UNSUPPORTED MARKET SYMBOL.");
            return;
        }

        if (apiKey.isEmpty()) {
            safeQuoteError(normalizedSymbol, callback,
                    "API KEY NOT CONFIGURED.");
            return;
        }

        final CopyOnWriteArrayList<MarketQuoteProvider.QuoteCallback>
                callbacks;

        synchronized (quoteInFlight) {
            if (stopped) {
                safeQuoteError(normalizedSymbol, callback,
                        "MARKET DATA PROVIDER STOPPED.");
                return;
            }

            QuoteCacheEntry cached = quoteCache.get(normalizedSymbol);
            long now = System.currentTimeMillis();

            if (cached != null
                    && now >= cached.savedAt
                    && now - cached.savedAt < CACHE_DURATION_MS) {

                safeQuoteReceived(
                        normalizedSymbol,
                        cached.price,
                        cached.percentChange,
                        cached.quoteTimestamp,
                        callback
                );
                return;
            }

            CopyOnWriteArrayList<MarketQuoteProvider.QuoteCallback>
                    existing = quoteInFlight.get(normalizedSymbol);

            if (existing != null) {
                existing.add(callback);
                return;
            }

            callbacks = new CopyOnWriteArrayList<>();
            callbacks.add(callback);
            quoteInFlight.put(normalizedSymbol, callbacks);
        }

        try {
            networkExecutor.execute(() ->
                    fetchQuote(normalizedSymbol, callbacks)
            );
        } catch (RejectedExecutionException exception) {
            synchronized (quoteInFlight) {
                quoteInFlight.remove(normalizedSymbol, callbacks);
            }

            notifyQuoteError(
                    normalizedSymbol,
                    callbacks,
                    "QUOTE REQUEST QUEUE IS BUSY."
            );
        }
    }

    private void fetchQuote(
            String symbol,
            CopyOnWriteArrayList<MarketQuoteProvider.QuoteCallback>
                    callbacks
    ) {
        HttpURLConnection connection = null;

        try {
            if (stopped) return;

            String encodedSymbol = URLEncoder.encode(symbol, "UTF-8");
            String encodedApiKey = URLEncoder.encode(apiKey, "UTF-8");

            String requestUrl = QUOTE_URL
                    + "?symbol=" + encodedSymbol
                    + "&apikey=" + encodedApiKey;

            connection = (HttpURLConnection)
                    new URL(requestUrl).openConnection();

            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECTION_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");

            int responseCode = connection.getResponseCode();

            InputStream stream =
                    responseCode >= 200 && responseCode < 300
                            ? connection.getInputStream()
                            : connection.getErrorStream();

            String responseText = readResponse(stream);

            if (stopped) return;

            JSONObject root;

            try {
                root = new JSONObject(responseText);
            } catch (Exception exception) {
                notifyQuoteError(
                        symbol,
                        callbacks,
                        "INVALID QUOTE RESPONSE."
                );
                return;
            }

            String apiMessage = root.optString(
                    "message",
                    root.optString("code", "")
            );

            if (responseCode == 429) {
                notifyQuoteError(
                        symbol,
                        callbacks,
                        "TWELVE DATA RATE LIMIT REACHED."
                );
                return;
            }

            if (responseCode == 401) {
                notifyQuoteError(
                        symbol,
                        callbacks,
                        "TWELVE DATA API KEY IS INVALID."
                );
                return;
            }

            if (responseCode == 403) {
                notifyQuoteError(
                        symbol,
                        callbacks,
                        "TWELVE DATA ACCESS DENIED. CHECK YOUR API PLAN."
                );
                return;
            }

            if (responseCode < 200 || responseCode >= 300) {
                notifyQuoteError(
                        symbol,
                        callbacks,
                        "QUOTE HTTP ERROR " + responseCode
                                + (apiMessage.isEmpty()
                                ? "" : ": " + apiMessage)
                );
                return;
            }

            if ("error".equalsIgnoreCase(
                    root.optString("status", ""))
                    || (root.has("code") && !root.has("close"))) {

                notifyQuoteError(
                        symbol,
                        callbacks,
                        "QUOTE ERROR: "
                                + (apiMessage.isEmpty()
                                ? "REQUEST FAILED" : apiMessage)
                );
                return;
            }

            double price = parseDouble(
                    root.optString("close",
                            root.optString("price", ""))
            );

            double percentChange = parseDouble(
                    root.optString("percent_change", "")
            );

            if (!isValidNumber(price) || price <= 0.0) {
                notifyQuoteError(
                        symbol,
                        callbacks,
                        "INVALID LIVE PRICE RECEIVED."
                );
                return;
            }

            if (!isValidNumber(percentChange)) {
                double previousClose = parseDouble(
                        root.optString("previous_close", "")
                );
                if (isValidNumber(previousClose) && previousClose > 0.0) {
                    percentChange = ((price - previousClose) / previousClose) * 100.0;
                } else {
                    percentChange = Double.NaN;
                }
            }

            long quoteTimestamp = parseQuoteTimestamp(root);

            if (quoteTimestamp <= 0L) {
                quoteTimestamp = System.currentTimeMillis();
            }

            long savedAt = System.currentTimeMillis();

            quoteCache.put(
                    symbol,
                    new QuoteCacheEntry(
                            price,
                            percentChange,
                            quoteTimestamp,
                            savedAt
                    )
            );

            notifyQuoteReceived(
                    symbol,
                    price,
                    percentChange,
                    quoteTimestamp,
                    callbacks
            );

        } catch (Exception exception) {
            if (!stopped) {
                notifyQuoteError(
                        symbol,
                        callbacks,
                        "QUOTE CONNECTION FAILED. CHECK INTERNET."
                );
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }

            synchronized (quoteInFlight) {
                quoteInFlight.remove(symbol, callbacks);
            }
        }
    }

    private long parseQuoteTimestamp(JSONObject root) {
        long timestamp = root.optLong("timestamp", 0L);

        if (timestamp > 0L) {
            // Twelve Data quote timestamps are Unix seconds.
            return timestamp < 100_000_000_000L
                    ? timestamp * 1000L : timestamp;
        }

        String datetime = root.optString("datetime", "");
        if (!datetime.isEmpty()) {
            long parsed = parseTimestamp(datetime);
            if (parsed > 0L) return parsed;
        }

        return 0L;
    }

    private void notifyQuoteReceived(
            String symbol,
            double price,
            double percentChange,
            long timestamp,
            List<MarketQuoteProvider.QuoteCallback> callbacks
    ) {
        if (stopped || callbacks == null) return;

        for (MarketQuoteProvider.QuoteCallback callback : callbacks) {
            safeQuoteReceived(
                    symbol,
                    price,
                    percentChange,
                    timestamp,
                    callback
            );
        }
    }

    private void safeQuoteReceived(
            String symbol,
            double price,
            double percentChange,
            long timestamp,
            MarketQuoteProvider.QuoteCallback callback
    ) {
        if (stopped || callback == null) return;

        try {
            callback.onQuoteReceived(
                    symbol,
                    price,
                    percentChange,
                    timestamp
            );
        } catch (RuntimeException ignored) {
            // A callback failure must not interrupt other quote listeners.
        }
    }

    private void notifyQuoteError(
            String symbol,
            List<MarketQuoteProvider.QuoteCallback> callbacks,
            String message
    ) {
        if (stopped || callbacks == null) return;

        for (MarketQuoteProvider.QuoteCallback callback : callbacks) {
            safeQuoteError(symbol, callback, message);
        }
    }

    private void safeQuoteError(
            String symbol,
            MarketQuoteProvider.QuoteCallback callback,
            String message
    ) {
        if (stopped || callback == null) return;

        try {
            callback.onQuoteError(symbol, message);
        } catch (RuntimeException ignored) {
            // Keep other callbacks independent.
        }
    }

    private void fetchCandles(
            String cacheKey,
            String symbol,
            String interval,
            CopyOnWriteArrayList<MarketDataManager.MarketDataCallback>
                    callbacks
    ) {
        HttpURLConnection connection = null;

        try {
            if (stopped) return;

            String encodedSymbol = URLEncoder.encode(symbol, "UTF-8");
            String encodedApiKey = URLEncoder.encode(apiKey, "UTF-8");

            String requestUrl = BASE_URL
                    + "?symbol=" + encodedSymbol
                    + "&interval=" + interval
                    + "&outputsize=" + OUTPUT_SIZE
                    + "&order=asc"
                    + "&timezone=UTC"
                    + "&apikey=" + encodedApiKey;

            connection = (HttpURLConnection)
                    new URL(requestUrl).openConnection();

            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECTION_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");

            int responseCode = connection.getResponseCode();

            InputStream stream =
                    responseCode >= 200 && responseCode < 300
                            ? connection.getInputStream()
                            : connection.getErrorStream();

            String responseText = readResponse(stream);

            if (stopped) return;

            JSONObject root;

            try {
                root = new JSONObject(responseText);
            } catch (Exception exception) {
                notifyError(callbacks,
                        "INVALID RESPONSE FROM TWELVE DATA (HTTP "
                                + responseCode + ").");
                return;
            }

            String status = root.optString("status", "");
            String apiMessage = root.optString(
                    "message",
                    root.optString("code", "")
            );

            if (responseCode == 429) {
                notifyError(callbacks,
                        "TWELVE DATA RATE LIMIT REACHED. WAIT BEFORE SCANNING AGAIN.");
                return;
            }

            if (responseCode == 401) {
                notifyError(callbacks,
                        "TWELVE DATA API KEY IS INVALID. CHECK YOUR API KEY.");
                return;
            }

            if (responseCode == 403) {
                notifyError(callbacks,
                        "TWELVE DATA ACCESS DENIED. CHECK YOUR API PLAN.");
                return;
            }

            if (responseCode < 200 || responseCode >= 300) {
                notifyError(callbacks,
                        "TWELVE DATA HTTP ERROR " + responseCode
                                + (apiMessage.isEmpty()
                                ? "" : ": " + apiMessage));
                return;
            }

            if ("error".equalsIgnoreCase(status)
                    || (root.has("code") && !root.has("values"))) {
                notifyError(callbacks,
                        "TWELVE DATA ERROR: "
                                + (apiMessage.isEmpty()
                                ? "REQUEST FAILED" : apiMessage));
                return;
            }

            List<Candle> candles = parseCandles(root);

            if (candles.isEmpty()) {
                notifyError(callbacks,
                        "TWELVE DATA RETURNED NO VALID CANDLES.");
                return;
            }

            if (stopped) return;

            cache.put(cacheKey, new CacheEntry(
                    candles, System.currentTimeMillis()));

            deliverCandles(candles, callbacks);

        } catch (Exception exception) {
            if (!stopped) {
                notifyError(callbacks,
                        "CONNECTION FAILED. CHECK INTERNET AND TRY AGAIN.");
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }

            synchronized (inFlight) {
                inFlight.remove(cacheKey, callbacks);
            }
        }
    }

    private List<MarketDataManager.MarketDataCallback>
    singletonCallback(
            MarketDataManager.MarketDataCallback callback
    ) {
        List<MarketDataManager.MarketDataCallback> result =
                new ArrayList<>(1);
        result.add(callback);
        return result;
    }

    private void notifyError(
            List<MarketDataManager.MarketDataCallback> callbacks,
            String message
    ) {
        if (stopped || callbacks == null) return;

        for (MarketDataManager.MarketDataCallback callback : callbacks) {
            safeError(callback, message);
        }
    }

    private void safeError(
            MarketDataManager.MarketDataCallback callback,
            String message
    ) {
        if (callback == null || stopped) return;

        try {
            callback.onError(message);
        } catch (RuntimeException ignored) {
            // One callback must not interrupt other listeners.
        }
    }

    private void deliverCandles(
            List<Candle> candles,
            List<MarketDataManager.MarketDataCallback> callbacks
    ) {
        if (candles == null || candles.isEmpty()
                || callbacks == null || stopped) {
            return;
        }

        List<Candle> safeCopy = new ArrayList<>(candles);
        Candle latest = safeCopy.get(safeCopy.size() - 1);

        if (!isValidCandle(latest)) {
            notifyError(callbacks, "INVALID CANDLE DATA.");
            return;
        }

        for (MarketDataManager.MarketDataCallback callback : callbacks) {
            if (stopped) return;
            if (callback == null) continue;

            try {
                callback.onCandlesReceived(new ArrayList<>(safeCopy));
            } catch (RuntimeException ignored) {
                // Continue delivering to other listeners.
            }

            try {
                callback.onPriceReceived(latest.getClose());
            } catch (RuntimeException ignored) {
                // Price notification is independent of candle delivery.
            }
        }
    }

    private String readResponse(InputStream stream) throws Exception {
        if (stream == null) return "";

        StringBuilder response = new StringBuilder();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                response.append(line);
            }
        }

        return response.toString();
    }

    private List<Candle> parseCandles(JSONObject root) {
        JSONArray values = root.optJSONArray("values");
        if (values == null) return new ArrayList<>();

        Map<Long, Candle> byTimestamp = new LinkedHashMap<>();

        for (int i = 0; i < values.length(); i++) {
            JSONObject item = values.optJSONObject(i);
            if (item == null) continue;

            double open = parseDouble(item.optString("open"));
            double high = parseDouble(item.optString("high"));
            double low = parseDouble(item.optString("low"));
            double close = parseDouble(item.optString("close"));

            if (!isValidNumber(open) || !isValidNumber(high)
                    || !isValidNumber(low) || !isValidNumber(close)
                    || open <= 0.0 || high <= 0.0 || low <= 0.0 || close <= 0.0
                    || high < Math.max(open, close)
                    || low > Math.min(open, close)
                    || high < low) {
                continue;
            }

            long timestamp = parseTimestamp(
                    item.optString("datetime"));

            if (timestamp <= 0L) continue;

            double volume = parseDouble(
                    item.optString("volume", "0"));

            if (!isValidNumber(volume) || volume < 0.0) {
                volume = 0.0;
            }

            byTimestamp.put(timestamp, new Candle(
                    timestamp, open, high, low, close, volume));
        }

        List<Candle> candles =
                new ArrayList<>(byTimestamp.values());

        Collections.sort(candles,
                Comparator.comparingLong(Candle::getTimestamp));

        return candles;
    }

    private double parseDouble(String value) {
        try {
            if (value == null || value.trim().isEmpty()) {
                return Double.NaN;
            }

            return Double.parseDouble(value.trim());

        } catch (Exception exception) {
            return Double.NaN;
        }
    }

    private long parseTimestamp(String datetime) {
        if (datetime == null || datetime.trim().isEmpty()) {
            return 0L;
        }

        String value = datetime.trim();
        SimpleDateFormat[] formats = DATE_FORMATS.get();

        for (SimpleDateFormat format : formats) {
            ParsePosition position = new ParsePosition(0);
            Date parsed = format.parse(value, position);

            if (parsed != null
                    && position.getIndex() == value.length()) {
                return parsed.getTime();
            }
        }

        return 0L;
    }

    private boolean isValidCandle(Candle candle) {
        return candle != null
                && candle.getTimestamp() > 0L
                && isValidNumber(candle.getOpen())
                && isValidNumber(candle.getHigh())
                && isValidNumber(candle.getLow())
                && isValidNumber(candle.getClose())
                && candle.getOpen() > 0.0
                && candle.getHigh() > 0.0
                && candle.getLow() > 0.0
                && candle.getClose() > 0.0
                && candle.getHigh()
                    >= Math.max(candle.getOpen(), candle.getClose())
                && candle.getLow()
                    <= Math.min(candle.getOpen(), candle.getClose())
                && candle.getHigh() >= candle.getLow();
    }

    private boolean isValidNumber(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value);
    }

    private String normalizeSymbol(String symbol) {
        if (symbol == null) return null;

        String normalized = symbol.trim()
                .toUpperCase(Locale.US)
                .replace('_', '/');

        switch (normalized) {
            case "EUR/USD":
            case "GBP/USD":
            case "USD/JPY":
            case "NZD/USD":
            case "AUD/USD":
            case "USD/CAD":
            case "USD/CHF":
            case "EUR/GBP":
            case "XAU/USD":
                return normalized;

            default:
                return null;
        }
    }

    private String convertTimeframe(String timeframe) {
        if (timeframe == null) return null;

        switch (timeframe.trim().toUpperCase(Locale.US)) {
            case "5M":
                return "5min";
            case "15M":
                return "15min";
            case "30M":
                return "30min";
            case "1H":
                return "1h";
            case "4H":
                return "4h";
            case "1D":
                return "1day";
            default:
                return null;
        }
    }

    @Override
    public void stop() {
        synchronized (inFlight) {
            stopped = true;
            inFlight.clear();
        }

        synchronized (quoteInFlight) {
            quoteInFlight.clear();
        }

        networkExecutor.shutdownNow();

        cache.clear();
        quoteCache.clear();
    }
}
