package com.forexpilot.aipro;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class BackgroundScanner {

    public interface ScanCallback {
        void onScanStarted();

        void onTimeframeResult(
                String market,
                String timeframe,
                Signal signal
        );

        void onScanCompleted(
                String market,
                List<Signal> signals
        );

        void onScanError(
                String market,
                String timeframe,
                String message
        );
    }

    public interface ScannerSource {
        void requestSignal(
                String market,
                String timeframe,
                SignalCallback callback
        );
    }

    public interface SignalCallback {
        void onSignal(Signal signal);
        void onError(String message);
    }

    private static final long DEFAULT_SCAN_INTERVAL =
            5L * 60L * 1000L;

    private static final long REQUEST_TIMEOUT =
            25L * 1000L;

    private static final List<String> TIMEFRAMES =
            Collections.unmodifiableList(Arrays.asList(
                    "5M", "15M", "30M", "1H", "4H", "1D"
            ));

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private final ScannerSource source;

    private ScanCallback callback;

    private String market;

    private long scanInterval =
            DEFAULT_SCAN_INTERVAL;

    private boolean running;
    private boolean scanInProgress;
    private boolean oneShotScan;

    private int timeframeIndex;

    // Invalidates callbacks from old scans.
    private long generation;

    private final List<Signal> scanResults =
            new ArrayList<>();

    private final Runnable scheduledScan =
            new Runnable() {
        @Override
        public void run() {
            if (running) {
                beginScan(false);
            }
        }
    };

    public BackgroundScanner(ScannerSource source) {
        this.source = source;
    }

    public void setCallback(ScanCallback callback) {
        this.callback = callback;
    }

    public void setMarket(String market) {
        if (market == null || market.trim().isEmpty()) {
            return;
        }

        String newMarket = market.trim();

        if (this.market == null
                || !newMarket.equalsIgnoreCase(this.market)) {

            this.market = newMarket;

            generation++;

            scanInProgress = false;
            oneShotScan = false;
            timeframeIndex = 0;

            scanResults.clear();

            handler.removeCallbacksAndMessages(null);

            if (running) {
                scheduleNextScan(0L);
            }
        }
    }

    public String getMarket() {
        return market;
    }

    public void setScanInterval(long milliseconds) {
        if (milliseconds > 0) {
            scanInterval = milliseconds;
        }
    }

    public long getScanInterval() {
        return scanInterval;
    }

    public List<String> getTimeframes() {
        return TIMEFRAMES;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isScanInProgress() {
        return scanInProgress;
    }

    public void start() {
        if (running
                || source == null
                || market == null
                || market.trim().isEmpty()) {
            return;
        }

        running = true;
        scheduleNextScan(0L);
    }

    public void stop() {
        running = false;
        oneShotScan = false;
        scanInProgress = false;

        generation++;

        handler.removeCallbacksAndMessages(null);

        timeframeIndex = 0;
        scanResults.clear();
    }

    /**
     * Starts one scan immediately.
     */
    public void scanNow() {
        if (source == null
                || market == null
                || market.trim().isEmpty()
                || scanInProgress) {
            return;
        }

        handler.removeCallbacks(scheduledScan);

        beginScan(!running);
    }

    private void scheduleNextScan(long delay) {
        if (!running) {
            return;
        }

        handler.removeCallbacks(scheduledScan);

        handler.postDelayed(
                scheduledScan,
                Math.max(0L, delay)
        );
    }

    private void beginScan(boolean oneShot) {
        if (scanInProgress
                || source == null
                || market == null
                || market.trim().isEmpty()) {
            return;
        }

        if (!running && !oneShot) {
            return;
        }

        scanInProgress = true;
        oneShotScan = oneShot;

        timeframeIndex = 0;
        scanResults.clear();

        final long scanToken = ++generation;

        if (callback != null) {
            try {
                callback.onScanStarted();
            } catch (RuntimeException ignored) {
                // A UI callback must not stop scanning.
            }
        }

        requestNextTimeframe(scanToken);
    }

    private void requestNextTimeframe(
            final long scanToken
    ) {
        if (!isCurrentScan(scanToken)) {
            return;
        }

        if (timeframeIndex >= TIMEFRAMES.size()) {
            finishScan(scanToken);
            return;
        }

        final String currentMarket = market;

        final String timeframe =
                TIMEFRAMES.get(timeframeIndex);

        final AtomicBoolean requestFinished =
                new AtomicBoolean(false);

        /*
         * If the data provider never returns a result,
         * skip this timeframe and continue the scan.
         */
        final Runnable timeoutRunnable = () -> {

            if (!isCurrentScan(scanToken)
                    || !requestFinished.compareAndSet(
                    false, true)) {
                return;
            }

            reportTimeframeError(
                    currentMarket,
                    timeframe,
                    "TIMEFRAME REQUEST TIMED OUT"
            );

            timeframeIndex++;

            requestNextTimeframe(scanToken);
        };

        handler.postDelayed(
                timeoutRunnable,
                REQUEST_TIMEOUT
        );

        try {

            source.requestSignal(
                    currentMarket,
                    timeframe,
                    new SignalCallback() {

                @Override
                public void onSignal(Signal signal) {

                    if (!requestFinished.compareAndSet(
                            false, true)) {
                        return;
                    }

                    handler.removeCallbacks(timeoutRunnable);

                    handler.post(() -> {

                        if (!isCurrentScan(scanToken)
                                || !currentMarket.equals(market)) {
                            return;
                        }

                        if (signal == null) {

                            reportTimeframeError(
                                    currentMarket,
                                    timeframe,
                                    "EMPTY SIGNAL RESULT"
                            );

                        } else if (
                                !currentMarket.equalsIgnoreCase(
                                        signal.getSymbol())
                                || !timeframe.equalsIgnoreCase(
                                        signal.getTimeframe())) {

                            reportTimeframeError(
                                    currentMarket,
                                    timeframe,
                                    "IGNORED MISMATCHED SCAN RESULT"
                            );

                        } else {

                            scanResults.add(signal);

                            notifyTimeframeResult(
                                    currentMarket,
                                    timeframe,
                                    signal
                            );
                        }

                        timeframeIndex++;

                        requestNextTimeframe(scanToken);
                    });
                }

                @Override
                public void onError(String message) {

                    if (!requestFinished.compareAndSet(
                            false, true)) {
                        return;
                    }

                    handler.removeCallbacks(timeoutRunnable);

                    handler.post(() -> {

                        if (!isCurrentScan(scanToken)
                                || !currentMarket.equals(market)) {
                            return;
                        }

                        reportTimeframeError(
                                currentMarket,
                                timeframe,
                                message == null
                                        ? "SCAN ERROR"
                                        : message
                        );

                        timeframeIndex++;

                        requestNextTimeframe(scanToken);
                    });
                }
            });

        } catch (RuntimeException exception) {

            if (!requestFinished.compareAndSet(
                    false, true)) {
                return;
            }

            handler.removeCallbacks(timeoutRunnable);

            if (!isCurrentScan(scanToken)) {
                return;
            }

            reportTimeframeError(
                    currentMarket,
                    timeframe,
                    "SCAN REQUEST FAILED"
            );

            timeframeIndex++;

            requestNextTimeframe(scanToken);
        }
    }

    private boolean isCurrentScan(long scanToken) {
        return scanInProgress
                && generation == scanToken
                && (running || oneShotScan);
    }

    private void notifyTimeframeResult(
            String currentMarket,
            String timeframe,
            Signal signal
    ) {
        if (callback == null) {
            return;
        }

        try {
            callback.onTimeframeResult(
                    currentMarket,
                    timeframe,
                    signal
            );
        } catch (RuntimeException ignored) {
            // Continue with remaining timeframes.
        }
    }

    private void reportTimeframeError(
            String currentMarket,
            String timeframe,
            String message
    ) {
        if (callback == null) {
            return;
        }

        try {
            callback.onScanError(
                    currentMarket,
                    timeframe,
                    message
            );
        } catch (RuntimeException ignored) {
            // Continue with remaining timeframes.
        }
    }

    private void finishScan(long scanToken) {

        if (!isCurrentScan(scanToken)) {
            return;
        }

        scanInProgress = false;

        final String completedMarket = market;

        List<Signal> completedResults =
                new ArrayList<>(scanResults);

        if (callback != null) {
            try {
                callback.onScanCompleted(
                        completedMarket,
                        Collections.unmodifiableList(
                                completedResults
                        )
                );
            } catch (RuntimeException ignored) {
                // Still schedule the next scan.
            }
        }

        scanResults.clear();

        oneShotScan = false;

        if (running) {
            scheduleNextScan(scanInterval);
        }
    }
}
