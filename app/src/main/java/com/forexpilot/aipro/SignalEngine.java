package com.forexpilot.aipro;

import java.util.List;

public final class SignalEngine {

    private static final int FAST_EMA = 20;
    private static final int SLOW_EMA = 50;
    private static final int RSI_PERIOD = 14;
    private static final int ATR_PERIOD = 14;
    private static final int MOMENTUM_PERIOD = 5;

    private static final int MACD_FAST = 12;
    private static final int MACD_SLOW = 26;
    private static final int MACD_SIGNAL = 9;

    private static final double BUY_RSI_MIN = 50.0;
    private static final double BUY_RSI_MAX = 70.0;
    private static final double SELL_RSI_MIN = 30.0;
    private static final double SELL_RSI_MAX = 50.0;

    private SignalEngine() {
    }

    public static Signal analyze(
            String symbol,
            String timeframe,
            List<Candle> candles
    ) {
        if (symbol == null || symbol.trim().isEmpty()
                || timeframe == null || timeframe.trim().isEmpty()) {
            return createWaitSignal(symbol, timeframe, "INVALID MARKET");
        }

        if (candles == null || candles.size() < 60) {
            return createWaitSignal(
                    symbol, timeframe, "INSUFFICIENT LIVE DATA"
            );
        }

        if (!validCandles(candles)) {
            return createWaitSignal(
                    symbol, timeframe, "INVALID MARKET CANDLES"
            );
        }

        double entry = candles.get(candles.size() - 1).getClose();

        double fastEma = IndicatorEngine.ema(candles, FAST_EMA);
        double slowEma = IndicatorEngine.ema(candles, SLOW_EMA);
        double rsi = IndicatorEngine.rsi(candles, RSI_PERIOD);
        double atr = IndicatorEngine.atr(candles, ATR_PERIOD);
        double momentum = IndicatorEngine.momentum(
                candles, MOMENTUM_PERIOD
        );

        String trend = IndicatorEngine.trend(
                candles, FAST_EMA, SLOW_EMA
        );

        double[] macd = calculateMacd(
                candles, MACD_FAST, MACD_SLOW, MACD_SIGNAL
        );

        double macdLine = macd[0];
        double macdSignal = macd[1];

        if (!isFinite(entry)
                || !isFinite(fastEma)
                || !isFinite(slowEma)
                || !isFinite(rsi)
                || !isFinite(atr)
                || !isFinite(momentum)
                || !isFinite(macdLine)
                || !isFinite(macdSignal)
                || atr <= 0.0
                || rsi < 0.0
                || rsi > 100.0) {

            return createWaitSignal(
                    symbol, timeframe, "CALCULATION DATA UNAVAILABLE"
            );
        }

        int buyScore = 0;
        int sellScore = 0;

        // 1. EMA trend confirmation.
        if (fastEma > slowEma) {
            buyScore++;
        } else if (fastEma < slowEma) {
            sellScore++;
        }

        // 2. RSI confirmation.
        // RSI 50 is neutral and cannot confirm either direction.
        if (rsi > BUY_RSI_MIN && rsi <= BUY_RSI_MAX) {
            buyScore++;
        } else if (rsi >= SELL_RSI_MIN && rsi < SELL_RSI_MAX) {
            sellScore++;
        }

        // 3. Momentum confirmation.
        if (momentum > 0.0) {
            buyScore++;
        } else if (momentum < 0.0) {
            sellScore++;
        }

        // 4. MACD confirmation.
        if (macdLine > macdSignal && macdLine > 0.0) {
            buyScore++;
        } else if (macdLine < macdSignal && macdLine < 0.0) {
            sellScore++;
        }

        Signal.Direction direction = Signal.Direction.WAIT;

        if (buyScore >= 3 && buyScore > sellScore) {
            direction = Signal.Direction.BUY;
        } else if (sellScore >= 3 && sellScore > buyScore) {
            direction = Signal.Direction.SELL;
        }

        if (direction == Signal.Direction.WAIT) {
            return new Signal(
                    symbol,
                    timeframe,
                    Signal.Direction.WAIT,
                    entry,
                    Double.NaN,
                    Double.NaN,
                    Double.NaN,
                    Double.NaN,
                    rsi,
                    atr,
                    trend,
                    System.currentTimeMillis()
            );
        }

        double stopLoss = TradeLevelEngine.calculateStopLoss(
                direction, entry, atr
        );

        if (!isFinite(stopLoss) || stopLoss <= 0.0) {
            return createWaitSignal(
                    symbol, timeframe, "INVALID STOP LOSS"
            );
        }

        double tp1 = TradeLevelEngine.calculateTakeProfit1(
                direction, entry, stopLoss
        );

        double tp2 = TradeLevelEngine.calculateTakeProfit2(
                direction, entry, stopLoss
        );

        double tp3 = TradeLevelEngine.calculateTakeProfit3(
                direction, entry, stopLoss
        );

        if (!validTradeLevels(direction, entry, stopLoss, tp1, tp2, tp3)) {
            return createWaitSignal(
                    symbol, timeframe, "INVALID TRADE LEVELS"
            );
        }

        return new Signal(
                symbol,
                timeframe,
                direction,
                entry,
                stopLoss,
                tp1,
                tp2,
                tp3,
                rsi,
                atr,
                trend,
                System.currentTimeMillis()
        );
    }

