
package com.forexpilot.aipro;

import java.util.List;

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

        if (symbol == null || symbol.trim().isEmpty()) {
            notifyError(callback, "INVALID MARKET SYMBOL");
            return;
        }

        if (timeframe == null || timeframe.trim().isEmpty()) {
            notifyError(callback, "INVALID TIMEFRAME");
            return;
        }

        try {
            provider.requestCandles(
                    symbol.trim(),
                    timeframe.trim(),
                    callback
            );
        } catch (RuntimeException error) {
            String message = error.getMessage();

            if (message == null || message.trim().isEmpty()) {
                message = "MARKET DATA REQUEST FAILED";
            }

            notifyError(callback, message);
        }
    }

    public void requestQuote(
            String symbol,
            MarketQuoteProvider.QuoteCallback callback
    ) {
        if (callback == null) {
            return;
        }

        if (symbol == null || symbol.trim().isEmpty()) {
            callback.onQuoteError(
                    symbol,
                    "INVALID MARKET SYMBOL"
            );
            return;
        }

        if (!(provider instanceof MarketQuoteProvider)) {
            callback.onQuoteError(
                    symbol,
                    "LIVE QUOTE PROVIDER NOT AVAILABLE"
            );
            return;
        }

        try {
            ((MarketQuoteProvider) provider).requestQuote(
                    symbol.trim(),
                    callback
            );
        } catch (RuntimeException error) {
            String message = error.getMessage();

            if (message == null || message.trim().isEmpty()) {
                message = "LIVE QUOTE REQUEST FAILED";
            }

            callback.onQuoteError(symbol, message);
        }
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
