package com.forexpilot.aipro;

/**
 * Contract for asynchronous market candle providers used by {@link MarketDataManager}
 * and {@link SignalRepository}.
 *
 * Implementations should guard against null callbacks, validate requested symbols and
 * timeframes, avoid delivering stale or malformed candles after {@link #stop()}, and
 * isolate listener exceptions so one callback failure does not break others.
 */
public interface MarketDataProvider {

    /**
     * Requests historical/current OHLCV candles for a given symbol and timeframe.
     *
     * @param symbol    Market pair identifier (for example, {@code "EUR/USD"} or {@code "XAU/USD"}).
     * @param timeframe Timeframe label (for example, {@code "5M"}, {@code "15M"}, {@code "30M"}, {@code "1H"}, {@code "4H"}, or {@code "1D"}).
     * @param callback  Listener receiving candle updates, optional live price ticks, or error messages.
     */
    void requestCandles(
            String symbol,
            String timeframe,
            MarketDataManager.MarketDataCallback callback
    );

    /**
     * Cancels in-flight work, clears provider caches, and prevents further callbacks.
     */
    void stop();
}
