package com.forexpilot.aipro;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ForexPilotIndicator {

    public enum SignalType {
        BUY,
        SELL,
        NONE
    }

    public static class Result {

        private final SignalType signalType;
        private final double trailingStop;
        private final double atr;
        private final double ema;
        private final double rsi;

        public Result(
                SignalType signalType,
                double trailingStop,
                double atr,
                double ema,
                double rsi
        ) {
            this.signalType = signalType == null ? SignalType.NONE : signalType;
            this.trailingStop = trailingStop;
            this.atr = atr;
            this.ema = ema;
            this.rsi = rsi;
        }

        public SignalType getSignalType() {
            return signalType;
        }

        public double getTrailingStop() {
            return trailingStop;
        }

        public double getAtr() {
            return atr;
        }

        public double getEma() {
            return ema;
        }

        public double getRsi() {
            return rsi;
        }
    }

    private static final int MIN_CANDLES = 30;
    private static final int ATR_PERIOD = 10;
    private static final int EMA_PERIOD = 20;
    private static final int RSI_PERIOD = 14;
    private static final int WARMUP_BARS = Math.max(
            ATR_PERIOD,
            Math.max(EMA_PERIOD, RSI_PERIOD)
    );

    /*
     * This controls how far the indicator's trailing stop
     * sits from price.
     *
     * It is intentionally an original ForexPilot parameter,
     * not copied from another indicator implementation.
     */
    private static final double TRAILING_MULTIPLIER = 1.5;

    private ForexPilotIndicator() {
    }

    public static List<Result> calculate(List<Candle> candles) {

        if (candles == null || candles.size() < MIN_CANDLES) {
            return Collections.emptyList();
        }

        Candle firstCandle = candles.get(0);
        if (!isValidCandle(firstCandle)) {
            return Collections.emptyList();
        }

        int size = candles.size();
        double[] atrSeries = computeAtrSeries(candles, ATR_PERIOD);
        double[] emaSeries = computeEmaSeries(candles, EMA_PERIOD);
        double[] rsiSeries = computeRsiSeries(candles, RSI_PERIOD);

        List<Result> results = new ArrayList<>(size);

        double previousTrailingStop = firstCandle.getClose();
        int previousTrend = 0;

        for (int i = 0; i < size; i++) {

            Candle candle = candles.get(i);
            if (!isValidCandle(candle)) {
                results.add(
                        new Result(
                                SignalType.NONE,
                                previousTrailingStop,
                                atrSeries[i],
                                emaSeries[i],
                                rsiSeries[i]
                        )
                );
                continue;
            }

            double close = candle.getClose();
            double atr = atrSeries[i];
            double ema = emaSeries[i];
            double rsi = rsiSeries[i];

            if (!isFinite(previousTrailingStop) || previousTrailingStop <= 0.0) {
                previousTrailingStop = close;
            }

            if (i < WARMUP_BARS) {
                results.add(
                        new Result(
                                SignalType.NONE,
                                close,
                                atr,
                                ema,
                                rsi
                        )
                );
                previousTrailingStop = close;
                continue;
            }

            double safeAtr = isFinite(atr) && atr > 0.0 ? atr : 0.0;
            double distance = safeAtr * TRAILING_MULTIPLIER;

            double trailingStop;
            if (close > previousTrailingStop) {
                trailingStop = Math.max(
                        previousTrailingStop,
                        close - distance
                );
            } else {
                trailingStop = Math.min(
                        previousTrailingStop,
                        close + distance
                );
            }

            if (!isFinite(trailingStop) || trailingStop <= 0.0) {
                trailingStop = close;
            }

            int currentTrend;
            if (close > trailingStop) {
                currentTrend = 1;
            } else if (close < trailingStop) {
                currentTrend = -1;
            } else {
                currentTrend = previousTrend;
            }

            SignalType signalType = SignalType.NONE;

            /*
             * A signal is generated only when the indicator
             * changes direction. This prevents every candle
             * in the same trend from becoming a new signal.
             */
            if (previousTrend <= 0 && currentTrend > 0) {

                /*
                 * BUY confirmation:
                 * price above EMA and RSI showing bullish momentum.
                 */
                if (isFinite(ema) && isFinite(rsi)
                        && close > ema && rsi >= 50.0) {
                    signalType = SignalType.BUY;
                }

            } else if (previousTrend >= 0 && currentTrend < 0) {

                /*
                 * SELL confirmation:
                 * price below EMA and RSI showing bearish momentum.
                 */
                if (isFinite(ema) && isFinite(rsi)
                        && close < ema && rsi <= 50.0) {
                    signalType = SignalType.SELL;
                }
            }

            results.add(
                    new Result(
                            signalType,
                            trailingStop,
                            atr,
                            ema,
                            rsi
                    )
            );

            previousTrailingStop = trailingStop;
            previousTrend = currentTrend;
        }

        return results;
    }

    private static double[] computeAtrSeries(List<Candle> candles, int period) {
        int size = candles.size();
        double[] series = new double[size];
        if (size == 0) {
            return series;
        }

        series[0] = 0.0;
        if (period <= 0) {
            return series;
        }

        double[] tr = new double[size];
        for (int i = 1; i < size; i++) {
            Candle current = candles.get(i);
            Candle previous = candles.get(i - 1);
            if (!isValidCandle(current) || !isValidCandle(previous)) {
                tr[i] = Double.NaN;
                continue;
            }

            double high = current.getHigh();
            double low = current.getLow();
            double prevClose = previous.getClose();

            double trueRange = Math.max(
                    high - low,
                    Math.max(
                            Math.abs(high - prevClose),
                            Math.abs(low - prevClose)
                    )
            );
            tr[i] = isFinite(trueRange) ? Math.max(0.0, trueRange) : Double.NaN;
        }

        double rollingSum = 0.0;
        int validCount = 0;

        for (int i = 1; i < size; i++) {
            if (isFinite(tr[i])) {
                rollingSum += tr[i];
                validCount++;
            }

            int outgoingIndex = i - period;
            if (outgoingIndex >= 1 && isFinite(tr[outgoingIndex])) {
                rollingSum -= tr[outgoingIndex];
                validCount--;
            }

            series[i] = validCount > 0 && isFinite(rollingSum)
                    ? Math.max(0.0, rollingSum / validCount)
                    : 0.0;
        }

        return series;
    }

    private static double[] computeEmaSeries(List<Candle> candles, int period) {
        int size = candles.size();
        double[] series = new double[size];
        if (size == 0) {
            return series;
        }

        if (period <= 0) {
            for (int i = 0; i < size; i++) {
                Candle c = candles.get(i);
                series[i] = isValidCandle(c) ? c.getClose() : 0.0;
            }
            return series;
        }

        double multiplier = 2.0 / (period + 1.0);
        double currentEma = Double.NaN;

        for (int i = 0; i < size; i++) {
            Candle c = candles.get(i);
            if (!isValidCandle(c)) {
                series[i] = isFinite(currentEma) ? currentEma : 0.0;
                continue;
            }

            double close = c.getClose();
            if (!isFinite(currentEma)) {
                currentEma = close;
            } else {
                double next = (close - currentEma) * multiplier + currentEma;
                if (isFinite(next)) {
                    currentEma = next;
                }
            }
            series[i] = currentEma;
        }

        return series;
    }

    private static double[] computeRsiSeries(List<Candle> candles, int period) {
        int size = candles.size();
        double[] series = new double[size];
        if (size == 0) {
            return series;
        }

        series[0] = 50.0;
        if (period <= 0) {
            for (int i = 1; i < size; i++) {
                series[i] = 50.0;
            }
            return series;
        }

        double[] gains = new double[size];
        double[] losses = new double[size];

        for (int i = 1; i < size; i++) {
            Candle current = candles.get(i);
            Candle previous = candles.get(i - 1);
            if (!isValidCandle(current) || !isValidCandle(previous)) {
                gains[i] = Double.NaN;
                losses[i] = Double.NaN;
                continue;
            }

            double change = current.getClose() - previous.getClose();
            if (!isFinite(change)) {
                gains[i] = Double.NaN;
                losses[i] = Double.NaN;
            } else if (change > 0.0) {
                gains[i] = change;
                losses[i] = 0.0;
            } else if (change < 0.0) {
                gains[i] = 0.0;
                losses[i] = -change;
            } else {
                gains[i] = 0.0;
                losses[i] = 0.0;
            }
        }

        double sumGain = 0.0;
        double sumLoss = 0.0;
        int validCount = 0;

        for (int i = 1; i < size; i++) {
            if (isFinite(gains[i]) && isFinite(losses[i])) {
                sumGain += gains[i];
                sumLoss += losses[i];
                validCount++;
            }

            int outgoingIndex = i - period;
            if (outgoingIndex >= 1
                    && isFinite(gains[outgoingIndex])
                    && isFinite(losses[outgoingIndex])) {
                sumGain -= gains[outgoingIndex];
                sumLoss -= losses[outgoingIndex];
                validCount--;
            }

            if (validCount <= 0 || !isFinite(sumGain) || !isFinite(sumLoss)) {
                series[i] = 50.0;
                continue;
            }

            double avgGain = sumGain / validCount;
            double avgLoss = sumLoss / validCount;

            if (avgLoss <= 0.0) {
                series[i] = avgGain <= 0.0 ? 50.0 : 100.0;
            } else {
                double rs = avgGain / avgLoss;
                double rsi = 100.0 - (100.0 / (1.0 + rs));
                series[i] = isFinite(rsi)
                        ? Math.max(0.0, Math.min(100.0, rsi))
                        : 50.0;
            }
        }

        return series;
    }

    private static boolean isValidCandle(Candle candle) {
        if (candle == null) {
            return false;
        }
        double open = candle.getOpen();
        double high = candle.getHigh();
        double low = candle.getLow();
        double close = candle.getClose();
        return isFinite(open) && open > 0.0
                && isFinite(high) && high > 0.0
                && isFinite(low) && low > 0.0
                && isFinite(close) && close > 0.0
                && high >= low;
    }

    private static boolean isFinite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}