    private static boolean validCandles(List<Candle> candles) {
        long previousTimestamp = Long.MIN_VALUE;

        for (Candle candle : candles) {
            if (candle == null) {
                return false;
            }

            double open = candle.getOpen();
            double high = candle.getHigh();
            double low = candle.getLow();
            double close = candle.getClose();

            if (!isFinite(open) || !isFinite(high)
                    || !isFinite(low) || !isFinite(close)
                    || open <= 0.0 || high <= 0.0
                    || low <= 0.0 || close <= 0.0) {
                return false;
            }

            if (high < low || high < open || high < close
                    || low > open || low > close) {
                return false;
            }

            long timestamp = candle.getTimestamp();

            if (timestamp < previousTimestamp) {
                return false;
            }

            previousTimestamp = timestamp;
        }

        return true;
    }

    private static boolean validTradeLevels(
            Signal.Direction direction,
            double entry,
            double stopLoss,
            double tp1,
            double tp2,
            double tp3
    ) {
        if (!isFinite(entry) || !isFinite(stopLoss)
                || !isFinite(tp1) || !isFinite(tp2)
                || !isFinite(tp3)) {
            return false;
        }

        if (entry <= 0.0 || stopLoss <= 0.0
                || tp1 <= 0.0 || tp2 <= 0.0 || tp3 <= 0.0) {
            return false;
        }

        if (direction == Signal.Direction.BUY) {
            return stopLoss < entry
                    && tp1 > entry
                    && tp2 > tp1
                    && tp3 > tp2;
        }

        if (direction == Signal.Direction.SELL) {
            return stopLoss > entry
                    && tp1 < entry
                    && tp2 < tp1
                    && tp3 < tp2;
        }

        return false;
    }

    private static double[] calculateMacd(
            List<Candle> candles,
            int fastPeriod,
            int slowPeriod,
            int signalPeriod
    ) {
        if (candles == null
                || fastPeriod <= 0
                || slowPeriod <= fastPeriod
                || signalPeriod <= 0
                || candles.size() < slowPeriod + signalPeriod) {
            return new double[]{Double.NaN, Double.NaN};
        }

        int size = candles.size();
        double[] values = new double[size];
        int validCount = 0;

        for (int i = 0; i < size; i++) {
            if (i + 1 < slowPeriod) {
                continue;
            }

            List<Candle> subset = candles.subList(0, i + 1);

            double fast = IndicatorEngine.ema(subset, fastPeriod);
            double slow = IndicatorEngine.ema(subset, slowPeriod);

            if (!isFinite(fast) || !isFinite(slow)) {
                return new double[]{Double.NaN, Double.NaN};
            }

            values[validCount++] = fast - slow;
        }

        if (validCount < signalPeriod) {
            return new double[]{Double.NaN, Double.NaN};
        }

        double signal = 0.0;

        for (int i = 0; i < signalPeriod; i++) {
            signal += values[i];
        }

        signal /= signalPeriod;

        double multiplier = 2.0 / (signalPeriod + 1.0);

        for (int i = signalPeriod; i < validCount; i++) {
            signal += (values[i] - signal) * multiplier;
        }

        double latest = values[validCount - 1];

        if (!isFinite(latest) || !isFinite(signal)) {
            return new double[]{Double.NaN, Double.NaN};
        }

        return new double[]{latest, signal};
    }

    private static Signal createWaitSignal(
            String symbol,
            String timeframe,
            String reason
    ) {
        return new Signal(
                symbol == null ? "UNKNOWN" : symbol,
                timeframe == null ? "UNKNOWN" : timeframe,
                Signal.Direction.WAIT,
                Double.NaN,
                Double.NaN,
                Double.NaN,
                Double.NaN,
                Double.NaN,
                Double.NaN,
                Double.NaN,
                reason,
                System.currentTimeMillis()
        );
    }

    private static boolean isFinite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
