package com.forexpilot.aipro;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

public class MainActivity extends Activity {

    private static final String PREFS = "forexpilot_preferences";
    private static final String CHART_PREFS = "forexpilot_chart_settings";

    private static final int NOTIFICATION_PERMISSION_REQUEST = 4101;
    private static final long CHART_REFRESH_INTERVAL_MS = 60_000L;
    private static final long MTF_SCAN_TIMEOUT_MS = 25_000L;

    // Pages:
    // 0 = HOME, 1 = CHARTS, 2 = SIGNALS, 3 = SETTINGS,
    // 4 = MARKET WATCH, 5 = SIGNAL HISTORY, 6 = ANALYSIS, 7 = TRADE PLAN
    private static final int PAGE_HOME = 0;
    private static final int PAGE_CHARTS = 1;
    private static final int PAGE_SIGNALS = 2;
    private static final int PAGE_SETTINGS = 3;
    private static final int PAGE_MARKET_WATCH = 4;
    private static final int PAGE_SIGNAL_HISTORY = 5;
    private static final int PAGE_ANALYSIS = 6;
    private static final int PAGE_TRADE_PLAN = 7;

    private static final TimeZone SAST_TZ = TimeZone.getTimeZone("Africa/Johannesburg");
    private static final TimeZone NY_TZ = TimeZone.getTimeZone("America/New_York");

    private static final ThreadLocal<SimpleDateFormat> SAST_TIME_FMT =
            ThreadLocal.withInitial(() -> {
                SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss", Locale.ENGLISH);
                fmt.setTimeZone(SAST_TZ);
                return fmt;
            });

    private static final ThreadLocal<SimpleDateFormat> SAST_DATE_FMT =
            ThreadLocal.withInitial(() -> {
                SimpleDateFormat fmt = new SimpleDateFormat("EEEE • dd MMMM yyyy", Locale.ENGLISH);
                fmt.setTimeZone(SAST_TZ);
                return fmt;
            });

    private static final ThreadLocal<SimpleDateFormat> HM_FMT =
            ThreadLocal.withInitial(() -> new SimpleDateFormat("HH:mm", Locale.ENGLISH));

    private ForexChartView forexChartView;
    private SignalRepository signalRepository;
    private MarketDataProvider marketDataProvider;

    private BackgroundScanner backgroundScanner;
    private SignalAlertCoordinator signalAlertCoordinator;
    private SignalNotificationManager signalNotificationManager;

    private ToneGenerator toneGenerator;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Handler chartRefreshHandler = new Handler(Looper.getMainLooper());
    private final Handler clockHandler = new Handler(Looper.getMainLooper());

    private Runnable mtfWatchdogRunnable;
    private ValueAnimator scanButtonAnimator;

