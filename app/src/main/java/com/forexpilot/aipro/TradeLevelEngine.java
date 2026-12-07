package com.forexpilot.aipro;

public final class TradeLevelEngine {

    private static final double ATR_STOP_MULTIPLIER = 1.5;

    private TradeLevelEngine() {
    }

    public static double calculateStopLoss(
            Signal.Direction direction,
            double entry,
            double atr
    ) {
        if (!isFinite(entry)
                || !isFinite(atr)
                || entry <= 0.0
                || atr <= 0.0
                || direction == null) {
            return Double.NaN;
        }

        double stopDistance = atr * ATR_STOP_MULTIPLIER;

        if (!isFinite(stopDistance) || stopDistance <= 0.0) {
            return Double.NaN;
        }

        if (direction == Signal.Direction.BUY) {
            double stopLoss = entry - stopDistance;

            return isFinite(stopLoss) && stopLoss > 0.0
                    ? stopLoss : Double.NaN;
        }

        if (direction == Signal.Direction.SELL) {
            double stopLoss = entry + stopDistance;

            return isFinite(stopLoss) && stopLoss > entry
                    ? stopLoss : Double.NaN;
        }

        return Double.NaN;
    }

    public static double calculateTakeProfit1(
            Signal.Direction direction,
            double entry,
            double stopLoss
    ) {
        return calculateTakeProfit(direction, entry, stopLoss, 1.0);
    }

    public static double calculateTakeProfit2(
            Signal.Direction direction,
            double entry,
            double stopLoss
    ) {
        return calculateTakeProfit(direction, entry, stopLoss, 2.0);
    }

    public static double calculateTakeProfit3(
            Signal.Direction direction,
            double entry,
            double stopLoss
    ) {
        return calculateTakeProfit(direction, entry, stopLoss, 3.0);
    }

    private static double calculateTakeProfit(
            Signal.Direction direction,
            double entry,
            double stopLoss,
            double riskMultiple
    ) {
        if (direction == null
                || !isFinite(entry)
                || !isFinite(stopLoss)
                || !isFinite(riskMultiple)
                || entry <= 0.0
                || stopLoss <= 0.0
                || riskMultiple <= 0.0) {
            return Double.NaN;
        }

        double risk;

        if (direction == Signal.Direction.BUY) {
            if (stopLoss >= entry) {
                return Double.NaN;
            }

            risk = entry - stopLoss;

        } else if (direction == Signal.Direction.SELL) {
            if (stopLoss <= entry) {
                return Double.NaN;
            }

            risk = stopLoss - entry;

        } else {
            return Double.NaN;
        }

        if (!isFinite(risk) || risk <= 0.0) {
            return Double.NaN;
        }

        double reward = risk * riskMultiple;

        if (!isFinite(reward) || reward <= 0.0) {
            return Double.NaN;
        }

        double target = direction == Signal.Direction.BUY
                ? entry + reward
                : entry - reward;

        if (!isFinite(target) || target <= 0.0) {
            return Double.NaN;
        }

        return target;
    }

    private static boolean isFinite(double value) {
        return !Double.isNaN(value)
                && !Double.isInfinite(value);
    }
}