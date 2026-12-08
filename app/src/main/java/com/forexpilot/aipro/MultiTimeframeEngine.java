package com.forexpilot.aipro;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MultiTimeframeEngine {

    private static final int EXPECTED_TIMEFRAMES = 6;

    private static final String[] ORDERED_TIMEFRAMES = {
            "5M", "15M", "30M", "1H", "4H", "1D"
    };

    public static class TimeframeResult {

        private final String timeframe;
        private final Signal.Direction direction;
        private final String trend;
        private final double rsi;
        private final double atr;

        public TimeframeResult(
                String timeframe,
                Signal.Direction direction,
                String trend,
                double rsi,
                double atr
        ) {
            this.timeframe = normalizeTimeframe(timeframe);
            this.direction = direction == null ? Signal.Direction.WAIT : direction;
            this.trend = (trend == null || trend.trim().isEmpty())
                    ? "UNKNOWN" : trend.trim();
            this.rsi = rsi;
            this.atr = atr;
        }

        public String getTimeframe() {
            return timeframe;
        }

        public Signal.Direction getDirection() {
            return direction;
        }

        public String getTrend() {
            return trend;
        }

        public double getRsi() {
            return rsi;
        }

        public double getAtr() {
            return atr;
        }

        public boolean hasValidIndicators() {
            return !Double.isNaN(rsi) && !Double.isInfinite(rsi)
                    && rsi >= 0.0 && rsi <= 100.0
                    && !Double.isNaN(atr) && !Double.isInfinite(atr)
                    && atr > 0.0;
        }
    }

    public static class ConfluenceResult {

        private final int buyCount;
        private final int sellCount;
        private final int waitCount;
        private final Signal.Direction direction;
        private final int strength;

        public ConfluenceResult(
                int buyCount,
                int sellCount,
                int waitCount,
                Signal.Direction direction,
                int strength
        ) {
            this.buyCount = Math.max(0, buyCount);
            this.sellCount = Math.max(0, sellCount);
            this.waitCount = Math.max(0, waitCount);
            this.direction = direction == null ? Signal.Direction.WAIT : direction;
            this.strength = Math.max(0, strength);
        }

        public int getBuyCount() {
            return buyCount;
        }

        public int getSellCount() {
            return sellCount;
        }

        public int getWaitCount() {
            return waitCount;
        }

        public Signal.Direction getDirection() {
            return direction;
        }

        public int getStrength() {
            return strength;
        }
    }

    private MultiTimeframeEngine() {
        // Utility class
    }

    public static TimeframeResult analyzeTimeframe(
            String symbol,
            String timeframe,
            List<Candle> candles
    ) {
        String safeTf = normalizeTimeframe(timeframe);

        Signal signal = SignalEngine.analyze(symbol, safeTf, candles);

        if (signal == null) {
            return new TimeframeResult(
                    safeTf,
                    Signal.Direction.WAIT,
                    "UNKNOWN",
                    Double.NaN,
                    Double.NaN
            );
        }

        return new TimeframeResult(
                safeTf,
                signal.getDirection(),
                signal.getTrend(),
                signal.getRsi(),
                signal.getAtr()
        );
    }

    public static ConfluenceResult calculateConfluence(
            List<TimeframeResult> results
    ) {
        if (results == null || results.isEmpty()) {
            return new ConfluenceResult(
                    0,
                    0,
                    0,
                    Signal.Direction.WAIT,
                    0
            );
        }

        Map<String, TimeframeResult> uniqueByTf = new LinkedHashMap<>();
        int nullCount = 0;

        for (TimeframeResult result : results) {
            if (result == null) {
                nullCount++;
                continue;
            }
            String tfKey = normalizeTimeframe(result.getTimeframe());
            TimeframeResult existing = uniqueByTf.get(tfKey);
            if (existing == null
                    || (existing.getDirection() == Signal.Direction.WAIT
                    && result.getDirection() != Signal.Direction.WAIT)) {
                uniqueByTf.put(tfKey, result);
            }
        }

        int buyCount = 0;
        int sellCount = 0;
        int waitCount = nullCount;

        for (TimeframeResult result : uniqueByTf.values()) {
            Signal.Direction direction = result.getDirection();
            if (direction == Signal.Direction.BUY) {
                buyCount++;
            } else if (direction == Signal.Direction.SELL) {
                sellCount++;
            } else {
                waitCount++;
            }
        }

        boolean hasAllSix = hasAllExpectedTimeframes(uniqueByTf);
        if (!hasAllSix || uniqueByTf.size() < EXPECTED_TIMEFRAMES) {
            return new ConfluenceResult(
                    buyCount,
                    sellCount,
                    waitCount,
                    Signal.Direction.WAIT,
                    0
            );
        }

        Signal.Direction direction = Signal.Direction.WAIT;
        int strength = 0;

        if (buyCount >= 4 && buyCount > sellCount) {
            direction = Signal.Direction.BUY;
            strength = calculateStrength(buyCount, EXPECTED_TIMEFRAMES);
        } else if (sellCount >= 4 && sellCount > buyCount) {
            direction = Signal.Direction.SELL;
            strength = calculateStrength(sellCount, EXPECTED_TIMEFRAMES);
        }

        return new ConfluenceResult(
                buyCount,
                sellCount,
                waitCount,
                direction,
                strength
        );
    }

    private static boolean hasAllExpectedTimeframes(
            Map<String, TimeframeResult> uniqueByTf
    ) {
        for (String tf : ORDERED_TIMEFRAMES) {
            if (!uniqueByTf.containsKey(tf)) {
                return false;
            }
        }
        return true;
    }

    private static int calculateStrength(
            int directionalCount,
            int totalTimeframes
    ) {
        if (totalTimeframes <= 0 || directionalCount <= 0) {
            return 0;
        }

        if (directionalCount >= 5) {
            return 5;
        }

        if (directionalCount == 4) {
            return 4;
        }

        double ratio = (double) directionalCount / (double) totalTimeframes;
        if (ratio >= 0.83d) {
            return 5;
        }
        if (ratio >= 0.66d) {
            return 4;
        }
        return 0;
    }

    private static String normalizeTimeframe(String timeframe) {
        if (timeframe == null || timeframe.trim().isEmpty()) {
            return "UNKNOWN";
        }
        return timeframe.trim().toUpperCase(Locale.US);
    }
}
