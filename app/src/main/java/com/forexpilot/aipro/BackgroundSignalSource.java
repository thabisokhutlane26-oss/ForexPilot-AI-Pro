package com.forexpilot.aipro;

import java.util.List;

/**
 * Adapts market data / signal scanning to {@link BackgroundScanner.ScannerSource}.
 *
 * Uses {@link MarketDataProvider} when available to fetch candles and analyze
 * a {@link Signal} directly via {@link SignalEngine}, and provides a clean
 * fallback if only {@link SignalRepository} is supplied.
 */
public class BackgroundSignalSource
        implements BackgroundScanner.ScannerSource {

    private final SignalRepository signalRepository;
    private final MarketDataProvider marketDataProvider;

    public BackgroundSignalSource(SignalRepository signalRepository) {
        this.signalRepository = signalRepository;
        this.marketDataProvider = null;
    }

    public BackgroundSignalSource(
            SignalRepository signalRepository,
            MarketDataProvider marketDataProvider
    ) {
        this.signalRepository = signalRepository;
        this.marketDataProvider = marketDataProvider;
    }

    @Override
    public void requestSignal(
            String market,
            String timeframe,
            BackgroundScanner.SignalCallback callback
    ) {
        if (callback == null) {
            return;
        }

        if (market == null || market.trim().isEmpty()
                || timeframe == null || timeframe.trim().isEmpty()) {
            callback.onError("INVALID MARKET OR TIMEFRAME");
            return;
        }

        final String cleanMarket = market.trim();
        final String cleanTimeframe = timeframe.trim();

        if (marketDataProvider != null) {
            marketDataProvider.requestCandles(
                    cleanMarket,
                    cleanTimeframe,
                    new MarketDataManager.MarketDataCallback() {
                        @Override
                        public void onCandlesReceived(List<Candle> candles) {
                            if (candles == null || candles.isEmpty()) {
                                callback.onError("NO CANDLE DATA");
                                return;
                            }

                            try {
                                Signal signal = SignalEngine.analyze(
                                        cleanMarket,
                                        cleanTimeframe,
                                        candles
                                );
                                if (signal == null) {
                                    callback.onError("EMPTY SIGNAL RESULT");
                                } else {
                                    callback.onSignal(signal);
                                }
                            } catch (RuntimeException ex) {
                                callback.onError("SIGNAL ANALYSIS FAILED");
                            }
                        }

                        @Override
                        public void onPriceReceived(double price) {
                            // Candle callback delivers full OHLC series for analysis.
                        }

                        @Override
                        public void onError(String message) {
                            callback.onError(
                                    (message == null || message.trim().isEmpty())
                                            ? "MARKET DATA ERROR"
                                            : message.trim()
                            );
                        }
                    }
            );
            return;
        }

        if (signalRepository == null) {
            callback.onError("SIGNAL SOURCE NOT CONFIGURED");
            return;
        }

        try {
            signalRepository.requestSignal(cleanMarket, cleanTimeframe);
            callback.onError("BACKGROUND SCAN REQUIRES MARKET DATA PROVIDER");
        } catch (RuntimeException ex) {
            callback.onError("SIGNAL REPOSITORY REQUEST FAILED");
        }
    }
}
