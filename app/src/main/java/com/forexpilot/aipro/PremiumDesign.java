
package com.forexpilot.aipro;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

public final class PremiumDesign {

    private PremiumDesign() {}

    // Main premium palette
    public static final int BACKGROUND = Color.rgb(8, 14, 26);
    public static final int SURFACE = Color.rgb(15, 25, 42);
    public static final int CARD = Color.rgb(18, 30, 49);
    public static final int CARD_BORDER = Color.rgb(39, 56, 79);

    // Brand colors
    public static final int GOLD = Color.rgb(217, 164, 65);
    public static final int GOLD_LIGHT = Color.rgb(239, 195, 103);
    public static final int BLUE = Color.rgb(55, 126, 255);
    public static final int BLUE_DARK = Color.rgb(29, 79, 166);

    // Trading colors
    public static final int BUY = Color.rgb(25, 204, 133);
    public static final int SELL = Color.rgb(239, 77, 91);
    public static final int WAIT = GOLD;

    // Text colors
    public static final int TEXT_PRIMARY = Color.rgb(245, 248, 255);
    public static final int TEXT_SECONDARY = Color.rgb(151, 167, 190);
    public static final int TEXT_MUTED = Color.rgb(105, 123, 149);

    // Input and divider colors
    public static final int INPUT = Color.rgb(10, 19, 33);
    public static final int DIVIDER = Color.rgb(37, 53, 75);

    public static GradientDrawable cardBackground() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(CARD);
        drawable.setCornerRadius(18f);
        drawable.setStroke(1, CARD_BORDER);
        return drawable;
    }

    public static GradientDrawable primaryButtonBackground() {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{BLUE_DARK, BLUE}
        );
        drawable.setCornerRadius(14f);
        return drawable;
    }

    public static GradientDrawable goldButtonBackground() {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{GOLD, GOLD_LIGHT}
        );
        drawable.setCornerRadius(14f);
        return drawable;
    }

    public static GradientDrawable inputBackground() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(INPUT);
        drawable.setCornerRadius(12f);
        drawable.setStroke(1, CARD_BORDER);
        return drawable;
    }

    public static GradientDrawable activeNavigationBackground() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(Color.rgb(22, 48, 85));
        drawable.setCornerRadius(14f);
        drawable.setStroke(1, BLUE);
        return drawable;
    }

    public static GradientDrawable inactiveNavigationBackground() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(Color.TRANSPARENT);
        drawable.setCornerRadius(14f);
        return drawable;
    }
}
