package com.forexpilot.aipro;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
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

    private final Object lock = new Object();

    private final Handler handler =
            new Handler(Looper.getMainLooper());

    private final ScannerSource source;

    private volatile ScanCallback callback;
    private volatile String market;
    private volatile long scanInterval = DEFAULT_SCAN_INTERVAL;

    private boolean running;
    private boolean scanInProgress;
    private boolean oneShotScan;

    private int timeframeIndex;
    private long generation;

    private final List<Signal> scanResults = new ArrayList<>();

    private final Runnable scheduledScan = new Runnable() {
        @Override
        public void run() {
            synchronized (lock) {
                if (running && !scanInProgress) {
                    beginScanLocked(false);
                }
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

        String newMarket = market.trim().toUpperCase(Locale.US);

        synchronized (lock) {
            if (this.market == null || !newMarket.equalsIgnoreCase(this.market)) {
                this.market = newMarket;

                generation++;
                scanInProgress = false;
                oneShotScan = false;
                timeframeIndex = 0;
                scanResults.clear();

                handler.removeCallbacksAndMessages(null);

                if (running) {
                    scheduleNextScanLocked(0L);
                }
            }
        }
    }

    public String getMarket() {
        return market;
    }

    public void setScanInterval(long milliseconds) {
        if (milliseconds > 0L) {
            synchronized (lock) {
                scanInterval = milliseconds;
                if (running && !scanInProgress) {
                    scheduleNextScanLocked(scanInterval);
                }
            }
        }
    }

    public long getScanInterval() {
        return scanInterval;
    }

    public List<String> getTimeframes() {
        return TIMEFRAMES;
    }

    public boolean isRunning() {
        synchronized (lock) {
            return running;
        }
    }

    public boolean isScanInProgress() {
        synchronized (lock) {
            return scanInProgress;
        }
    }

    public void start() {
        synchronized (lock) {
            String currentMarket = market;
            if (running
                    || source == null
                    || currentMarket == null
                    || currentMarket.trim().isEmpty()) {
                return;
            }

            running = true;
            scheduleNextScanLocked(0L);
        }
    }

    public void stop() {
        synchronized (lock) {
            running = false;
            oneShotScan = false;
            scanInProgress = false;

            generation++;

            handler.removeCallbacksAndMessages(null);

            timeframeIndex = 0;
            scanResults.clear();
        }
    }

    /**
     * Starts one scan immediately.
     */
    public void scanNow() {
        synchronized (lock) {
            String currentMarket = market;
            if (source == null
                    || currentMarket == null
                    || currentMarket.trim().isEmpty()
                    || scanInProgress) {
                return;
            }

            handler.removeCallbacks(scheduledScan);
            beginScanLocked(!running);
        }
    }

    private void scheduleNextScanLocked(long delay) {
        if (!running) {
            return;
        }

        handler.removeCallbacks(scheduledScan);
        handler.postDelayed(scheduledScan, Math.max(0L, delay));
    }

    private void beginScanLocked(boolean oneShot) {
        String currentMarket = market;
        if (scanInProgress
                || source == null
                || currentMarket == null
                || currentMarket.trim().isEmpty()) {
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

        handler.post(() -> {
            synchronized (lock) {
                if (!isCurrentScanLocked(scanToken)) {
                    return;
                }
            }
            notifyScanStarted();
        });

        requestNextTimeframeOnMain(scanToken);
    }

    private void requestNextTimeframeOnMain(final long scanToken) {
        handler.post(() -> {
            final String currentMarket;
            final String timeframe;
            final int currentIndex;

            synchronized (lock) {
                if (!isCurrentScanLocked(scanToken)) {
                    return;
                }

                if (timeframeIndex >= TIMEFRAMES.size()) {
                    finishScanLocked(scanToken);
                    return;
                }

                String activeMarket = market;
                if (activeMarket == null || activeMarket.trim().isEmpty()) {
                    finishScanLocked(scanToken);
                    return;
                }

                currentMarket = activeMarket;
                currentIndex = timeframeIndex;
                timeframe = TIMEFRAMES.get(currentIndex);
            }

            final AtomicBoolean requestFinished = new AtomicBoolean(false);

            final Runnable timeoutRunnable = () -> {
                if (!requestFinished.compareAndSet(false, true)) {
                    return;
                }

                synchronized (lock) {
                    if (!isCurrentScanLocked(scanToken)
                            || timeframeIndex != currentIndex
                            || !currentMarket.equalsIgnoreCase(market)) {
                        return;
                    }

                    timeframeIndex++;
                }

                reportTimeframeError(
                        currentMarket,
                        timeframe,
                        "TIMEFRAME REQUEST TIMED OUT"
                );
                requestNextTimeframeOnMain(scanToken);
            };

            handler.postDelayed(timeoutRunnable, REQUEST_TIMEOUT);

            try {
                source.requestSignal(
                        currentMarket,
                        timeframe,
                        new SignalCallback() {

                            @Override
                            public void onSignal(Signal signal) {
                                if (!requestFinished.compareAndSet(false, true)) {
                                    return;
                                }

                                handler.removeCallbacks(timeoutRunnable);

                                handler.post(() -> {
                                    boolean validResult = false;
                                    String errorMessage = null;

                                    synchronized (lock) {
                                        if (!isCurrentScanLocked(scanToken)
                                                || timeframeIndex != currentIndex
                                                || !currentMarket.equalsIgnoreCase(market)) {
                                            return;
                                        }

                                        if (signal == null) {
                                            errorMessage = "EMPTY SIGNAL RESULT";
                                        } else if (signal.getSymbol() == null
                                                || signal.getTimeframe() == null
                                                || !currentMarket.equalsIgnoreCase(
                                                        signal.getSymbol().trim())
                                                || !timeframe.equalsIgnoreCase(
                                                        signal.getTimeframe().trim())) {
                                            errorMessage = "IGNORED MISMATCHED SCAN RESULT";
                                        } else {
                                            scanResults.add(signal);
                                            validResult = true;
                                        }

                                        timeframeIndex++;
                                    }

                                    if (validResult) {
                                        notifyTimeframeResult(
                                                currentMarket,
                                                timeframe,
                                                signal
                                        );
                                    } else {
                                        reportTimeframeError(
                                                currentMarket,
                                                timeframe,
                                                errorMessage
                                        );
                                    }

                                    requestNextTimeframeOnMain(scanToken);
                                });
                            }

                            @Override
                            public void onError(String message) {
                                if (!requestFinished.compareAndSet(false, true)) {
                                    return;
                                }

                                handler.removeCallbacks(timeoutRunnable);

                                handler.post(() -> {
                                    String safeError = (message == null || message.trim().isEmpty())
                                            ? "SCAN ERROR"
                                            : message.trim();

                                    synchronized (lock) {
                                        if (!isCurrentScanLocked(scanToken)
                                                || timeframeIndex != currentIndex
                                                || !currentMarket.equalsIgnoreCase(market)) {
                                            return;
                                        }

                                        timeframeIndex++;
                                    }

                                    reportTimeframeError(
                                            currentMarket,
                                            timeframe,
                                            safeError
                                    );
                                    requestNextTimeframeOnMain(scanToken);
                                });
                            }
                        });

            } catch (RuntimeException exception) {
                if (!requestFinished.compareAndSet(false, true)) {
                    return;
                }

                handler.removeCallbacks(timeoutRunnable);

                synchronized (lock) {
                    if (!isCurrentScanLocked(scanToken)
                            || timeframeIndex != currentIndex
                            || !currentMarket.equalsIgnoreCase(market)) {
                        return;
                    }

                    timeframeIndex++;
                }

                reportTimeframeError(
                        currentMarket,
                        timeframe,
                        "SCAN REQUEST FAILED"
                );
                requestNextTimeframeOnMain(scanToken);
            }
        });
    }

    private boolean isCurrentScanLocked(long scanToken) {
        return scanInProgress
                && generation == scanToken
                && (running || oneShotScan);
    }

    private void notifyScanStarted() {
        ScanCallback activeCallback = callback;
        if (activeCallback == null) {
            return;
        }

        try {
            activeCallback.onScanStarted();
        } catch (RuntimeException ignored) {
            // A UI callback must not stop scanning.
        }
    }

    private void notifyTimeframeResult(
            String currentMarket,
            String timeframe,
            Signal signal
    ) {
        ScanCallback activeCallback = callback;
        if (activeCallback == null) {
            return;
        }

        try {
            activeCallback.onTimeframeResult(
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
        ScanCallback activeCallback = callback;
        if (activeCallback == null) {
            return;
        }

        try {
            activeCallback.onScanError(
                    currentMarket,
                    timeframe,
                    message
            );
        } catch (RuntimeException ignored) {
            // Continue with remaining timeframes.
        }
    }

    private void finishScanLocked(long scanToken) {
        if (!isCurrentScanLocked(scanToken)) {
            return;
        }

        scanInProgress = false;

        final String completedMarket = market;
        final List<Signal> completedResults = Collections.unmodifiableList(
                new ArrayList<>(scanResults)
        );
        final boolean shouldScheduleNext = running;
        final long nextDelay = scanInterval;

        scanResults.clear();
        oneShotScan = false;

        ScanCallback activeCallback = callback;
        if (activeCallback != null) {
            try {
                activeCallback.onScanCompleted(
                        completedMarket,
                        completedResults
                );
            } catch (RuntimeException ignored) {
                // Still schedule the next scan.
            }
        }

        if (shouldScheduleNext) {
            scheduleNextScanLocked(nextDelay);
        }
    }
}
