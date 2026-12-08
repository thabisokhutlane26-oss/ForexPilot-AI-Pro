package com.forexpilot.aipro;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public class TwelveDataLiveProvider extends TwelveDataProvider
        implements MarketQuoteProvider {

    private static final String PRICE_URL =
            "https://api.twelvedata.com/price";

    private static final long CACHE_TIME_MS = 60_000L;

    private static final int TIMEOUT_MS = 15_000;

    private final String apiKey;

    private final ExecutorService quoteExecutor =
            Executors.newSingleThreadExecutor();

    private final ConcurrentHashMap<String, QuoteCache> quoteCache =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<String,
            CopyOnWriteArrayList<QuoteCallback>> quoteInFlight =
            new ConcurrentHashMap<>();

    private volatile boolean quoteStopped = false;

    private static class QuoteCache {
        final double price;
        final long timestamp;

        QuoteCache(double price, long timestamp) {
            this.price = price;
            this.timestamp = timestamp;
        }
    }

    public TwelveDataLiveProvider(String apiKey) {
        super(apiKey);
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    @Override
    public void requestQuote(
            String symbol,
            QuoteCallback callback
    ) {
        if (callback == null) return;

        final String rawSymbol = symbol == null ? "" : symbol.trim();

        if (quoteStopped) {
            safeError(rawSymbol, callback, "QUOTE PROVIDER STOPPED");
            return;
        }

        if (rawSymbol.isEmpty()) {
            safeError(rawSymbol, callback, "INVALID MARKET SYMBOL");
            return;
        }

        final String normalized = normalizeSupportedSymbol(rawSymbol);
        if (normalized == null) {
            safeError(rawSymbol, callback, "UNSUPPORTED MARKET SYMBOL");
            return;
        }

        if (apiKey.isEmpty()) {
            safeError(normalized, callback, "API KEY NOT CONFIGURED");
            return;
        }

        final CopyOnWriteArrayList<QuoteCallback> callbacks;

        synchronized (quoteInFlight) {
            if (quoteStopped) {
                safeError(normalized, callback, "QUOTE PROVIDER STOPPED");
                return;
            }

            QuoteCache cached = quoteCache.get(normalized);
            long now = System.currentTimeMillis();

            if (cached != null
                    && now >= cached.timestamp
                    && now - cached.timestamp < CACHE_TIME_MS
                    && isFinitePositive(cached.price)) {

                safeQuoteReceived(normalized, cached.price, cached.timestamp, callback);
                return;
            }

            CopyOnWriteArrayList<QuoteCallback> existing = quoteInFlight.get(normalized);
            if (existing != null) {
                existing.add(callback);
                return;
            }

            callbacks = new CopyOnWriteArrayList<>();
            callbacks.add(callback);
            quoteInFlight.put(normalized, callbacks);
        }

        try {
            quoteExecutor.execute(() -> fetchQuote(normalized, callbacks));
        } catch (RejectedExecutionException error) {
            synchronized (quoteInFlight) {
                quoteInFlight.remove(normalized, callbacks);
            }
            notifyError(normalized, callbacks, "QUOTE REQUEST QUEUE IS BUSY");
        } catch (RuntimeException error) {
            synchronized (quoteInFlight) {
                quoteInFlight.remove(normalized, callbacks);
            }
            notifyError(normalized, callbacks, "QUOTE REQUEST COULD NOT BE STARTED");
        }
    }

    private void fetchQuote(
            String symbol,
            CopyOnWriteArrayList<QuoteCallback> callbacks
    ) {
        HttpURLConnection connection = null;

        try {
            if (quoteStopped) return;

            String encodedSymbol = URLEncoder.encode(symbol, "UTF-8");
            String encodedKey = URLEncoder.encode(apiKey, "UTF-8");

            String requestUrl = PRICE_URL
                    + "?symbol=" + encodedSymbol
                    + "&apikey=" + encodedKey;

            connection = (HttpURLConnection)
                    new URL(requestUrl).openConnection();

            connection.setRequestMethod("GET");
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");

            int responseCode = connection.getResponseCode();

            InputStream stream =
                    responseCode >= 200 && responseCode < 300
                            ? connection.getInputStream()
                            : connection.getErrorStream();

            String response = readQuoteResponse(stream);

            if (quoteStopped) return;

            JSONObject json;
            try {
                json = new JSONObject(response);
            } catch (Exception parseError) {
                notifyError(symbol, callbacks, "INVALID QUOTE RESPONSE");
                return;
            }

            String apiMessage = json.optString("message", json.optString("code", ""));

            if (responseCode == 429) {
                notifyError(symbol, callbacks, "TWELVE DATA RATE LIMIT REACHED");
                return;
            }

            if (responseCode == 401) {
                notifyError(symbol, callbacks, "TWELVE DATA API KEY IS INVALID");
                return;
            }

            if (responseCode == 403) {
                notifyError(symbol, callbacks, "TWELVE DATA ACCESS DENIED");
                return;
            }

            if (responseCode < 200 || responseCode >= 300) {
                String errorText = "QUOTE HTTP ERROR " + responseCode;
                if (!apiMessage.isEmpty()) {
                    errorText += ": " + apiMessage;
                }
                notifyError(symbol, callbacks, errorText);
                return;
            }

            if ("error".equalsIgnoreCase(json.optString("status", ""))
                    || (json.has("code") && !json.has("price"))) {
                notifyError(
                        symbol,
                        callbacks,
                        apiMessage.isEmpty() ? "QUOTE DATA REQUEST FAILED" : apiMessage
                );
                return;
            }

            String rawPrice = json.optString("price", "").trim();
            if (rawPrice.isEmpty()) {
                notifyError(symbol, callbacks, "INVALID PRICE RECEIVED");
                return;
            }

            double price;
            try {
                price = Double.parseDouble(rawPrice);
            } catch (NumberFormatException numberError) {
                notifyError(symbol, callbacks, "INVALID PRICE RECEIVED");
                return;
            }

            if (!isFinitePositive(price)) {
                notifyError(symbol, callbacks, "INVALID MARKET PRICE");
                return;
            }

            long receivedAt = System.currentTimeMillis();
            quoteCache.put(symbol, new QuoteCache(price, receivedAt));

            notifyQuoteReceived(symbol, price, receivedAt, callbacks);

        } catch (Exception error) {
            if (!quoteStopped) {
                notifyError(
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

    private void notifyQuoteReceived(
            String symbol,
            double price,
            long timestamp,
            List<QuoteCallback> callbacks
    ) {
        if (quoteStopped || callbacks == null) return;

        for (QuoteCallback callback : callbacks) {
            safeQuoteReceived(symbol, price, timestamp, callback);
        }
    }

    private void safeQuoteReceived(
            String symbol,
            double price,
            long timestamp,
            QuoteCallback callback
    ) {
        if (quoteStopped || callback == null) return;

        try {
            callback.onQuoteReceived(symbol, price, timestamp);
        } catch (RuntimeException ignored) {
            // Isolate callback errors so remaining listeners still update.
        }
    }

    private void notifyError(
            String symbol,
            List<QuoteCallback> callbacks,
            String message
    ) {
        if (quoteStopped || callbacks == null) return;

        for (QuoteCallback callback : callbacks) {
            safeError(symbol, callback, message);
        }
    }

    private void safeError(
            String symbol,
            QuoteCallback callback,
            String message
    ) {
        if (quoteStopped || callback == null) return;

        try {
            callback.onQuoteError(symbol, message);
        } catch (RuntimeException ignored) {
            // Isolate callback errors.
        }
    }

    private String readQuoteResponse(InputStream stream) throws Exception {
        if (stream == null) return "";

        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line);
            }
        }
        return result.toString();
    }

    private String normalizeSupportedSymbol(String symbol) {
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

    private boolean isFinitePositive(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value) && value > 0.0;
    }

    @Override
    public void stop() {
        synchronized (quoteInFlight) {
            quoteStopped = true;
            quoteInFlight.clear();
        }

        super.stop();

        quoteExecutor.shutdownNow();
        quoteCache.clear();
    }
}
