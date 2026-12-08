
package com.forexpilot.aipro;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TwelveDataLiveProvider extends TwelveDataProvider
        implements MarketQuoteProvider {

    private static final String PRICE_URL =
            "https://api.twelvedata.com/price";

    private static final long CACHE_TIME_MS = 60_000L;

    private static final int TIMEOUT_MS = 15000;

    private final String apiKey;

    private final ExecutorService quoteExecutor =
            Executors.newSingleThreadExecutor();

    private final ConcurrentHashMap<String, QuoteCache> quoteCache =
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

        if (quoteStopped) {
            callback.onQuoteError(symbol, "QUOTE PROVIDER STOPPED");
            return;
        }

        if (symbol == null || symbol.trim().isEmpty()) {
            callback.onQuoteError(symbol, "INVALID MARKET SYMBOL");
            return;
        }

        if (apiKey.isEmpty()) {
            callback.onQuoteError(
                    symbol,
                    "API KEY NOT CONFIGURED"
            );
            return;
        }

        String normalized = symbol.trim()
                .toUpperCase(Locale.US)
                .replace('_', '/');

        QuoteCache cached = quoteCache.get(normalized);
        long now = System.currentTimeMillis();

        if (cached != null
                && now >= cached.timestamp
                && now - cached.timestamp < CACHE_TIME_MS) {

            callback.onQuoteReceived(
                    normalized,
                    cached.price,
                    cached.timestamp
            );
            return;
        }

        try {
            quoteExecutor.execute(() ->
                    fetchQuote(normalized, callback));
        } catch (RuntimeException error) {
            callback.onQuoteError(
                    normalized,
                    "QUOTE REQUEST COULD NOT BE STARTED"
            );
        }
    }

    private void fetchQuote(
            String symbol,
            QuoteCallback callback
    ) {
        HttpURLConnection connection = null;

        try {
            if (quoteStopped) return;

            String encodedSymbol =
                    URLEncoder.encode(symbol, "UTF-8");

            String encodedKey =
                    URLEncoder.encode(apiKey, "UTF-8");

            String requestUrl = PRICE_URL
                    + "?symbol=" + encodedSymbol
                    + "&apikey=" + encodedKey;

            connection = (HttpURLConnection)
                    new URL(requestUrl).openConnection();

            connection.setRequestMethod("GET");
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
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

            String response = readQuoteResponse(stream);

            if (quoteStopped) return;

            JSONObject json = new JSONObject(response);

            if (responseCode < 200 || responseCode >= 300) {
                callback.onQuoteError(
                        symbol,
                        "QUOTE HTTP ERROR " + responseCode
                );
                return;
            }

            if (json.has("code") || json.has("status")
                    && "error".equalsIgnoreCase(
                    json.optString("status"))) {

                callback.onQuoteError(
                        symbol,
                        json.optString(
                                "message",
                                "QUOTE DATA REQUEST FAILED"
                        )
                );
                return;
            }

            String rawPrice = json.optString("price", "");

            double price;

            try {
                price = Double.parseDouble(rawPrice);
            } catch (NumberFormatException error) {
                callback.onQuoteError(
                        symbol,
                        "INVALID PRICE RECEIVED"
                );
                return;
            }

            if (Double.isNaN(price)
                    || Double.isInfinite(price)
                    || price <= 0) {

                callback.onQuoteError(
                        symbol,
                        "INVALID MARKET PRICE"
                );
                return;
            }

            long receivedAt = System.currentTimeMillis();

            quoteCache.put(
                    symbol,
                    new QuoteCache(price, receivedAt)
            );

            if (!quoteStopped) {
                callback.onQuoteReceived(
                        symbol,
                        price,
                        receivedAt
                );
            }

        } catch (Exception error) {
            if (!quoteStopped) {
                callback.onQuoteError(
                        symbol,
                        "QUOTE CONNECTION FAILED. CHECK INTERNET."
                );
            }
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private String readQuoteResponse(InputStream stream)
            throws Exception {

        if (stream == null) return "";

        StringBuilder result = new StringBuilder();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(
                        stream,
                        StandardCharsets.UTF_8
                ))) {

            String line;

            while ((line = reader.readLine()) != null) {
                result.append(line);
            }
        }

        return result.toString();
    }

    @Override
    public void stop() {
        super.stop();

        quoteStopped = true;
        quoteExecutor.shutdownNow();
        quoteCache.clear();
    }
}
