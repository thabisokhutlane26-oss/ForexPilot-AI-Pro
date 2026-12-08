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

        // Optional overload with both absolute price delta and daily percentage change.
        default void onQuoteReceived(
                String symbol,
                double price,
                double priceChange,
                double dailyChangePercent,
                long timestamp
        ) {
            onQuoteReceived(symbol, price, dailyChangePercent, timestamp);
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

    default void stop() {
        // Optional lifecycle hook for providers holding network/timer resources.
    }
}
