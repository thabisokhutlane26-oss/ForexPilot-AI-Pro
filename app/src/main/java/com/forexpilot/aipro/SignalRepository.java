package com.forexpilot.aipro;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class SignalRepository {

    private static final long REQUEST_TIMEOUT_MS =
            25L * 1000L;

    private final MarketDataManager marketDataManager;
    private final SignalCallback callback;

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private long requestGeneration = 0L;
    private boolean stopped = false;

    public interface SignalCallback {

        void onSignal(Signal signal);

        void onCandles(
                String symbol,
                String timeframe,
                List<Candle> candles
        );

        void onError(String message);
    }

    public SignalRepository(
            MarketDataProvider provider,
            SignalCallback callback
    ) {
        this.callback = callback;

        this.marketDataManager =
                new MarketDataManager(provider);
    }

    public synchronized void requestSignal(
            String symbol,
            String timeframe
    ) {
        if (stopped) {
            notifyError("SIGNAL REPOSITORY STOPPED");
            return;
        }

        if (callback == null) {
            return;
        }

        final String requestedSymbol =
                symbol == null ? "" : symbol.trim();

        final String requestedTimeframe =
                timeframe == null ? "" : timeframe.trim();

        if (requestedSymbol.isEmpty()) {
            notifyError("INVALID MARKET SYMBOL");
            return;
        }

        if (requestedTimeframe.isEmpty()) {
            notifyError("INVALID TIMEFRAME");
            return;
        }

        final long requestId =
                ++requestGeneration;

        final AtomicBoolean requestFinished =
                new AtomicBoolean(false);

        final Runnable timeoutRunnable = () -> {

            if (!isCurrentRequest(requestId)
                    || !requestFinished.compareAndSet(
                    false, true)) {
                return;
            }

            notifyErrorIfCurrent(
                    requestId,
                    "PRIMARY SIGNAL REQUEST TIMED OUT"
            );
        };

        handler.postDelayed(
                timeoutRunnable,
                REQUEST_TIMEOUT_MS
        );

        try {

            marketDataManager.requestCandles(
                    requestedSymbol,
                    requestedTimeframe,
                    new MarketDataManager.MarketDataCallback() {

                @Override
                public void onCandlesReceived(
                        List<Candle> candles
                ) {

                    if (!requestFinished.compareAndSet(
                            false, true)) {
                        return;
                    }

                    handler.removeCallbacks(
                            timeoutRunnable
                    );

                    if (!isCurrentRequest(requestId)) {
                        return;
                    }

                    List<Candle> safeCandles =
                            prepareCandles(candles);

                    if (safeCandles == null
                            || safeCandles.size() < 60) {

                        notifyErrorIfCurrent(
                                requestId,
                                "NOT ENOUGH VALID CANDLE DATA"
                        );

                        return;
                    }

                    notifyCandles(
                            requestedSymbol,
                            requestedTimeframe,
                            safeCandles,
                            requestId
                    );

                    if (!isCurrentRequest(requestId)) {
                        return;
                    }

                    try {

                        Signal signal =
                                SignalEngine.analyze(
                                        requestedSymbol,
                                        requestedTimeframe,
                                        safeCandles
                                );

                        if (signal == null) {

                            notifyErrorIfCurrent(
                                    requestId,
                                    "SIGNAL ANALYSIS RETURNED NO RESULT"
                            );

                            return;
                        }

                        notifySignal(signal, requestId);

                    } catch (RuntimeException exception) {

                        notifyErrorIfCurrent(
                                requestId,
                                "SIGNAL ANALYSIS FAILED"
                        );
                    }
                }

                @Override
                public void onPriceReceived(double price) {
                    // Reserved for live price updates.
                }

                @Override
                public void onError(String message) {

                    if (!requestFinished.compareAndSet(
                            false, true)) {
                        return;
                    }

                    handler.removeCallbacks(
                            timeoutRunnable
                    );

                    notifyErrorIfCurrent(
                            requestId,
                            message
                    );
                }
            });

        } catch (RuntimeException exception) {

            if (requestFinished.compareAndSet(
                    false, true)) {

                handler.removeCallbacks(
                        timeoutRunnable
                );

                notifyErrorIfCurrent(
                        requestId,
                        "MARKET DATA REQUEST FAILED"
                );
            }
        }
    }

    private List<Candle> prepareCandles(
            List<Candle> candles
    ) {
        if (candles == null || candles.isEmpty()) {
            return null;
        }

        List<Candle> result = new ArrayList<>();

        for (Candle candle : candles) {
            if (!isValidCandle(candle)) {
                continue;
            }

            result.add(candle);
        }

        if (result.isEmpty()) {
            return null;
        }

        Collections.sort(
                result,
                new Comparator<Candle>() {
                    @Override
                    public int compare(
                            Candle first,
                            Candle second
                    ) {
                        return Long.compare(
                                first.getTimestamp(),
                                second.getTimestamp()
                        );
                    }
                }
        );

        List<Candle> unique = new ArrayList<>();

        for (Candle candle : result) {

            if (unique.isEmpty()) {
                unique.add(candle);
                continue;
            }

            int lastIndex = unique.size() - 1;

            Candle previous =
                    unique.get(lastIndex);

            if (candle.getTimestamp()
                    == previous.getTimestamp()) {

                unique.set(lastIndex, candle);

            } else if (candle.getTimestamp()
                    > previous.getTimestamp()) {

                unique.add(candle);
            }
        }

        return unique;
    }

    private boolean isValidCandle(Candle candle) {

        if (candle == null) {
            return false;
        }

        double open = candle.getOpen();
        double high = candle.getHigh();
        double low = candle.getLow();
        double close = candle.getClose();
        double volume = candle.getVolume();

        if (!isFinitePositive(open)
                || !isFinitePositive(high)
                || !isFinitePositive(low)
                || !isFinitePositive(close)) {
            return false;
        }

        if (Double.isNaN(volume)
                || Double.isInfinite(volume)
                || volume < 0) {
            return false;
        }

        if (high < low) {
            return false;
        }

        if (high < open || high < close) {
            return false;
        }

        if (low > open || low > close) {
            return false;
        }

        return true;
    }

    private boolean isFinitePositive(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value)
                && value > 0;
    }

    private synchronized boolean isCurrentRequest(
            long requestId
    ) {
        return !stopped
                && requestId == requestGeneration;
    }

    private void notifyCandles(
            String symbol,
            String timeframe,
            List<Candle> candles,
            long requestId
    ) {
        if (!isCurrentRequest(requestId)) {
            return;
        }

        try {
            callback.onCandles(
                    symbol,
                    timeframe,
                    new ArrayList<>(candles)
            );
        } catch (RuntimeException ignored) {
            // Isolate callback failures.
        }
    }

    private void notifySignal(
            Signal signal,
            long requestId
    ) {
        if (!isCurrentRequest(requestId)) {
            return;
        }

        try {
            callback.onSignal(signal);
        } catch (RuntimeException ignored) {
            // Isolate callback failures.
        }
    }

    private void notifyErrorIfCurrent(
            long requestId,
            String message
    ) {
        if (isCurrentRequest(requestId)) {
            notifyError(message);
        }
    }

    private void notifyError(String message) {

        if (callback == null) {
            return;
        }

        try {

            callback.onError(
                    message == null
                            || message.trim().isEmpty()
                            ? "UNKNOWN MARKET DATA ERROR"
                            : message
            );

        } catch (RuntimeException ignored) {
            // Keep callback failures isolated.
        }
    }

    public synchronized void stop() {

        if (stopped) {
            return;
        }

        stopped = true;
        requestGeneration++;

        handler.removeCallbacksAndMessages(null);

        marketDataManager.stop();
    }
}
