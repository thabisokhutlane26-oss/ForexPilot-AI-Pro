package com.forexpilot.aipro;

import java.util.List;

public final class SignalEngine {

    private static final int MIN_CANDLES = 60;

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
        String safeSymbol = (symbol == null || symbol.trim().isEmpty())
                ? "UNKNOWN" : symbol.trim();
        String safeTimeframe = (timeframe == null || timeframe.trim().isEmpty())
                ? "UNKNOWN" : timeframe.trim();

        if ("UNKNOWN".equals(safeSymbol) || "UNKNOWN".equals(safeTimeframe)) {
            return createWaitSignal(safeSymbol, safeTimeframe, Double.NaN, "INVALID MARKET");
        }

        double fallbackEntry = extractLatestValidClose(candles);

        if (candles == null || candles.size() < MIN_CANDLES) {
            return createWaitSignal(
                    safeSymbol, safeTimeframe, fallbackEntry, "INSUFFICIENT LIVE DATA"
            );
        }

        if (!hasValidOhlcValues(candles)) {
            return createWaitSignal(
                    safeSymbol, safeTimeframe, fallbackEntry, "INVALID MARKET CANDLES"
            );
        }

        double entry = candles.get(candles.size() - 1).getClose();

        double fastEma = IndicatorEngine.ema(candles, FAST_EMA);
        double slowEma = IndicatorEngine.ema(candles, SLOW_EMA);
        double rsi = IndicatorEngine.rsi(candles, RSI_PERIOD);
        double atr = IndicatorEngine.atr(candles, ATR_PERIOD);
        double momentum = IndicatorEngine.momentum(candles, MOMENTUM_PERIOD);
        String trend = IndicatorEngine.trend(candles, FAST_EMA, SLOW_EMA);

        double[] macd = calculateMacd(
                candles, MACD_FAST, MACD_SLOW, MACD_SIGNAL
        );

        double macdLine = macd[0];
        double macdSignal = macd[1];

        if (!isFinite(entry) || entry <= 0.0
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

            String safeTrend = (trend == null || trend.trim().isEmpty())
                    ? "CALCULATION DATA UNAVAILABLE" : trend;
            return createWaitSignal(safeSymbol, safeTimeframe, entry, safeTrend);
        }

        int buyScore = 0;
        int sellScore = 0;

        // 1. EMA trend confirmation.
        if (fastEma > slowEma) {
            buyScore++;
        } else if (fastEma < slowEma) {
            sellScore++;
        }

        // 2. RSI confirmation (50 is neutral).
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
                    safeSymbol,
                    safeTimeframe,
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
                    safeSymbol, safeTimeframe, entry, "INVALID STOP LOSS"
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
                    safeSymbol, safeTimeframe, entry, "INVALID TRADE LEVELS"
            );
        }

        return new Signal(
                safeSymbol,
                safeTimeframe,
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

    private static double extractLatestValidClose(List<Candle> candles) {
        if (candles == null || candles.isEmpty()) {
            return Double.NaN;
        }
        for (int i = candles.size() - 1; i >= 0; i--) {
            Candle c = candles.get(i);
            if (c != null && isFinite(c.getClose()) && c.getClose() > 0.0) {
                return c.getClose();
            }
        }
        return Double.NaN;
    }

    private static boolean hasValidOhlcValues(List<Candle> candles) {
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
        double fastMult = 2.0 / (fastPeriod + 1.0);
        double slowMult = 2.0 / (slowPeriod + 1.0);

        double fastEma = 0.0;
        double slowEma = 0.0;

        for (int i = 0; i < slowPeriod; i++) {
            double c = candles.get(i).getClose();
            if (i == 0) {
                fastEma = c;
                slowEma = c;
            } else {
                fastEma = (c - fastEma) * fastMult + fastEma;
                slowEma = (c - slowEma) * slowMult + slowEma;
            }
        }

        double[] macdSeries = new double[size - slowPeriod + 1];
        int idx = 0;
        macdSeries[idx++] = fastEma - slowEma;

        for (int i = slowPeriod; i < size; i++) {
            double c = candles.get(i).getClose();
            fastEma = (c - fastEma) * fastMult + fastEma;
            slowEma = (c - slowEma) * slowMult + slowEma;
            macdSeries[idx++] = fastEma - slowEma;
        }

        if (idx < signalPeriod) {
            return new double[]{Double.NaN, Double.NaN};
        }

        double signalSum = 0.0;
        for (int i = 0; i < signalPeriod; i++) {
            signalSum += macdSeries[i];
        }

        double signalLine = signalSum / signalPeriod;
        double sigMult = 2.0 / (signalPeriod + 1.0);

        for (int i = signalPeriod; i < idx; i++) {
            signalLine = (macdSeries[i] - signalLine) * sigMult + signalLine;
        }

        double latestMacd = macdSeries[idx - 1];

        if (!isFinite(latestMacd) || !isFinite(signalLine)) {
            return new double[]{Double.NaN, Double.NaN};
        }

        return new double[]{latestMacd, signalLine};
    }

    private static Signal createWaitSignal(
            String symbol,
            String timeframe,
            double entry,
            String trendLabel
    ) {
        return new Signal(
                symbol,
                timeframe,
                Signal.Direction.WAIT,
                entry,
                Double.NaN,
                Double.NaN,
                Double.NaN,
                Double.NaN,
                Double.NaN,
                Double.NaN,
                trendLabel,
                System.currentTimeMillis()
        );
    }

    private static boolean isFinite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