    private final Runnable chartRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isActivityActive()) {
                return;
            }
            if (marketDataProvider != null) {
                requestChartCandles();
                refreshWatchlistSnapshot();
            }
            chartRefreshHandler.postDelayed(this, CHART_REFRESH_INTERVAL_MS);
        }
    };

    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isActivityActive()) {
                return;
            }
            updateTimeAndSessions();
            clockHandler.postDelayed(this, 1000L);
        }
    };

    // FULL-SCREEN LANDSCAPE CHART
    private FrameLayout fullscreenChartOverlay;
    private ViewGroup chartOriginalParent;
    private ViewGroup.LayoutParams chartOriginalLayoutParams;
    private int chartOriginalIndex = -1;
    private int previousSystemUiVisibility;
    private int previousRequestedOrientation;
    private boolean fullscreenChart = false;

    // Header & clock
    private TextView connectionStatus, clockText, dateText;
    private TextView forexStatusText, nextMarketText;
    private TextView sydneySessionText, tokyoSessionText;
    private TextView londonSessionText, newYorkSessionText;

    // Home 2x2 watch cards & market cache
    private final Map<String, WatchCardRefs> watchCardMap = new LinkedHashMap<>();
    private final Map<String, List<Candle>> latestCandlesByPair = new LinkedHashMap<>();
    private final Map<String, Signal> collectedSignalsByPair = new LinkedHashMap<>();

    // Latest AI Signal section on Home
    private ForexPilotVisuals.FlagPairBadge latestFlagBadge;
    private TextView latestPairText, latestBadgeText, latestTfPillText, latestMtfBadgeText;
    private TextView latestEntryText, latestSlText, latestTpText, latestRrText;
    private TextView latestStatusText;
    private TextView homeTradeStyleText, homeConfidenceText;
    private TextView homeReviewTimeText, homeStyleReasonText;

    // Chart screen controls
    private Spinner chartPairSpinner;
    private TextView chartPriceText, chartDeltaText;
    private final List<Button> chartTfButtons = new ArrayList<>();
    private float chartZoomFactor = 1.0f;
    private boolean suppressPairSpinnerCallback = false;
    private boolean suppressFilterSpinnerCallback = false;

    // Signals screen
    private Spinner signalFilterSpinner;
    private LinearLayout signalsListContainer;
    private String selectedSignalFilter = "All Pairs";

    // Analysis & Trade Plan views
    private TextView marketName, priceText, signalText;
    private TextView trendText, momentumText;
    private TextView entryText, stopLossText, tp1Text, tp2Text, tp3Text;
    private TextView mtf5mText, mtf15mText, mtf30mText;
    private TextView mtf1hText, mtf4hText, mtf1dText;
    private TextView mtfConfluenceText;
    private TextView tradeStyleText, confidenceText;
    private TextView reviewTimeText, styleReasonText;

    // Settings toggle labels
    private TextView alertTileTitleView;
    private TextView themeTileTitleView;

    private TradeStyleEngine.TradeStylePlan currentTradeStylePlan;
    private Signal latestConfirmedSignal;
    private Signal latestPreviewSignal;

    private Button scanButton;
    private SignalHistoryStore signalHistoryStore;
    private LinearLayout marketWatchBody, signalHistoryBody;
    private String lastSavedHistoryKey = "";

    private Button candlesButton, lineButton, barsButton;

    private FrameLayout pageContainer;
    private View[] appPages;
    private Button[] navigationButtons;

    private int currentPage = PAGE_HOME;
    private String selectedMarket = "EUR/USD";
    private String selectedTimeframe = "15M";

    private int chartMode = ForexChartView.MODE_CANDLES;
    private boolean lightMode = false;
    private boolean notificationsEnabled = true;
    private boolean lastForexOpen = false;
    private boolean mtfScanning = false;
    private boolean activityStarted = false;

    private int mtfGeneration = 0;
    private Signal pendingPrimarySignal;
    private final List<MultiTimeframeEngine.TimeframeResult> mtfResults = new ArrayList<>();
    private int mtfRequestIndex = 0;

    private final String[] homeWatchPairs = {
            "EUR/USD", "GBP/USD", "USD/JPY", "XAU/USD"
    };

    private final String[] markets = {
            "EUR/USD", "GBP/USD", "USD/JPY", "XAU/USD", "NZD/USD"
    };

    private final String[] timeframes = {
            "5M", "15M", "30M", "1H", "4H", "1D"
    };

    private int BACKGROUND, CARD, CARD_BORDER, BANNER_BG;
    private int WHITE, MUTED, GREEN, RED, YELLOW, BLUE, GOLD;
    private int FIELD_BACKGROUND, BUTTON_BACKGROUND;

    private SharedPreferences preferences;
    private SharedPreferences chartPreferences;

    private static class WatchCardRefs {
        ForexPilotVisuals.FlagPairBadge flagBadge;
        TextView tfTagView;
        TextView priceView;
        TextView changeView;
        TextView rangeView;
        ForexPilotVisuals.SparklineView sparklineView;
        LinearLayout cardView;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        chartPreferences = getSharedPreferences(CHART_PREFS, MODE_PRIVATE);

        lightMode = preferences.getBoolean("light_mode", false);
        notificationsEnabled = preferences.getBoolean("notifications_enabled", true);
        signalHistoryStore = new SignalHistoryStore(this);

        initSoundEffects();

        chartMode = chartPreferences.getInt(
                "chart_mode",
                preferences.getBoolean("line_chart_mode", false)
                        ? ForexChartView.MODE_LINE
                        : ForexChartView.MODE_CANDLES);

        applyThemeColors();
        buildDashboard();
        requestNotificationPermission();
        updateTimeAndSessions();
        connectToMarketData();

        requestChartCandles();
        refreshWatchlistSnapshot();

        if (isForexMarketOpen(new Date())) {
            requestCurrentSignal();
        } else {
            showMarketClosedState();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        activityStarted = true;
        initSoundEffects();
        updateTimeAndSessions();
        clockHandler.removeCallbacks(clockRunnable);
        clockHandler.post(clockRunnable);
        chartRefreshHandler.removeCallbacks(chartRefreshRunnable);
        chartRefreshHandler.postDelayed(chartRefreshRunnable, CHART_REFRESH_INTERVAL_MS);
        if (scanButton != null) {
            if (scanButtonAnimator != null) {
                scanButtonAnimator.cancel();
            }
            scanButtonAnimator = ForexPilotVisuals.startScanButtonBreath(scanButton);
        }
    }

    @Override
    protected void onStop() {
        activityStarted = false;
        clockHandler.removeCallbacks(clockRunnable);
        chartRefreshHandler.removeCallbacks(chartRefreshRunnable);
        if (scanButtonAnimator != null) {
            scanButtonAnimator.cancel();
            scanButtonAnimator = null;
        }
        releaseSoundEffects();
        super.onStop();
    }

    private void initSoundEffects() {
        if (toneGenerator != null) return;
        try {
            toneGenerator = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70);
        } catch (Exception ignored) {
            toneGenerator = null;
        }
    }

    private void releaseSoundEffects() {
        if (toneGenerator != null) {
            try {
                toneGenerator.release();
            } catch (Exception ignored) {
            }
            toneGenerator = null;
        }
    }

    private void playSound(int toneType, int durationMs) {
        if (!notificationsEnabled || !isActivityActive()) return;
        initSoundEffects();
        if (toneGenerator == null) return;
        try {
            toneGenerator.startTone(toneType, durationMs);
        } catch (Exception ignored) {
        }
    }

    private void playTapSound() {
        playSound(ToneGenerator.TONE_PROP_BEEP, 45);
    }

    private void playScanSound() {
        playSound(ToneGenerator.TONE_PROP_ACK, 90);
    }

    private void playConfirmedSignalSound() {
        playSound(ToneGenerator.TONE_PROP_BEEP2, 160);
    }

    private void playAlertSound() {
        playSound(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 180);
    }

    private boolean isActivityActive() {
        if (isFinishing()) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed()) {
            return false;
        }
        return true;
    }

    private void runOnUiThreadSafe(Runnable action) {
        if (action == null || !isActivityActive()) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run();
        } else {
            mainHandler.post(() -> {
                if (isActivityActive()) {
                    action.run();
                }
            });
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    NOTIFICATION_PERMISSION_REQUEST);
        }
    }

    private void applyThemeColors() {
        GREEN = ForexPilotVisuals.COLOR_BUY;
        RED = ForexPilotVisuals.COLOR_SELL;
        YELLOW = ForexPilotVisuals.COLOR_GOLD;
        BLUE = ForexPilotVisuals.COLOR_CYAN;
        GOLD = ForexPilotVisuals.COLOR_GOLD;

        // Text-only / transparent surfaces so floating text stays clear over the robot
        BACKGROUND = Color.TRANSPARENT;
        CARD = Color.TRANSPARENT;
        CARD_BORDER = Color.TRANSPARENT;
        BANNER_BG = Color.TRANSPARENT;
        FIELD_BACKGROUND = Color.TRANSPARENT;
        BUTTON_BACKGROUND = Color.TRANSPARENT;

        WHITE = ForexPilotVisuals.COLOR_TEXT_PRIMARY;
        MUTED = ForexPilotVisuals.COLOR_TEXT_MUTED;
    }

    private void toggleTheme() {
        playTapSound();
        int pageBeforeRebuild = currentPage;
        lightMode = !lightMode;
        if (preferences != null) {
            preferences.edit().putBoolean("light_mode", lightMode).apply();
        }

        applyThemeColors();
        buildDashboard();
        showPage(pageBeforeRebuild);
        updateTimeAndSessions();
        refreshWatchlistUI();
        renderSignalsList();
        syncLatestSignalCard();

        if (pageBeforeRebuild == PAGE_MARKET_WATCH) {
            loadMarketWatch();
        } else if (pageBeforeRebuild == PAGE_SIGNAL_HISTORY) {
            loadSignalHistory();
        }

        if (marketDataProvider != null) {
            requestChartCandles();
        }
        if (signalRepository != null && isForexMarketOpen(new Date())) {
            requestCurrentSignal();
        } else {
            resetTradeStyleDisplay();
        }
    }

    private void toggleAlerts() {
        notificationsEnabled = !notificationsEnabled;
        if (preferences != null) {
            preferences.edit().putBoolean("notifications_enabled", notificationsEnabled).apply();
        }

        if (notificationsEnabled) {
            playAlertSound();
        }

        if (alertTileTitleView != null) {
            alertTileTitleView.setText(notificationsEnabled ? "Alerts: ON" : "Alerts: OFF");
        }

        if (signalAlertCoordinator != null) {
            if (notificationsEnabled && isForexMarketOpen(new Date())) {
                signalAlertCoordinator.setMarket(selectedMarket);
                signalAlertCoordinator.start();
            } else {
                signalAlertCoordinator.stop();
            }
        }

        Toast.makeText(
                this,
                notificationsEnabled ? "Signal alerts & sounds enabled" : "Signal alerts & sounds paused",
                Toast.LENGTH_SHORT).show();
    }

    private void buildDashboard() {
        watchCardMap.clear();
        chartTfButtons.clear();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.TRANSPARENT);

        // TOP HEADER (TEXT-ONLY OVER ROBOT)
        LinearLayout topHeader = new LinearLayout(this);
        topHeader.setOrientation(LinearLayout.HORIZONTAL);
        topHeader.setGravity(Gravity.CENTER_VERTICAL);
        topHeader.setPadding(dp(14), dp(8), dp(14), dp(8));
        topHeader.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout brandColumn = new LinearLayout(this);
        brandColumn.setOrientation(LinearLayout.VERTICAL);

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView brandTitle = createText("ForexPilot", 19, WHITE, true);
        TextView proTag = createText(" AI PRO", 12, GOLD, true);
        brandRow.addView(brandTitle);
        brandRow.addView(proTag);
        brandColumn.addView(brandRow);

        clockText = createText("--:--:-- SAST", 10, MUTED, true);
        brandColumn.addView(clockText, params(1));

        topHeader.addView(brandColumn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout statusColumn = new LinearLayout(this);
        statusColumn.setOrientation(LinearLayout.VERTICAL);
        statusColumn.setGravity(Gravity.END);

        forexStatusText = createText("● MARKET OPEN", 10, GREEN, true);
        statusColumn.addView(forexStatusText);

        connectionStatus = createText("Forex Market", 10, MUTED, false);
        statusColumn.addView(connectionStatus, params(1));

        topHeader.addView(statusColumn);

        TextView bellButton = createText("  🔔", 17, GOLD, true);
        bellButton.setPadding(dp(8), dp(2), dp(2), dp(2));
        bellButton.setOnClickListener(v -> {
            playTapSound();
            showPage(PAGE_SETTINGS);
        });
        topHeader.addView(bellButton);

        root.addView(topHeader);

        // PAGE CONTAINER
        pageContainer = new FrameLayout(this);
        root.addView(pageContainer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        appPages = new View[8];
        navigationButtons = new Button[4];

        LinearLayout home = createPage(PAGE_HOME);
        LinearLayout charts = createPage(PAGE_CHARTS);
        LinearLayout signals = createPage(PAGE_SIGNALS);
        LinearLayout settings = createPage(PAGE_SETTINGS);
        LinearLayout marketWatch = createPage(PAGE_MARKET_WATCH);
        LinearLayout signalHistory = createPage(PAGE_SIGNAL_HISTORY);
        LinearLayout analysis = createPage(PAGE_ANALYSIS);
        LinearLayout trade = createPage(PAGE_TRADE_PLAN);

        // ==================== 1. HOME SCREEN (TEXT-ONLY FLOATING LAYOUT) ====================
        LinearLayout heroBanner = new LinearLayout(this);
        heroBanner.setOrientation(LinearLayout.VERTICAL);
        heroBanner.setPadding(dp(6), dp(6), dp(6), dp(6));
        heroBanner.setBackgroundColor(Color.TRANSPARENT);

        heroBanner.addView(createText("AI POWERED SIGNALS", 15, WHITE, true));
        heroBanner.addView(createText("Trade with Confidence", 11, GOLD, true), params(1));

        dateText = createText("", 9, MUTED, false);
        heroBanner.addView(dateText, params(1));

        nextMarketText = createText("SCANNER • READY", 10, MUTED, true);
        heroBanner.addView(nextMarketText, params(2));

        home.addView(heroBanner, params(2));

        // Market Watch Header Row
        LinearLayout watchHeaderRow = new LinearLayout(this);
        watchHeaderRow.setOrientation(LinearLayout.HORIZONTAL);
        watchHeaderRow.setGravity(Gravity.CENTER_VERTICAL);
        watchHeaderRow.setPadding(dp(6), dp(5), dp(6), dp(2));

        TextView watchTitle = createText("Market Watch", 14, WHITE, true);
        watchHeaderRow.addView(watchTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView livePricesLink = createText("Live Prices ›", 11, GOLD, true);
        livePricesLink.setPadding(dp(6), dp(2), dp(2), dp(2));
        livePricesLink.setOnClickListener(v -> {
            playTapSound();
            showPage(PAGE_MARKET_WATCH);
            loadMarketWatch();
        });
        watchHeaderRow.addView(livePricesLink);
        home.addView(watchHeaderRow);

        // 2x2 Market Watch Grid (Transparent slots over robot)
        LinearLayout watchGridBox = new LinearLayout(this);
        watchGridBox.setOrientation(LinearLayout.VERTICAL);

        LinearLayout gridRow1 = new LinearLayout(this);
        gridRow1.setOrientation(LinearLayout.HORIZONTAL);
        gridRow1.addView(createWatchCard(homeWatchPairs[0]), weightFillParams(0, 0, dp(4), dp(4)));
        gridRow1.addView(createWatchCard(homeWatchPairs[1]), weightFillParams(dp(4), 0, 0, dp(4)));

        LinearLayout.LayoutParams row1Params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        watchGridBox.addView(gridRow1, row1Params);

        LinearLayout gridRow2 = new LinearLayout(this);
        gridRow2.setOrientation(LinearLayout.HORIZONTAL);
        gridRow2.addView(createWatchCard(homeWatchPairs[2]), weightFillParams(0, dp(4), dp(4), 0));
        gridRow2.addView(createWatchCard(homeWatchPairs[3]), weightFillParams(dp(4), dp(4), 0, 0));

        LinearLayout.LayoutParams row2Params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        watchGridBox.addView(gridRow2, row2Params);

        LinearLayout.LayoutParams watchGridBoxParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 0.88f);
        watchGridBoxParams.topMargin = dp(2);
        home.addView(watchGridBox, watchGridBoxParams);

        // Latest AI Signal Section (Transparent text-only)
        LinearLayout latestSignalCard = new LinearLayout(this);
        latestSignalCard.setOrientation(LinearLayout.VERTICAL);
        latestSignalCard.setPadding(dp(6), dp(7), dp(6), dp(7));
        latestSignalCard.setBackgroundColor(Color.TRANSPARENT);
        latestSignalCard.setOnClickListener(v -> {
            playTapSound();
            showPage(PAGE_SIGNALS);
        });

        LinearLayout signalTopRow = new LinearLayout(this);
        signalTopRow.setOrientation(LinearLayout.HORIZONTAL);
        signalTopRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView latestHeading = createText("★  Latest AI Signal", 12, GOLD, true);
        signalTopRow.addView(latestHeading, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        latestMtfBadgeText = ForexPilotVisuals.createMtfProgressBadge(this);
        LinearLayout.LayoutParams mtfPillParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mtfPillParams.rightMargin = dp(8);
        signalTopRow.addView(latestMtfBadgeText, mtfPillParams);

        latestTfPillText = createText(selectedTimeframe, 10, WHITE, true);
        latestTfPillText.setPadding(dp(6), dp(2), dp(6), dp(2));
        signalTopRow.addView(latestTfPillText);
        latestSignalCard.addView(signalTopRow);

        LinearLayout pairBadgeRow = new LinearLayout(this);
        pairBadgeRow.setOrientation(LinearLayout.HORIZONTAL);
        pairBadgeRow.setGravity(Gravity.CENTER_VERTICAL);

        latestPairText = createText(selectedMarket, 16, WHITE, true);
        pairBadgeRow.addView(latestPairText);

        latestFlagBadge = new ForexPilotVisuals.FlagPairBadge(this);
        latestFlagBadge.setPair(selectedMarket);
        LinearLayout.LayoutParams latestFlagParams = new LinearLayout.LayoutParams(dp(44), dp(22));
        latestFlagParams.leftMargin = dp(6);
        pairBadgeRow.addView(latestFlagBadge, latestFlagParams);

        latestBadgeText = createText("WAIT", 11, YELLOW, true);
        latestBadgeText.setPadding(dp(8), dp(2), dp(8), dp(2));

        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeParams.leftMargin = dp(8);
        pairBadgeRow.addView(latestBadgeText, badgeParams);

        latestRrText = createText("R:R --", 10, WHITE, true);
        latestRrText.setPadding(dp(8), dp(2), dp(8), dp(2));
        LinearLayout.LayoutParams rrParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rrParams.leftMargin = dp(6);
        pairBadgeRow.addView(latestRrText, rrParams);

        latestSignalCard.addView(pairBadgeRow, params(4));

        LinearLayout levelsInlineRow = new LinearLayout(this);
        levelsInlineRow.setOrientation(LinearLayout.HORIZONTAL);

        latestEntryText = createText("Entry: --", 11, WHITE, true);
        latestSlText = createText("SL: --", 11, RED, true);
        latestTpText = createText("TP: --", 11, GREEN, true);

        LinearLayout.LayoutParams slParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slParams.leftMargin = dp(10);

        LinearLayout.LayoutParams tpParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tpParams.leftMargin = dp(10);

        levelsInlineRow.addView(latestEntryText);
        levelsInlineRow.addView(latestSlText, slParams);
        levelsInlineRow.addView(latestTpText, tpParams);
        latestSignalCard.addView(levelsInlineRow, params(4));

        latestSignalCard.addView(ForexPilotVisuals.createCardDivider(this));

        latestStatusText = createText("STATUS • AWAITING MTF CONFIRMATION", 10, YELLOW, true);
        latestSignalCard.addView(latestStatusText, params(3));

        homeTradeStyleText = createText("TRADE STYLE • WAIT", 11, YELLOW, true);
        latestSignalCard.addView(homeTradeStyleText, params(2));

        homeConfidenceText = createText("CONFIDENCE • --", 10, MUTED, true);
        latestSignalCard.addView(homeConfidenceText, params(1));

        homeReviewTimeText = createText("REVIEW • --", 10, WHITE, true);
        latestSignalCard.addView(homeReviewTimeText, params(1));

        homeStyleReasonText = createText("Waiting for confirmed timeframe agreement.", 10, MUTED, false);
        homeStyleReasonText.setMaxLines(2);
        latestSignalCard.addView(homeStyleReasonText, params(1));

        home.addView(latestSignalCard, params(6));

        // Scan Markets Text Action
        scanButton = new Button(this);
        scanButton.setText("◎  SCAN MARKETS");
        scanButton.setTextSize(14);
        scanButton.setTextColor(GOLD);
        scanButton.setAllCaps(false);
        scanButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        scanButton.setMinHeight(dp(42));
        scanButton.setMinimumHeight(dp(42));
        scanButton.setBackgroundColor(Color.TRANSPARENT);
        scanButton.setShadowLayer(6f, 0f, 2f, Color.BLACK);
        scanButton.setOnClickListener(v -> {
            playScanSound();
            ForexPilotVisuals.pulseView(scanButton);
            scanAllMarkets();
        });
        home.addView(scanButton, params(4));

        // ==================== 2. CHARTS SCREEN ====================
        LinearLayout chartTopBar = createCompactCard();
        LinearLayout pairSelectRow = new LinearLayout(this);
        pairSelectRow.setOrientation(LinearLayout.HORIZONTAL);
        pairSelectRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView backFromChart = createText("←  ", 17, WHITE, true);
        backFromChart.setPadding(dp(2), dp(2), dp(6), dp(2));
        backFromChart.setOnClickListener(v -> {
            playTapSound();
            showPage(PAGE_HOME);
        });
        pairSelectRow.addView(backFromChart);

        chartPairSpinner = createSpinner(markets);
        suppressPairSpinnerCallback = true;
        chartPairSpinner.setSelection(indexOf(markets, selectedMarket));
        pairSelectRow.addView(chartPairSpinner, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button fsBtn = createSmallActionButton("⛶ FULL");
        fsBtn.setOnClickListener(v -> {
            playTapSound();
            enterFullscreenChart();
        });
        pairSelectRow.addView(fsBtn);

        chartTopBar.addView(pairSelectRow);

        LinearLayout priceRow = new LinearLayout(this);
        priceRow.setOrientation(LinearLayout.HORIZONTAL);
        priceRow.setGravity(Gravity.CENTER_VERTICAL);

        chartPriceText = createText("--", 22, WHITE, true);
        priceRow.addView(chartPriceText);

        chartDeltaText = createText("  +0.000%", 12, GREEN, true);
        priceRow.addView(chartDeltaText);
        chartTopBar.addView(priceRow, params(4));

        HorizontalScrollView tfScroll = new HorizontalScrollView(this);
        tfScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tfStrip = new LinearLayout(this);
        tfStrip.setOrientation(LinearLayout.HORIZONTAL);

        for (String tf : timeframes) {
            Button tfBtn = createSmallActionButton(tf);
            tfBtn.setOnClickListener(v -> {
                playTapSound();
                selectTimeframe(tf);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = dp(5);
            tfStrip.addView(tfBtn, p);
            chartTfButtons.add(tfBtn);
        }
        tfScroll.addView(tfStrip);
        chartTopBar.addView(tfScroll, params(5));
        charts.addView(chartTopBar, params(2));

        LinearLayout chartCanvasCard = createCompactCard();
        LinearLayout.LayoutParams chartCardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        chartCardParams.topMargin = dp(5);
        charts.addView(chartCanvasCard, chartCardParams);

        LinearLayout styleRow = new LinearLayout(this);
        styleRow.setOrientation(LinearLayout.HORIZONTAL);

        candlesButton = createSmallActionButton("CANDLES");
        lineButton = createSmallActionButton("LINE");
        barsButton = createSmallActionButton("BARS");

        candlesButton.setOnClickListener(v -> {
            playTapSound();
            selectChartMode(ForexChartView.MODE_CANDLES);
        });
        lineButton.setOnClickListener(v -> {
            playTapSound();
            selectChartMode(ForexChartView.MODE_LINE);
        });
        barsButton.setOnClickListener(v -> {
            playTapSound();
            selectChartMode(ForexChartView.MODE_BARS);
        });

        styleRow.addView(candlesButton, weightParams());
        styleRow.addView(lineButton, weightParams());
        styleRow.addView(barsButton, weightParams());
        chartCanvasCard.addView(styleRow);

        forexChartView = new ForexChartView(this);
        forexChartView.setChartMode(chartMode);

        int minChartHeight = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE ? 140 : 180;
        forexChartView.setMinimumHeight(dp(minChartHeight));

        LinearLayout.LayoutParams chartCanvasParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        chartCanvasParams.topMargin = dp(6);
        chartCanvasCard.addView(forexChartView, chartCanvasParams);

        LinearLayout chartToolsRow = new LinearLayout(this);
        chartToolsRow.setOrientation(LinearLayout.HORIZONTAL);

        Button zoomInBtn = createSmallActionButton("+  Zoom In");
        zoomInBtn.setOnClickListener(v -> {
            playTapSound();
            adjustChartZoom(1.25f);
        });

        Button zoomOutBtn = createSmallActionButton("−  Zoom Out");
        zoomOutBtn.setOnClickListener(v -> {
            playTapSound();
            adjustChartZoom(0.8f);
        });

        Button resetZoomBtn = createSmallActionButton("↺  Reset");
        resetZoomBtn.setOnClickListener(v -> {
            playTapSound();
            resetChartZoom();
        });

        Button planShortcutBtn = createSmallActionButton("Trade Plan ›");
        planShortcutBtn.setOnClickListener(v -> {
            playTapSound();
            showPage(PAGE_TRADE_PLAN);
        });

        chartToolsRow.addView(zoomInBtn, weightParams());
        chartToolsRow.addView(zoomOutBtn, weightParams());
        chartToolsRow.addView(resetZoomBtn, weightParams());
        chartToolsRow.addView(planShortcutBtn, weightParams());

        chartCanvasCard.addView(chartToolsRow, params(6));

        // ==================== 3. SIGNALS SCREEN ====================
        LinearLayout signalsHeaderCard = createCompactCard();
        LinearLayout sigTitleRow = new LinearLayout(this);
        sigTitleRow.setOrientation(LinearLayout.HORIZONTAL);
        sigTitleRow.setGravity(Gravity.CENTER_VERTICAL);

        sigTitleRow.addView(createText("⚡  AI Signals", 17, WHITE, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        List<String> filterOptions = new ArrayList<>();
        filterOptions.add("All Pairs");
        for (String m : markets) {
            filterOptions.add(m);
        }
        signalFilterSpinner = createSpinner(filterOptions.toArray(new String[0]));
        suppressFilterSpinnerCallback = true;
        signalFilterSpinner.setSelection(Math.max(0, filterOptions.indexOf(selectedSignalFilter)));
        sigTitleRow.addView(signalFilterSpinner);

        signalsHeaderCard.addView(sigTitleRow);
        signals.addView(signalsHeaderCard, params(2));

        signalsListContainer = new LinearLayout(this);
        signalsListContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams signalsListParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        signalsListParams.topMargin = dp(5);
        signals.addView(signalsListContainer, signalsListParams);

        // ==================== 4. SETTINGS SCREEN ====================
        LinearLayout settingsTopCard = createCompactCard();
        settingsTopCard.addView(createText("⚙  Settings", 17, WHITE, true));
        settingsTopCard.addView(createText("Scanners, history, analysis & preferences.", 10, MUTED, false), params(1));
        settings.addView(settingsTopCard, params(2));

        LinearLayout setRow1 = new LinearLayout(this);
        setRow1.setOrientation(LinearLayout.HORIZONTAL);
        setRow1.addView(createCompactSettingsTile("📈", "Market Watch", null, GOLD, () -> {
            playTapSound();
            showPage(PAGE_MARKET_WATCH);
            loadMarketWatch();
        }), weightParams());
        setRow1.addView(createCompactSettingsTile("🕒", "Signal History", null, GOLD, () -> {
            playTapSound();
            showPage(PAGE_SIGNAL_HISTORY);
            loadSignalHistory();
        }), weightParams());
        settings.addView(setRow1, params(4));

        LinearLayout setRow2 = new LinearLayout(this);
        setRow2.setOrientation(LinearLayout.HORIZONTAL);
        setRow2.addView(createCompactSettingsTile("🎯", "Analysis", null, WHITE, () -> {
            playTapSound();
            showPage(PAGE_ANALYSIS);
        }), weightParams());
        setRow2.addView(createCompactSettingsTile("📋", "Trade Plan", null, GREEN, () -> {
            playTapSound();
            showPage(PAGE_TRADE_PLAN);
        }), weightParams());
        settings.addView(setRow2, params(4));

        LinearLayout setRow3 = new LinearLayout(this);
        setRow3.setOrientation(LinearLayout.HORIZONTAL);

        final TextView[] alertRef = new TextView[1];
        setRow3.addView(createCompactSettingsTile(
                "🔔",
                notificationsEnabled ? "Alerts: ON" : "Alerts: OFF",
                alertRef,
                GOLD,
                this::toggleAlerts), weightParams());
        alertTileTitleView = alertRef[0];

        final TextView[] themeRef = new TextView[1];
        setRow3.addView(createCompactSettingsTile(
                "🎨",
                lightMode ? "Dark Mode" : "Light Mode",
                themeRef,
                WHITE,
                this::toggleTheme), weightParams());
        themeTileTitleView = themeRef[0];

        settings.addView(setRow3, params(4));

        LinearLayout proBanner = new LinearLayout(this);
        proBanner.setOrientation(LinearLayout.VERTICAL);
        proBanner.setPadding(dp(8), dp(8), dp(8), dp(8));
        proBanner.setBackgroundColor(Color.TRANSPARENT);
        proBanner.addView(createText("👑  ForexPilot AI Pro • Trade Smarter. Trade Better.", 11, GOLD, true));
        proBanner.addView(createText("Signals are informational and not financial advice.", 9, MUTED, false), params(2));
        settings.addView(proBanner, params(5));

        LinearLayout sessionsCard = createCompactCard();
        LinearLayout.LayoutParams sessionsCardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        sessionsCardParams.topMargin = dp(5);
        sessionsCard.addView(createText("FOREX SESSIONS • SAST", 12, WHITE, true));

        LinearLayout sessionsGrid = new LinearLayout(this);
        sessionsGrid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sessionsGridParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        sessionsGridParams.topMargin = dp(4);

        sydneySessionText = createCompactSessionRow("SYDNEY");
        tokyoSessionText = createCompactSessionRow("TOKYO");
        londonSessionText = createCompactSessionRow("LONDON");
        newYorkSessionText = createCompactSessionRow("NEW YORK");

        LinearLayout.LayoutParams sessionRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        sessionRowParams.topMargin = dp(2);

        sessionsGrid.addView(sydneySessionText, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        sessionsGrid.addView(tokyoSessionText, sessionRowParams);
        sessionsGrid.addView(londonSessionText, sessionRowParams);
        sessionsGrid.addView(newYorkSessionText, sessionRowParams);

        sessionsCard.addView(sessionsGrid, sessionsGridParams);
        settings.addView(sessionsCard, sessionsCardParams);

        // ==================== SUBPAGES (SCROLLABLE) ====================
        addSubpageBackButton(marketWatch, "MARKET WATCH", PAGE_SETTINGS);
        marketWatchBody = new LinearLayout(this);
        marketWatchBody.setOrientation(LinearLayout.VERTICAL);
        marketWatch.addView(marketWatchBody, params(8));

        addSubpageBackButton(signalHistory, "SIGNAL HISTORY", PAGE_SETTINGS);
        signalHistoryBody = new LinearLayout(this);
        signalHistoryBody.setOrientation(LinearLayout.VERTICAL);
        signalHistory.addView(signalHistoryBody, params(8));

        addSubpageBackButton(analysis, "MARKET ANALYSIS", PAGE_SETTINGS);
        LinearLayout analysisCard = createCard();
        analysisCard.addView(createText("TREND & MOMENTUM", 16, WHITE, true));

        marketName = createText(selectedMarket, 20, WHITE, true);
        analysisCard.addView(marketName, params(6));

        priceText = createText("PRICE  --", 16, GOLD, true);
        analysisCard.addView(priceText, params(4));

        signalText = createText("WAIT", 26, YELLOW, true);
        analysisCard.addView(signalText, params(6));

        LinearLayout metricRow = createMetricRow();
        trendText = createMetric("TREND", "--");
        momentumText = createMetric("TIMEFRAME", selectedTimeframe);
        metricRow.addView(trendText, weightParams());
        metricRow.addView(momentumText, weightParams());
        analysisCard.addView(metricRow, params(8));
        analysis.addView(analysisCard, params(8));

        LinearLayout mtfCard = createCard();
        mtfCard.addView(createText("MULTI-TIMEFRAME CONFIRMATION", 15, WHITE, true));
        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        horizontal.setHorizontalScrollBarEnabled(false);
        LinearLayout timeframeRow = new LinearLayout(this);
        timeframeRow.setOrientation(LinearLayout.HORIZONTAL);

        mtf5mText = createTimeframeBox("5M\nWAIT");
        mtf15mText = createTimeframeBox("15M\nWAIT");
        mtf30mText = createTimeframeBox("30M\nWAIT");
        mtf1hText = createTimeframeBox("1H\nWAIT");
        mtf4hText = createTimeframeBox("4H\nWAIT");
        mtf1dText = createTimeframeBox("1D\nWAIT");

        timeframeRow.addView(mtf5mText);
        timeframeRow.addView(mtf15mText);
        timeframeRow.addView(mtf30mText);
        timeframeRow.addView(mtf1hText);
        timeframeRow.addView(mtf4hText);
        timeframeRow.addView(mtf1dText);
        horizontal.addView(timeframeRow);
        mtfCard.addView(horizontal, params(8));

        mtfConfluenceText = createText("MTF CONFLUENCE • WAIT", 13, YELLOW, true);
        mtfCard.addView(mtfConfluenceText, params(10));
        analysis.addView(mtfCard, params(8));

        addSubpageBackButton(trade, "TRADE PLAN", PAGE_SETTINGS);
        LinearLayout tradeCard = createCard();
        tradeStyleText = createTradeRow("TRADE STYLE", YELLOW);
        confidenceText = createTradeRow("RULE-BASED CONFIDENCE", MUTED);
        reviewTimeText = createTradeRow("SUGGESTED REVIEW", MUTED);
        styleReasonText = createText("Waiting for confirmed timeframe agreement.", 12, MUTED, false);
        styleReasonText.setPadding(dp(12), dp(8), dp(12), dp(8));

        tradeCard.addView(tradeStyleText, params(6));
        tradeCard.addView(confidenceText, params(6));
        tradeCard.addView(reviewTimeText, params(6));
        tradeCard.addView(styleReasonText, params(6));

        entryText = createTradeRow("ENTRY", GOLD);
        stopLossText = createTradeRow("STOP LOSS", RED);
        tp1Text = createTradeRow("TAKE PROFIT 1", GREEN);
        tp2Text = createTradeRow("TAKE PROFIT 2", GREEN);
        tp3Text = createTradeRow("TAKE PROFIT 3", GREEN);

        tradeCard.addView(entryText, params(8));
        tradeCard.addView(stopLossText, params(6));
        tradeCard.addView(tp1Text, params(6));
        tradeCard.addView(tp2Text, params(6));
        tradeCard.addView(tp3Text, params(6));

        Button tradeScan = createButton("SCAN FOR A TRADE");
        tradeScan.setOnClickListener(v -> {
            playScanSound();
            requestCurrentSignal();
        });
        tradeCard.addView(tradeScan, params(12));
        trade.addView(tradeCard, params(8));

        // ==================== BOTTOM NAV (4 TABS, TEXT-ONLY) ====================
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setPadding(dp(4), dp(5), dp(4), dp(5));
        nav.setBackgroundColor(Color.TRANSPARENT);

        String[] navLabels = {
                "⌂\nHome", "▥\nCharts", "⚡\nSignals", "⚙\nSettings"
        };

        for (int i = 0; i < navLabels.length; i++) {
            final int targetPage = i;
            Button button = new Button(this);
            navigationButtons[i] = button;
            button.setText(navLabels[i]);
            button.setTextSize(10);
            button.setAllCaps(false);
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setMinHeight(0);
            button.setMinimumHeight(0);
            button.setPadding(dp(2), dp(3), dp(2), dp(3));
            button.setBackgroundColor(Color.TRANSPARENT);
            button.setTextColor(WHITE);
            button.setShadowLayer(6f, 0f, 2f, Color.BLACK);
            button.setOnClickListener(v -> {
                playTapSound();
                ForexPilotVisuals.pulseView(button);
                showPage(targetPage);
            });

            LinearLayout.LayoutParams navParams = new LinearLayout.LayoutParams(0, dp(50), 1f);
            navParams.setMargins(dp(3), 0, dp(3), 0);
            nav.addView(button, navParams);
        }

        root.addView(nav);
        setContentView(root);

        chartPairSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressPairSpinnerCallback) {
                    suppressPairSpinnerCallback = false;
                    return;
                }
                if (position < 0 || position >= markets.length) return;
                String chosen = markets[position];
                if (!chosen.equals(selectedMarket)) {
                    playTapSound();
                    selectedMarket = chosen;
                    resetForNewSelection();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        signalFilterSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressFilterSpinnerCallback) {
                    suppressFilterSpinnerCallback = false;
                    return;
                }
                if (position < 0 || position >= filterOptions.size()) return;
                playTapSound();
                selectedSignalFilter = filterOptions.get(position);
                renderSignalsList();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        resetTradeStyleDisplay();
        showPage(currentPage);
        updateChartModeButtons();
        updateTimeframeButtons();
        renderSignalsList();
        syncLatestSignalCard();
    }

    private LinearLayout createWatchCard(String pair) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(8), dp(6), dp(8), dp(6));
        card.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView pairLabel = createText(pair, 12, WHITE, true);
        topRow.addView(pairLabel);

        ForexPilotVisuals.FlagPairBadge flagBadge = new ForexPilotVisuals.FlagPairBadge(this);
        flagBadge.setPair(pair);
        LinearLayout.LayoutParams flagParams = new LinearLayout.LayoutParams(dp(42), dp(20));
        flagParams.leftMargin = dp(5);
        topRow.addView(flagBadge, flagParams);

        TextView tfTag = createText(selectedTimeframe, 9, MUTED, true);
        LinearLayout.LayoutParams tfParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tfTag.setGravity(Gravity.END);
        topRow.addView(tfTag, tfParams);
        card.addView(topRow);

        TextView priceView = createText("--", 15, WHITE, true);
        card.addView(priceView, params(2));

        TextView rangeView = createText("H/L --", 9, MUTED, false);
        card.addView(rangeView, params(1));

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView changeView = createText("—", 10, MUTED, true);
        bottomRow.addView(changeView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ForexPilotVisuals.SparklineView sparkline = new ForexPilotVisuals.SparklineView(this);
        bottomRow.addView(sparkline, new LinearLayout.LayoutParams(dp(48), dp(18)));

        card.addView(bottomRow, params(2));

        card.setOnClickListener(v -> {
            playTapSound();
            ForexPilotVisuals.pulseView(card);
            selectedMarket = pair;
            if (chartPairSpinner != null) {
                int idx = indexOf(markets, pair);
                if (chartPairSpinner.getSelectedItemPosition() != idx) {
                    suppressPairSpinnerCallback = true;
                    chartPairSpinner.setSelection(idx);
                }
            }
            resetForNewSelection();
            showPage(PAGE_CHARTS);
        });

        WatchCardRefs refs = new WatchCardRefs();
        refs.flagBadge = flagBadge;
        refs.tfTagView = tfTag;
        refs.priceView = priceView;
        refs.changeView = changeView;
        refs.rangeView = rangeView;
        refs.sparklineView = sparkline;
        refs.cardView = card;
        watchCardMap.put(pair, refs);

        return card;
    }

    private LinearLayout createCompactSettingsTile(
            String icon,
            String title,
            TextView[] outTitleRef,
            int accentColor,
            Runnable onClick) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(8), dp(9), dp(8), dp(9));
        tile.setBackgroundColor(Color.TRANSPARENT);
        tile.setOnClickListener(v -> {
            ForexPilotVisuals.pulseView(tile);
            if (onClick != null) {
                onClick.run();
            }
        });

        TextView iconView = createText(icon, 18, accentColor, true);
        tile.addView(iconView);

        TextView titleView = createText(title, 12, WHITE, true);
        titleView.setGravity(Gravity.CENTER);
        tile.addView(titleView, params(3));

        if (outTitleRef != null && outTitleRef.length > 0) {
            outTitleRef[0] = titleView;
        }

        return tile;
    }

    private void refreshWatchlistSnapshot() {
        if (marketDataProvider == null) return;
        for (String pair : homeWatchPairs) {
            marketDataProvider.requestCandles(pair, selectedTimeframe, new MarketDataManager.MarketDataCallback() {
                @Override
                public void onCandlesReceived(List<Candle> candles) {
                    runOnUiThreadSafe(() -> {
                        if (candles != null && !candles.isEmpty()) {
                            latestCandlesByPair.put(pair, new ArrayList<>(candles));
                            refreshWatchlistUI();
                        }
                    });
                }

                @Override
                public void onPriceReceived(double price) { }

                @Override
                public void onError(String message) { }
            });
        }
    }

    private void refreshWatchlistUI() {
        for (Map.Entry<String, WatchCardRefs> entry : watchCardMap.entrySet()) {
            String pair = entry.getKey();
            WatchCardRefs refs = entry.getValue();
            if (refs.flagBadge != null) {
                refs.flagBadge.setPair(pair);
            }
            if (refs.tfTagView != null) {
                refs.tfTagView.setText(selectedTimeframe);
            }

            List<Candle> candles = latestCandlesByPair.get(pair);
            if (candles == null || candles.size() < 2) continue;

            Candle last = candles.get(candles.size() - 1);
            Candle prev = candles.get(candles.size() - 2);
            if (last == null || prev == null
                    || !isFinite(last.getClose()) || !isFinite(prev.getClose())
                    || prev.getClose() == 0.0) {
                continue;
            }

            double close = last.getClose();
            double deltaPct = ((close - prev.getClose()) / prev.getClose()) * 100.0;
            boolean positive = deltaPct >= 0.0;
            String pctText = String.format(Locale.US, "%.3f%%", deltaPct);

            refs.priceView.setText(formatPrice(pair, close));
            refs.changeView.setText((positive ? "▲ +" : "▼ ") + pctText);
            refs.changeView.setTextColor(positive ? GREEN : RED);

            if (refs.rangeView != null) {
                double high = last.getHigh();
                double low = last.getLow();
                int windowStart = Math.max(0, candles.size() - 12);
                for (int i = windowStart; i < candles.size(); i++) {
                    Candle c = candles.get(i);
                    if (c != null) {
                        if (isFinite(c.getHigh()) && (!isFinite(high) || c.getHigh() > high)) {
                            high = c.getHigh();
                        }
                        if (isFinite(c.getLow()) && (!isFinite(low) || c.getLow() < low)) {
                            low = c.getLow();
                        }
                    }
                }
                if (isFinite(high) && isFinite(low)) {
                    refs.rangeView.setText("H " + formatPrice(pair, high) + " • L " + formatPrice(pair, low));
                } else {
                    refs.rangeView.setText("H/L --");
                }
            }

            List<Double> closes = new ArrayList<>();
            int start = Math.max(0, candles.size() - 20);
            for (int i = start; i < candles.size(); i++) {
                Candle c = candles.get(i);
                if (c != null && isFinite(c.getClose())) {
                    closes.add(c.getClose());
                }
            }
            refs.sparklineView.setSeries(closes, positive ? GREEN : RED);

            if (pair.equals(selectedMarket)) {
                if (chartPriceText != null) {
                    chartPriceText.setText(formatPrice(pair, close));
                }
                if (chartDeltaText != null) {
                    chartDeltaText.setText("  " + (positive ? "▲ +" : "▼ ") + pctText);
                    chartDeltaText.setTextColor(positive ? GREEN : RED);
                }
            }
        }
    }

    private void scanAllMarkets() {
        if (!isForexMarketOpen(new Date())) {
            Toast.makeText(this, "Market closed — refreshing historical data", Toast.LENGTH_SHORT).show();
            requestChartCandles();
            refreshWatchlistSnapshot();
            return;
        }

        mtfScanning = false;
        requestCurrentSignal();
        refreshWatchlistSnapshot();

        if (marketDataProvider == null) return;
        for (String pair : markets) {
            marketDataProvider.requestCandles(pair, selectedTimeframe, new MarketDataManager.MarketDataCallback() {
                @Override
                public void onCandlesReceived(List<Candle> candles) {
                    if (candles == null || candles.isEmpty()) return;
                    Signal sig = SignalEngine.analyze(pair, selectedTimeframe, candles);
                    if (sig != null) {
                        runOnUiThreadSafe(() -> {
                            collectedSignalsByPair.put(pair, sig);
                            if (latestPreviewSignal == null || pair.equals(selectedMarket)) {
                                latestPreviewSignal = sig;
                            }
                            renderSignalsList();
                            syncLatestSignalCard();
                        });
                    }
                }

                @Override
                public void onPriceReceived(double price) { }

                @Override
                public void onError(String message) { }
            });
        }
    }

    private void syncLatestSignalCard() {
        if (latestPairText == null) return;

        Signal active = latestConfirmedSignal != null ? latestConfirmedSignal : latestPreviewSignal;
        String pairToShow = active != null ? active.getSymbol() : selectedMarket;
        if (latestFlagBadge != null) {
            latestFlagBadge.setPair(pairToShow);
        }

        boolean isConfirmed = false;
        if (active != null && latestConfirmedSignal != null) {
            isConfirmed = latestConfirmedSignal.getSymbol().equals(active.getSymbol())
                    && latestConfirmedSignal.getTimeframe().equals(active.getTimeframe())
                    && latestConfirmedSignal.getDirection() == active.getDirection();
        }

        ForexPilotVisuals.updateMtfProgressBadge(
                this,
                latestMtfBadgeText,
                mtfResults.size(),
                timeframes.length,
                mtfScanning,
                isConfirmed);

        if (active == null) {
            latestPairText.setText(selectedMarket);
            if (latestTfPillText != null) latestTfPillText.setText(selectedTimeframe);
            if (latestBadgeText != null) {
                latestBadgeText.setText("WAIT");
                latestBadgeText.setTextColor(YELLOW);
                latestBadgeText.setBackgroundColor(Color.TRANSPARENT);
            }
            if (latestRrText != null) latestRrText.setText("R:R --");
            if (latestEntryText != null) latestEntryText.setText("Entry: --");
            if (latestSlText != null) latestSlText.setText("SL: --");
            if (latestTpText != null) latestTpText.setText("TP: --");
            if (latestStatusText != null) {
                latestStatusText.setText("STATUS • AWAITING SIGNAL SCAN");
                latestStatusText.setTextColor(MUTED);
            }
            return;
        }

        latestPairText.setText(active.getSymbol());
        if (latestTfPillText != null) latestTfPillText.setText(active.getTimeframe());

        boolean isBuy = active.getDirection() == Signal.Direction.BUY;
        boolean isSell = active.getDirection() == Signal.Direction.SELL;
        int badgeColor = isBuy ? GREEN : (isSell ? RED : YELLOW);

        if (latestBadgeText != null) {
            latestBadgeText.setText(active.getDirection().name());
            latestBadgeText.setTextColor(badgeColor);
            latestBadgeText.setBackgroundColor(Color.TRANSPARENT);
            ForexPilotVisuals.pulseView(latestBadgeText);
        }

        if (latestEntryText != null) {
            latestEntryText.setText("Entry: " + formatPrice(active.getSymbol(), active.getEntry()));
        }
        if (latestSlText != null) {
            latestSlText.setText("SL: " + (isFinite(active.getStopLoss()) && active.getStopLoss() > 0
                    ? formatPrice(active.getSymbol(), active.getStopLoss()) : "--"));
        }
        if (latestTpText != null) {
            latestTpText.setText("TP: " + (isFinite(active.getTakeProfit1()) && active.getTakeProfit1() > 0
                    ? formatPrice(active.getSymbol(), active.getTakeProfit1()) : "--"));
        }

        if (latestRrText != null) {
            double entry = active.getEntry();
            double sl = active.getStopLoss();
            double tp1 = active.getTakeProfit1();
            double risk = Math.abs(entry - sl);
            double reward = Math.abs(tp1 - entry);
            if ((isBuy || isSell) && isFinite(risk) && risk > 0.0 && isFinite(reward) && reward > 0.0) {
                latestRrText.setText(String.format(Locale.US, "R:R 1:%.1f", reward / risk));
            } else {
                latestRrText.setText("R:R --");
            }
        }

        if (latestStatusText != null) {
            if (mtfScanning) {
                latestStatusText.setText("STATUS • SCANNING TIMEFRAMES ("
                        + Math.min(mtfRequestIndex + 1, timeframes.length) + "/" + timeframes.length + ")");
                latestStatusText.setTextColor(YELLOW);
            } else if (isConfirmed) {
                latestStatusText.setText("STATUS • MTF CONFIRMED");
                latestStatusText.setTextColor(GREEN);
            } else {
                latestStatusText.setText("STATUS • PREVIEW (AWAITING MTF ALIGNMENT)");
                latestStatusText.setTextColor(YELLOW);
            }
        }
    }

    private void renderSignalsList() {
        if (signalsListContainer == null) return;
        signalsListContainer.removeAllViews();

        List<Signal> rows = new ArrayList<>();
        if (latestConfirmedSignal != null) {
            rows.add(latestConfirmedSignal);
        }
        for (Signal s : collectedSignalsByPair.values()) {
            if (s != null && (latestConfirmedSignal == null
                    || !s.getSymbol().equals(latestConfirmedSignal.getSymbol())
                    || !s.getTimeframe().equals(latestConfirmedSignal.getTimeframe()))) {
                rows.add(s);
            }
        }

        List<Signal> filtered = new ArrayList<>();
        for (Signal s : rows) {
            if ("All Pairs".equals(selectedSignalFilter) || selectedSignalFilter.equals(s.getSymbol())) {
                filtered.add(s);
            }
        }

        if (filtered.isEmpty()) {
            LinearLayout emptyCard = createCard();
            emptyCard.addView(createText("No active scanned signals yet.", 14, WHITE, true));
            emptyCard.addView(createText("Tap \"SCAN MARKETS\" on Home to scan pairs.", 12, MUTED, false), params(4));
            signalsListContainer.addView(emptyCard);
            return;
        }

        int maxVisibleCards = 4;
        int visibleCount = Math.min(filtered.size(), maxVisibleCards);

        for (int i = 0; i < visibleCount; i++) {
            Signal sig = filtered.get(i);
            LinearLayout itemCard = new LinearLayout(this);
            itemCard.setOrientation(LinearLayout.HORIZONTAL);
            itemCard.setGravity(Gravity.CENTER_VERTICAL);
            itemCard.setPadding(dp(8), dp(9), dp(8), dp(9));
            itemCard.setBackgroundColor(Color.TRANSPARENT);

            boolean isBuy = sig.getDirection() == Signal.Direction.BUY;
            boolean isSell = sig.getDirection() == Signal.Direction.SELL;
            int pillColor = isBuy ? GREEN : (isSell ? RED : YELLOW);

            TextView badge = createText(sig.getDirection().name(), 12, pillColor, true);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(dp(6), dp(8), dp(6), dp(8));
            badge.setBackgroundColor(Color.TRANSPARENT);
            itemCard.addView(badge, new LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout midCol = new LinearLayout(this);
            midCol.setOrientation(LinearLayout.VERTICAL);
            midCol.setPadding(dp(10), 0, dp(8), 0);

            LinearLayout pairTitleRow = new LinearLayout(this);
            pairTitleRow.setOrientation(LinearLayout.HORIZONTAL);
            pairTitleRow.setGravity(Gravity.CENTER_VERTICAL);
            pairTitleRow.addView(createText(sig.getSymbol(), 14, WHITE, true));

            ForexPilotVisuals.FlagPairBadge rowBadge = new ForexPilotVisuals.FlagPairBadge(this);
            rowBadge.setPair(sig.getSymbol());
            LinearLayout.LayoutParams rowBadgeParams = new LinearLayout.LayoutParams(dp(36), dp(18));
            rowBadgeParams.leftMargin = dp(5);
            pairTitleRow.addView(rowBadge, rowBadgeParams);

            midCol.addView(pairTitleRow);
            midCol.addView(createText(sig.getTimeframe() + " • " + sig.getTrend(), 10, MUTED, false), params(1));
            itemCard.addView(midCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout rightCol = new LinearLayout(this);
            rightCol.setOrientation(LinearLayout.VERTICAL);
            rightCol.setGravity(Gravity.END);
            rightCol.addView(createText("Entry: " + formatPrice(sig.getSymbol(), sig.getEntry()), 10, WHITE, true));
            rightCol.addView(createText("SL: " + (isFinite(sig.getStopLoss()) && sig.getStopLoss() > 0
                    ? formatPrice(sig.getSymbol(), sig.getStopLoss()) : "--"), 10, RED, false), params(1));
            rightCol.addView(createText("TP: " + (isFinite(sig.getTakeProfit1()) && sig.getTakeProfit1() > 0
                    ? formatPrice(sig.getSymbol(), sig.getTakeProfit1()) : "--"), 10, GREEN, false), params(1));
            itemCard.addView(rightCol);

            itemCard.setOnClickListener(v -> {
                playTapSound();
                selectedMarket = sig.getSymbol();
                selectedTimeframe = sig.getTimeframe();
                if (chartPairSpinner != null) {
                    int idx = indexOf(markets, selectedMarket);
                    if (chartPairSpinner.getSelectedItemPosition() != idx) {
                        suppressPairSpinnerCallback = true;
                        chartPairSpinner.setSelection(idx);
                    }
                }
                updateTimeframeButtons();
                resetForNewSelection();
                showPage(PAGE_TRADE_PLAN);
            });

            signalsListContainer.addView(itemCard, params(i == 0 ? 0 : 5));
        }

        if (filtered.size() > maxVisibleCards) {
            TextView moreNote = createText(
                    "Showing top " + maxVisibleCards + " of " + filtered.size() + " signals (filter by pair above).",
                    10, MUTED, false);
            signalsListContainer.addView(moreNote, params(5));
        }
    }

    private void selectTimeframe(String tf) {
        if (tf == null || tf.equals(selectedTimeframe)) return;
        selectedTimeframe = tf;
        if (latestTfPillText != null) {
            latestTfPillText.setText(tf);
        }
        if (momentumText != null) {
            momentumText.setText("TIMEFRAME\n" + tf);
        }
        updateTimeframeButtons();
        resetForNewSelection();
    }

    private void updateTimeframeButtons() {
        for (Button btn : chartTfButtons) {
            boolean active = btn.getText().toString().equals(selectedTimeframe);
            setActionButtonSelected(btn, active);
        }
    }

    private void adjustChartZoom(float factor) {
        chartZoomFactor = Math.max(0.35f, Math.min(12f, chartZoomFactor * factor));
        if (forexChartView != null) {
            forexChartView.setZoomScale(chartZoomFactor);
        }
        Toast.makeText(this, String.format(Locale.US, "Chart zoom: %.0f%%", chartZoomFactor * 100f), Toast.LENGTH_SHORT).show();
    }

    private void resetChartZoom() {
        chartZoomFactor = 1.0f;
        if (forexChartView != null) {
            forexChartView.resetViewport();
        }
        Toast.makeText(this, "Chart view reset", Toast.LENGTH_SHORT).show();
    }

    private void selectChartMode(int mode) {
        chartMode = mode;
        if (chartPreferences != null) {
            chartPreferences.edit().putInt("chart_mode", chartMode).apply();
        }
        if (forexChartView != null) {
            forexChartView.setChartMode(chartMode);
        }
        updateChartModeButtons();
    }

    private void updateChartModeButtons() {
        if (candlesButton == null) return;
        setActionButtonSelected(candlesButton, chartMode == ForexChartView.MODE_CANDLES);
        setActionButtonSelected(lineButton, chartMode == ForexChartView.MODE_LINE);
        setActionButtonSelected(barsButton, chartMode == ForexChartView.MODE_BARS);
    }

    private void setActionButtonSelected(Button button, boolean selected) {
        if (button == null) return;
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setTextColor(selected ? GOLD : MUTED);
    }

    private Button createSmallActionButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(10);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(8), dp(5), dp(8), dp(5));
        button.setTextColor(WHITE);
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setShadowLayer(6f, 0f, 2f, Color.BLACK);
        return button;
    }

    private LinearLayout createPage(int index) {
        boolean isMainTab = index >= PAGE_HOME && index <= PAGE_SETTINGS;

        if (isMainTab) {
            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(10), dp(6), dp(10), dp(8));
            body.setBackgroundColor(Color.TRANSPARENT);

            View pageView = ForexPilotVisuals.wrapWithAiRobotBackdrop(this, body);

            appPages[index] = pageView;
            pageContainer.addView(pageView, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            return body;
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.BLACK);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), dp(8), dp(12), dp(16));
        body.setBackgroundColor(Color.TRANSPARENT);
        scroll.addView(body);

        View wrappedSubpage = ForexPilotVisuals.wrapWithAiRobotBackdrop(this, scroll);
        appPages[index] = wrappedSubpage;
        pageContainer.addView(wrappedSubpage, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return body;
    }

    private void showPage(int index) {
        if (appPages == null || navigationButtons == null) return;
        currentPage = Math.max(0, Math.min(index, appPages.length - 1));

        for (int i = 0; i < appPages.length; i++) {
            if (appPages[i] != null) {
                appPages[i].setVisibility(i == currentPage ? View.VISIBLE : View.GONE);
            }
        }

        int activeNav = -1;
        if (currentPage == PAGE_HOME) activeNav = 0;
        else if (currentPage == PAGE_CHARTS) activeNav = 1;
        else if (currentPage == PAGE_SIGNALS) activeNav = 2;
        else if (currentPage == PAGE_SETTINGS
                || currentPage == PAGE_MARKET_WATCH
                || currentPage == PAGE_SIGNAL_HISTORY
                || currentPage == PAGE_ANALYSIS
                || currentPage == PAGE_TRADE_PLAN) {
            activeNav = 3;
        }

        for (int i = 0; i < navigationButtons.length; i++) {
            Button button = navigationButtons[i];
            if (button == null) continue;
            button.setBackgroundColor(Color.TRANSPARENT);
            button.setTextColor(i == activeNav ? GOLD : MUTED);
        }
    }

    private void addSubpageBackButton(LinearLayout page, String title, int returnPage) {
        Button back = createButton("←  BACK");
        back.setTextSize(11);
        back.setOnClickListener(v -> {
            playTapSound();
            showPage(returnPage);
        });
        page.addView(back, params(4));
        page.addView(createText(title, 18, WHITE, true), params(8));
    }

    private void loadMarketWatch() {
        if (marketWatchBody == null) return;
        marketWatchBody.removeAllViews();

        if (marketDataProvider == null) {
            marketWatchBody.addView(createText("CONNECTING TO MARKET DATA...", 13, YELLOW, true));
            return;
        }

        MarketWatchView view = new MarketWatchView(
                this,
                marketDataProvider,
                symbol -> {
                    playTapSound();
                    selectedMarket = symbol;
                    if (chartPairSpinner != null) {
                        int idx = indexOf(markets, symbol);
                        if (chartPairSpinner.getSelectedItemPosition() != idx) {
                            suppressPairSpinnerCallback = true;
                            chartPairSpinner.setSelection(idx);
                        }
                    }
                    resetForNewSelection();
                    showPage(PAGE_CHARTS);
                });

        marketWatchBody.addView(view, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void loadSignalHistory() {
        if (signalHistoryBody == null) return;
        signalHistoryBody.removeAllViews();

        SignalHistoryView view = new SignalHistoryView(this, signalHistoryStore);
        signalHistoryBody.addView(view, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private int indexOf(String[] values, String target) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(target)) return i;
        }
        return 0;
    }

    private void updateTradeStyleDisplay(TradeStyleEngine.TradeStylePlan plan) {
        if (plan == null || !plan.isTradeAllowed()) {
            resetTradeStyleDisplay();
            return;
        }

        currentTradeStylePlan = plan;
        String styleName;
        switch (plan.getStyle()) {
            case SCALP:
                styleName = "SCALP";
                break;
            case DAY_TRADE:
                styleName = "DAY TRADE";
                break;
            case SWING:
                styleName = "SWING";
                break;
            default:
                resetTradeStyleDisplay();
                return;
        }

        int directionColor = plan.getDirection() == Signal.Direction.BUY ? GREEN : RED;
        String styleLabel = "TRADE STYLE • " + styleName + " • " + plan.getDirection().name();
        String confidenceLabel = "CONFIDENCE • " + plan.getConfidence() + "/100";
        String reviewLabel = "REVIEW • " + plan.getReviewTime();

        if (homeTradeStyleText != null) {
            homeTradeStyleText.setText(styleLabel);
            homeTradeStyleText.setTextColor(directionColor);
        }
        if (homeConfidenceText != null) {
            homeConfidenceText.setText(confidenceLabel);
            homeConfidenceText.setTextColor(WHITE);
        }
        if (homeReviewTimeText != null) {
            homeReviewTimeText.setText(reviewLabel);
            homeReviewTimeText.setTextColor(GOLD);
        }
        if (homeStyleReasonText != null) {
            homeStyleReasonText.setText(plan.getReason());
            homeStyleReasonText.setTextColor(MUTED);
        }
        if (tradeStyleText != null) {
            tradeStyleText.setText(styleLabel);
            tradeStyleText.setTextColor(directionColor);
        }
        if (confidenceText != null) {
            confidenceText.setText("RULE-BASED CONFIDENCE • " + plan.getConfidence() + "/100");
            confidenceText.setTextColor(WHITE);
        }
        if (reviewTimeText != null) {
            reviewTimeText.setText("SUGGESTED REVIEW • " + plan.getReviewTime());
            reviewTimeText.setTextColor(GOLD);
        }
        if (styleReasonText != null) {
            styleReasonText.setText(plan.getReason()
                    + "\n\nReview time is a reminder to reassess the market, not a guaranteed exit time.");
            styleReasonText.setTextColor(MUTED);
        }
    }

    private void resetTradeStyleDisplay() {
        currentTradeStylePlan = null;

        if (homeTradeStyleText != null) {
            homeTradeStyleText.setText("TRADE STYLE • WAIT");
            homeTradeStyleText.setTextColor(YELLOW);
        }
        if (homeConfidenceText != null) {
            homeConfidenceText.setText("CONFIDENCE • --");
            homeConfidenceText.setTextColor(MUTED);
        }
        if (homeReviewTimeText != null) {
            homeReviewTimeText.setText("REVIEW • --");
            homeReviewTimeText.setTextColor(MUTED);
        }
        if (homeStyleReasonText != null) {
            homeStyleReasonText.setText("Waiting for confirmed timeframe agreement.");
            homeStyleReasonText.setTextColor(MUTED);
        }
        if (tradeStyleText != null) {
            tradeStyleText.setText("TRADE STYLE                  WAIT");
            tradeStyleText.setTextColor(YELLOW);
        }
        if (confidenceText != null) {
            confidenceText.setText("RULE-BASED CONFIDENCE       --");
            confidenceText.setTextColor(MUTED);
        }
        if (reviewTimeText != null) {
            reviewTimeText.setText("SUGGESTED REVIEW             --");
            reviewTimeText.setTextColor(MUTED);
        }
        if (styleReasonText != null) {
            styleReasonText.setText("Waiting for confirmed timeframe agreement.");
            styleReasonText.setTextColor(MUTED);
        }
    }

    private void cancelMtfWatchdog() {
        if (mtfWatchdogRunnable != null) {
            mainHandler.removeCallbacks(mtfWatchdogRunnable);
            mtfWatchdogRunnable = null;
        }
    }

    private void resetForNewSelection() {
        cancelMtfWatchdog();
        mtfGeneration++;
        mtfScanning = false;
        pendingPrimarySignal = null;
        mtfResults.clear();
        mtfRequestIndex = 0;
        chartZoomFactor = 1.0f;

        resetMtfDisplay();
        resetTradeStyleDisplay();
        clearTradeLevels();
        syncLatestSignalCard();

        if (signalText != null) {
            signalText.setText("WAIT");
            signalText.setTextColor(YELLOW);
        }
        if (priceText != null) priceText.setText("PRICE  --");
        if (chartPriceText != null) chartPriceText.setText("--");
        if (trendText != null) trendText.setText("TREND\n--");
        if (momentumText != null) momentumText.setText("TIMEFRAME\n" + selectedTimeframe);

        if (forexChartView != null) {
            forexChartView.clearChart();
            forexChartView.clearTradeLevels();
            forexChartView.setChartMode(chartMode);
        }

        if (signalAlertCoordinator != null) {
            signalAlertCoordinator.setMarket(selectedMarket);
        }

        requestChartCandles();
        if (signalRepository != null && isForexMarketOpen(new Date())) {
            requestCurrentSignal();
        }
    }

    private void updateTimeAndSessions() {
        Date now = new Date();

        String timeStr = SAST_TIME_FMT.get().format(now);
        String dateStr = SAST_DATE_FMT.get().format(now).toUpperCase(Locale.ENGLISH);

        if (clockText != null) {
            clockText.setText(timeStr + " SAST");
        }
        if (dateText != null) {
            dateText.setText(dateStr);
        }

        boolean open = isForexMarketOpen(now);

        if (forexStatusText != null) {
            forexStatusText.setText(open ? "● MARKET OPEN" : "● MARKET CLOSED");
            forexStatusText.setTextColor(open ? GREEN : RED);
        }

        if (nextMarketText != null) {
            if (open) {
                nextMarketText.setText(mtfScanning
                        ? "SCANNER • MULTI-TIMEFRAME ANALYSIS"
                        : "SCANNER • ACTIVE");
                nextMarketText.setTextColor(GREEN);
            } else {
                nextMarketText.setText("MARKET CLOSED • HISTORICAL DATA AVAILABLE");
                nextMarketText.setTextColor(MUTED);
            }
        }

        if (open && !lastForexOpen && signalRepository != null) {
            requestCurrentSignal();
        }
        if (!open && lastForexOpen) {
            resetTradeStyleDisplay();
        }

        if (signalAlertCoordinator != null) {
            if (open && notificationsEnabled) {
                signalAlertCoordinator.setMarket(selectedMarket);
                signalAlertCoordinator.start();
            } else if (lastForexOpen || !notificationsEnabled) {
                signalAlertCoordinator.stop();
            }
        }

        lastForexOpen = open;

        updateSession(sydneySessionText, "SYDNEY", "Australia/Sydney", 8, 17, now);
        updateSession(tokyoSessionText, "TOKYO", "Asia/Tokyo", 9, 18, now);
        updateSession(londonSessionText, "LONDON", "Europe/London", 8, 17, now);
        updateSession(newYorkSessionText, "NEW YORK", "America/New_York", 8, 17, now);
    }

    private boolean isForexMarketOpen(Date date) {
        Calendar ny = Calendar.getInstance(NY_TZ, Locale.ENGLISH);
        ny.setTime(date);

        int day = ny.get(Calendar.DAY_OF_WEEK);
        int minutes = ny.get(Calendar.HOUR_OF_DAY) * 60 + ny.get(Calendar.MINUTE);

        if (day == Calendar.SATURDAY) return false;
        if (day == Calendar.SUNDAY) return minutes >= 17 * 60;
        if (day == Calendar.FRIDAY) return minutes < 17 * 60;
        return true;
    }

    private void updateSession(
            TextView view,
            String name,
            String zoneId,
            int openHour,
            int closeHour,
            Date now
    ) {
        if (view == null) return;
        TimeZone zone = TimeZone.getTimeZone(zoneId);
        Calendar local = Calendar.getInstance(zone, Locale.ENGLISH);
        local.setTime(now);

        int day = local.get(Calendar.DAY_OF_WEEK);
        int minutes = local.get(Calendar.HOUR_OF_DAY) * 60 + local.get(Calendar.MINUTE);

        boolean weekend = day == Calendar.SATURDAY || day == Calendar.SUNDAY;
        boolean open = !weekend && minutes >= openHour * 60 && minutes < closeHour * 60;

        SimpleDateFormat hm = HM_FMT.get();
        hm.setTimeZone(zone);
        String localTime = hm.format(now);

        hm.setTimeZone(SAST_TZ);
        String sastTime = hm.format(now);

        view.setText("● " + name + " • " + (open ? "OPEN" : "CLOSED")
                + " • " + localTime + " (" + sastTime + " SAST)");
        view.setTextColor(open ? GREEN : MUTED);
    }

    private void showMarketClosedState() {
        cancelMtfWatchdog();
        mtfGeneration++;
        mtfScanning = false;
        pendingPrimarySignal = null;
        mtfResults.clear();

        if (signalText != null) {
            signalText.setText("WAIT");
            signalText.setTextColor(YELLOW);
        }
        if (trendText != null) {
            trendText.setText("TREND\nHISTORICAL");
        }
        clearTradeLevels();
        resetMtfDisplay();
        resetTradeStyleDisplay();
        syncLatestSignalCard();
    }

    private void connectToMarketData() {
        String apiKey = AppConfig.getTwelveDataApiKey();
        marketDataProvider = new TwelveDataProvider(apiKey);

        signalRepository = new SignalRepository(
                marketDataProvider,
                new SignalRepository.SignalCallback() {

            @Override
            public void onCandles(String symbol, String timeframe, List<Candle> candles) {
                runOnUiThreadSafe(() -> {
                    if (candles != null && !candles.isEmpty()) {
                        latestCandlesByPair.put(symbol, new ArrayList<>(candles));
                        refreshWatchlistUI();
                    }
                    if (forexChartView == null
                            || !selectedMarket.equals(symbol)
                            || !selectedTimeframe.equals(timeframe)
                            || candles == null
                            || candles.isEmpty()) {
                        return;
                    }
                    forexChartView.setCandles(candles);
                });
            }

            @Override
            public void onSignal(Signal signal) {
                runOnUiThreadSafe(() -> {
                    if (signal == null) return;
                    collectedSignalsByPair.put(signal.getSymbol(), signal);
                    if (latestPreviewSignal == null || selectedMarket.equals(signal.getSymbol())) {
                        latestPreviewSignal = signal;
                    }
                    renderSignalsList();
                    syncLatestSignalCard();

                    if (!selectedMarket.equals(signal.getSymbol())
                            || !selectedTimeframe.equals(signal.getTimeframe())) {
                        return;
                    }

                    if (!isForexMarketOpen(new Date())) {
                        updatePrimaryDashboard(signal);
                        resetTradeStyleDisplay();
                        return;
                    }

                    pendingPrimarySignal = signal;
                    resetTradeStyleDisplay();
                    updatePrimaryDashboard(signal);
                    requestMultiTimeframeAnalysis(signal.getSymbol());
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThreadSafe(() -> {
                    cancelMtfWatchdog();
                    mtfGeneration++;
                    mtfScanning = false;
                    pendingPrimarySignal = null;

                    resetTradeStyleDisplay();
                    clearTradeLevels();
                    syncLatestSignalCard();

                    if (signalText != null) {
                        signalText.setText("WAIT");
                        signalText.setTextColor(YELLOW);
                    }
                    if (nextMarketText != null && message != null && !message.trim().isEmpty()) {
                        nextMarketText.setText("DATA ERROR • " + message);
                    }
                    if (mtfConfluenceText != null) {
                        mtfConfluenceText.setText("MTF CONFLUENCE • DATA ERROR");
                        mtfConfluenceText.setTextColor(RED);
                    }
                    resetMtfDisplay();
                });
            }
        });

        signalNotificationManager = new SignalNotificationManager(this);

        backgroundScanner = new BackgroundScanner((market, timeframe, callback) -> {
            if (marketDataProvider == null) {
                callback.onError("NO MARKET DATA PROVIDER");
                return;
            }
            marketDataProvider.requestCandles(market, timeframe, new MarketDataManager.MarketDataCallback() {
                @Override
                public void onCandlesReceived(List<Candle> candles) {
                    if (candles == null || candles.isEmpty()) {
                        callback.onError("NO CANDLE DATA");
                        return;
                    }
                    callback.onSignal(SignalEngine.analyze(market, timeframe, candles));
                }

                @Override
                public void onPriceReceived(double price) { }

                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        });

        signalAlertCoordinator = new SignalAlertCoordinator(backgroundScanner, signalNotificationManager);
        signalAlertCoordinator.setMarket(selectedMarket);

        if (isForexMarketOpen(new Date()) && notificationsEnabled) {
            signalAlertCoordinator.start();
        }
    }

    private void requestChartCandles() {
        if (marketDataProvider == null) return;

        final String market = selectedMarket;
        final String timeframe = selectedTimeframe;

        marketDataProvider.requestCandles(market, timeframe, new MarketDataManager.MarketDataCallback() {
            @Override
            public void onCandlesReceived(List<Candle> candles) {
                runOnUiThreadSafe(() -> {
                    if (candles != null && !candles.isEmpty()) {
                        latestCandlesByPair.put(market, new ArrayList<>(candles));
                        refreshWatchlistUI();

                        if (!collectedSignalsByPair.containsKey(market)) {
                            Signal preview = SignalEngine.analyze(market, timeframe, candles);
                            if (preview != null) {
                                collectedSignalsByPair.put(market, preview);
                                if (latestPreviewSignal == null) {
                                    latestPreviewSignal = preview;
                                }
                                renderSignalsList();
                                syncLatestSignalCard();
                            }
                        }
                    }
                    if (!market.equals(selectedMarket) || !timeframe.equals(selectedTimeframe)) {
                        return;
                    }
                    if (candles == null || candles.isEmpty()) return;

                    if (forexChartView != null) {
                        forexChartView.setCandles(candles);
                    }

                    Candle latest = candles.get(candles.size() - 1);
                    if (latest != null && isFinite(latest.getClose())) {
                        String formatted = formatPrice(market, latest.getClose());
                        if (priceText != null) priceText.setText("PRICE  " + formatted);
                        if (chartPriceText != null) chartPriceText.setText(formatted);
                    }
                });
            }

            @Override
            public void onPriceReceived(double price) {
                runOnUiThreadSafe(() -> {
                    if (market.equals(selectedMarket) && isFinite(price)) {
                        String formatted = formatPrice(market, price);
                        if (priceText != null) priceText.setText("PRICE  " + formatted);
                        if (chartPriceText != null) chartPriceText.setText(formatted);
                    }
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThreadSafe(() -> {
                    if (market.equals(selectedMarket) && timeframe.equals(selectedTimeframe) && nextMarketText != null) {
                        nextMarketText.setText("CHART ERROR • " + (message == null ? "UNKNOWN ERROR" : message));
                        nextMarketText.setTextColor(RED);
                    }
                });
            }
        });
    }

    private void requestCurrentSignal() {
        if (signalRepository == null) return;

        if (!isForexMarketOpen(new Date())) {
            requestChartCandles();
            resetTradeStyleDisplay();
            return;
        }

        final String market = selectedMarket;
        final String timeframe = selectedTimeframe;

        cancelMtfWatchdog();
        mtfGeneration++;
        mtfScanning = false;
        pendingPrimarySignal = null;
        mtfResults.clear();
        mtfRequestIndex = 0;

        resetMtfDisplay();
        resetTradeStyleDisplay();
        syncLatestSignalCard();

        if (signalText != null) {
            signalText.setText("WAIT");
            signalText.setTextColor(YELLOW);
        }
        clearTradeLevels();
        if (priceText != null) priceText.setText("PRICE  --");

        signalRepository.requestSignal(market, timeframe);
    }

    private void requestMultiTimeframeAnalysis(String market) {
        if (marketDataProvider == null) {
            finishMtfWithWait("NO DATA PROVIDER");
            return;
        }
        if (!isForexMarketOpen(new Date()) || !market.equals(selectedMarket)) {
            finishMtfWithWait("MARKET OR SELECTION CHANGED");
            return;
        }

        cancelMtfWatchdog();
        mtfResults.clear();
        mtfRequestIndex = 0;
        mtfScanning = true;

        final int activeGeneration = mtfGeneration;
        mtfWatchdogRunnable = () -> {
            if (isActivityActive() && mtfScanning && activeGeneration == mtfGeneration) {
                finishMtfWithWait("SCAN TIMED OUT");
            }
        };
        mainHandler.postDelayed(mtfWatchdogRunnable, MTF_SCAN_TIMEOUT_MS);

        resetMtfDisplay();
        resetTradeStyleDisplay();

        if (mtfConfluenceText != null) {
            mtfConfluenceText.setText("MTF CONFLUENCE • SCANNING 1/" + timeframes.length);
            mtfConfluenceText.setTextColor(YELLOW);
        }
        syncLatestSignalCard();

        requestNextMtfTimeframe(market, activeGeneration);
    }

    private void requestNextMtfTimeframe(String market, int scanGeneration) {
        if (!mtfScanning || scanGeneration != mtfGeneration) return;
        if (!isForexMarketOpen(new Date()) || !market.equals(selectedMarket)) {
            finishMtfWithWait("MARKET OR SELECTION CHANGED");
            return;
        }
        if (mtfRequestIndex >= timeframes.length) {
            finishMtfAnalysis(scanGeneration);
            return;
        }

        final String timeframe = timeframes[mtfRequestIndex];

        if (mtfConfluenceText != null) {
            mtfConfluenceText.setText("MTF CONFLUENCE • SCANNING "
                    + (mtfRequestIndex + 1) + "/" + timeframes.length + " • " + timeframe);
        }
        syncLatestSignalCard();

        marketDataProvider.requestCandles(market, timeframe, new MarketDataManager.MarketDataCallback() {
            @Override
            public void onCandlesReceived(List<Candle> candles) {
                runOnUiThreadSafe(() -> {
                    if (!mtfScanning || scanGeneration != mtfGeneration || !market.equals(selectedMarket)) return;

                    MultiTimeframeEngine.TimeframeResult result =
                            MultiTimeframeEngine.analyzeTimeframe(market, timeframe, candles);

                    if (result == null) {
                        result = new MultiTimeframeEngine.TimeframeResult(
                                timeframe, Signal.Direction.WAIT, "DATA ERROR", Double.NaN, Double.NaN);
                    }

                    mtfResults.add(result);
                    updateMtfBox(timeframe, result);
                    mtfRequestIndex++;
                    syncLatestSignalCard();

                    if (mtfRequestIndex < timeframes.length) {
                        requestNextMtfTimeframe(market, scanGeneration);
                    } else {
                        finishMtfAnalysis(scanGeneration);
                    }
                });
            }

            @Override
            public void onPriceReceived(double price) {
                runOnUiThreadSafe(() -> {
                    if (scanGeneration == mtfGeneration && market.equals(selectedMarket) && isFinite(price) && priceText != null) {
                        priceText.setText("PRICE  " + formatPrice(market, price));
                    }
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThreadSafe(() -> {
                    if (!mtfScanning || scanGeneration != mtfGeneration || !market.equals(selectedMarket)) return;

                    MultiTimeframeEngine.TimeframeResult result =
                            new MultiTimeframeEngine.TimeframeResult(
                                    timeframe, Signal.Direction.WAIT, "DATA ERROR", Double.NaN, Double.NaN);

                    mtfResults.add(result);
                    updateMtfBox(timeframe, result);
                    mtfRequestIndex++;
                    syncLatestSignalCard();

                    if (mtfRequestIndex < timeframes.length) {
                        requestNextMtfTimeframe(market, scanGeneration);
                    } else {
                        finishMtfAnalysis(scanGeneration);
                    }
                });
            }
        });
    }

    private boolean hasCompleteMtfData() {
        if (mtfResults.size() != timeframes.length) return false;

        for (String timeframe : timeframes) {
            MultiTimeframeEngine.TimeframeResult found = null;
            for (MultiTimeframeEngine.TimeframeResult result : mtfResults) {
                if (result != null && timeframe.equals(result.getTimeframe())) {
                    found = result;
                    break;
                }
            }
            if (found == null || found.getDirection() == null) return false;
            String trend = found.getTrend();
            if (trend == null || "UNKNOWN".equalsIgnoreCase(trend) || "DATA ERROR".equalsIgnoreCase(trend)) {
                return false;
            }
            if (!isFinite(found.getRsi()) || !isFinite(found.getAtr())) {
                return false;
            }
        }
        return true;
    }

    private void finishMtfAnalysis(int scanGeneration) {
        if (scanGeneration != mtfGeneration) return;
        cancelMtfWatchdog();
        mtfScanning = false;

        if (!isForexMarketOpen(new Date())
                || pendingPrimarySignal == null
                || !selectedMarket.equals(pendingPrimarySignal.getSymbol())
                || !selectedTimeframe.equals(pendingPrimarySignal.getTimeframe())) {
            finishMtfWithWait("PRIMARY SIGNAL OR MARKET CHANGED");
            return;
        }

        if (!hasCompleteMtfData()) {
            finishMtfWithWait("INCOMPLETE TIMEFRAME DATA");
            return;
        }

        MultiTimeframeEngine.ConfluenceResult confluence =
                MultiTimeframeEngine.calculateConfluence(mtfResults);

        if (confluence == null) {
            finishMtfWithWait("NO CONFLUENCE RESULT");
            return;
        }

        if (mtfConfluenceText != null) {
            mtfConfluenceText.setText("MTF CONFLUENCE • BUY " + confluence.getBuyCount()
                    + " • SELL " + confluence.getSellCount()
                    + " • WAIT " + confluence.getWaitCount()
                    + " • STRENGTH " + confluence.getStrength());
        }

        Signal.Direction primary = pendingPrimarySignal.getDirection();
        Signal.Direction mtf = confluence.getDirection();

        boolean primaryTrade = primary == Signal.Direction.BUY || primary == Signal.Direction.SELL;
        boolean mtfTrade = mtf == Signal.Direction.BUY || mtf == Signal.Direction.SELL;

        boolean confirmed = primaryTrade && mtfTrade && primary == mtf && confluence.getStrength() >= 4;

        if (confirmed) {
            TradeStyleEngine.TradeStylePlan plan =
                    TradeStyleEngine.selectBestStyle(pendingPrimarySignal, mtfResults);

            if (plan == null || !plan.isTradeAllowed()) {
                finishMtfWithWait("NO SUITABLE STYLE • "
                        + (plan == null ? "INSUFFICIENT CONFIRMATION" : plan.getReason()));
                return;
            }

            playConfirmedSignalSound();

            int color = mtf == Signal.Direction.BUY ? GREEN : RED;
            if (mtfConfluenceText != null) mtfConfluenceText.setTextColor(color);

            latestConfirmedSignal = pendingPrimarySignal;
            latestPreviewSignal = pendingPrimarySignal;
            collectedSignalsByPair.put(pendingPrimarySignal.getSymbol(), pendingPrimarySignal);
            renderSignalsList();
            syncLatestSignalCard();

            updateTradeStyleDisplay(plan);

            String historyKey = pendingPrimarySignal.getSymbol()
                    + "|" + pendingPrimarySignal.getTimeframe()
                    + "|" + pendingPrimarySignal.getDirection().name()
                    + "|" + pendingPrimarySignal.getEntry();

            if (signalHistoryStore != null && !historyKey.equals(lastSavedHistoryKey)) {
                signalHistoryStore.save(pendingPrimarySignal);
                lastSavedHistoryKey = historyKey;
            }

            if (forexChartView != null) {
                forexChartView.setTradeLevels(pendingPrimarySignal);
            }

            updateDashboard(pendingPrimarySignal);
        } else {
            if (mtfConfluenceText != null) mtfConfluenceText.setTextColor(YELLOW);
            if (signalText != null) {
                signalText.setText("WAIT");
                signalText.setTextColor(YELLOW);
            }
            resetTradeStyleDisplay();
            clearTradeLevels();
            syncLatestSignalCard();
        }
    }

    private void finishMtfWithWait(String reason) {
        cancelMtfWatchdog();
        mtfGeneration++;
        mtfScanning = false;
        pendingPrimarySignal = null;

        resetTradeStyleDisplay();

        if (signalText != null) {
            signalText.setText("WAIT");
            signalText.setTextColor(YELLOW);
        }
        clearTradeLevels();
        syncLatestSignalCard();
        if (forexChartView != null) {
            forexChartView.clearTradeLevels();
        }
        if (mtfConfluenceText != null) {
            mtfConfluenceText.setText("MTF CONFLUENCE • WAIT • " + reason);
            mtfConfluenceText.setTextColor(YELLOW);
        }
    }

    private void resetMtfDisplay() {
        setMtfBox(mtf5mText, "5M", Signal.Direction.WAIT);
        setMtfBox(mtf15mText, "15M", Signal.Direction.WAIT);
        setMtfBox(mtf30mText, "30M", Signal.Direction.WAIT);
        setMtfBox(mtf1hText, "1H", Signal.Direction.WAIT);
        setMtfBox(mtf4hText, "4H", Signal.Direction.WAIT);
        setMtfBox(mtf1dText, "1D", Signal.Direction.WAIT);

        if (mtfConfluenceText != null) {
            mtfConfluenceText.setText("MTF CONFLUENCE • WAIT");
            mtfConfluenceText.setTextColor(YELLOW);
        }
    }

    private void updateMtfBox(String timeframe, MultiTimeframeEngine.TimeframeResult result) {
        if (result != null) {
            setMtfBox(getMtfTextView(timeframe), timeframe, result.getDirection());
        }
    }

    private TextView getMtfTextView(String timeframe) {
        if ("5M".equals(timeframe)) return mtf5mText;
        if ("15M".equals(timeframe)) return mtf15mText;
        if ("30M".equals(timeframe)) return mtf30mText;
        if ("1H".equals(timeframe)) return mtf1hText;
        if ("4H".equals(timeframe)) return mtf4hText;
        return mtf1dText;
    }

    private void setMtfBox(TextView view, String timeframe, Signal.Direction direction) {
        if (view == null) return;
        String label = direction == null ? "WAIT" : direction.name();
        view.setText(timeframe + "\n" + label);
        view.setTextColor(
                direction == Signal.Direction.BUY ? GREEN
                        : direction == Signal.Direction.SELL ? RED : YELLOW);
    }

    private TextView createCompactSessionRow(String name) {
        TextView view = createText("● " + name + " • CHECKING...", 11, MUTED, true);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(dp(6), dp(4), dp(6), dp(4));
        view.setBackgroundColor(Color.TRANSPARENT);
        return view;
    }

    private Spinner createSpinner(String[] values) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this, android.R.layout.simple_spinner_item, values) {

            private TextView styleText(View view) {
                TextView text = (TextView) view;
                text.setTextColor(WHITE);
                text.setBackgroundColor(Color.parseColor("#141418"));
                text.setPadding(dp(10), dp(6), dp(10), dp(6));
                text.setShadowLayer(4f, 0f, 1f, Color.BLACK);
                return text;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                return styleText(super.getView(position, convertView, parent));
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                return styleText(super.getDropDownView(position, convertView, parent));
            }
        };
        spinner.setAdapter(adapter);
        return spinner;
    }

    private TextView createMetric(String label, String value) {
        TextView view = createText(label + "\n" + value, 14, WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(8), dp(12), dp(8), dp(12));
        view.setBackgroundColor(Color.TRANSPARENT);
        return view;
    }

    private TextView createTradeRow(String label, int color) {
        TextView view = createText(label + "                         --", 13, color, true);
        view.setPadding(dp(8), dp(12), dp(8), dp(12));
        view.setBackgroundColor(Color.TRANSPARENT);
        return view;
    }

    private TextView createTimeframeBox(String text) {
        TextView view = createText(text, 12, WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(14), dp(12), dp(14), dp(12));
        view.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(0, 0, dp(7), 0);
        view.setLayoutParams(p);
        return view;
    }

    private LinearLayout createMetricRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(8), dp(10), dp(8), dp(10));
        card.setBackgroundColor(Color.TRANSPARENT);
        return card;
    }

    private LinearLayout createCompactCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(8), dp(6), dp(8), dp(6));
        card.setBackgroundColor(Color.TRANSPARENT);
        return card;
    }

    private GradientDrawable createRoundedBackground(int color, int strokeColor, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.TRANSPARENT);
        background.setCornerRadius(dp(radius));
        return background;
    }

    private LinearLayout.LayoutParams params(int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(topMargin);
        return p;
    }

    private LinearLayout.LayoutParams weightParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.setMargins(dp(3), 0, dp(3), 0);
        return p;
    }

    private LinearLayout.LayoutParams weightFillParams(int leftMargin, int topMargin, int rightMargin, int bottomMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        p.setMargins(leftMargin, topMargin, rightMargin, bottomMargin);
        return p;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private boolean isFinite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }

    private TextView createText(String text, float size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setBackgroundColor(Color.TRANSPARENT);
        view.setShadowLayer(6f, 0f, 2f, Color.BLACK);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        return view;
    }

    private Button createButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(12);
        button.setTextColor(GOLD);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setMinHeight(dp(42));
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setShadowLayer(6f, 0f, 2f, Color.BLACK);
        return button;
    }

    private String formatPrice(String symbol, double value) {
        if (!isFinite(value)) return "--";
        if ("USD/JPY".equalsIgnoreCase(symbol)) {
            return String.format(Locale.US, "%.3f", value);
        }
        if ("XAU/USD".equalsIgnoreCase(symbol)) {
            return String.format(Locale.US, "%.2f", value);
        }
        return String.format(Locale.US, "%.5f", value);
    }

    private void updatePrimaryDashboard(Signal signal) {
        if (signal == null
                || !selectedMarket.equals(signal.getSymbol())
                || !selectedTimeframe.equals(signal.getTimeframe())) {
            return;
        }

        if (isFinite(signal.getEntry())) {
            String p = formatPrice(signal.getSymbol(), signal.getEntry());
            if (priceText != null) priceText.setText("PRICE  " + p);
            if (chartPriceText != null) chartPriceText.setText(p);
        }
        if (trendText != null) trendText.setText("TREND\n" + signal.getTrend());
        if (momentumText != null) momentumText.setText("TIMEFRAME\n" + signal.getTimeframe());
        syncLatestSignalCard();
    }

    private void updateDashboard(Signal signal) {
        if (signal == null
                || !selectedMarket.equals(signal.getSymbol())
                || !selectedTimeframe.equals(signal.getTimeframe())) {
            return;
        }

        if (!isForexMarketOpen(new Date())) {
            updatePrimaryDashboard(signal);
            resetTradeStyleDisplay();
            return;
        }

        if (marketName != null) marketName.setText(signal.getSymbol());

        boolean isBuy = signal.getDirection() == Signal.Direction.BUY;
        boolean isSell = signal.getDirection() == Signal.Direction.SELL;
        int dirColor = isBuy ? GREEN : (isSell ? RED : YELLOW);

        if (isFinite(signal.getEntry())) {
            String entryStr = formatPrice(signal.getSymbol(), signal.getEntry());
            if (priceText != null) priceText.setText("PRICE  " + entryStr);
            if (chartPriceText != null) chartPriceText.setText(entryStr);
        }

        if (signalText != null) {
            signalText.setText(signal.getDirection().name());
            signalText.setTextColor(dirColor);
        }

        if (trendText != null) trendText.setText("TREND\n" + signal.getTrend());
        if (momentumText != null) momentumText.setText("TIMEFRAME\n" + signal.getTimeframe());

        if (isBuy || isSell) {
            String slStr = formatPrice(signal.getSymbol(), signal.getStopLoss());
            String tp1Str = formatPrice(signal.getSymbol(), signal.getTakeProfit1());
            String tp2Str = formatPrice(signal.getSymbol(), signal.getTakeProfit2());
            String tp3Str = formatPrice(signal.getSymbol(), signal.getTakeProfit3());

            if (entryText != null) entryText.setText("ENTRY                         " + formatPrice(signal.getSymbol(), signal.getEntry()));
            if (stopLossText != null) stopLossText.setText("STOP LOSS                  " + slStr);
            if (tp1Text != null) tp1Text.setText("TAKE PROFIT 1          " + tp1Str);
            if (tp2Text != null) tp2Text.setText("TAKE PROFIT 2          " + tp2Str);
            if (tp3Text != null) tp3Text.setText("TAKE PROFIT 3          " + tp3Str);

            if (forexChartView != null) {
                forexChartView.setTradeLevels(signal);
            }
        } else {
            resetTradeStyleDisplay();
            clearTradeLevels();
        }
        syncLatestSignalCard();
    }

    private void clearTradeLevels() {
        if (entryText != null) entryText.setText("ENTRY                         --");
        if (stopLossText != null) stopLossText.setText("STOP LOSS                  --");
        if (tp1Text != null) tp1Text.setText("TAKE PROFIT 1          --");
        if (tp2Text != null) tp2Text.setText("TAKE PROFIT 2          --");
        if (tp3Text != null) tp3Text.setText("TAKE PROFIT 3          --");

        if (forexChartView != null) {
            forexChartView.clearTradeLevels();
        }
    }

    private void enterFullscreenChart() {
        if (fullscreenChart || forexChartView == null) return;
        if (!(forexChartView.getParent() instanceof ViewGroup)) return;

        chartOriginalParent = (ViewGroup) forexChartView.getParent();
        chartOriginalIndex = chartOriginalParent.indexOfChild(forexChartView);
        chartOriginalLayoutParams = forexChartView.getLayoutParams();
        chartOriginalParent.removeView(forexChartView);

        View decorView = getWindow().getDecorView();
        previousSystemUiVisibility = decorView.getSystemUiVisibility();
        previousRequestedOrientation = getRequestedOrientation();

        fullscreenChartOverlay = new FrameLayout(this);
        fullscreenChartOverlay.setBackgroundColor(Color.BLACK);
        fullscreenChartOverlay.setFocusableInTouchMode(true);

        fullscreenChartOverlay.addView(forexChartView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        Button exitButton = createSmallActionButton("EXIT FULL SCREEN  ✕");
        exitButton.setOnClickListener(v -> {
            playTapSound();
            exitFullscreenChart();
        });

        FrameLayout.LayoutParams exitParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        exitParams.setMargins(dp(8), dp(8), dp(12), dp(8));
        fullscreenChartOverlay.addView(exitButton, exitParams);

        FrameLayout content = findViewById(android.R.id.content);
        if (content != null) {
            content.addView(fullscreenChartOverlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        int immersiveFlags = View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;

        decorView.setSystemUiVisibility(immersiveFlags);
        fullscreenChart = true;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        fullscreenChartOverlay.requestFocus();
    }

    private void exitFullscreenChart() {
        if (!fullscreenChart) return;

        if (forexChartView != null && forexChartView.getParent() instanceof ViewGroup) {
            ((ViewGroup) forexChartView.getParent()).removeView(forexChartView);
        }

        if (fullscreenChartOverlay != null) {
            FrameLayout content = findViewById(android.R.id.content);
            if (content != null) {
                content.removeView(fullscreenChartOverlay);
            }
            fullscreenChartOverlay = null;
        }

        if (chartOriginalParent != null && forexChartView != null) {
            int index = Math.max(0, Math.min(chartOriginalIndex, chartOriginalParent.getChildCount()));
            chartOriginalParent.addView(forexChartView, index, chartOriginalLayoutParams);
        }

        fullscreenChart = false;
        getWindow().getDecorView().setSystemUiVisibility(previousSystemUiVisibility);
        setRequestedOrientation(previousRequestedOrientation);

        if (forexChartView != null) forexChartView.requestLayout();

        chartOriginalParent = null;
        chartOriginalLayoutParams = null;
        chartOriginalIndex = -1;
    }

    @Override
    public void onBackPressed() {
        if (fullscreenChart) {
            exitFullscreenChart();
            return;
        }
        if (currentPage == PAGE_MARKET_WATCH
                || currentPage == PAGE_SIGNAL_HISTORY
                || currentPage == PAGE_ANALYSIS
                || currentPage == PAGE_TRADE_PLAN) {
            showPage(PAGE_SETTINGS);
            return;
        }
        if (currentPage != PAGE_HOME) {
            showPage(PAGE_HOME);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        activityStarted = false;
        cancelMtfWatchdog();
        mtfGeneration++;
        mainHandler.removeCallbacksAndMessages(null);
        clockHandler.removeCallbacksAndMessages(null);
        chartRefreshHandler.removeCallbacksAndMessages(null);
        if (scanButtonAnimator != null) {
            scanButtonAnimator.cancel();
            scanButtonAnimator = null;
        }
        releaseSoundEffects();

        if (signalAlertCoordinator != null) signalAlertCoordinator.stop();
        if (backgroundScanner != null) backgroundScanner.stop();
        if (signalRepository != null) signalRepository.stop();
        if (marketDataProvider != null) marketDataProvider.stop();

        super.onDestroy();
    }
}
