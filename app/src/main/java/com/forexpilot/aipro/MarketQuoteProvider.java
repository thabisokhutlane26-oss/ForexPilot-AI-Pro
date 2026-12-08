
package com.forexpilot.aipro;

public interface MarketQuoteProvider {

    interface QuoteCallback {
        void onQuoteReceived(
                String symbol,
                double price,
                long timestamp
        );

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
