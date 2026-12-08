package com.forexpilot.aipro;

import java.util.List;
import java.util.Locale;

public class MarketDataManager {

    public interface MarketDataCallback {
        void onCandlesReceived(List<Candle> candles);

        void onPriceReceived(double price);

        void onError(String message);
    }

    private final MarketDataProvider provider;

    public MarketDataManager(MarketDataProvider provider) {
        this.provider = provider;
    }

    public void requestCandles(
            String symbol,
            String timeframe,
            MarketDataCallback callback
    ) {
        if (callback == null) {
            return;
        }

        if (provider == null) {
            notifyError(callback, "LIVE DATA PROVIDER NOT CONFIGURED");
            return;
        }

        String cleanSymbol = normalizeToken(symbol);
        if (cleanSymbol == null) {
            notifyError(callback, "INVALID MARKET SYMBOL");
            return;
        }

        String cleanTimeframe = normalizeToken(timeframe);
        if (cleanTimeframe == null) {
            notifyError(callback, "INVALID TIMEFRAME");
            return;
        }

        try {
            provider.requestCandles(
                    cleanSymbol,
                    cleanTimeframe,
                    callback
            );
        } catch (RuntimeException error) {
            String message = error.getMessage();
            String safeMessage = (message == null || message.trim().isEmpty())
                    ? "MARKET DATA REQUEST FAILED"
                    : message.trim();

            notifyError(callback, safeMessage);
        }
    }

    public void requestQuote(
            String symbol,
            MarketQuoteProvider.QuoteCallback callback
    ) {
        if (callback == null) {
            return;
        }

        String safeSymbol = symbol == null ? "" : symbol.trim();
        String cleanSymbol = normalizeToken(safeSymbol);

        if (cleanSymbol == null) {
            notifyQuoteError(callback, safeSymbol, "INVALID MARKET SYMBOL");
            return;
        }

        if (!(provider instanceof MarketQuoteProvider)) {
            notifyQuoteError(callback, cleanSymbol, "LIVE QUOTE PROVIDER NOT AVAILABLE");
            return;
        }

        MarketQuoteProvider quoteProvider = (MarketQuoteProvider) provider;

        try {
            quoteProvider.requestQuote(
                    cleanSymbol,
                    callback
            );
        } catch (RuntimeException error) {
            String message = error.getMessage();
            String safeMessage = (message == null || message.trim().isEmpty())
                    ? "LIVE QUOTE REQUEST FAILED"
                    : message.trim();

            notifyQuoteError(callback, cleanSymbol, safeMessage);
        }
    }

    private String normalizeToken(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim().toUpperCase(Locale.US);
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void notifyError(
            MarketDataCallback callback,
            String message
    ) {
        if (callback == null) {
            return;
        }

        try {
            callback.onError(message);
        } catch (RuntimeException ignored) {
            // Prevent callback failures from crashing the app.
        }
    }

    private void notifyQuoteError(
            MarketQuoteProvider.QuoteCallback callback,
            String symbol,
            String message
    ) {
        if (callback == null) {
            return;
        }

        try {
            callback.onQuoteError(symbol, message);
        } catch (RuntimeException ignored) {
            // Prevent callback failures from crashing the app.
        }
    }

    public void stop() {
        if (provider == null) {
            return;
        }

        try {
            provider.stop();
        } catch (RuntimeException ignored) {
            // Shutdown failures must not crash the app.
        }
    }
}
