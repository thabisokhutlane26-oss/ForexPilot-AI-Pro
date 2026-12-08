package com.forexpilot.aipro;

public interface MarketQuoteProvider {

    interface QuoteCallback {

        // Backward-compatible price callback.
        void onQuoteReceived(
                String symbol,
                double price,
                long timestamp
        );

        // Includes the percentage change against
        // the previous trading day's close.
        default void onQuoteReceived(
                String symbol,
                double price,
                double dailyChangePercent,
                long timestamp
        ) {
            onQuoteReceived(symbol, price, timestamp);
        }

        void onQuoteError(
                String symbol,
                String message
        );
    }

    void requestQuote(
            String symbol,
            QuoteCallback callback
    );
}
