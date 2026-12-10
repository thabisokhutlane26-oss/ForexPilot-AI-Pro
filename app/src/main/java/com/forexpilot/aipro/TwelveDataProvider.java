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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

public class TwelveDataProvider
        implements MarketDataProvider, MarketQuoteProvider {

    private static final String BASE_URL =
            "https://api.twelvedata.com/time_series";

    private static final String QUOTE_URL =
            "https://api.twelvedata.com/quote";

    private static final long CACHE_DURATION_MS = 15L * 60L * 1000L;
    private static final long MIN_REQUEST_INTERVAL_MS = 8_000L;
    private static final long COOLDOWN_DURATION_MS = 15L * 60L * 1000L;

    private static final int CONNECTION_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 15_000;
    private static final int OUTPUT_SIZE = 200;

    private final Object queueLock = new Object();

    private volatile boolean stopped = false;

    private final String apiKey;

    private final ExecutorService requestExecutor =
            Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(
                        runnable, "TwelveData-SingleQueue");
                thread.setDaemon(true);
                return thread;
            });

    private final ConcurrentHashMap<String, CacheEntry> cache =
            new ConcurrentHashMap<>();

    private final Map<String, List<MarketDataManager.MarketDataCallback>>
            inFlight = new HashMap<>();

    private final ConcurrentHashMap<String, QuoteCacheEntry>
            quoteCache = new ConcurrentHashMap<>();

    private final Map<String, List<MarketQuoteProvider.QuoteCallback>>
            quoteInFlight = new HashMap<>();

    private long lastNetworkRequestAtMs = 0L;
    private long cooldownUntilMs = 0L;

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

        boolean isFresh(long nowMs) {
            return nowMs >= savedAt
                    && (nowMs - savedAt) < CACHE_DURATION_MS
                    && !candles.isEmpty();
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

        boolean isFresh(long nowMs) {
            return nowMs >= savedAt
                    && (nowMs - savedAt) < CACHE_DURATION_MS;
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

        if (stopped || requestExecutor.isShutdown()) {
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
        final List<MarketDataManager.MarketDataCallback> callbacks;

        synchronized (queueLock) {
            if (stopped || requestExecutor.isShutdown()) {
                safeError(callback, "MARKET DATA PROVIDER STOPPED.");
                return;
            }

            long now = System.currentTimeMillis();
            CacheEntry cached = cache.get(cacheKey);

            if (cached != null && cached.isFresh(now)) {
                deliverCandles(
                        cached.candles,
                        singletonCallback(callback)
                );
                return;
            }

            if (isCoolingDownLocked(now)) {
                String cooldownMsg = buildCooldownMessage(now);
                if (cached != null && !cached.candles.isEmpty()) {
                    deliverCandles(
                            cached.candles,
                            singletonCallback(callback)
                    );
                } else {
                    safeError(callback, cooldownMsg);
                }
                return;
            }

            List<MarketDataManager.MarketDataCallback> existing =
                    inFlight.get(cacheKey);

            if (existing != null) {
                existing.add(callback);
                return;
            }

            callbacks = new ArrayList<>();
            callbacks.add(callback);
            inFlight.put(cacheKey, callbacks);
        }

        try {
            requestExecutor.execute(() ->
                    fetchCandles(
                            cacheKey,
                            normalizedSymbol,
                            interval,
                            callbacks
                    )
            );
        } catch (RejectedExecutionException exception) {
            List<MarketDataManager.MarketDataCallback> removed;
            synchronized (queueLock) {
                removed = removeInFlightCandlesLocked(cacheKey, callbacks);
            }

            notifyError(
                    removed,
                    stopped || requestExecutor.isShutdown()
                            ? "MARKET DATA PROVIDER STOPPED."
                            : "MARKET DATA QUEUE IS BUSY. PLEASE TRY AGAIN."
            );
        }
    }

    @Override
    public void requestQuote(
            String symbol,
            MarketQuoteProvider.QuoteCallback callback
    ) {
        if (callback == null) return;

        if (stopped || requestExecutor.isShutdown()) {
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

        final List<MarketQuoteProvider.QuoteCallback> callbacks;

        synchronized (queueLock) {
            if (stopped || requestExecutor.isShutdown()) {
                safeQuoteError(normalizedSymbol, callback,
                        "MARKET DATA PROVIDER STOPPED.");
                return;
            }

            long now = System.currentTimeMillis();
            QuoteCacheEntry cached = quoteCache.get(normalizedSymbol);

            if (cached != null && cached.isFresh(now)) {
                safeQuoteReceived(
                        normalizedSymbol,
                        cached.price,
                        cached.percentChange,
                        cached.quoteTimestamp,
                        callback
                );
                return;
            }

            if (isCoolingDownLocked(now)) {
                String cooldownMsg = buildCooldownMessage(now);
                if (cached != null) {
                    safeQuoteReceived(
                            normalizedSymbol,
                            cached.price,
                            cached.percentChange,
                            cached.quoteTimestamp,
                            callback
                    );
                } else {
                    safeQuoteError(normalizedSymbol, callback, cooldownMsg);
                }
                return;
            }

            List<MarketQuoteProvider.QuoteCallback> existing =
                    quoteInFlight.get(normalizedSymbol);

            if (existing != null) {
                existing.add(callback);
                return;
            }

            callbacks = new ArrayList<>();
            callbacks.add(callback);
            quoteInFlight.put(normalizedSymbol, callbacks);
        }

        try {
            requestExecutor.execute(() ->
                    fetchQuote(normalizedSymbol, callbacks)
            );
        } catch (RejectedExecutionException exception) {
            List<MarketQuoteProvider.QuoteCallback> removed;
            synchronized (queueLock) {
                removed = removeInFlightQuotesLocked(
                        normalizedSymbol, callbacks);
            }

            notifyQuoteError(
                    normalizedSymbol,
                    removed,
                    stopped || requestExecutor.isShutdown()
                            ? "MARKET DATA PROVIDER STOPPED."
                            : "QUOTE REQUEST QUEUE IS BUSY."
            );
        }
    }

    private void fetchQuote(
            String symbol,
            List<MarketQuoteProvider.QuoteCallback> callbacks
    ) {
        HttpURLConnection connection = null;

        try {
            if (stopped || Thread.currentThread().isInterrupted()) {
                failInFlightQuotes(symbol, callbacks,
                        "MARKET DATA PROVIDER STOPPED.");
                return;
            }

            long nowBeforeSpacing = System.currentTimeMillis();
            synchronized (queueLock) {
                if (stopped) {
                    failInFlightQuotesLocked(symbol, callbacks,
                            "MARKET DATA PROVIDER STOPPED.");
                    return;
                }
                if (isCoolingDownLocked(nowBeforeSpacing)) {
                    resolveQuoteFallbackOrErrorLocked(
                            symbol,
                            callbacks,
                            buildCooldownMessage(nowBeforeSpacing)
                    );
                    return;
                }
            }

            enforceGlobalSpacing();

            if (stopped || Thread.currentThread().isInterrupted()) {
                failInFlightQuotes(symbol, callbacks,
                        "MARKET DATA PROVIDER STOPPED.");
                return;
            }

            long nowAfterSpacing = System.currentTimeMillis();
            synchronized (queueLock) {
                if (stopped) {
                    failInFlightQuotesLocked(symbol, callbacks,
                            "MARKET DATA PROVIDER STOPPED.");
                    return;
                }
                if (isCoolingDownLocked(nowAfterSpacing)) {
                    resolveQuoteFallbackOrErrorLocked(
                            symbol,
                            callbacks,
                            buildCooldownMessage(nowAfterSpacing)
                    );
                    return;
                }
            }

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

            if (stopped) {
                failInFlightQuotes(symbol, callbacks,
                        "MARKET DATA PROVIDER STOPPED.");
                return;
            }

            if (responseCode == 429) {
                String cooldownMsg = activateSharedCooldownAndMessage();
                synchronized (queueLock) {
                    resolveQuoteFallbackOrErrorLocked(
                            symbol, callbacks, cooldownMsg);
                }
                return;
            }

            JSONObject root;

            try {
                root = new JSONObject(responseText);
            } catch (Exception exception) {
                synchronized (queueLock) {
                    resolveQuoteFallbackOrErrorLocked(
                            symbol,
                            callbacks,
                            "INVALID QUOTE RESPONSE."
                    );
                }
                return;
            }

            String apiMessage = root.optString(
                    "message",
                    root.optString("code", "")
            );

            if (responseCode == 401) {
                synchronized (queueLock) {
                    resolveQuoteFallbackOrErrorLocked(
                            symbol,
                            callbacks,
                            "TWELVE DATA API KEY IS INVALID."
                    );
                }
                return;
            }

            if (responseCode == 403) {
                synchronized (queueLock) {
                    resolveQuoteFallbackOrErrorLocked(
                            symbol,
                            callbacks,
                            "TWELVE DATA ACCESS DENIED. CHECK YOUR API PLAN."
                    );
                }
                return;
            }

            if (responseCode < 200 || responseCode >= 300) {
                synchronized (queueLock) {
                    resolveQuoteFallbackOrErrorLocked(
                            symbol,
                            callbacks,
                            "QUOTE HTTP ERROR " + responseCode
                                    + (apiMessage.isEmpty()
                                    ? "" : ": " + apiMessage)
                    );
                }
                return;
            }

            if ("error".equalsIgnoreCase(
                    root.optString("status", ""))
                    || (root.has("code") && !root.has("close"))) {

                synchronized (queueLock) {
                    resolveQuoteFallbackOrErrorLocked(
                            symbol,
                            callbacks,
                            "QUOTE ERROR: "
                                    + (apiMessage.isEmpty()
                                    ? "REQUEST FAILED" : apiMessage)
                    );
                }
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
                synchronized (queueLock) {
                    resolveQuoteFallbackOrErrorLocked(
                            symbol,
                            callbacks,
                            "INVALID LIVE PRICE RECEIVED."
                    );
                }
                return;
            }

            if (!isValidNumber(percentChange)) {
                double previousClose = parseDouble(
                        root.optString("previous_close", "")
                );
                if (isValidNumber(previousClose) && previousClose > 0.0) {
                    percentChange =
                            ((price - previousClose) / previousClose) * 100.0;
                } else {
                    percentChange = Double.NaN;
                }
            }

            long quoteTimestamp = parseQuoteTimestamp(root);

            if (quoteTimestamp <= 0L) {
                quoteTimestamp = System.currentTimeMillis();
            }

            long savedAt = System.currentTimeMillis();

            List<MarketQuoteProvider.QuoteCallback> targets;
            synchronized (queueLock) {
                quoteCache.put(
                        symbol,
                        new QuoteCacheEntry(
                                price,
                                percentChange,
                                quoteTimestamp,
                                savedAt
                        )
                );
                targets = removeInFlightQuotesLocked(symbol, callbacks);
            }

            notifyQuoteReceived(
                    symbol,
                    price,
                    percentChange,
                    quoteTimestamp,
                    targets
            );

        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            failInFlightQuotes(symbol, callbacks,
                    "MARKET DATA PROVIDER STOPPED.");
        } catch (Exception exception) {
            if (!stopped) {
                synchronized (queueLock) {
                    resolveQuoteFallbackOrErrorLocked(
                            symbol,
                            callbacks,
                            "QUOTE CONNECTION FAILED. CHECK INTERNET."
                    );
                }
            } else {
                failInFlightQuotes(symbol, callbacks,
                        "MARKET DATA PROVIDER STOPPED.");
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }

            synchronized (queueLock) {
                removeInFlightQuotesLocked(symbol, callbacks);
            }
        }
    }

    private void fetchCandles(
            String cacheKey,
            String symbol,
            String interval,
            List<MarketDataManager.MarketDataCallback> callbacks
    ) {
        HttpURLConnection connection = null;

        try {
            if (stopped || Thread.currentThread().isInterrupted()) {
                failInFlightCandles(cacheKey, callbacks,
                        "MARKET DATA PROVIDER STOPPED.");
                return;
            }

            long nowBeforeSpacing = System.currentTimeMillis();
            synchronized (queueLock) {
                if (stopped) {
                    failInFlightCandlesLocked(cacheKey, callbacks,
                            "MARKET DATA PROVIDER STOPPED.");
                    return;
                }
                if (isCoolingDownLocked(nowBeforeSpacing)) {
                    resolveCandleFallbackOrErrorLocked(
                            cacheKey,
                            callbacks,
                            buildCooldownMessage(nowBeforeSpacing)
                    );
                    return;
                }
            }

            enforceGlobalSpacing();

            if (stopped || Thread.currentThread().isInterrupted()) {
                failInFlightCandles(cacheKey, callbacks,
                        "MARKET DATA PROVIDER STOPPED.");
                return;
            }

            long nowAfterSpacing = System.currentTimeMillis();
            synchronized (queueLock) {
                if (stopped) {
                    failInFlightCandlesLocked(cacheKey, callbacks,
                            "MARKET DATA PROVIDER STOPPED.");
                    return;
                }
                if (isCoolingDownLocked(nowAfterSpacing)) {
                    resolveCandleFallbackOrErrorLocked(
                            cacheKey,
                            callbacks,
                            buildCooldownMessage(nowAfterSpacing)
                    );
                    return;
                }
            }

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

            if (stopped) {
                failInFlightCandles(cacheKey, callbacks,
                        "MARKET DATA PROVIDER STOPPED.");
                return;
            }

            if (responseCode == 429) {
                String cooldownMsg = activateSharedCooldownAndMessage();
                synchronized (queueLock) {
                    resolveCandleFallbackOrErrorLocked(
                            cacheKey, callbacks, cooldownMsg);
                }
                return;
            }

            JSONObject root;

            try {
                root = new JSONObject(responseText);
            } catch (Exception exception) {
                synchronized (queueLock) {
                    resolveCandleFallbackOrErrorLocked(
                            cacheKey,
                            callbacks,
                            "INVALID RESPONSE FROM TWELVE DATA (HTTP "
                                    + responseCode + ")."
                    );
                }
                return;
            }

            String status = root.optString("status", "");
            String apiMessage = root.optString(
                    "message",
                    root.optString("code", "")
            );

            if (responseCode == 401) {
                synchronized (queueLock) {
                    resolveCandleFallbackOrErrorLocked(
                            cacheKey,
                            callbacks,
                            "TWELVE DATA API KEY IS INVALID. CHECK YOUR API KEY."
                    );
                }
                return;
            }

            if (responseCode == 403) {
                synchronized (queueLock) {
                    resolveCandleFallbackOrErrorLocked(
                            cacheKey,
                            callbacks,
                            "TWELVE DATA ACCESS DENIED. CHECK YOUR API PLAN."
                    );
                }
                return;
            }

            if (responseCode < 200 || responseCode >= 300) {
                synchronized (queueLock) {
                    resolveCandleFallbackOrErrorLocked(
                            cacheKey,
                            callbacks,
                            "TWELVE DATA HTTP ERROR " + responseCode
                                    + (apiMessage.isEmpty()
                                    ? "" : ": " + apiMessage)
                    );
                }
                return;
            }

            if ("error".equalsIgnoreCase(status)
                    || (root.has("code") && !root.has("values"))) {
                synchronized (queueLock) {
                    resolveCandleFallbackOrErrorLocked(
                            cacheKey,
                            callbacks,
                            "TWELVE DATA ERROR: "
                                    + (apiMessage.isEmpty()
                                    ? "REQUEST FAILED" : apiMessage)
                    );
                }
                return;
            }

            List<Candle> candles = parseCandles(root);

            if (candles.isEmpty()) {
                synchronized (queueLock) {
                    resolveCandleFallbackOrErrorLocked(
                            cacheKey,
                            callbacks,
                            "TWELVE DATA RETURNED NO VALID CANDLES."
                    );
                }
                return;
            }

            List<MarketDataManager.MarketDataCallback> targets;
            synchronized (queueLock) {
                if (stopped) {
                    failInFlightCandlesLocked(cacheKey, callbacks,
                            "MARKET DATA PROVIDER STOPPED.");
                    return;
                }
                cache.put(cacheKey, new CacheEntry(
                        candles, System.currentTimeMillis()));
                targets = removeInFlightCandlesLocked(cacheKey, callbacks);
            }

            deliverCandles(candles, targets);

        } catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            failInFlightCandles(cacheKey, callbacks,
                    "MARKET DATA PROVIDER STOPPED.");
        } catch (Exception exception) {
            if (!stopped) {
                synchronized (queueLock) {
                    resolveCandleFallbackOrErrorLocked(
                            cacheKey,
                            callbacks,
                            "CONNECTION FAILED. CHECK INTERNET AND TRY AGAIN."
                    );
                }
            } else {
                failInFlightCandles(cacheKey, callbacks,
                        "MARKET DATA PROVIDER STOPPED.");
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }

            synchronized (queueLock) {
                removeInFlightCandlesLocked(cacheKey, callbacks);
            }
        }
    }

    private void enforceGlobalSpacing() throws InterruptedException {
        long sleepMs = 0L;
        synchronized (queueLock) {
            long now = System.currentTimeMillis();
            if (lastNetworkRequestAtMs > 0L) {
                long elapsed = now - lastNetworkRequestAtMs;
                if (elapsed < MIN_REQUEST_INTERVAL_MS) {
                    sleepMs = MIN_REQUEST_INTERVAL_MS - elapsed;
                }
            }
        }

        if (sleepMs > 0L) {
            Thread.sleep(sleepMs);
        }

        synchronized (queueLock) {
            lastNetworkRequestAtMs = System.currentTimeMillis();
        }
    }

    private String activateSharedCooldownAndMessage() {
        long remainingMs;
        synchronized (queueLock) {
            long now = System.currentTimeMillis();
            long targetEnd = now + COOLDOWN_DURATION_MS;
            if (targetEnd > cooldownUntilMs) {
                cooldownUntilMs = targetEnd;
            }
            remainingMs = Math.max(0L, cooldownUntilMs - now);
        }
        return "TWELVE DATA RATE LIMIT REACHED (HTTP 429). COOLDOWN ACTIVE FOR "
                + formatDuration(remainingMs) + " REMAINING.";
    }

    private boolean isCoolingDownLocked(long nowMs) {
        return cooldownUntilMs > 0L && nowMs < cooldownUntilMs;
    }

    private String buildCooldownMessage(long nowMs) {
        long remainingMs = Math.max(0L, cooldownUntilMs - nowMs);
        return "TWELVE DATA RATE LIMIT COOLDOWN ACTIVE ("
                + formatDuration(remainingMs) + " REMAINING).";
    }

    private static String formatDuration(long durationMs) {
        long totalSeconds = Math.max(1L, (durationMs + 999L) / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        if (minutes > 0L) {
            return minutes + "M " + seconds + "S";
        }
        return seconds + "S";
    }

    private void resolveQuoteFallbackOrErrorLocked(
            String symbol,
            List<MarketQuoteProvider.QuoteCallback> callbacks,
            String errorMessage
    ) {
        List<MarketQuoteProvider.QuoteCallback> targets =
                removeInFlightQuotesLocked(symbol, callbacks);
        QuoteCacheEntry cached = quoteCache.get(symbol);

        if (cached != null) {
            for (MarketQuoteProvider.QuoteCallback callback : targets) {
                safeQuoteReceived(
                        symbol,
                        cached.price,
                        cached.percentChange,
                        cached.quoteTimestamp,
                        callback
                );
            }
        } else {
            notifyQuoteError(symbol, targets, errorMessage);
        }
    }

    private void resolveCandleFallbackOrErrorLocked(
            String cacheKey,
            List<MarketDataManager.MarketDataCallback> callbacks,
            String errorMessage
    ) {
        List<MarketDataManager.MarketDataCallback> targets =
                removeInFlightCandlesLocked(cacheKey, callbacks);
        CacheEntry cached = cache.get(cacheKey);

        if (cached != null && !cached.candles.isEmpty()) {
            deliverCandles(cached.candles, targets);
        } else {
            notifyError(targets, errorMessage);
        }
    }

    private void failInFlightQuotes(
            String symbol,
            List<MarketQuoteProvider.QuoteCallback> callbacks,
            String message
    ) {
        List<MarketQuoteProvider.QuoteCallback> targets;
        synchronized (queueLock) {
            targets = removeInFlightQuotesLocked(symbol, callbacks);
        }
        notifyQuoteError(symbol, targets, message);
    }

    private void failInFlightQuotesLocked(
            String symbol,
            List<MarketQuoteProvider.QuoteCallback> callbacks,
            String message
    ) {
        List<MarketQuoteProvider.QuoteCallback> targets =
                removeInFlightQuotesLocked(symbol, callbacks);
        notifyQuoteError(symbol, targets, message);
    }

    private void failInFlightCandles(
            String cacheKey,
            List<MarketDataManager.MarketDataCallback> callbacks,
            String message
    ) {
        List<MarketDataManager.MarketDataCallback> targets;
        synchronized (queueLock) {
            targets = removeInFlightCandlesLocked(cacheKey, callbacks);
        }
        notifyError(targets, message);
    }

    private void failInFlightCandlesLocked(
            String cacheKey,
            List<MarketDataManager.MarketDataCallback> callbacks,
            String message
    ) {
        List<MarketDataManager.MarketDataCallback> targets =
                removeInFlightCandlesLocked(cacheKey, callbacks);
        notifyError(targets, message);
    }

    private List<MarketQuoteProvider.QuoteCallback> removeInFlightQuotesLocked(
            String symbol,
            List<MarketQuoteProvider.QuoteCallback> expectedList
    ) {
        List<MarketQuoteProvider.QuoteCallback> active =
                quoteInFlight.get(symbol);
        if (active == null) {
            return expectedList != null
                    ? new ArrayList<>(expectedList)
                    : Collections.emptyList();
        }
        if (expectedList == null || active == expectedList) {
            quoteInFlight.remove(symbol);
            return new ArrayList<>(active);
        }
        active.removeAll(expectedList);
        if (active.isEmpty()) {
            quoteInFlight.remove(symbol);
        }
        return new ArrayList<>(expectedList);
    }

    private List<MarketDataManager.MarketDataCallback> removeInFlightCandlesLocked(
            String cacheKey,
            List<MarketDataManager.MarketDataCallback> expectedList
    ) {
        List<MarketDataManager.MarketDataCallback> active =
                inFlight.get(cacheKey);
        if (active == null) {
            return expectedList != null
                    ? new ArrayList<>(expectedList)
                    : Collections.emptyList();
        }
        if (expectedList == null || active == expectedList) {
            inFlight.remove(cacheKey);
            return new ArrayList<>(active);
        }
        active.removeAll(expectedList);
        if (active.isEmpty()) {
            inFlight.remove(cacheKey);
        }
        return new ArrayList<>(expectedList);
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

    private void notifyShutdownQuoteError(
            String symbol,
            MarketQuoteProvider.QuoteCallback callback,
            String message
    ) {
        if (callback == null) return;

        try {
            callback.onQuoteError(symbol, message);
        } catch (RuntimeException ignored) {
            // Keep other shutdown listeners independent.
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

    private void notifyShutdownCandleError(
            MarketDataManager.MarketDataCallback callback,
            String message
    ) {
        if (callback == null) return;

        try {
            callback.onError(message);
        } catch (RuntimeException ignored) {
            // One callback must not interrupt other shutdown listeners.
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
        List<MarketDataManager.MarketDataCallback> pendingCandles =
                new ArrayList<>();
        Map<String, List<MarketQuoteProvider.QuoteCallback>> pendingQuotes =
                new LinkedHashMap<>();

        synchronized (queueLock) {
            stopped = true;
            cooldownUntilMs = 0L;

            for (List<MarketDataManager.MarketDataCallback> list
                    : inFlight.values()) {
                if (list != null) {
                    for (MarketDataManager.MarketDataCallback cb : list) {
                        if (cb != null && !pendingCandles.contains(cb)) {
                            pendingCandles.add(cb);
                        }
                    }
                }
            }
            inFlight.clear();

            for (Map.Entry<String, List<MarketQuoteProvider.QuoteCallback>> entry
                    : quoteInFlight.entrySet()) {
                String symbol = entry.getKey();
                List<MarketQuoteProvider.QuoteCallback> list = entry.getValue();
                if (list != null && !list.isEmpty()) {
                    List<MarketQuoteProvider.QuoteCallback> uniqueList =
                            pendingQuotes.computeIfAbsent(
                                    symbol, k -> new ArrayList<>());
                    for (MarketQuoteProvider.QuoteCallback cb : list) {
                        if (cb != null && !uniqueList.contains(cb)) {
                            uniqueList.add(cb);
                        }
                    }
                }
            }
            quoteInFlight.clear();
        }

        requestExecutor.shutdownNow();
        try {
            requestExecutor.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }

        cache.clear();
        quoteCache.clear();

        final String stopMessage = "MARKET DATA PROVIDER STOPPED.";

        for (MarketDataManager.MarketDataCallback callback : pendingCandles) {
            notifyShutdownCandleError(callback, stopMessage);
        }

        for (Map.Entry<String, List<MarketQuoteProvider.QuoteCallback>> entry
                : pendingQuotes.entrySet()) {
            String symbol = entry.getKey();
            for (MarketQuoteProvider.QuoteCallback callback : entry.getValue()) {
                notifyShutdownQuoteError(symbol, callback, stopMessage);
            }
        }
    }
}
