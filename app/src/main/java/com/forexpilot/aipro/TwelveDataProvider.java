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
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class TwelveDataProvider
        implements MarketDataProvider, MarketQuoteProvider {

    private static final String BASE_URL =
            "https://api.twelvedata.com/time_series";

    private static final String QUOTE_URL =
            "https://api.twelvedata.com/quote";

    private static final long QUOTE_CACHE_DURATION_MS =
            60L * 1000L;

    private static final long MIN_REQUEST_INTERVAL_MS =
            8_000L;

    private static final long COOLDOWN_DURATION_MS =
            15L * 60L * 1000L;

    private static final int CONNECTION_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 15_000;
    private static final int OUTPUT_SIZE = 200;

    /*
     * Lock order:
     *
     * 1. deliveryLock
     * 2. queueLock
     *
     * Normal request registration uses queueLock only.
     * Callback completion and stop() use deliveryLock first.
     *
     * Callbacks are never invoked while queueLock is held.
     */
    private final Object queueLock = new Object();
    private final Object deliveryLock = new Object();

    private volatile boolean stopped = false;

    private final String apiKey;

    private final ExecutorService requestExecutor =
            Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(
                        runnable,
                        "TwelveData-SingleQueue"
                );
                thread.setDaemon(true);
                return thread;
            });

    private volatile HttpURLConnection activeConnection;

    private long lastNetworkRequestAtMs = 0L;
    private long cooldownUntilMs = 0L;

    /*
     * All cache and in-flight collections are protected by queueLock.
     * This avoids mixing synchronized maps with ordinary maps.
     */
    private final Map<String, CacheEntry> cache =
            new HashMap<>();

    private final Map<String, QuoteCacheEntry> quoteCache =
            new HashMap<>();

    private final Map<String, List<CandleSubscriber>> inFlight =
            new HashMap<>();

    private final Map<String, List<QuoteSubscriber>> quoteInFlight =
            new HashMap<>();

    /*
     * These sets contain every accepted request that has not yet
     * received a terminal callback.
     *
     * IdentityHashMap is intentional: two requests may use the same
     * callback object but must still complete independently.
     */
    private final Set<CandleSubscriber> pendingCandleSubscribers =
            Collections.newSetFromMap(
                    new IdentityHashMap<CandleSubscriber, Boolean>()
            );

    private final Set<QuoteSubscriber> pendingQuoteSubscribers =
            Collections.newSetFromMap(
                    new IdentityHashMap<QuoteSubscriber, Boolean>()
            );

    private static class CacheEntry {
        final List<Candle> candles;
        final long savedAt;

        CacheEntry(List<Candle> candles, long savedAt) {
            this.candles = new ArrayList<>(candles);
            this.savedAt = savedAt;
        }

        boolean isFresh(long nowMs, long durationMs) {
            return nowMs >= savedAt
                    && nowMs - savedAt < durationMs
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
                    && nowMs - savedAt < QUOTE_CACHE_DURATION_MS;
        }
    }

    private static class CandleSubscriber {
        final MarketDataManager.MarketDataCallback callback;
        boolean completed = false;

        CandleSubscriber(
                MarketDataManager.MarketDataCallback callback
        ) {
            this.callback = callback;
        }
    }

    private static class QuoteSubscriber {
        final String symbol;
        final MarketQuoteProvider.QuoteCallback callback;
        boolean completed = false;

        QuoteSubscriber(
                String symbol,
                MarketQuoteProvider.QuoteCallback callback
        ) {
            this.symbol = symbol;
            this.callback = callback;
        }
    }

    public TwelveDataProvider(String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    /*
     * Candle cache lifetimes follow the requested timeframe.
     * Short intervals refresh sooner; higher intervals need fewer
     * network requests because their candles change less frequently.
     */
    private static long candleCacheDurationMs(String interval) {
        if (interval == null) {
            return 60L * 1000L;
        }

        switch (interval) {
            case "5min":
                return 60L * 1000L;
            case "15min":
                return 3L * 60L * 1000L;
            case "30min":
                return 5L * 60L * 1000L;
            case "1h":
                return 10L * 60L * 1000L;
            case "4h":
                return 30L * 60L * 1000L;
            case "1day":
                return 60L * 60L * 1000L;
            default:
                return 60L * 1000L;
        }
    }

    // ---------------------------------------------------------
    // CANDLE REQUESTS
    // ---------------------------------------------------------

    @Override
    public void requestCandles(
            String symbol,
            String timeframe,
            MarketDataManager.MarketDataCallback callback
    ) {
        if (callback == null) {
            return;
        }

        if (stopped) {
            safeDirectCandleError(
                    callback,
                    "MARKET DATA PROVIDER STOPPED."
            );
            return;
        }

        final String normalizedSymbol = normalizeSymbol(symbol);
        final String interval = convertTimeframe(timeframe);

        if (normalizedSymbol == null || interval == null) {
            safeDirectCandleError(
                    callback,
                    "UNSUPPORTED SYMBOL OR TIMEFRAME."
            );
            return;
        }

        if (apiKey.isEmpty()) {
            safeDirectCandleError(
                    callback,
                    "API KEY NOT CONFIGURED. CHECK TWELVE DATA SETTINGS."
            );
            return;
        }

        final String cacheKey =
                normalizedSymbol + "|" + interval;

        final CandleSubscriber subscriber =
                new CandleSubscriber(callback);

        List<CandleSubscriber> groupToSchedule = null;
        List<Candle> immediateCandles = null;
        String immediateError = null;
        boolean providerStopped = false;

        synchronized (queueLock) {
            if (stopped) {
                providerStopped = true;
            } else {
                pendingCandleSubscribers.add(subscriber);

                long now = System.currentTimeMillis();
                CacheEntry cached = cache.get(cacheKey);

                if (cached != null
                        && cached.isFresh(
                                now,
                                candleCacheDurationMs(interval)
                        )) {
                    immediateCandles =
                            new ArrayList<>(cached.candles);

                } else if (isCoolingDownLocked(now)) {
                    if (cached != null
                            && !cached.candles.isEmpty()) {

                        immediateCandles =
                                new ArrayList<>(cached.candles);
                    } else {
                        immediateError =
                                buildCooldownMessageLocked(now);
                    }

                } else {
                    List<CandleSubscriber> existing =
                            inFlight.get(cacheKey);

                    if (existing != null) {
                        existing.add(subscriber);
                    } else {
                        groupToSchedule = new ArrayList<>();
                        groupToSchedule.add(subscriber);
                        inFlight.put(cacheKey, groupToSchedule);
                    }
                }
            }
        }

        if (providerStopped) {
            safeDirectCandleError(
                    callback,
                    "MARKET DATA PROVIDER STOPPED."
            );
            return;
        }

        if (immediateCandles != null) {
            completeCandleSuccess(
                    subscriber,
                    immediateCandles
            );
            return;
        }

        if (immediateError != null) {
            completeCandleError(
                    subscriber,
                    immediateError
            );
            return;
        }

        if (groupToSchedule != null) {
            final List<CandleSubscriber> exactGroup =
                    groupToSchedule;

            try {
                requestExecutor.execute(() ->
                        fetchCandles(
                                cacheKey,
                                normalizedSymbol,
                                interval,
                                exactGroup
                        )
                );

            } catch (RejectedExecutionException exception) {
                finishCandleGroupError(
                        cacheKey,
                        exactGroup,
                        stopped
                                ? "MARKET DATA PROVIDER STOPPED."
                                : "MARKET DATA QUEUE IS BUSY. PLEASE TRY AGAIN."
                );
            }
        }
    }

    // ---------------------------------------------------------
    // QUOTE REQUESTS
    // ---------------------------------------------------------

    @Override
    public void requestQuote(
            String symbol,
            MarketQuoteProvider.QuoteCallback callback
    ) {
        if (callback == null) {
            return;
        }

        if (stopped) {
            safeDirectQuoteError(
                    symbol,
                    callback,
                    "MARKET DATA PROVIDER STOPPED."
            );
            return;
        }

        final String normalizedSymbol = normalizeSymbol(symbol);

        if (normalizedSymbol == null) {
            safeDirectQuoteError(
                    symbol,
                    callback,
                    "UNSUPPORTED MARKET SYMBOL."
            );
            return;
        }

        if (apiKey.isEmpty()) {
            safeDirectQuoteError(
                    normalizedSymbol,
                    callback,
                    "API KEY NOT CONFIGURED."
            );
            return;
        }

        final QuoteSubscriber subscriber =
                new QuoteSubscriber(normalizedSymbol, callback);

        List<QuoteSubscriber> groupToSchedule = null;
        QuoteCacheEntry immediateQuote = null;
        String immediateError = null;
        boolean providerStopped = false;

        synchronized (queueLock) {
            if (stopped) {
                providerStopped = true;
            } else {
                pendingQuoteSubscribers.add(subscriber);

                long now = System.currentTimeMillis();
                QuoteCacheEntry cached =
                        quoteCache.get(normalizedSymbol);

                if (cached != null && cached.isFresh(now)) {
                    immediateQuote = cached;

                } else if (isCoolingDownLocked(now)) {
                    if (cached != null) {
                        immediateQuote = cached;
                    } else {
                        immediateError =
                                buildCooldownMessageLocked(now);
                    }

                } else {
                    List<QuoteSubscriber> existing =
                            quoteInFlight.get(normalizedSymbol);

                    if (existing != null) {
                        existing.add(subscriber);
                    } else {
                        groupToSchedule = new ArrayList<>();
                        groupToSchedule.add(subscriber);

                        quoteInFlight.put(
                                normalizedSymbol,
                                groupToSchedule
                        );
                    }
                }
            }
        }

        if (providerStopped) {
            safeDirectQuoteError(
                    normalizedSymbol,
                    callback,
                    "MARKET DATA PROVIDER STOPPED."
            );
            return;
        }

        if (immediateQuote != null) {
            completeQuoteSuccess(
                    subscriber,
                    immediateQuote.price,
                    immediateQuote.percentChange,
                    immediateQuote.quoteTimestamp
            );
            return;
        }

        if (immediateError != null) {
            completeQuoteError(
                    subscriber,
                    immediateError
            );
            return;
        }

        if (groupToSchedule != null) {
            final List<QuoteSubscriber> exactGroup =
                    groupToSchedule;

            try {
                requestExecutor.execute(() ->
                        fetchQuote(normalizedSymbol, exactGroup)
                );

            } catch (RejectedExecutionException exception) {
                finishQuoteGroupError(
                        normalizedSymbol,
                        exactGroup,
                        stopped
                                ? "MARKET DATA PROVIDER STOPPED."
                                : "QUOTE REQUEST QUEUE IS BUSY."
                );
            }
        }
    }

    // ---------------------------------------------------------
    // CANDLE NETWORK REQUEST
    // ---------------------------------------------------------

    private void fetchCandles(
            String cacheKey,
            String symbol,
            String interval,
            List<CandleSubscriber> group
    ) {
        HttpURLConnection connection = null;

        try {
            if (stopped || Thread.currentThread().isInterrupted()) {
                finishCandleGroupError(
                        cacheKey,
                        group,
                        "MARKET DATA PROVIDER STOPPED."
                );
                return;
            }

            String cooldownMessage =
                    getActiveCooldownMessage();

            if (cooldownMessage != null) {
                finishCandleGroupFallbackOrError(
                        cacheKey,
                        group,
                        cooldownMessage
                );
                return;
            }

            if (!waitForNetworkSlot()) {
                finishCandleGroupError(
                        cacheKey,
                        group,
                        "MARKET DATA PROVIDER STOPPED."
                );
                return;
            }

            if (stopped || Thread.currentThread().isInterrupted()) {
                finishCandleGroupError(
                        cacheKey,
                        group,
                        "MARKET DATA PROVIDER STOPPED."
                );
                return;
            }

            cooldownMessage = getActiveCooldownMessage();

            if (cooldownMessage != null) {
                finishCandleGroupFallbackOrError(
                        cacheKey,
                        group,
                        cooldownMessage
                );
                return;
            }

            String encodedSymbol =
                    URLEncoder.encode(symbol, "UTF-8");

            String encodedApiKey =
                    URLEncoder.encode(apiKey, "UTF-8");

            String requestUrl = BASE_URL
                    + "?symbol=" + encodedSymbol
                    + "&interval=" + interval
                    + "&outputsize=" + OUTPUT_SIZE
                    + "&order=asc"
                    + "&timezone=UTC"
                    + "&apikey=" + encodedApiKey;

            connection = (HttpURLConnection)
                    new URL(requestUrl).openConnection();

            activeConnection = connection;

            if (stopped) {
                finishCandleGroupError(
                        cacheKey,
                        group,
                        "MARKET DATA PROVIDER STOPPED."
                );
                return;
            }

            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECTION_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestProperty(
                    "Accept",
                    "application/json"
            );

            int responseCode = connection.getResponseCode();

            InputStream stream =
                    responseCode >= 200 && responseCode < 300
                            ? connection.getInputStream()
                            : connection.getErrorStream();

            String responseText = readResponse(stream);

            if (stopped) {
                finishCandleGroupError(
                        cacheKey,
                        group,
                        "MARKET DATA PROVIDER STOPPED."
                );
                return;
            }

            if (responseCode == 429) {
                String message = activateSharedCooldown();

                finishCandleGroupFallbackOrError(
                        cacheKey,
                        group,
                        message
                );
                return;
            }

            JSONObject root;

            try {
                root = new JSONObject(responseText);
            } catch (Exception exception) {
                finishCandleGroupFallbackOrError(
                        cacheKey,
                        group,
                        "INVALID RESPONSE FROM TWELVE DATA (HTTP "
                                + responseCode + ")."
                );
                return;
            }

            String status =
                    root.optString("status", "");

            String apiMessage =
                    root.optString(
                            "message",
                            root.optString("code", "")
                    );

            if (responseCode == 401) {
                finishCandleGroupFallbackOrError(
                        cacheKey,
                        group,
                        "TWELVE DATA API KEY IS INVALID. CHECK YOUR API KEY."
                );
                return;
            }

            if (responseCode == 403) {
                finishCandleGroupFallbackOrError(
                        cacheKey,
                        group,
                        "TWELVE DATA ACCESS DENIED. CHECK YOUR API PLAN."
                );
                return;
            }

            if (responseCode < 200 || responseCode >= 300) {
                finishCandleGroupFallbackOrError(
                        cacheKey,
                        group,
                        "TWELVE DATA HTTP ERROR " + responseCode
                                + (apiMessage.isEmpty()
                                ? "" : ": " + apiMessage)
                );
                return;
            }

            if ("error".equalsIgnoreCase(status)
                    || (root.has("code")
                    && !root.has("values"))) {

                finishCandleGroupFallbackOrError(
                        cacheKey,
                        group,
                        "TWELVE DATA ERROR: "
                                + (apiMessage.isEmpty()
                                ? "REQUEST FAILED" : apiMessage)
                );
                return;
            }

            List<Candle> candles = parseCandles(root);

            if (candles.isEmpty()) {
                finishCandleGroupFallbackOrError(
                        cacheKey,
                        group,
                        "TWELVE DATA RETURNED NO VALID CANDLES."
                );
                return;
            }

            finishCandleGroupSuccess(
                    cacheKey,
                    group,
                    candles
            );

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            finishCandleGroupError(
                    cacheKey,
                    group,
                    "MARKET DATA PROVIDER STOPPED."
            );

        } catch (Exception exception) {
            finishCandleGroupFallbackOrError(
                    cacheKey,
                    group,
                    stopped
                            ? "MARKET DATA PROVIDER STOPPED."
                            : "CONNECTION FAILED. CHECK INTERNET AND TRY AGAIN."
            );

        } finally {
            if (connection != null) {
                connection.disconnect();
            }

            if (activeConnection == connection) {
                activeConnection = null;
            }
        }
    }

    // ---------------------------------------------------------
    // QUOTE NETWORK REQUEST
    // ---------------------------------------------------------

    private void fetchQuote(
            String symbol,
            List<QuoteSubscriber> group
    ) {
        HttpURLConnection connection = null;

        try {
            if (stopped || Thread.currentThread().isInterrupted()) {
                finishQuoteGroupError(
                        symbol,
                        group,
                        "MARKET DATA PROVIDER STOPPED."
                );
                return;
            }

            String cooldownMessage =
                    getActiveCooldownMessage();

            if (cooldownMessage != null) {
                finishQuoteGroupFallbackOrError(
                        symbol,
                        group,
                        cooldownMessage
                );
                return;
            }

            if (!waitForNetworkSlot()) {
                finishQuoteGroupError(
                        symbol,
                        group,
                        "MARKET DATA PROVIDER STOPPED."
                );
                return;
            }

            if (stopped || Thread.currentThread().isInterrupted()) {
                finishQuoteGroupError(
                        symbol,
                        group,
                        "MARKET DATA PROVIDER STOPPED."
                );
                return;
            }

            cooldownMessage = getActiveCooldownMessage();

            if (cooldownMessage != null) {
                finishQuoteGroupFallbackOrError(
                        symbol,
                        group,
                        cooldownMessage
                );
                return;
            }

            String encodedSymbol =
                    URLEncoder.encode(symbol, "UTF-8");

            String encodedApiKey =
                    URLEncoder.encode(apiKey, "UTF-8");

            String requestUrl = QUOTE_URL
                    + "?symbol=" + encodedSymbol
                    + "&apikey=" + encodedApiKey;

            connection = (HttpURLConnection)
                    new URL(requestUrl).openConnection();

            activeConnection = connection;

            if (stopped) {
                finishQuoteGroupError(
                        symbol,
                        group,
                        "MARKET DATA PROVIDER STOPPED."
                );
                return;
            }

            connection.setRequestMethod("GET");
            connection.setConnectTimeout(CONNECTION_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestProperty(
                    "Accept",
                    "application/json"
            );

            int responseCode = connection.getResponseCode();

            InputStream stream =
                    responseCode >= 200 && responseCode < 300
                            ? connection.getInputStream()
                            : connection.getErrorStream();

            String responseText = readResponse(stream);

            if (stopped) {
                finishQuoteGroupError(
                        symbol,
                        group,
                        "MARKET DATA PROVIDER STOPPED."
                );
                return;
            }

            if (responseCode == 429) {
                String message = activateSharedCooldown();

                finishQuoteGroupFallbackOrError(
                        symbol,
                        group,
                        message
                );
                return;
            }

            JSONObject root;

            try {
                root = new JSONObject(responseText);
            } catch (Exception exception) {
                finishQuoteGroupFallbackOrError(
                        symbol,
                        group,
                        "INVALID QUOTE RESPONSE."
                );
                return;
            }

            String apiMessage =
                    root.optString(
                            "message",
                            root.optString("code", "")
                    );

            if (responseCode == 401) {
                finishQuoteGroupFallbackOrError(
                        symbol,
                        group,
                        "TWELVE DATA API KEY IS INVALID."
                );
                return;
            }

            if (responseCode == 403) {
                finishQuoteGroupFallbackOrError(
                        symbol,
                        group,
                        "TWELVE DATA ACCESS DENIED. CHECK YOUR API PLAN."
                );
                return;
            }

            if (responseCode < 200 || responseCode >= 300) {
                finishQuoteGroupFallbackOrError(
                        symbol,
                        group,
                        "QUOTE HTTP ERROR " + responseCode
                                + (apiMessage.isEmpty()
                                ? "" : ": " + apiMessage)
                );
                return;
            }

            if ("error".equalsIgnoreCase(
                    root.optString("status", ""))
                    || (root.has("code") && !root.has("close"))) {

                finishQuoteGroupFallbackOrError(
                        symbol,
                        group,
                        "QUOTE ERROR: "
                                + (apiMessage.isEmpty()
                                ? "REQUEST FAILED" : apiMessage)
                );
                return;
            }

            double price = parseDouble(
                    root.optString(
                            "close",
                            root.optString("price", "")
                    )
            );

            double percentChange = parseDouble(
                    root.optString("percent_change", "")
            );

            if (!isValidNumber(price) || price <= 0.0) {
                finishQuoteGroupFallbackOrError(
                        symbol,
                        group,
                        "INVALID LIVE PRICE RECEIVED."
                );
                return;
            }

            if (!isValidNumber(percentChange)) {
                double previousClose = parseDouble(
                        root.optString("previous_close", "")
                );

                if (isValidNumber(previousClose)
                        && previousClose > 0.0) {

                    percentChange =
                            ((price - previousClose)
                                    / previousClose) * 100.0;

                } else {
                    percentChange = Double.NaN;
                }
            }

            long quoteTimestamp =
                    parseQuoteTimestamp(root);

            if (quoteTimestamp <= 0L) {
                quoteTimestamp = System.currentTimeMillis();
            }

            finishQuoteGroupSuccess(
                    symbol,
                    group,
                    price,
                    percentChange,
                    quoteTimestamp
            );

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            finishQuoteGroupError(
                    symbol,
                    group,
                    "MARKET DATA PROVIDER STOPPED."
            );

        } catch (Exception exception) {
            finishQuoteGroupFallbackOrError(
                    symbol,
                    group,
                    stopped
                            ? "MARKET DATA PROVIDER STOPPED."
                            : "QUOTE CONNECTION FAILED. CHECK INTERNET."
            );

        } finally {
            if (connection != null) {
                connection.disconnect();
            }

            if (activeConnection == connection) {
                activeConnection = null;
            }
        }
    }

    // ---------------------------------------------------------
    // NETWORK SPACING AND RATE LIMIT COOLDOWN
    // ---------------------------------------------------------

    private boolean waitForNetworkSlot()
            throws InterruptedException {

        long sleepMs = 0L;

        synchronized (queueLock) {
            if (stopped) {
                return false;
            }

            long now = System.currentTimeMillis();

            if (lastNetworkRequestAtMs > 0L) {
                long elapsed = now - lastNetworkRequestAtMs;

                if (elapsed < MIN_REQUEST_INTERVAL_MS) {
                    sleepMs =
                            MIN_REQUEST_INTERVAL_MS - elapsed;
                }
            }
        }

        if (sleepMs > 0L) {
            Thread.sleep(sleepMs);
        }

        synchronized (queueLock) {
            if (stopped) {
                return false;
            }

            lastNetworkRequestAtMs =
                    System.currentTimeMillis();

            return true;
        }
    }

    private String activateSharedCooldown() {
        synchronized (queueLock) {
            long now = System.currentTimeMillis();

            long targetEnd =
                    now + COOLDOWN_DURATION_MS;

            if (targetEnd > cooldownUntilMs) {
                cooldownUntilMs = targetEnd;
            }

            long remainingMs =
                    Math.max(0L, cooldownUntilMs - now);

            return "TWELVE DATA RATE LIMIT REACHED (HTTP 429). "
                    + "COOLDOWN ACTIVE FOR "
                    + formatDuration(remainingMs)
                    + " REMAINING.";
        }
    }

    private String getActiveCooldownMessage() {
        synchronized (queueLock) {
            long now = System.currentTimeMillis();

            if (!isCoolingDownLocked(now)) {
                return null;
            }

            return buildCooldownMessageLocked(now);
        }
    }

    private boolean isCoolingDownLocked(long nowMs) {
        return cooldownUntilMs > 0L
                && nowMs < cooldownUntilMs;
    }

    private String buildCooldownMessageLocked(long nowMs) {
        long remainingMs =
                Math.max(0L, cooldownUntilMs - nowMs);

        return "TWELVE DATA RATE LIMIT COOLDOWN ACTIVE ("
                + formatDuration(remainingMs)
                + " REMAINING).";
    }

    private static String formatDuration(long durationMs) {
        long totalSeconds =
                Math.max(1L, (durationMs + 999L) / 1000L);

        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;

        if (minutes > 0L) {
            return minutes + "M " + seconds + "S";
        }

        return seconds + "S";
    }

    // ---------------------------------------------------------
    // GROUP COMPLETION
    // ---------------------------------------------------------

    private void finishCandleGroupSuccess(
            String cacheKey,
            List<CandleSubscriber> group,
            List<Candle> candles
    ) {
        if (candles == null || candles.isEmpty()) {
            finishCandleGroupError(
                    cacheKey,
                    group,
                    "TWELVE DATA RETURNED NO VALID CANDLES."
            );
            return;
        }

        List<CandleSubscriber> targets;

        synchronized (queueLock) {
            if (stopped) {
                return;
            }

            cache.put(
                    cacheKey,
                    new CacheEntry(
                            candles,
                            System.currentTimeMillis()
                    )
            );

            targets = detachCandleGroupLocked(
                    cacheKey,
                    group
            );
        }

        for (CandleSubscriber subscriber : targets) {
            completeCandleSuccess(subscriber, candles);
        }
    }

    private void finishCandleGroupError(
            String cacheKey,
            List<CandleSubscriber> group,
            String message
    ) {
        List<CandleSubscriber> targets;

        synchronized (queueLock) {
            targets = detachCandleGroupLocked(
                    cacheKey,
                    group
            );
        }

        for (CandleSubscriber subscriber : targets) {
            completeCandleError(subscriber, message);
        }
    }

    private void finishCandleGroupFallbackOrError(
            String cacheKey,
            List<CandleSubscriber> group,
            String message
    ) {
        List<CandleSubscriber> targets;
        List<Candle> fallbackCandles = null;

        synchronized (queueLock) {
            targets = detachCandleGroupLocked(
                    cacheKey,
                    group
            );

            CacheEntry cached = cache.get(cacheKey);

            if (cached != null && !cached.candles.isEmpty()) {
                fallbackCandles =
                        new ArrayList<>(cached.candles);
            }
        }

        for (CandleSubscriber subscriber : targets) {
            if (fallbackCandles != null) {
                completeCandleSuccess(
                        subscriber,
                        fallbackCandles
                );
            } else {
                completeCandleError(
                        subscriber,
                        message
                );
            }
        }
    }

    private void finishQuoteGroupSuccess(
            String symbol,
            List<QuoteSubscriber> group,
            double price,
            double percentChange,
            long timestamp
    ) {
        List<QuoteSubscriber> targets;

        synchronized (queueLock) {
            if (stopped) {
                return;
            }

            quoteCache.put(
                    symbol,
                    new QuoteCacheEntry(
                            price,
                            percentChange,
                            timestamp,
                            System.currentTimeMillis()
                    )
            );

            targets = detachQuoteGroupLocked(
                    symbol,
                    group
            );
        }

        for (QuoteSubscriber subscriber : targets) {
            completeQuoteSuccess(
                    subscriber,
                    price,
                    percentChange,
                    timestamp
            );
        }
    }

    private void finishQuoteGroupError(
            String symbol,
            List<QuoteSubscriber> group,
            String message
    ) {
        List<QuoteSubscriber> targets;

        synchronized (queueLock) {
            targets = detachQuoteGroupLocked(
                    symbol,
                    group
            );
        }

        for (QuoteSubscriber subscriber : targets) {
            completeQuoteError(subscriber, message);
        }
    }

    private void finishQuoteGroupFallbackOrError(
            String symbol,
            List<QuoteSubscriber> group,
            String message
    ) {
        List<QuoteSubscriber> targets;
        QuoteCacheEntry fallbackQuote;

        synchronized (queueLock) {
            targets = detachQuoteGroupLocked(
                    symbol,
                    group
            );

            fallbackQuote = quoteCache.get(symbol);
        }

        for (QuoteSubscriber subscriber : targets) {
            if (fallbackQuote != null) {
                completeQuoteSuccess(
                        subscriber,
                        fallbackQuote.price,
                        fallbackQuote.percentChange,
                        fallbackQuote.quoteTimestamp
                );
            } else {
                completeQuoteError(subscriber, message);
            }
        }
    }

    /*
     * These methods only detach the exact group captured by its
     * network task. An older task cannot remove a newer request group
     * that happens to use the same symbol/timeframe key.
     *
     * Must be called while holding queueLock.
     */

    private List<CandleSubscriber> detachCandleGroupLocked(
            String cacheKey,
            List<CandleSubscriber> expectedGroup
    ) {
        List<CandleSubscriber> active =
                inFlight.get(cacheKey);

        if (active == expectedGroup) {
            inFlight.remove(cacheKey);
        }

        return new ArrayList<>(expectedGroup);
    }

    private List<QuoteSubscriber> detachQuoteGroupLocked(
            String symbol,
            List<QuoteSubscriber> expectedGroup
    ) {
        List<QuoteSubscriber> active =
                quoteInFlight.get(symbol);

        if (active == expectedGroup) {
            quoteInFlight.remove(symbol);
        }

        return new ArrayList<>(expectedGroup);
    }

    // ---------------------------------------------------------
    // EXACTLY-ONCE CALLBACK DELIVERY
    // ---------------------------------------------------------

    private void completeCandleSuccess(
            CandleSubscriber subscriber,
            List<Candle> candles
    ) {
        if (subscriber == null || candles == null || candles.isEmpty()) {
            return;
        }

        List<Candle> safeCopy = new ArrayList<>(candles);

        Candle latest =
                safeCopy.get(safeCopy.size() - 1);

        if (!isValidCandle(latest)) {
            completeCandleError(
                    subscriber,
                    "INVALID CANDLE DATA."
            );
            return;
        }

        synchronized (deliveryLock) {
            synchronized (queueLock) {
                if (subscriber.completed) {
                    return;
                }

                subscriber.completed = true;
                pendingCandleSubscribers.remove(subscriber);

                if (stopped) {
                    return;
                }
            }

            try {
                subscriber.callback.onCandlesReceived(
                        new ArrayList<>(safeCopy)
                );
            } catch (RuntimeException ignored) {
                // Keep the price callback independent.
            }

            try {
                subscriber.callback.onPriceReceived(
                        latest.getClose()
                );
            } catch (RuntimeException ignored) {
                // One callback failure must not affect other requests.
            }
        }
    }

    private void completeCandleError(
            CandleSubscriber subscriber,
            String message
    ) {
        if (subscriber == null) {
            return;
        }

        synchronized (deliveryLock) {
            synchronized (queueLock) {
                if (subscriber.completed) {
                    return;
                }

                subscriber.completed = true;
                pendingCandleSubscribers.remove(subscriber);

                if (stopped) {
                    return;
                }
            }

            try {
                subscriber.callback.onError(message);
            } catch (RuntimeException ignored) {
                // Keep other request callbacks independent.
            }
        }
    }

    private void completeQuoteSuccess(
            QuoteSubscriber subscriber,
            double price,
            double percentChange,
            long timestamp
    ) {
        if (subscriber == null) {
            return;
        }

        synchronized (deliveryLock) {
            synchronized (queueLock) {
                if (subscriber.completed) {
                    return;
                }

                subscriber.completed = true;
                pendingQuoteSubscribers.remove(subscriber);

                if (stopped) {
                    return;
                }
            }

            try {
                subscriber.callback.onQuoteReceived(
                        subscriber.symbol,
                        price,
                        percentChange,
                        timestamp
                );
            } catch (RuntimeException ignored) {
                // Keep other quote listeners independent.
            }
        }
    }

    private void completeQuoteError(
            QuoteSubscriber subscriber,
            String message
    ) {
        if (subscriber == null) {
            return;
        }

        synchronized (deliveryLock) {
            synchronized (queueLock) {
                if (subscriber.completed) {
                    return;
                }

                subscriber.completed = true;
                pendingQuoteSubscribers.remove(subscriber);

                if (stopped) {
                    return;
                }
            }

            try {
                subscriber.callback.onQuoteError(
                        subscriber.symbol,
                        message
                );
            } catch (RuntimeException ignored) {
                // Keep other quote listeners independent.
            }
        }
    }

    private void safeDirectCandleError(
            MarketDataManager.MarketDataCallback callback,
            String message
    ) {
        if (callback == null) {
            return;
        }

        try {
            callback.onError(message);
        } catch (RuntimeException ignored) {
            // Ignore callback failures.
        }
    }

    private void safeDirectQuoteError(
            String symbol,
            MarketQuoteProvider.QuoteCallback callback,
            String message
    ) {
        if (callback == null) {
            return;
        }

        try {
            callback.onQuoteError(symbol, message);
        } catch (RuntimeException ignored) {
            // Ignore callback failures.
        }
    }

    // ---------------------------------------------------------
    // HTTP RESPONSE READING
    // ---------------------------------------------------------

    private String readResponse(InputStream stream)
            throws Exception {

        if (stream == null) {
            return "";
        }

        StringBuilder response = new StringBuilder();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(
                        stream,
                        StandardCharsets.UTF_8
                ))) {

            String line;

            while ((line = reader.readLine()) != null) {
                response.append(line);
            }
        }

        return response.toString();
    }

    // ---------------------------------------------------------
    // CANDLE PARSING
    // ---------------------------------------------------------

    private List<Candle> parseCandles(JSONObject root) {
        JSONArray values = root.optJSONArray("values");

        if (values == null) {
            return new ArrayList<>();
        }

        Map<Long, Candle> byTimestamp =
                new HashMap<>();

        for (int i = 0; i < values.length(); i++) {
            JSONObject item = values.optJSONObject(i);

            if (item == null) {
                continue;
            }

            double open =
                    parseDouble(item.optString("open", ""));

            double high =
                    parseDouble(item.optString("high", ""));

            double low =
                    parseDouble(item.optString("low", ""));

            double close =
                    parseDouble(item.optString("close", ""));

            if (!isValidNumber(open)
                    || !isValidNumber(high)
                    || !isValidNumber(low)
                    || !isValidNumber(close)
                    || open <= 0.0
                    || high <= 0.0
                    || low <= 0.0
                    || close <= 0.0
                    || high < Math.max(open, close)
                    || low > Math.min(open, close)
                    || high < low) {

                continue;
            }

            long timestamp = parseTimestamp(
                    item.optString("datetime", "")
            );

            if (timestamp <= 0L) {
                continue;
            }

            double volume = parseDouble(
                    item.optString("volume", "0")
            );

            if (!isValidNumber(volume) || volume < 0.0) {
                volume = 0.0;
            }

            byTimestamp.put(
                    timestamp,
                    new Candle(
                            timestamp,
                            open,
                            high,
                            low,
                            close,
                            volume
                    )
            );
        }

        List<Candle> candles =
                new ArrayList<>(byTimestamp.values());

        Collections.sort(
                candles,
                Comparator.comparingLong(Candle::getTimestamp)
        );

        return candles;
    }

    // ---------------------------------------------------------
    // QUOTE TIMESTAMP PARSING
    // ---------------------------------------------------------

    private long parseQuoteTimestamp(JSONObject root) {
        long timestamp =
                root.optLong("timestamp", 0L);

        if (timestamp > 0L) {
            // Twelve Data quote timestamps are Unix seconds.
            return timestamp < 100_000_000_000L
                    ? timestamp * 1000L
                    : timestamp;
        }

        String datetime =
                root.optString("datetime", "");

        if (!datetime.isEmpty()) {
            long parsed = parseTimestamp(datetime);

            if (parsed > 0L) {
                return parsed;
            }
        }

        return 0L;
    }

    // ---------------------------------------------------------
    // NUMBER AND DATE PARSING
    // ---------------------------------------------------------

    private double parseDouble(String value) {
        if (value == null || value.trim().isEmpty()) {
            return Double.NaN;
        }

        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException exception) {
            return Double.NaN;
        }
    }

    /*
     * A new formatter is created for each parse. This avoids shared
     * SimpleDateFormat state and avoids ThreadLocal.withInitial(),
     * which is not available on every supported Android API level.
     */
    private long parseTimestamp(String datetime) {
        if (datetime == null || datetime.trim().isEmpty()) {
            return 0L;
        }

        String value = datetime.trim();

        String[] patterns = {
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd"
        };

        for (String pattern : patterns) {
            SimpleDateFormat format =
                    new SimpleDateFormat(pattern, Locale.US);

            format.setLenient(false);
            format.setTimeZone(
                    TimeZone.getTimeZone("UTC")
            );

            ParsePosition position =
                    new ParsePosition(0);

            Date parsed = format.parse(value, position);

            if (parsed != null
                    && position.getIndex() == value.length()) {
                return parsed.getTime();
            }
        }

        return 0L;
    }

    private boolean isValidNumber(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value);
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
                    >= Math.max(
                            candle.getOpen(),
                            candle.getClose()
                    )
                && candle.getLow()
                    <= Math.min(
                            candle.getOpen(),
                            candle.getClose()
                    )
                && candle.getHigh() >= candle.getLow();
    }

    // ---------------------------------------------------------
    // SYMBOL AND TIMEFRAME NORMALIZATION
    // ---------------------------------------------------------

    private String normalizeSymbol(String symbol) {
        if (symbol == null) {
            return null;
        }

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
        if (timeframe == null) {
            return null;
        }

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

    // ---------------------------------------------------------
    // SHUTDOWN
    // ---------------------------------------------------------

    @Override
    public void stop() {
        List<CandleSubscriber> candleShutdownCallbacks;
        List<QuoteSubscriber> quoteShutdownCallbacks;

        /*
         * deliveryLock ensures that:
         *
         * - A callback already in progress finishes before stop()
         *   marks the provider stopped.
         * - A callback not yet delivered is completed with a
         *   shutdown error.
         * - No normal success/error callback can run after stop()
         *   has completed.
         */
        synchronized (deliveryLock) {
            synchronized (queueLock) {
                if (stopped) {
                    return;
                }

                stopped = true;
                cooldownUntilMs = 0L;

                candleShutdownCallbacks =
                        new ArrayList<>(
                                pendingCandleSubscribers
                        );

                quoteShutdownCallbacks =
                        new ArrayList<>(
                                pendingQuoteSubscribers
                        );

                for (CandleSubscriber subscriber
                        : candleShutdownCallbacks) {

                    subscriber.completed = true;
                }

                for (QuoteSubscriber subscriber
                        : quoteShutdownCallbacks) {

                    subscriber.completed = true;
                }

                pendingCandleSubscribers.clear();
                pendingQuoteSubscribers.clear();

                inFlight.clear();
                quoteInFlight.clear();

                cache.clear();
                quoteCache.clear();
            }

            HttpURLConnection connection =
                    activeConnection;

            if (connection != null) {
                connection.disconnect();
            }

            requestExecutor.shutdownNow();

            final String message =
                    "MARKET DATA PROVIDER STOPPED.";

            for (CandleSubscriber subscriber
                    : candleShutdownCallbacks) {

                try {
                    subscriber.callback.onError(message);
                } catch (RuntimeException ignored) {
                    // Continue notifying other shutdown listeners.
                }
            }

            for (QuoteSubscriber subscriber
                    : quoteShutdownCallbacks) {

                try {
                    subscriber.callback.onQuoteError(
                            subscriber.symbol,
                            message
                    );
                } catch (RuntimeException ignored) {
                    // Continue notifying other shutdown listeners.
                }
            }
        }
    }
}