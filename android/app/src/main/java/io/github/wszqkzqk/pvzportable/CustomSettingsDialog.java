/*
 * Modernized Adaptive In-Game & Pre-Launch Custom Gameplay / Level / Plant Workshop Dialog.
 * Uses pure Android framework widgets so it renders crisply in both SDLActivity and AppCompatActivity.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class CustomSettingsDialog {
    // Modern Deep-Forest Emerald Palette
    private static final int COLOR_BG          = 0xFA0B1610;
    private static final int COLOR_SIDEBAR     = 0xFF08110C;
    private static final int COLOR_CARD        = 0xFF13241A;
    private static final int COLOR_CARD_HERO   = 0xFF162D20;
    private static final int COLOR_BORDER      = 0xFF244330;
    private static final int COLOR_BORDER_HI   = 0xFF3E8E5A;
    private static final int COLOR_ACCENT      = 0xFF2ECC71;
    private static final int COLOR_ACCENT_DARK = 0xFF1E8449;
    private static final int COLOR_AMBER       = 0xFFFFB74D;
    private static final int COLOR_CYAN        = 0xFF4DD0E1;
    private static final int COLOR_PURPLE      = 0xFFCE93D8;
    private static final int COLOR_DANGER      = 0xFFD32F2F;
    private static final int COLOR_TEXT        = 0xFFF0FDF4;
    private static final int COLOR_SUBTEXT     = 0xFF9AC4AA;
    private static final int COLOR_MUTED       = 0xFF6B9079;
    private static final int COLOR_INPUT_BG    = 0xFF0A140E;
    private static final int COLOR_CHIP_BG     = 0xFF1A3224;
    private static final int COLOR_CHIP_ACTIVE = 0xFF245737;

    private static final String[] TAB_ICONS = {"🎮", "🗺️", "🌱", "🧟", "⚡"};
    private static final String[] TAB_NAMES = {"玩法画面", "关卡精调", "植物高阶", "僵尸数值", "预设工具"};
    private static final String[] TAB_FULL_TITLES = {
        "🎮 核心玩法与画面显示",
        "🗺️ 自定义关卡与波次精调",
        "🌱 植物基础数值与高阶动态机制",
        "🧟 僵尸全局与单体属性调整",
        "⚡ 精选玩法预设与局内即时工具"
    };

    private final Context context;
    private final boolean isInGame;
    private final Runnable onDismissCallback;

    private Dialog dialog;
    private JSONObject config;
    private int currentTab = 0;
    private boolean isLandscape = false;
    private boolean suppressEvents = false;

    private final Button[] tabButtons = new Button[5];
    private final LinearLayout[] tabPanels = new LinearLayout[5];
    private TextView tvHeaderTitle;
    private TextView tvHeaderBadge;
    private ScrollView mainScrollView;

    // Tab 0: Core Gameplay & Display
    private Switch swEnabled;
    private Switch swShowPlantStackHud;
    private Spinner spDisplayScaleMode;
    private TextView tvDisplayScaleDesc;
    private Spinner spRenderBackend;
    private Spinner spRenderSharpness;
    private TextView tvSharpnessDesc;
    private Spinner spTargetFps;
    private Spinner spVsyncMode;
    private Switch swRenderInterpolation;
    private Switch swShowFpsOverlay;
    private Spinner spMode;
    private TextView tvModeDesc;
    private NumberControl ncGameSpeed;
    private Switch swAutoCollect;
    private Switch swNoCooldown;
    private NumberControl ncCooldownMult;

    // Tab 1: Custom Level Configuration
    private Spinner spCustomMap;
    private Switch swPauseZombieSpawning;
    private Spinner spDispatchRow;
    private Spinner spDispatchZombie;
    private NumberControl ncDispatchCount;
    private final Button[] laneEnableButtons = new Button[6];
    private final Button[] laneEditButtons = new Button[6];
    private final boolean[] laneEnabledState = {true, true, true, true, true, true};
    private final List<Set<Integer>> laneZombieSets = new ArrayList<>();
    private int activeEditLane = 0;
    private final Map<Integer, Button> laneZombieButtons = new HashMap<>();
    private TextView tvLaneRuleSummary;
    private NumberControl ncInitialSun;
    private Switch swUnlimitedSun;
    private NumberControl ncSunCap;
    private NumberControl ncSunDropMult;
    private NumberControl ncSunValuePct;
    private Spinner spSeedSlots;
    private NumberControl ncExactWaveCount;
    private NumberControl ncWaveCountMult;
    private NumberControl ncWaveDensityMult;
    private NumberControl ncFirstWaveDelay;
    private NumberControl ncWaveIntervalMult;
    private Spinner spZombiePool;
    private TextView tvZombiePoolDesc;
    private LinearLayout customZombiePickerBox;
    private TextView tvCustomZombieCount;
    private final Set<Integer> selectedCustomZombies = new HashSet<>();
    private final Map<Integer, Button> customZombieButtons = new HashMap<>();
    private Switch swFreePlantAnywhere;
    private Switch swDisableFog;
    private Switch swDisableGraves;
    private Switch swInfiniteMowers;

    // Tab 2: Plants (Global + Per-Plant Scope Toggle & Dual Simultaneous Config Slots)
    private boolean plantScopePerUnit = false;
    private int plantActiveSlot = 0; // 0 = 配置1(主配置), 1 = 配置2(叠加副配置)
    private Button btnScopeGlobal;
    private Button btnScopePerPlant;
    private Button btnPlantSlot1;
    private Button btnPlantSlot2;
    private LinearLayout globalSlot2BannerBox;
    private Switch swGlobalSlot2Enabled;
    private LinearLayout unitSlot2BannerBox;
    private Spinner spUnitSlot2State;
    private LinearLayout plantGlobalContainer;
    private LinearLayout plantUnitContainer;

    // Tab 2 - Global Plant Controls
    private NumberControl ncGlobalPlantCost;
    private NumberControl ncGlobalPlantHp;
    private NumberControl ncGlobalPlantDmg;
    private NumberControl ncGlobalPlantRate;
    private NumberControl ncGlobalAttackInterval;
    private Spinner spGlobalGrowthTrigger;
    private Spinner spGlobalGrowthFormula;
    private LinearLayout globalAlgoCompoundBox;
    private LinearLayout globalAlgoBasePctBox;
    private LinearLayout globalAlgoRefPctBox;
    private NumberControl ncGlobalRateScale;
    private NumberControl ncGlobalRateAdd;
    private NumberControl ncGlobalRateBasePct;
    private NumberControl ncGlobalRateRefVal;
    private NumberControl ncGlobalRateRefPct;
    private NumberControl ncGlobalMaxRate;
    private NumberControl ncGlobalDmgScale;
    private NumberControl ncGlobalDmgAdd;
    private NumberControl ncGlobalDmgBasePct;
    private NumberControl ncGlobalDmgRefVal;
    private NumberControl ncGlobalDmgRefPct;
    private NumberControl ncGlobalMaxDmg;
    private NumberControl ncGlobalGrowthCd;
    private NumberControl ncGlobalShotsPerStack;
    private TextView tvGlobalPreview;
    private NumberControl ncGlobalMultishot;
    private NumberControl ncGlobalPierce;
    private NumberControl ncGlobalCritChance;
    private NumberControl ncGlobalCritMult;
    private NumberControl ncGlobalSplashRad;
    private NumberControl ncGlobalSplashPct;
    private Spinner spGlobalBonusEffect;
    private NumberControl ncGlobalRegen;
    private Switch swGlobalExplode;

    // Tab 2 - Per-Plant Controls
    private EditText etPlantSearch;
    private Spinner spPlantUnit;
    private final List<CustomConfigCatalog.PlantInfo> filteredPlants = new ArrayList<>();
    private int selectedPlantId = 0;
    private TextView tvPlantRef;
    private NumberControl ncUnitPlantCost;
    private NumberControl ncUnitPlantCd;
    private NumberControl ncUnitPlantHp;
    private NumberControl ncUnitPlantDmg;
    private NumberControl ncUnitPlantRate;
    private NumberControl ncUnitAttackInterval;
    private Spinner spUnitGrowthTrigger;
    private Spinner spUnitGrowthFormula;
    private LinearLayout unitAlgoCompoundBox;
    private LinearLayout unitAlgoBasePctBox;
    private LinearLayout unitAlgoRefPctBox;
    private NumberControl ncUnitRateScale;
    private NumberControl ncUnitRateAdd;
    private NumberControl ncUnitRateBasePct;
    private NumberControl ncUnitRateRefVal;
    private NumberControl ncUnitRateRefPct;
    private NumberControl ncUnitMaxRate;
    private NumberControl ncUnitDmgScale;
    private NumberControl ncUnitDmgAdd;
    private NumberControl ncUnitDmgBasePct;
    private NumberControl ncUnitDmgRefVal;
    private NumberControl ncUnitDmgRefPct;
    private NumberControl ncUnitMaxDmg;
    private NumberControl ncUnitGrowthCd;
    private NumberControl ncUnitShotsPerStack;
    private TextView tvUnitPreview;
    private NumberControl ncUnitMultishot;
    private NumberControl ncUnitPierce;
    private NumberControl ncUnitCritChance;
    private NumberControl ncUnitCritMult;
    private NumberControl ncUnitSplashRad;
    private NumberControl ncUnitSplashPct;
    private Spinner spUnitBonusEffect;
    private NumberControl ncUnitRegen;
    private Spinner spUnitExplode;
    private LinearLayout plantOverrideChipsBox;
    private TextView tvPlantOverrideEmpty;

    // Tab 3: Zombies
    private NumberControl ncZombieHp;
    private NumberControl ncZombieSpeed;
    private NumberControl ncZombieDmg;
    private EditText etZombieSearch;
    private Spinner spZombieUnit;
    private final List<CustomConfigCatalog.ZombieInfo> filteredZombies = new ArrayList<>();
    private int selectedZombieId = 0;
    private TextView tvZombieRef;
    private NumberControl ncUnitZombieBodyHp;
    private NumberControl ncUnitZombieHpMult;
    private NumberControl ncUnitZombieSpeedMult;
    private NumberControl ncUnitZombieDmgMult;
    private LinearLayout zombieOverrideChipsBox;
    private TextView tvZombieOverrideEmpty;

    public static void show(Context context, boolean isInGame, Runnable onDismiss) {
        new CustomSettingsDialog(context, isInGame, onDismiss).open();
    }

    private CustomSettingsDialog(Context context, boolean isInGame, Runnable onDismiss) {
        this.context = context;
        this.isInGame = isInGame;
        this.onDismissCallback = onDismiss;
        this.config = CustomConfigBridge.loadConfig(context, isInGame);
    }

    private void open() {
        dialog = new Dialog(context, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        isLandscape = dm.widthPixels > dm.heightPixels;

        LinearLayout rootShell = new LinearLayout(context);
        rootShell.setOrientation(isLandscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        rootShell.setBackground(makeRoundRect(COLOR_BG, COLOR_BORDER_HI, 16, 1.5f));
        rootShell.setClipToPadding(false);

        if (isLandscape) {
            rootShell.addView(buildLandscapeSidebar(), new LinearLayout.LayoutParams(dp(122), ViewGroup.LayoutParams.MATCH_PARENT));
            rootShell.addView(buildRightContentColumn(), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        } else {
            rootShell.addView(buildPortraitTopBar());
            rootShell.addView(buildRightContentColumn(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        dialog.setContentView(rootShell);

        Window win = dialog.getWindow();
        if (win != null) {
            int maxW = Math.min((int) (dm.widthPixels * (isLandscape ? 0.94f : 0.96f)), dp(960));
            int maxH = Math.min((int) (dm.heightPixels * (isLandscape ? 0.93f : 0.90f)), dp(720));
            win.setLayout(maxW, maxH);
            win.setGravity(Gravity.CENTER);
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            if (isInGame) {
                win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                WindowManager.LayoutParams lp = win.getAttributes();
                lp.dimAmount = 0.62f;
                win.setAttributes(lp);
            }
        }

        dialog.setOnDismissListener(d -> {
            if (onDismissCallback != null) {
                onDismissCallback.run();
            }
        });

        bindConfigToViews();
        switchTab(0);
        dialog.show();
    }

    // ==================== SHELL LAYOUTS ====================

    private View buildLandscapeSidebar() {
        LinearLayout rail = new LinearLayout(context);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setPadding(dp(8), dp(12), dp(8), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_SIDEBAR);
        float r = dp(16);
        bg.setCornerRadii(new float[]{r, r, 0, 0, 0, 0, r, r});
        rail.setBackground(bg);

        TextView brand = new TextView(context);
        brand.setText("🌿 自定义工坊");
        brand.setTextColor(COLOR_TEXT);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        brand.setTypeface(null, Typeface.BOLD);
        brand.setGravity(Gravity.CENTER);
        rail.addView(brand);

        TextView ver = new TextView(context);
        ver.setText("v3.2 · 地图/双配置/叠层HUD");
        ver.setTextColor(COLOR_ACCENT);
        ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, dp(2), 0, dp(10));
        rail.addView(ver);

        ScrollView navScroll = new ScrollView(context);
        LinearLayout navCol = new LinearLayout(context);
        navCol.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            Button btn = new Button(context);
            btn.setText(TAB_ICONS[i] + " " + TAB_NAMES[i]);
            btn.setAllCaps(false);
            btn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            btn.setPadding(dp(10), dp(10), dp(8), dp(10));
            btn.setMinHeight(0);
            btn.setMinimumHeight(0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(6));
            btn.setOnClickListener(v -> switchTab(idx));
            tabButtons[i] = btn;
            navCol.addView(btn, lp);
        }
        navScroll.addView(navCol);
        rail.addView(navScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView tip = new TextView(context);
        tip.setText(isInGame ? "● 局内实时生效" : "● 预配置模式");
        tip.setTextColor(COLOR_MUTED);
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, dp(6), 0, 0);
        rail.addView(tip);
        return rail;
    }

    private View buildPortraitTopBar() {
        LinearLayout top = new LinearLayout(context);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(12), dp(10), dp(12), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_SIDEBAR);
        float r = dp(16);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        top.setBackground(bg);

        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView brand = new TextView(context);
        brand.setText("🌿 PvZ 自定义工坊 v3.1");
        brand.setTextColor(COLOR_TEXT);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        brand.setTypeface(null, Typeface.BOLD);
        titleRow.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button closeX = makePillButton("✕", 0xFF1F3527, COLOR_SUBTEXT, 13);
        closeX.setOnClickListener(v -> dialog.dismiss());
        titleRow.addView(closeX);
        top.addView(titleRow);

        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = new LinearLayout(context);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setPadding(0, dp(8), 0, dp(2));
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            Button btn = new Button(context);
            btn.setText(TAB_ICONS[i] + " " + TAB_NAMES[i]);
            btn.setAllCaps(false);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            btn.setPadding(dp(11), dp(6), dp(11), dp(6));
            btn.setMinHeight(0);
            btn.setMinimumHeight(0);
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            btn.setOnClickListener(v -> switchTab(idx));
            tabButtons[i] = btn;
            strip.addView(btn, lp);
        }
        hsv.addView(strip);
        top.addView(hsv);
        return top;
    }

    private View buildRightContentColumn() {
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), dp(10), dp(12), dp(10));

        // Slim Header Row
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(2), 0, dp(2), dp(8));

        tvHeaderTitle = new TextView(context);
        tvHeaderTitle.setTextColor(COLOR_TEXT);
        tvHeaderTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, isLandscape ? 15 : 13.5f);
        tvHeaderTitle.setTypeface(null, Typeface.BOLD);
        header.addView(tvHeaderTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tvHeaderBadge = new TextView(context);
        tvHeaderBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvHeaderBadge.setTypeface(null, Typeface.BOLD);
        tvHeaderBadge.setPadding(dp(9), dp(3), dp(9), dp(3));
        header.addView(tvHeaderBadge);

        if (isLandscape) {
            Button closeBtn = makePillButton("✕", 0xFF1B3023, COLOR_SUBTEXT, 12);
            closeBtn.setOnClickListener(v -> dialog.dismiss());
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.setMargins(dp(8), 0, 0, 0);
            header.addView(closeBtn, clp);
        }
        col.addView(header);

        // Main Content Scroll Area
        mainScrollView = new ScrollView(context);
        mainScrollView.setFillViewport(true);
        LinearLayout panelHost = new LinearLayout(context);
        panelHost.setOrientation(LinearLayout.VERTICAL);

        tabPanels[0] = buildTab0Core();
        tabPanels[1] = buildTab1Level();
        tabPanels[2] = buildTab2Plants();
        tabPanels[3] = buildTab3Zombies();
        tabPanels[4] = buildTab4PresetsTools();

        for (LinearLayout panel : tabPanels) {
            panelHost.addView(panel, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        mainScrollView.addView(panelHost);
        col.addView(mainScrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Sticky Footer Bar
        LinearLayout footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(0, dp(8), 0, 0);

        Button btnReset = makeActionButton("↺ 恢复默认", 0xFF28201E, 0xFFFFAB91);
        btnReset.setOnClickListener(v -> {
            config = CustomConfigBridge.createDefaultConfig();
            bindConfigToViews();
            Toast.makeText(context, "已恢复默认参数（点击「保存并生效」应用）", Toast.LENGTH_SHORT).show();
        });
        footer.addView(btnReset, new LinearLayout.LayoutParams(0, dp(40), 0.9f));

        Button btnCancel = makeActionButton("取消", 0xFF1A2D22, COLOR_SUBTEXT);
        btnCancel.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, dp(40), 0.8f);
        cancelLp.setMargins(dp(8), 0, dp(8), 0);
        footer.addView(btnCancel, cancelLp);

        Button btnSave = makeActionButton("✓ 保存并生效", COLOR_ACCENT_DARK, Color.WHITE);
        btnSave.setTypeface(null, Typeface.BOLD);
        btnSave.setBackground(makeRoundRect(COLOR_ACCENT_DARK, COLOR_ACCENT, 10, 1.2f));
        btnSave.setOnClickListener(v -> {
            collectViewsIntoConfig();
            boolean ok = CustomConfigBridge.saveAndApply(context, config, isInGame);
            if (context instanceof PvZPortableActivity) {
                ((PvZPortableActivity) context).applyPreferredRefreshRate(config.optInt("targetFps", 120));
            }
            Toast.makeText(context, ok
                    ? (isInGame ? "✓ 已保存并即时生效！" : "✓ 配置已保存，进入游戏自动生效")
                    : "配置写入失败，请检查存储权限", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });
        footer.addView(btnSave, new LinearLayout.LayoutParams(0, dp(40), 1.4f));

        col.addView(footer);
        return col;
    }

    // ==================== TAB 0: CORE & DISPLAY ====================

    private LinearLayout buildTab0Core() {
        LinearLayout panel = makePanel();

        // Card 1: Master & In-Game HUD
        LinearLayout c1 = makeCard("核心总开关", "画质、比例与高帧率设置在关闭数值引擎后仍独立生效", COLOR_ACCENT);
        swEnabled = addSwitchRow(c1, "启用自定义玩法与数值引擎",
                "关闭后所有数值自动回归原版（下方画质、比例与高帧率优化仍保持生效）");
        swEnabled.setOnCheckedChangeListener((b, checked) -> updateHeaderBadge());
        swShowPlantStackHud = addSwitchRow(c1, "对局中在植物后方实时显示叠层数与效果",
                "在每株已叠层/可成长植物后方实时显示层数(L)、攻速(F/间隔)与伤害倍率(D)");
        panel.addView(c1);

        // Card 1.5: Graphics Clarity, Aspect Ratio & High-FPS Engine
        LinearLayout cDisplay = makeCard("画质清晰度、画面比例与高帧率引擎", "切换图形后端需退出并重启游戏，其他显示设置保存后生效", COLOR_CYAN);
        spRenderBackend = addSpinnerRow(cDisplay, "图形后端", new String[]{"自动 · 优先 Vulkan", "兼容 · OpenGL ES 2.0"});
        String backendNote = "Vulkan 初始化失败时自动使用 OpenGL ES 2.0。若显示异常，请在启动前选择兼容模式。";
        if (isInGame) {
            backendNote = "当前使用 " + (CustomConfigBridge.nativeUsingVulkan() ? "Vulkan" : "OpenGL ES 2.0") + "。" + backendNote;
        }
        cDisplay.addView(makeNoteText(backendNote));
        spDisplayScaleMode = addSpinnerRow(cDisplay, "画面比例与防拉伸适配", CustomConfigCatalog.DISPLAY_SCALE_MODE_NAMES);
        tvDisplayScaleDesc = makeNoteText("");
        cDisplay.addView(tvDisplayScaleDesc);
        spDisplayScaleMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos >= 0 && pos < CustomConfigCatalog.DISPLAY_SCALE_MODE_DESCS.length) {
                    tvDisplayScaleDesc.setText(CustomConfigCatalog.DISPLAY_SCALE_MODE_DESCS[pos]);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        spRenderSharpness = addSpinnerRow(cDisplay, "画质锐化与高清渲染", CustomConfigCatalog.RENDER_SHARPNESS_NAMES);
        tvSharpnessDesc = makeNoteText("");
        cDisplay.addView(tvSharpnessDesc);
        spRenderSharpness.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos >= 0 && pos < CustomConfigCatalog.RENDER_SHARPNESS_DESCS.length) {
                    tvSharpnessDesc.setText(CustomConfigCatalog.RENDER_SHARPNESS_DESCS[pos]);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        spTargetFps = addSpinnerRow(cDisplay, "目标帧率上限（解锁高刷）", CustomConfigCatalog.TARGET_FPS_NAMES);
        spVsyncMode = addSpinnerRow(cDisplay, "帧同步策略（防掉帧卡顿）", CustomConfigCatalog.VSYNC_MODE_NAMES);
        swRenderInterpolation = addSwitchRow(cDisplay, "高帧率动态补帧插值（丝滑动画与弹道）",
                "在不改变原版 100Hz 物理机制的前提下，对植物/僵尸骨骼动画、子弹、阳光与小推车逐帧插值，让 90/120/144/165+ FPS 真正丝滑");
        swShowFpsOverlay = addSwitchRow(cDisplay, "屏幕角落实时显示帧率（FPS / 帧耗时）",
                "对局时显示在左下角，菜单界面显示在左上角，实时监控流畅度");
        String displayInfo = detectDisplayRefreshSummary();
        if (!displayInfo.isEmpty()) {
            cDisplay.addView(makeNoteText(displayInfo));
        }
        panel.addView(cDisplay);

        // Card 2: Gameplay Mode
        LinearLayout c2 = makeCard("特殊玩法模式", "内置 5 种玩法预设引擎，可与自定义数值自由叠加", COLOR_CYAN);
        spMode = addSpinnerRow(c2, "当前玩法模式", CustomConfigCatalog.GAMEPLAY_MODE_NAMES);
        tvModeDesc = makeNoteText("");
        c2.addView(tvModeDesc);
        spMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos >= 0 && pos < CustomConfigCatalog.GAMEPLAY_MODE_DESCS.length) {
                    tvModeDesc.setText(CustomConfigCatalog.GAMEPLAY_MODE_DESCS[pos]);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        panel.addView(c2);

        // Card 3: Rhythm & Convenience
        LinearLayout c3 = makeCard("对局节奏与便捷功能", "调节全局倍速、自动收集与卡牌冷却", COLOR_AMBER);
        ncGameSpeed = addNumberControl(c3, "游戏全局倍速", "范围 0.1x ~ 500x（实时生效）",
                false, false, 0.1, 500.0, 0.25, "x",
                new String[]{"0.5x", "1x", "2x", "5x", "20x", "100x", "500x"},
                new String[]{"0.5", "1.0", "2.0", "5.0", "20.0", "100.0", "500.0"}, null);
        swAutoCollect = addSwitchRow(c3, "自动收集阳光与金币", "掉落的阳光、银币、金币与钻石自动飞入账");
        swNoCooldown = addSwitchRow(c3, "卡牌零冷却（无 CD 连续种植）", "所有植物卡槽种下后瞬间就绪");
        ncCooldownMult = addNumberControl(c3, "全局卡牌冷却倍率", "范围 0.001x ~ 300x（越小冷却越快）",
                false, false, 0.001, 300.0, 0.1, "x",
                new String[]{"0.001x", "0.05x", "0.5x", "1x", "10x", "100x"},
                new String[]{"0.001", "0.05", "0.5", "1.0", "10.0", "100.0"}, null);
        panel.addView(c3);

        return panel;
    }

    // ==================== TAB 1: DETAILED CUSTOM LEVEL ====================

    private LinearLayout buildTab1Level() {
        LinearLayout panel = makePanel();
        if (laneZombieSets.isEmpty()) {
            for (int r = 0; r < 6; r++) laneZombieSets.add(new HashSet<>());
        }

        // Card 0: Custom Map Selection & Real-Time Zombie Dispatch / Pause / Clear
        LinearLayout cMap = makeCard("🗺️ 自定义地图选择 & 实时派遣僵尸控制台",
                "自由切换 6 大经典地图，支持局内随时派遣指定路/具体僵尸/数量、清除与暂停自动刷怪", COLOR_PURPLE);
        spCustomMap = addSpinnerRow(cMap, "自定义关卡地图（保存即生效，重开本关更完整）", CustomConfigCatalog.MAP_BACKGROUND_NAMES);

        swPauseZombieSpawning = addSwitchRow(cMap, "⏸ 暂停自动刷怪波次（沙盒测试开关）",
                "暂停关卡波次倒计时且不会误触胜利结算；手动派遣僵尸依然实时有效");
        swPauseZombieSpawning.setOnCheckedChangeListener((b, checked) -> {
            if (!suppressEvents && isInGame) {
                CustomConfigBridge.trySetPauseZombieSpawning(checked);
            }
        });

        spDispatchRow = addSpinnerRow(cMap, "实时派遣：目标行路", CustomConfigCatalog.DISPATCH_ROW_NAMES);
        List<String> dispZLabels = new ArrayList<>();
        for (int zId : CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS) {
            CustomConfigCatalog.ZombieInfo zi = CustomConfigCatalog.findZombie(zId);
            dispZLabels.add(zi != null ? ("#" + zId + " " + zi.name) : ("#" + zId));
        }
        spDispatchZombie = addSpinnerRow(cMap, "实时派遣：具体僵尸种类", dispZLabels.toArray(new String[0]));
        ncDispatchCount = addNumberControl(cMap, "实时派遣：僵尸数量", "一次派遣 1 ~ 10000 只（多只自动错开纵队进场）",
                true, false, 1, 10000, 5, "只",
                new String[]{"1只", "5只", "20只", "100只", "500只", "2000只"},
                new String[]{"1", "5", "20", "100", "500", "2000"}, null);
        ncDispatchCount.setIntValue(5);

        if (isInGame) {
            LinearLayout dRow1 = makeRow(4, 4);
            addLiveToolBtn(dRow1, "🧟 立即派遣", COLOR_ACCENT_DARK, Color.WHITE, () -> {
                int rowSel = spDispatchRow.getSelectedItemPosition();
                int row = (rowSel <= 0) ? -1 : (rowSel - 1);
                int zPos = clampInt(spDispatchZombie.getSelectedItemPosition(), 0, CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS.length - 1);
                int zId = CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS[zPos];
                int cnt = clampInt(ncDispatchCount.getIntOr(1), 1, 10000);
                CustomConfigBridge.trySpawnZombies(row, zId, cnt);
                CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.findZombie(zId);
                String rowTxt = (row < 0) ? "随机路" : ("第" + (row + 1) + "路");
                Toast.makeText(context, "✓ 已向" + rowTxt + "派遣 " + cnt + " 只" + (info != null ? info.name : "僵尸"), Toast.LENGTH_SHORT).show();
            });
            addLiveToolBtn(dRow1, "🧹 清除该路", 0xFF263544, 0xFF81D4FA, () -> {
                int rowSel = spDispatchRow.getSelectedItemPosition();
                int row = (rowSel <= 0) ? -1 : (rowSel - 1);
                CustomConfigBridge.tryClearZombiesInRow(row);
                Toast.makeText(context, row < 0 ? "🧹 已清除全场僵尸" : ("🧹 已清除第 " + (row + 1) + " 路僵尸"), Toast.LENGTH_SHORT).show();
            });
            addLiveToolBtn(dRow1, "💥 清空全场", 0xFF421D1D, 0xFFFFAB91, () -> {
                CustomConfigBridge.tryClearZombiesInRow(-1);
                Toast.makeText(context, "💥 已实时清除全场所有僵尸", Toast.LENGTH_SHORT).show();
            });
            cMap.addView(dRow1);
        } else {
            cMap.addView(makeNoteText("💡 进入对局后，可在本页或点击右下角悬浮「🧟 派遣」按钮随时实时派遣/清场/暂停！"));
        }
        panel.addView(cMap);

        // Card 0B: Per-Lane Spawn Enable & Per-Lane Specific Zombie Types
        LinearLayout cLane = makeCard("🛣️ 分路出怪定制（指定哪一路出怪 & 每路出什么僵尸）",
                "勾选允许出怪的行路，并可分别为第 1~6 路指定只出哪些具体僵尸（某路留空则跟随全局出怪池）", COLOR_AMBER);

        TextView tvRowEnableLbl = makeNoteText("允许自动波次出怪的行路（点击开关，5路地图自动忽略第6路）：");
        tvRowEnableLbl.setTextColor(COLOR_TEXT);
        cLane.addView(tvRowEnableLbl);

        LinearLayout laneToggleRow = makeRow(2, 4);
        for (int r = 0; r < 6; r++) {
            final int rowIdx = r;
            Button b = makePillButton("✓ " + (r + 1) + "路", COLOR_CHIP_ACTIVE, Color.WHITE, 11f);
            b.setSingleLine(true);
            b.setOnClickListener(v -> {
                laneEnabledState[rowIdx] = !laneEnabledState[rowIdx];
                refreshLaneConfigVisuals();
            });
            laneEnableButtons[r] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(32), 1f);
            if (r > 0) lp.setMargins(dp(4), 0, 0, 0);
            laneToggleRow.addView(b, lp);
        }
        cLane.addView(laneToggleRow);

        HorizontalScrollView laneQuickHsv = new HorizontalScrollView(context);
        laneQuickHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout laneQuickRow = new LinearLayout(context);
        laneQuickRow.setOrientation(LinearLayout.HORIZONTAL);
        laneQuickRow.setPadding(0, dp(2), 0, dp(6));
        addLaneMaskQuickBtn(laneQuickRow, "全路开启", 63);
        addLaneMaskQuickBtn(laneQuickRow, "只出第3路(中路)", 1 << 2);
        addLaneMaskQuickBtn(laneQuickRow, "只出1/3/5路", (1 << 0) | (1 << 2) | (1 << 4));
        addLaneMaskQuickBtn(laneQuickRow, "只出2/4路", (1 << 1) | (1 << 3));
        addLaneMaskQuickBtn(laneQuickRow, "全路关闭", 0);
        laneQuickHsv.addView(laneQuickRow);
        cLane.addView(laneQuickHsv);

        TextView tvLaneZTitle = makeNoteText("为指定行路配置具体出怪僵尸（先点选要编辑的路，再勾选下方僵尸）：");
        tvLaneZTitle.setTextColor(COLOR_TEXT);
        cLane.addView(tvLaneZTitle);

        LinearLayout laneEditRow = makeRow(2, 6);
        for (int r = 0; r < 6; r++) {
            final int rowIdx = r;
            Button b = makePillButton((r + 1) + "路", COLOR_CHIP_BG, COLOR_SUBTEXT, 11f);
            b.setSingleLine(true);
            b.setOnClickListener(v -> {
                activeEditLane = rowIdx;
                refreshLaneConfigVisuals();
            });
            laneEditButtons[r] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(32), 1f);
            if (r > 0) lp.setMargins(dp(4), 0, 0, 0);
            laneEditRow.addView(b, lp);
        }
        cLane.addView(laneEditRow);

        LinearLayout lanePickerBox = new LinearLayout(context);
        lanePickerBox.setOrientation(LinearLayout.VERTICAL);
        lanePickerBox.setPadding(dp(8), dp(8), dp(8), dp(8));
        lanePickerBox.setBackground(makeRoundRect(COLOR_INPUT_BG, COLOR_BORDER_HI, 10, 1f));

        HorizontalScrollView lqHsv = new HorizontalScrollView(context);
        lqHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout lqRow = new LinearLayout(context);
        lqRow.setOrientation(LinearLayout.HORIZONTAL);
        lqRow.setPadding(0, 0, 0, dp(6));
        addLaneZombieQuickBtn(lqRow, "清空(跟随全局)", new int[]{});
        addLaneZombieQuickBtn(lqRow, "仅普通", new int[]{0});
        addLaneZombieQuickBtn(lqRow, "仅巨人+红眼", new int[]{23, 32});
        addLaneZombieQuickBtn(lqRow, "重甲精英", new int[]{4, 7, 12, 22, 23});
        addLaneZombieQuickBtn(lqRow, "泳池水怪", new int[]{11, 14, 16});
        addLaneZombieQuickBtn(lqRow, "植物僵尸", new int[]{26, 27, 28, 29, 30, 31});
        lqHsv.addView(lqRow);
        lanePickerBox.addView(lqHsv);

        int lCols = isLandscape ? 4 : 3;
        LinearLayout lGridRow = null;
        laneZombieButtons.clear();
        for (int i = 0; i < CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS.length; i++) {
            if (i % lCols == 0) {
                lGridRow = new LinearLayout(context);
                lGridRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.setMargins(0, 0, 0, dp(5));
                lanePickerBox.addView(lGridRow, rlp);
            }
            final int zId = CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS[i];
            CustomConfigCatalog.ZombieInfo zInfo = CustomConfigCatalog.findZombie(zId);
            String shortName = (zInfo != null ? zInfo.name.replace("僵尸", "") : ("#" + zId));
            if (shortName.isEmpty()) shortName = "普通";
            Button btn = makePillButton(shortName, COLOR_CHIP_BG, COLOR_SUBTEXT, 11f);
            btn.setSingleLine(true);
            btn.setOnClickListener(v -> {
                Set<Integer> cur = laneZombieSets.get(activeEditLane);
                if (cur.contains(zId)) cur.remove(zId);
                else cur.add(zId);
                refreshLaneConfigVisuals();
            });
            laneZombieButtons.put(zId, btn);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(30), 1f);
            if (i % lCols != 0) blp.setMargins(dp(4), 0, 0, 0);
            lGridRow.addView(btn, blp);
        }
        int lRem = CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS.length % lCols;
        if (lRem != 0 && lGridRow != null) {
            for (int k = lRem; k < lCols; k++) {
                View spacer = new View(context);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(30), 1f);
                slp.setMargins(dp(4), 0, 0, 0);
                lGridRow.addView(spacer, slp);
            }
        }
        cLane.addView(lanePickerBox);

        tvLaneRuleSummary = makeNoteText("");
        tvLaneRuleSummary.setTextColor(COLOR_CYAN);
        cLane.addView(tvLaneRuleSummary);
        panel.addView(cLane);

        // Card 1: Sun & Economy
        LinearLayout c1 = makeCard("☀️ 阳光经济与卡槽配置", "自由掌控开局阳光、阳光上限、天降频率与卡槽数", COLOR_AMBER);
        ncInitialSun = addNumberControl(c1, "开局初始阳光", "-1 = 跟随原版关卡，或填 0 ~ 10亿（新开关卡生效）",
                true, false, -1, 1000000000.0, 100, "",
                new String[]{"原版(-1)", "1000", "1万", "100万", "1亿", "10亿"},
                new String[]{"-1", "1000", "10000", "1000000", "100000000", "1000000000"}, null);
        swUnlimitedSun = addSwitchRow(c1, "无限阳光（种植不扣阳光）",
                "开启后任意植物均可直接种植且不消耗阳光，实时生效");
        ncSunCap = addNumberControl(c1, "阳光存储上限", "原版上限 9990，最高可扩至 10亿",
                true, false, 9990, 1000000000.0, 10000, "",
                new String[]{"9990", "10万", "1000万", "1亿", "10亿"},
                new String[]{"9990", "100000", "10000000", "100000000", "1000000000"}, null);
        ncSunValuePct = addNumberControl(c1, "单颗阳光收益比例", "范围 10% ~ 100万%（200% = 每颗大阳光 50）",
                true, false, 10, 1000000.0, 50, "%",
                new String[]{"100%", "500%", "2000%", "1万%", "10万%", "100万%"},
                new String[]{"100", "500", "2000", "10000", "100000", "1000000"}, null);
        ncSunDropMult = addNumberControl(c1, "天降阳光间隔倍率", "范围 0.01x ~ 300x（越小掉得越快，0.01x = 100倍天降频率）",
                false, false, 0.01, 300.0, 0.1, "x",
                new String[]{"0.01x", "0.1x", "0.5x", "1x", "10x", "100x"},
                new String[]{"0.01", "0.1", "0.5", "1.0", "10.0", "100.0"}, null);
        spSeedSlots = addSpinnerRow(c1, "卡槽数量覆写",
                new String[]{"遵循原版进度", "6 槽", "7 槽", "8 槽", "9 槽", "10 槽"});
        panel.addView(c1);

        // Card 2: Waves & Zombie Pool
        LinearLayout c2 = makeCard("🌊 波次编排与出怪池定制", "保存后当前关卡剩余波次、密度、出怪种类立即热生效！", COLOR_CYAN);
        ncExactWaveCount = addNumberControl(c2, "指定精确总波数", "填 0 = 按下方倍率缩放；填 1~10000 = 强制本关总波数（进度条左侧同步显示 当前/总波数）",
                true, false, 0, 10000, 5, "波",
                new String[]{"按倍率(0)", "10波", "50波", "200波", "1000波", "10000波"},
                new String[]{"0", "10", "50", "200", "1000", "10000"}, null);
        ncWaveCountMult = addNumberControl(c2, "波数缩放倍率", "当精确波数为 0 时生效（0.2x ~ 500x）",
                false, false, 0.2, 500.0, 0.25, "x",
                new String[]{"0.5x", "1x", "5x", "20x", "100x", "500x"},
                new String[]{"0.5", "1.0", "5.0", "20.0", "100.0", "500.0"}, null);
        ncWaveDensityMult = addNumberControl(c2, "每波僵尸密度倍率", "直接按倍数放大每波实际出怪数量（0.2x ~ 1000x）",
                false, false, 0.2, 1000.0, 0.5, "x",
                new String[]{"1x", "5x", "20x", "100x", "500x", "1000x"},
                new String[]{"1.0", "5.0", "20.0", "100.0", "500.0", "1000.0"}, null);
        ncFirstWaveDelay = addNumberControl(c2, "首波来袭延迟倍率", "范围 0.01x ~ 300x（0.01x = 开局几乎立刻来怪）",
                false, false, 0.01, 300.0, 0.2, "x",
                new String[]{"0.01x", "0.2x", "1x", "10x", "100x"},
                new String[]{"0.01", "0.2", "1.0", "10.0", "100.0"}, null);
        ncWaveIntervalMult = addNumberControl(c2, "波次间隔时间倍率", "范围 0.01x ~ 300x（0.01x = 极速高压刷波）",
                false, false, 0.01, 300.0, 0.2, "x",
                new String[]{"0.01x", "0.2x", "1x", "10x", "100x"},
                new String[]{"0.01", "0.2", "1.0", "10.0", "100.0"}, null);

        spZombiePool = addSpinnerRow(c2, "关卡出怪池模式", CustomConfigCatalog.ZOMBIE_POOL_NAMES);
        tvZombiePoolDesc = makeNoteText("");
        c2.addView(tvZombiePoolDesc);

        // Collapsible Custom Zombie Types Multi-Select Panel (visible when mode == 5)
        customZombiePickerBox = new LinearLayout(context);
        customZombiePickerBox.setOrientation(LinearLayout.VERTICAL);
        customZombiePickerBox.setPadding(dp(8), dp(8), dp(8), dp(8));
        customZombiePickerBox.setBackground(makeRoundRect(COLOR_INPUT_BG, COLOR_BORDER_HI, 10, 1f));
        LinearLayout.LayoutParams czLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        czLp.setMargins(0, dp(4), 0, dp(4));
        customZombiePickerBox.setLayoutParams(czLp);

        tvCustomZombieCount = new TextView(context);
        tvCustomZombieCount.setTextColor(COLOR_AMBER);
        tvCustomZombieCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvCustomZombieCount.setTypeface(null, Typeface.BOLD);
        tvCustomZombieCount.setPadding(0, 0, 0, dp(6));
        customZombiePickerBox.addView(tvCustomZombieCount);

        HorizontalScrollView qHsv = new HorizontalScrollView(context);
        qHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout qRow = new LinearLayout(context);
        qRow.setOrientation(LinearLayout.HORIZONTAL);
        qRow.setPadding(0, 0, 0, dp(6));
        addCustomZombieQuickBtn(qRow, "全部常用", new int[]{0, 2, 3, 4, 5, 6, 7, 8, 12, 15, 16, 17, 18, 21, 22, 23, 32});
        addCustomZombieQuickBtn(qRow, "只选巨人", new int[]{23, 32});
        addCustomZombieQuickBtn(qRow, "重甲精英", new int[]{4, 6, 7, 12, 21, 22, 23, 32});
        addCustomZombieQuickBtn(qRow, "植物僵尸", new int[]{26, 27, 28, 29, 30, 31});
        addCustomZombieQuickBtn(qRow, "清空", new int[]{});
        qHsv.addView(qRow);
        customZombiePickerBox.addView(qHsv);

        int cols = isLandscape ? 4 : 3;
        LinearLayout gridRow = null;
        customZombieButtons.clear();
        for (int i = 0; i < CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS.length; i++) {
            if (i % cols == 0) {
                gridRow = new LinearLayout(context);
                gridRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.setMargins(0, 0, 0, dp(5));
                customZombiePickerBox.addView(gridRow, rlp);
            }
            final int zId = CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS[i];
            CustomConfigCatalog.ZombieInfo zInfo = CustomConfigCatalog.findZombie(zId);
            String shortName = (zInfo != null ? zInfo.name.replace("僵尸", "") : ("#" + zId));
            if (shortName.isEmpty()) shortName = "普通";
            Button btn = makePillButton(shortName, COLOR_CHIP_BG, COLOR_SUBTEXT, 11f);
            btn.setSingleLine(true);
            btn.setOnClickListener(v -> {
                if (selectedCustomZombies.contains(zId)) {
                    selectedCustomZombies.remove(zId);
                } else {
                    selectedCustomZombies.add(zId);
                }
                refreshCustomZombieGridVisuals();
            });
            customZombieButtons.put(zId, btn);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(32), 1f);
            if (i % cols != 0) blp.setMargins(dp(4), 0, 0, 0);
            gridRow.addView(btn, blp);
        }
        // Pad last row so buttons align evenly
        int rem = CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS.length % cols;
        if (rem != 0 && gridRow != null) {
            for (int k = rem; k < cols; k++) {
                View spacer = new View(context);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, dp(32), 1f);
                slp.setMargins(dp(4), 0, 0, 0);
                gridRow.addView(spacer, slp);
            }
        }
        customZombiePickerBox.setVisibility(View.GONE);
        c2.addView(customZombiePickerBox);

        spZombiePool.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (pos >= 0 && pos < CustomConfigCatalog.ZOMBIE_POOL_DESCS.length) {
                    tvZombiePoolDesc.setText(CustomConfigCatalog.ZOMBIE_POOL_DESCS[pos]);
                }
                customZombiePickerBox.setVisibility(pos == 5 ? View.VISIBLE : View.GONE);
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        panel.addView(c2);

        // Card 3: Terrain & Battlefield Rules
        LinearLayout c3 = makeCard("🧱 地形机制与防线规则", "突破场地限制、迷雾、墓碑与小推车机制（均支持局内即时生效）", COLOR_ACCENT);
        swFreePlantAnywhere = addSwitchRow(c3, "无视地形自由种植",
                "跳过水池需睡莲、屋顶需花盆、墓碑/弹坑/冰道/未铺草地限制，且可直接种大部分紫卡升级植物");
        swDisableFog = addSwitchRow(c3, "迷雾关卡永久去雾（实时生效）",
                "彻底清除黑夜泳池迷雾，全场视野清晰无遮挡");
        swDisableGraves = addSwitchRow(c3, "禁止生成墓碑（局内保存立刻清墓碑）",
                "黑夜与墓碑关卡开局不再刷出墓碑，局内开启也会立刻清除现有墓碑");
        swInfiniteMowers = addSwitchRow(c3, "无限小推车（全行配车 + 触发后自动补车）",
                "每行都有推车保护，触发压过僵尸后立即滚入一辆全新小推车");

        if (isInGame) {
            Button btnRestart = makeActionButton("🔄 保存配置并重开当前关卡（从第 1 波全新体验）", 0xFF1E3342, 0xFF81D4FA);
            btnRestart.setBackground(makeRoundRect(0xFF1E3342, COLOR_CYAN, 10, 1f));
            btnRestart.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
            rlp.setMargins(0, dp(8), 0, 0);
            btnRestart.setOnClickListener(v -> {
                collectViewsIntoConfig();
                CustomConfigBridge.saveAndApply(context, config, true);
                CustomConfigBridge.tryRestartLevel();
                Toast.makeText(context, "✓ 已保存配置并正在重新开始本关！", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
            });
            c3.addView(btnRestart, rlp);
        }
        panel.addView(c3);

        return panel;
    }

    // ==================== TAB 2: PLANTS (BASE + DYNAMIC SCALING + SPECIAL) ====================

    private LinearLayout buildTab2Plants() {
        LinearLayout panel = makePanel();

        // Scope Segmented Switcher: Global vs Per-Plant
        LinearLayout scopeBar = new LinearLayout(context);
        scopeBar.setOrientation(LinearLayout.HORIZONTAL);
        scopeBar.setPadding(dp(4), dp(4), dp(4), dp(4));
        scopeBar.setBackground(makeRoundRect(COLOR_SIDEBAR, COLOR_BORDER, 12, 1f));
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sblp.setMargins(0, 0, 0, dp(10));
        scopeBar.setLayoutParams(sblp);

        btnScopeGlobal = makePillButton("🌍 全局规则（所有植物生效）", COLOR_ACCENT_DARK, Color.WHITE, 12.5f);
        btnScopePerPlant = makePillButton("🎯 单体精调（49种独立配置）", Color.TRANSPARENT, COLOR_SUBTEXT, 12.5f);
        btnScopeGlobal.setOnClickListener(v -> setPlantScope(false));
        btnScopePerPlant.setOnClickListener(v -> setPlantScope(true));
        scopeBar.addView(btnScopeGlobal, new LinearLayout.LayoutParams(0, dp(36), 1f));
        scopeBar.addView(btnScopePerPlant, new LinearLayout.LayoutParams(0, dp(36), 1f));
        panel.addView(scopeBar);

        // Dual Simultaneous Config Slot Switcher (Config 1 + Config 2 running simultaneously on the same plant!)
        LinearLayout slotBar = new LinearLayout(context);
        slotBar.setOrientation(LinearLayout.HORIZONTAL);
        slotBar.setPadding(dp(4), dp(4), dp(4), dp(4));
        slotBar.setBackground(makeRoundRect(COLOR_SIDEBAR, COLOR_PURPLE, 12, 1f));
        LinearLayout.LayoutParams slotLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slotLp.setMargins(0, 0, 0, dp(10));
        slotBar.setLayoutParams(slotLp);

        btnPlantSlot1 = makePillButton("⚡ 配置 1（主配置）", COLOR_ACCENT_DARK, Color.WHITE, 12f);
        btnPlantSlot2 = makePillButton("✨ 配置 2（叠加副配置 · 同株共存）", Color.TRANSPARENT, COLOR_PURPLE, 12f);
        btnPlantSlot1.setOnClickListener(v -> setPlantActiveSlot(0));
        btnPlantSlot2.setOnClickListener(v -> setPlantActiveSlot(1));
        slotBar.addView(btnPlantSlot1, new LinearLayout.LayoutParams(0, dp(34), 1f));
        slotBar.addView(btnPlantSlot2, new LinearLayout.LayoutParams(0, dp(34), 1.15f));
        panel.addView(slotBar);

        // ---- Container A: Global Plant Settings ----
        plantGlobalContainer = new LinearLayout(context);
        plantGlobalContainer.setOrientation(LinearLayout.VERTICAL);

        globalSlot2BannerBox = makeCard("✨ 全局叠加配置 2（与配置 1 同时在同一株植物上生效）",
                "双配置并行叠加：独立叠层轨道 + 攻速/伤害相乘 + 连发/穿透/暴击/回血/双特效同时触发！", COLOR_PURPLE);
        swGlobalSlot2Enabled = addSwitchRow(globalSlot2BannerBox, "开启全局叠加配置 2",
                "开启后所有植物同时应用「配置 1」与「配置 2」（单体植物页也可单独为某一种植物独立开启配置 2）");
        swGlobalSlot2Enabled.setOnCheckedChangeListener((b, checked) -> {
            if (!suppressEvents) {
                refreshSlotSwitcherBadges();
                updateGlobalPreview();
            }
        });
        HorizontalScrollView g2TplHsv = new HorizontalScrollView(context);
        g2TplHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout g2TplRow = new LinearLayout(context);
        g2TplRow.setOrientation(LinearLayout.HORIZONTAL);
        g2TplRow.setPadding(0, dp(4), 0, dp(2));
        addSlot2QuickTemplateBtn(g2TplRow, "🎯 命中叠伤", 0, false);
        addSlot2QuickTemplateBtn(g2TplRow, "💀 击杀叠速", 1, false);
        addSlot2QuickTemplateBtn(g2TplRow, "❄️ 寒冰+2连发", 2, false);
        addSlot2QuickTemplateBtn(g2TplRow, "💨 击退+暴击", 3, false);
        addSlot2QuickTemplateBtn(g2TplRow, "📋 复制配置1", 98, false);
        addSlot2QuickTemplateBtn(g2TplRow, "🧹 清空配置2", 99, false);
        g2TplHsv.addView(g2TplRow);
        globalSlot2BannerBox.addView(g2TplHsv);
        globalSlot2BannerBox.setVisibility(View.GONE);
        plantGlobalContainer.addView(globalSlot2BannerBox);

        LinearLayout gBase = makeCard("⚙️ 全局基础数值（已解除攻速/伤害上限与卡弹限制）",
                "任意攻速均可流畅发射，不再出现高攻速吞弹或卡死", COLOR_ACCENT);
        ncGlobalPlantRate = addNumberControl(gBase, "全局基础攻速倍率", "范围 0.1x ~ 10万x（平滑支持超高速连射）",
                false, false, 0.1, 100000.0, 1.0, "x",
                new String[]{"1x", "5x", "50x", "500x", "5000x", "10万x"},
                new String[]{"1.0", "5.0", "50.0", "500.0", "5000.0", "100000.0"},
                this::updateGlobalPreview);
        ncGlobalPlantDmg = addNumberControl(gBase, "全局基础伤害倍率", "范围 0.1x ~ 1亿x",
                false, false, 0.1, 100000000.0, 1.0, "x",
                new String[]{"1x", "10x", "1000x", "10万x", "1000万x", "1亿x"},
                new String[]{"1.0", "10.0", "1000.0", "100000.0", "10000000.0", "100000000.0"},
                this::updateGlobalPreview);
        ncGlobalPlantHp = addNumberControl(gBase, "全局生命值倍率", "范围 0.1x ~ 1亿x（新种植物生效）",
                false, false, 0.1, 100000000.0, 1.0, "x",
                new String[]{"1x", "10x", "1000x", "10万x", "1亿x"},
                new String[]{"1.0", "10.0", "1000.0", "100000.0", "100000000.0"}, null);
        ncGlobalPlantCost = addNumberControl(gBase, "全局阳光花费倍率", "0 = 全部免费，最高 500x",
                false, false, 0.0, 500.0, 0.25, "x",
                new String[]{"免费(0)", "0.5x", "1x", "10x", "100x", "500x"},
                new String[]{"0.0", "0.5", "1.0", "10.0", "100.0", "500.0"}, null);
        plantGlobalContainer.addView(gBase);

        LinearLayout gFun = makeCard("🎮 趣味设置：自定义攻击间隔（0.0001s 极速 ~ 500s 慢放）",
                "直接指定植物基础攻击间隔（0 = 关闭/沿用原版与攻速倍率；最低 0.0001 秒最高 500 秒，动态叠层仍可继续加速）", COLOR_PURPLE);
        ncGlobalAttackInterval = addNumberControl(gFun, "植物攻击间隔 (秒)",
                "0 = 关闭(原版)；0.0001s = 每秒1万发极速弹幕，500s = 超慢放趣味体验",
                false, false, 0.0, 500.0, 0.05, "s",
                new String[]{"原版(关)", "0.0001s", "0.001s", "0.01s", "0.1s", "1s", "10s", "500s"},
                new String[]{"0.0", "0.0001", "0.001", "0.01", "0.1", "1.0", "10.0", "500.0"},
                this::updateGlobalPreview);
        plantGlobalContainer.addView(gFun);

        LinearLayout gDyn = makeCard("🔥 动态叠层成长（击杀 / 命中自由切换 · 3种叠层算法）",
                "自选「击杀僵尸」或「命中僵尸」叠层，并支持当前值复利、原基础值比例、指定参考值比例三种算法", COLOR_AMBER);
        spGlobalGrowthTrigger = addSpinnerRow(gDyn, "成长触发方式（击杀 / 命中二选一，含全场与开火）", CustomConfigCatalog.GROWTH_TRIGGER_NAMES);
        addTriggerQuickBar(gDyn, spGlobalGrowthTrigger, false);
        spGlobalGrowthTrigger.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (!suppressEvents) {
                    updateGlobalPreview();
                    updateUnitPreview();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        spGlobalGrowthFormula = addSpinnerRow(gDyn, "叠层计算算法", CustomConfigCatalog.GROWTH_FORMULA_NAMES);
        spGlobalGrowthFormula.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                refreshGlobalAlgoVisibility();
                refreshUnitAlgoVisibility();
                if (!suppressEvents) {
                    updateGlobalPreview();
                    updateUnitPreview();
                }
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        // Algorithm 0: Compound on current value + linear add
        globalAlgoCompoundBox = new LinearLayout(context);
        globalAlgoCompoundBox.setOrientation(LinearLayout.VERTICAL);
        ncGlobalRateScale = addNumberControl(globalAlgoCompoundBox, "每叠 1 层·攻速复利乘倍 (×N)",
                "公式：当前值 × N（1.0 ~ 1000x）；例如 ×1.1 = 每层按当前值 +10%",
                false, false, 1.0, 1000.0, 0.05, "x",
                new String[]{"关(1)", "×1.1", "×1.5", "×5", "×50", "×1000"},
                new String[]{"1.0", "1.1", "1.5", "5.0", "50.0", "1000.0"},
                this::updateGlobalPreview);
        ncGlobalRateAdd = addNumberControl(globalAlgoCompoundBox, "每叠 1 层·攻速固定加值 (+N)",
                "每叠 1 层额外线性增加 +N 倍攻速（0 ~ 10万x）",
                false, false, 0.0, 100000.0, 0.5, "x",
                new String[]{"0", "+0.5", "+5", "+100", "+5000", "+10万"},
                new String[]{"0.0", "0.5", "5.0", "100.0", "5000.0", "100000.0"},
                this::updateGlobalPreview);
        ncGlobalDmgScale = addNumberControl(globalAlgoCompoundBox, "每叠 1 层·伤害复利乘倍 (×N)",
                "公式：当前值 × N（1.0 ~ 1000x）",
                false, false, 1.0, 1000.0, 0.05, "x",
                new String[]{"关(1)", "×1.1", "×1.5", "×5", "×50", "×1000"},
                new String[]{"1.0", "1.1", "1.5", "5.0", "50.0", "1000.0"},
                this::updateGlobalPreview);
        ncGlobalDmgAdd = addNumberControl(globalAlgoCompoundBox, "每叠 1 层·伤害固定加值 (+N)",
                "每叠 1 层额外线性增加 +N 倍伤害（0 ~ 10亿x）",
                false, false, 0.0, 1000000000.0, 1.0, "x",
                new String[]{"0", "+1", "+100", "+1万", "+100万", "+10亿"},
                new String[]{"0.0", "1.0", "100.0", "10000.0", "1000000.0", "1000000000.0"},
                this::updateGlobalPreview);
        gDyn.addView(globalAlgoCompoundBox);

        // Algorithm 1: Fixed % of ORIGINAL base value per stack
        globalAlgoBasePctBox = new LinearLayout(context);
        globalAlgoBasePctBox.setOrientation(LinearLayout.VERTICAL);
        ncGlobalRateBasePct = addNumberControl(globalAlgoBasePctBox, "每叠 1 层·增加原基础攻速的比例 (%)",
                "公式：原基础值 + 层数 × (原基础值 × N%)，范围 0 ~ 100万%",
                false, false, 0.0, 1000000.0, 5.0, "%",
                new String[]{"关(0%)", "+10%", "+100%", "+1000%", "+10万%"},
                new String[]{"0.0", "10.0", "100.0", "1000.0", "100000.0"},
                this::updateGlobalPreview);
        ncGlobalDmgBasePct = addNumberControl(globalAlgoBasePctBox, "每叠 1 层·增加原基础伤害的比例 (%)",
                "公式：原基础值 + 层数 × (原基础值 × N%)，范围 0 ~ 1亿%",
                false, false, 0.0, 100000000.0, 5.0, "%",
                new String[]{"关(0%)", "+10%", "+100%", "+1万%", "+100万%", "+1亿%"},
                new String[]{"0.0", "10.0", "100.0", "10000.0", "1000000.0", "100000000.0"},
                this::updateGlobalPreview);
        gDyn.addView(globalAlgoBasePctBox);

        // Algorithm 2: Fixed % of a custom reference value per stack
        globalAlgoRefPctBox = new LinearLayout(context);
        globalAlgoRefPctBox.setOrientation(LinearLayout.VERTICAL);
        ncGlobalRateRefVal = addNumberControl(globalAlgoRefPctBox, "攻速参考数值 (某个值 R)",
                "自定义参考基数 R（0.01 ~ 1000万），每层将增加 R × 比例%",
                false, false, 0.01, 10000000.0, 1.0, "",
                new String[]{"1", "10", "100", "1万", "100万", "1000万"},
                new String[]{"1.0", "10.0", "100.0", "10000.0", "1000000.0", "10000000.0"},
                this::updateGlobalPreview);
        ncGlobalRateRefPct = addNumberControl(globalAlgoRefPctBox, "每叠 1 层·增加攻速参考值的比例 (%)",
                "公式：基础 + 层数 × (参考值 R × N%)，范围 0 ~ 100万%",
                false, false, 0.0, 1000000.0, 5.0, "%",
                new String[]{"关(0%)", "+10%", "+100%", "+1万%", "+100万%"},
                new String[]{"0.0", "10.0", "100.0", "10000.0", "1000000.0"},
                this::updateGlobalPreview);
        ncGlobalDmgRefVal = addNumberControl(globalAlgoRefPctBox, "伤害参考数值 (某个值 R)",
                "自定义参考基数 R（0.01 ~ 1000亿），每层将增加 R × 比例%",
                false, false, 0.01, 100000000000.0, 1.0, "",
                new String[]{"1", "100", "1万", "100万", "1亿", "1000亿"},
                new String[]{"1.0", "100.0", "10000.0", "1000000.0", "100000000.0", "100000000000.0"},
                this::updateGlobalPreview);
        ncGlobalDmgRefPct = addNumberControl(globalAlgoRefPctBox, "每叠 1 层·增加伤害参考值的比例 (%)",
                "公式：基础 + 层数 × (参考值 R × N%)，范围 0 ~ 1亿%",
                false, false, 0.0, 100000000.0, 5.0, "%",
                new String[]{"关(0%)", "+10%", "+100%", "+1万%", "+100万%", "+1亿%"},
                new String[]{"0.0", "10.0", "100.0", "10000.0", "1000000.0", "100000000.0"},
                this::updateGlobalPreview);
        gDyn.addView(globalAlgoRefPctBox);

        ncGlobalMaxRate = addNumberControl(gDyn, "动态攻速成长上限",
                "最高支持 100万x 动态攻速上限",
                false, false, 1.0, 1000000.0, 10.0, "x",
                new String[]{"100x", "1000x", "1万x", "10万x", "100万x"},
                new String[]{"100.0", "1000.0", "10000.0", "100000.0", "1000000.0"},
                this::updateGlobalPreview);
        ncGlobalMaxDmg = addNumberControl(gDyn, "动态伤害成长上限",
                "最高支持 1000亿x 伤害叠层上限",
                false, false, 1.0, 100000000000.0, 50.0, "x",
                new String[]{"500x", "1万x", "100万x", "1亿x", "100亿x", "1000亿x"},
                new String[]{"500.0", "10000.0", "1000000.0", "100000000.0", "10000000000.0", "100000000000.0"},
                this::updateGlobalPreview);
        ncGlobalShotsPerStack = addNumberControl(gDyn, "每触发几次叠 1 层",
                "击杀模式=每击杀N只；命中模式=每命中N次；攻击模式=每攻击N轮叠1层（1~10000）",
                true, false, 1, 10000, 1, "次",
                new String[]{"1次", "3次", "10次", "100次", "1000次", "10000次"},
                new String[]{"1", "3", "10", "100", "1000", "10000"},
                this::updateGlobalPreview);
        ncGlobalGrowthCd = addNumberControl(gDyn, "叠层冷却时间 (秒)",
                "0 = 无冷却；范围 0 ~ 3000 秒",
                false, false, 0.0, 3000.0, 0.2, "s",
                new String[]{"无CD(0s)", "0.5s", "2s", "10s", "60s", "3000s"},
                new String[]{"0.0", "0.5", "2.0", "10.0", "60.0", "3000.0"},
                this::updateGlobalPreview);
        tvGlobalPreview = makePreviewBanner();
        gDyn.addView(tvGlobalPreview);
        plantGlobalContainer.addView(gDyn);

        LinearLayout gCombat = makeCard("💥 弹幕、穿透、暴击与特种特效",
                "赋予所有植物多发连射、穿透尸潮、暴击、范围溅射与异常状态", COLOR_CYAN);
        ncGlobalMultishot = addNumberControl(gCombat, "单次连发子弹数",
                "每次开火同时射出 1 ~ 1000 发子弹",
                true, false, 1, 1000, 1, "发",
                new String[]{"1发", "3发", "10发", "50发", "200发", "1000发"},
                new String[]{"1", "3", "10", "50", "200", "1000"}, null);
        ncGlobalPierce = addNumberControl(gCombat, "子弹穿透次数",
                "0 = 原版不穿透；1~9998 = 穿透 N 只僵尸；9999 = 无限穿透整行",
                true, false, 0, 9999, 1, "次",
                new String[]{"不穿透(0)", "穿3只", "穿20只", "穿100只", "无限(9999)"},
                new String[]{"0", "3", "20", "100", "9999"}, null);
        ncGlobalCritChance = addNumberControl(gCombat, "暴击概率",
                "0% ~ 100% 触发暴击伤害倍率",
                true, false, 0, 100, 10, "%",
                new String[]{"0%", "20%", "50%", "100%"},
                new String[]{"0", "20", "50", "100"}, null);
        ncGlobalCritMult = addNumberControl(gCombat, "暴击伤害倍率",
                "范围 1.5x ~ 10万x",
                false, false, 1.5, 100000.0, 0.5, "x",
                new String[]{"2x", "5x", "50x", "1000x", "10万x"},
                new String[]{"2.0", "5.0", "50.0", "1000.0", "100000.0"}, null);
        ncGlobalSplashRad = addNumberControl(gCombat, "额外溅射范围 (px)",
                "0 = 关闭；800px 即可覆盖全屏，最高 20000px",
                true, false, 0, 20000, 20, "px",
                new String[]{"关(0)", "80px", "200px", "800px(全屏)", "20000px"},
                new String[]{"0", "80", "200", "800", "20000"}, null);
        ncGlobalSplashPct = addNumberControl(gCombat, "额外溅射伤害比例",
                "范围 0% ~ 10000%（占主弹伤害百分比）",
                true, false, 0, 10000, 10, "%",
                new String[]{"50%", "100%", "500%", "2000%", "10000%"},
                new String[]{"50", "100", "500", "2000", "10000"}, null);
        spGlobalBonusEffect = addSpinnerRow(gCombat, "子弹附加特种特效", CustomConfigCatalog.BONUS_EFFECT_NAMES);
        plantGlobalContainer.addView(gCombat);

        LinearLayout gSurv = makeCard("🛡️ 植物生存自愈与阵亡亡语",
                "强化防线续航与高能反制", COLOR_ACCENT);
        ncGlobalRegen = addNumberControl(gSurv, "每秒自动回血",
                "0 = 关闭；最高每秒回复 100亿 点生命",
                true, false, 0, 10000000000.0, 50, "HP/s",
                new String[]{"关(0)", "100", "1万", "100万", "1亿", "100亿"},
                new String[]{"0", "100", "10000", "1000000", "100000000", "10000000000"}, null);
        swGlobalExplode = addSwitchRow(gSurv, "阵亡 3×3 樱桃自爆",
                "植物被僵尸啃死/压死时触发 3×3 范围高伤爆炸（铲子铲除不触发）");
        plantGlobalContainer.addView(gSurv);

        panel.addView(plantGlobalContainer);

        // ---- Container B: Per-Plant Detailed Tuning ----
        plantUnitContainer = new LinearLayout(context);
        plantUnitContainer.setOrientation(LinearLayout.VERTICAL);

        LinearLayout uPick = makeCard("🎯 选择单体植物（49 种全支持 · 留空自动继承全局）",
                "例如：单独把「豌豆射手」设为每发攻速 ×2、3连发、烈焰火球", COLOR_ACCENT);

        etPlantSearch = makeSearchInput("🔍 搜索植物名称（如：豌豆 / 机枪 / 西瓜 / 香蒲...）");
        etPlantSearch.addTextChangedListener(new SimpleTextWatcher(() -> refreshPlantSpinnerFilter(etPlantSearch.getText().toString())));
        uPick.addView(etPlantSearch);

        spPlantUnit = makeStyledSpinner();
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        splp.setMargins(0, dp(6), 0, dp(4));
        uPick.addView(spPlantUnit, splp);

        tvPlantRef = makeNoteText("");
        tvPlantRef.setTextColor(COLOR_CYAN);
        uPick.addView(tvPlantRef);

        spPlantUnit.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (suppressEvents || pos < 0 || pos >= filteredPlants.size()) return;
                // Auto-stash previous plant edits before switching
                saveCurrentPlantOverride(false);
                selectedPlantId = filteredPlants.get(pos).id;
                loadSelectedPlantToFields();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        plantUnitContainer.addView(uPick);

        unitSlot2BannerBox = makeCard("✨ 单体叠加配置 2（为当前植物同时应用两套自定义配置）",
                "可给单株植物同时挂载「配置 1」+「配置 2」，例如配置1命中叠攻速、配置2击杀叠伤害+寒冰击退！", COLOR_PURPLE);
        spUnitSlot2State = addSpinnerRow(unitSlot2BannerBox, "当前植物配置 2 生效方式", CustomConfigCatalog.SLOT2_UNIT_STATE_NAMES);
        spUnitSlot2State.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (!suppressEvents) updateUnitPreview();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        HorizontalScrollView u2TplHsv = new HorizontalScrollView(context);
        u2TplHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout u2TplRow = new LinearLayout(context);
        u2TplRow.setOrientation(LinearLayout.HORIZONTAL);
        u2TplRow.setPadding(0, dp(4), 0, dp(2));
        addSlot2QuickTemplateBtn(u2TplRow, "🎯 命中叠伤", 0, true);
        addSlot2QuickTemplateBtn(u2TplRow, "💀 击杀叠速", 1, true);
        addSlot2QuickTemplateBtn(u2TplRow, "❄️ 寒冰+2连发", 2, true);
        addSlot2QuickTemplateBtn(u2TplRow, "💨 击退+暴击", 3, true);
        addSlot2QuickTemplateBtn(u2TplRow, "📋 复制配置1", 98, true);
        addSlot2QuickTemplateBtn(u2TplRow, "🧹 清空配置2", 99, true);
        u2TplHsv.addView(u2TplRow);
        unitSlot2BannerBox.addView(u2TplHsv);
        unitSlot2BannerBox.setVisibility(View.GONE);
        plantUnitContainer.addView(unitSlot2BannerBox);

        LinearLayout uBase = makeCard("⚙️ 单体基础数值（留空 = 继承全局）", null, COLOR_ACCENT);
        ncUnitPlantCost = addNumberControl(uBase, "指定阳光花费", "留空=继承，0 ~ 100万",
                true, true, 0, 1000000.0, 25, "",
                new String[]{"继承", "0", "50", "200", "1000", "1万", "100万"},
                new String[]{"", "0", "50", "200", "1000", "10000", "1000000"}, null);
        ncUnitPlantCd = addNumberControl(uBase, "指定冷却时间 (秒)", "留空=继承，0 ~ 30000 秒",
                false, true, 0.0, 30000.0, 1.0, "s",
                new String[]{"继承", "0s", "2s", "7.5s", "60s", "600s", "30000s"},
                new String[]{"", "0", "2", "7.5", "60", "600", "30000"}, null);
        ncUnitPlantHp = addNumberControl(uBase, "指定生命值", "留空=继承，10 ~ 1000亿",
                true, true, 10, 100000000000.0, 500, "",
                new String[]{"继承", "1万", "100万", "1亿", "100亿", "1000亿"},
                new String[]{"", "10000", "1000000", "100000000", "10000000000", "100000000000"}, null);
        ncUnitPlantRate = addNumberControl(uBase, "单体基础攻速倍率", "留空=继承全局，0.1x ~ 10万x",
                false, true, 0.1, 100000.0, 1.0, "x",
                new String[]{"继承", "1x", "5x", "50x", "500x", "5000x", "10万x"},
                new String[]{"", "1.0", "5.0", "50.0", "500.0", "5000.0", "100000.0"},
                this::updateUnitPreview);
        ncUnitPlantDmg = addNumberControl(uBase, "单体基础伤害倍率", "留空=继承全局，0.1x ~ 1亿x",
                false, true, 0.1, 100000000.0, 1.0, "x",
                new String[]{"继承", "1x", "10x", "1000x", "10万x", "1000万x", "1亿x"},
                new String[]{"", "1.0", "10.0", "1000.0", "100000.0", "10000000.0", "100000000.0"},
                this::updateUnitPreview);
        ncUnitAttackInterval = addNumberControl(uBase, "🎮 趣味：单体攻击间隔 (秒)", "留空=继承全局，0=原版间隔，0.0001 ~ 500s",
                false, true, 0.0, 500.0, 0.05, "s",
                new String[]{"继承", "原版(关)", "0.0001s", "0.001s", "0.01s", "0.1s", "1s", "10s", "500s"},
                new String[]{"", "0.0", "0.0001", "0.001", "0.01", "0.1", "1.0", "10.0", "500.0"},
                this::updateUnitPreview);
        plantUnitContainer.addView(uBase);

        LinearLayout uDyn = makeCard("🔥 单体动态叠层成长（留空 = 继承全局）",
                "可为单种植物单独设置击杀/命中方式与 3 种叠层算法", COLOR_AMBER);
        spUnitGrowthTrigger = addSpinnerRow(uDyn, "单体成长触发方式", CustomConfigCatalog.GROWTH_TRIGGER_UNIT_NAMES);
        addTriggerQuickBar(uDyn, spUnitGrowthTrigger, true);
        spUnitGrowthTrigger.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (!suppressEvents) updateUnitPreview();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        spUnitGrowthFormula = addSpinnerRow(uDyn, "单体叠层计算算法", CustomConfigCatalog.GROWTH_FORMULA_UNIT_NAMES);
        spUnitGrowthFormula.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                refreshUnitAlgoVisibility();
                if (!suppressEvents) updateUnitPreview();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        unitAlgoCompoundBox = new LinearLayout(context);
        unitAlgoCompoundBox.setOrientation(LinearLayout.VERTICAL);
        ncUnitRateScale = addNumberControl(unitAlgoCompoundBox, "每层攻速复利乘倍 (×N)", "1.0 ~ 1000x，例如填 1.1 = 每层按当前值 ×1.1",
                false, true, 1.0, 1000.0, 0.05, "x",
                new String[]{"继承", "关(1)", "×1.1", "×1.5", "×5", "×50", "×1000"},
                new String[]{"", "1.0", "1.1", "1.5", "5.0", "50.0", "1000.0"},
                this::updateUnitPreview);
        ncUnitRateAdd = addNumberControl(unitAlgoCompoundBox, "每层攻速固定增量 (+N)", "0 ~ 10万x（线性独立叠加）",
                false, true, 0.0, 100000.0, 0.5, "x",
                new String[]{"继承", "0", "+0.5", "+5", "+100", "+5000", "+10万"},
                new String[]{"", "0.0", "0.5", "5.0", "100.0", "5000.0", "100000.0"},
                this::updateUnitPreview);
        ncUnitDmgScale = addNumberControl(unitAlgoCompoundBox, "每层伤害复利乘倍 (×N)", "1.0 ~ 1000x",
                false, true, 1.0, 1000.0, 0.05, "x",
                new String[]{"继承", "关(1)", "×1.1", "×1.5", "×5", "×50", "×1000"},
                new String[]{"", "1.0", "1.1", "1.5", "5.0", "50.0", "1000.0"},
                this::updateUnitPreview);
        ncUnitDmgAdd = addNumberControl(unitAlgoCompoundBox, "每层伤害固定增量 (+N)", "0 ~ 10亿x（线性独立叠加）",
                false, true, 0.0, 1000000000.0, 1.0, "x",
                new String[]{"继承", "0", "+1", "+100", "+1万", "+100万", "+10亿"},
                new String[]{"", "0.0", "1.0", "100.0", "10000.0", "1000000.0", "1000000000.0"},
                this::updateUnitPreview);
        uDyn.addView(unitAlgoCompoundBox);

        unitAlgoBasePctBox = new LinearLayout(context);
        unitAlgoBasePctBox.setOrientation(LinearLayout.VERTICAL);
        ncUnitRateBasePct = addNumberControl(unitAlgoBasePctBox, "每层增加原基础攻速比例 (%)", "留空=继承，0 ~ 100万%（按原基础值而非当前值）",
                false, true, 0.0, 1000000.0, 5.0, "%",
                new String[]{"继承", "关(0%)", "+10%", "+100%", "+1000%", "+10万%"},
                new String[]{"", "0.0", "10.0", "100.0", "1000.0", "100000.0"},
                this::updateUnitPreview);
        ncUnitDmgBasePct = addNumberControl(unitAlgoBasePctBox, "每层增加原基础伤害比例 (%)", "留空=继承，0 ~ 1亿%（按原基础值而非当前值）",
                false, true, 0.0, 100000000.0, 5.0, "%",
                new String[]{"继承", "关(0%)", "+10%", "+100%", "+1万%", "+100万%", "+1亿%"},
                new String[]{"", "0.0", "10.0", "100.0", "10000.0", "1000000.0", "100000000.0"},
                this::updateUnitPreview);
        uDyn.addView(unitAlgoBasePctBox);

        unitAlgoRefPctBox = new LinearLayout(context);
        unitAlgoRefPctBox.setOrientation(LinearLayout.VERTICAL);
        ncUnitRateRefVal = addNumberControl(unitAlgoRefPctBox, "攻速参考数值 (R)", "留空=继承，0.01 ~ 1000万",
                false, true, 0.01, 10000000.0, 1.0, "",
                new String[]{"继承", "1", "10", "100", "1万", "100万", "1000万"},
                new String[]{"", "1.0", "10.0", "100.0", "10000.0", "1000000.0", "10000000.0"},
                this::updateUnitPreview);
        ncUnitRateRefPct = addNumberControl(unitAlgoRefPctBox, "攻速每层增加参考值比例 (%)", "留空=继承，0 ~ 100万%",
                false, true, 0.0, 1000000.0, 5.0, "%",
                new String[]{"继承", "关(0%)", "+10%", "+100%", "+1万%", "+100万%"},
                new String[]{"", "0.0", "10.0", "100.0", "10000.0", "1000000.0"},
                this::updateUnitPreview);
        ncUnitDmgRefVal = addNumberControl(unitAlgoRefPctBox, "伤害参考数值 (R)", "留空=继承，0.01 ~ 1000亿",
                false, true, 0.01, 100000000000.0, 1.0, "",
                new String[]{"继承", "1", "100", "1万", "100万", "1亿", "1000亿"},
                new String[]{"", "1.0", "100.0", "10000.0", "1000000.0", "100000000.0", "100000000000.0"},
                this::updateUnitPreview);
        ncUnitDmgRefPct = addNumberControl(unitAlgoRefPctBox, "伤害每层增加参考值比例 (%)", "留空=继承，0 ~ 1亿%",
                false, true, 0.0, 100000000.0, 5.0, "%",
                new String[]{"继承", "关(0%)", "+10%", "+100%", "+1万%", "+100万%", "+1亿%"},
                new String[]{"", "0.0", "10.0", "100.0", "10000.0", "1000000.0", "100000000.0"},
                this::updateUnitPreview);
        uDyn.addView(unitAlgoRefPctBox);

        ncUnitMaxRate = addNumberControl(uDyn, "动态攻速上限", "1 ~ 100万x",
                false, true, 1.0, 1000000.0, 10.0, "x",
                new String[]{"继承", "100x", "1000x", "1万x", "10万x", "100万x"},
                new String[]{"", "100.0", "1000.0", "10000.0", "100000.0", "1000000.0"},
                this::updateUnitPreview);
        ncUnitMaxDmg = addNumberControl(uDyn, "动态伤害上限", "1 ~ 1000亿x",
                false, true, 1.0, 100000000000.0, 50.0, "x",
                new String[]{"继承", "500x", "1万x", "100万x", "1亿x", "100亿x", "1000亿x"},
                new String[]{"", "500.0", "10000.0", "1000000.0", "100000000.0", "10000000000.0", "100000000000.0"},
                this::updateUnitPreview);
        ncUnitShotsPerStack = addNumberControl(uDyn, "每触发几次叠 1 层", "留空=继承全局，1 ~ 10000 次（击杀/命中/攻击）",
                true, true, 1, 10000, 1, "次",
                new String[]{"继承", "1次", "3次", "10次", "100次", "1000次", "10000次"},
                new String[]{"", "1", "3", "10", "100", "1000", "10000"},
                this::updateUnitPreview);
        ncUnitGrowthCd = addNumberControl(uDyn, "叠层冷却时间 (秒)", "留空=继承全局，0 ~ 3000 秒（0 = 无CD）",
                false, true, 0.0, 3000.0, 0.2, "s",
                new String[]{"继承", "无CD(0s)", "0.5s", "2s", "10s", "60s", "3000s"},
                new String[]{"", "0.0", "0.5", "2.0", "10.0", "60.0", "3000.0"},
                this::updateUnitPreview);
        tvUnitPreview = makePreviewBanner();
        uDyn.addView(tvUnitPreview);
        plantUnitContainer.addView(uDyn);

        LinearLayout uSpec = makeCard("💥 单体弹幕、暴击、特效与亡语（留空 = 继承全局）", null, COLOR_CYAN);
        ncUnitMultishot = addNumberControl(uSpec, "单次连发子弹数", "1 ~ 1000发",
                true, true, 1, 1000, 1, "发",
                new String[]{"继承", "1发", "3发", "10发", "50发", "200发", "1000发"},
                new String[]{"", "1", "3", "10", "50", "200", "1000"}, null);
        ncUnitPierce = addNumberControl(uSpec, "子弹穿透次数", "0=不穿，9999=无限穿透",
                true, true, 0, 9999, 1, "次",
                new String[]{"继承", "不穿透(0)", "穿3只", "穿20只", "穿100只", "无限(9999)"},
                new String[]{"", "0", "3", "20", "100", "9999"}, null);
        ncUnitCritChance = addNumberControl(uSpec, "暴击概率 (%)", "0 ~ 100%",
                true, true, 0, 100, 10, "%",
                new String[]{"继承", "0%", "20%", "50%", "100%"},
                new String[]{"", "0", "20", "50", "100"}, null);
        ncUnitCritMult = addNumberControl(uSpec, "暴击伤害倍率", "1.5 ~ 10万x",
                false, true, 1.5, 100000.0, 0.5, "x",
                new String[]{"继承", "2x", "5x", "50x", "1000x", "10万x"},
                new String[]{"", "2.0", "5.0", "50.0", "1000.0", "100000.0"}, null);
        ncUnitSplashRad = addNumberControl(uSpec, "额外溅射范围 (px)", "0 ~ 20000px（800px=全屏）",
                true, true, 0, 20000, 20, "px",
                new String[]{"继承", "关(0)", "80px", "200px", "800px(全屏)", "20000px"},
                new String[]{"", "0", "80", "200", "800", "20000"}, null);
        ncUnitSplashPct = addNumberControl(uSpec, "溅射伤害比例 (%)", "0 ~ 10000%",
                true, true, 0, 10000, 10, "%",
                new String[]{"继承", "50%", "100%", "500%", "2000%", "10000%"},
                new String[]{"", "50", "100", "500", "2000", "10000"}, null);
        spUnitBonusEffect = addSpinnerRow(uSpec, "子弹附加特效", CustomConfigCatalog.BONUS_EFFECT_UNIT_NAMES);
        ncUnitRegen = addNumberControl(uSpec, "每秒自动回血", "0 ~ 100亿 HP/s",
                true, true, 0, 10000000000.0, 50, "HP/s",
                new String[]{"继承", "关(0)", "100", "1万", "100万", "1亿", "100亿"},
                new String[]{"", "0", "100", "10000", "1000000", "100000000", "10000000000"}, null);
        spUnitExplode = addSpinnerRow(uSpec, "阵亡 3×3 自爆", new String[]{"继承全局设置", "关闭自爆", "开启 3×3 自爆"});

        LinearLayout uBtnRow = new LinearLayout(context);
        uBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        uBtnRow.setPadding(0, dp(8), 0, dp(4));
        Button btnSavePlant = makeActionButton("✓ 保存当前植物", COLOR_ACCENT_DARK, Color.WHITE);
        btnSavePlant.setOnClickListener(v -> saveCurrentPlantOverride(true));
        Button btnClearPlant = makeActionButton("清除当前植物覆写", 0xFF332020, 0xFFFFAB91);
        btnClearPlant.setOnClickListener(v -> clearCurrentPlantOverride());
        uBtnRow.addView(btnSavePlant, new LinearLayout.LayoutParams(0, dp(38), 1.15f));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        clp.setMargins(dp(8), 0, 0, 0);
        uBtnRow.addView(btnClearPlant, clp);
        uSpec.addView(uBtnRow);

        TextView summaryTitle = new TextView(context);
        summaryTitle.setText("已独立配置的植物（点击快速跳转）：");
        summaryTitle.setTextColor(COLOR_SUBTEXT);
        summaryTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        summaryTitle.setPadding(0, dp(6), 0, dp(4));
        uSpec.addView(summaryTitle);

        tvPlantOverrideEmpty = makeNoteText("暂无单独覆写的植物，当前全部植物使用全局配置。");
        uSpec.addView(tvPlantOverrideEmpty);

        HorizontalScrollView chipScroll = new HorizontalScrollView(context);
        chipScroll.setHorizontalScrollBarEnabled(false);
        plantOverrideChipsBox = new LinearLayout(context);
        plantOverrideChipsBox.setOrientation(LinearLayout.HORIZONTAL);
        chipScroll.addView(plantOverrideChipsBox);
        uSpec.addView(chipScroll);

        plantUnitContainer.addView(uSpec);
        panel.addView(plantUnitContainer);

        refreshPlantSpinnerFilter("");
        setPlantScope(false);
        return panel;
    }

    // ==================== TAB 3: ZOMBIES ====================

    private LinearLayout buildTab3Zombies() {
        LinearLayout panel = makePanel();

        LinearLayout cGlobal = makeCard("🧟 僵尸全局倍率", "调整全图鉴僵尸的生命（含防具）、移速与啃咬伤害", COLOR_AMBER);
        ncZombieHp = addNumberControl(cGlobal, "全局僵尸生命倍率", "范围 0.1x ~ 5亿x（新刷出僵尸生效）",
                false, false, 0.1, 500000000.0, 0.5, "x",
                new String[]{"0.5x", "1x", "10x", "1000x", "10万x", "1亿x", "5亿x"},
                new String[]{"0.5", "1.0", "10.0", "1000.0", "100000.0", "100000000.0", "500000000.0"}, null);
        ncZombieSpeed = addNumberControl(cGlobal, "全局僵尸移速倍率", "范围 0.1x ~ 600x",
                false, false, 0.1, 600.0, 0.25, "x",
                new String[]{"0.5x", "1x", "2x", "10x", "100x", "600x"},
                new String[]{"0.5", "1.0", "2.0", "10.0", "100.0", "600.0"}, null);
        ncZombieDmg = addNumberControl(cGlobal, "全局啃咬伤害倍率", "范围 0.1x ~ 10亿x",
                false, false, 0.1, 1000000000.0, 0.5, "x",
                new String[]{"1x", "10x", "1000x", "10万x", "1亿x", "10亿x"},
                new String[]{"1.0", "10.0", "1000.0", "100000.0", "100000000.0", "1000000000.0"}, null);
        panel.addView(cGlobal);

        LinearLayout cUnit = makeCard("🎯 单体僵尸精调（33 种全支持）", "可按名称搜索并单独调整任意僵尸（留空 = 继承全局）", COLOR_CYAN);
        etZombieSearch = makeSearchInput("🔍 搜索僵尸名称（如：巨人 / 铁桶 / 橄榄球 / 冰车...）");
        etZombieSearch.addTextChangedListener(new SimpleTextWatcher(() -> refreshZombieSpinnerFilter(etZombieSearch.getText().toString())));
        cUnit.addView(etZombieSearch);

        spZombieUnit = makeStyledSpinner();
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        splp.setMargins(0, dp(6), 0, dp(4));
        cUnit.addView(spZombieUnit, splp);

        tvZombieRef = makeNoteText("");
        tvZombieRef.setTextColor(COLOR_CYAN);
        cUnit.addView(tvZombieRef);

        spZombieUnit.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (suppressEvents || pos < 0 || pos >= filteredZombies.size()) return;
                saveCurrentZombieOverride(false);
                selectedZombieId = filteredZombies.get(pos).id;
                loadSelectedZombieToFields();
            }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        ncUnitZombieBodyHp = addNumberControl(cUnit, "指定本体生命值", "10 ~ 1000亿（留空=继承全局）",
                true, true, 10, 100000000000.0, 500, "",
                new String[]{"继承", "1万", "100万", "1亿", "100亿", "1000亿"},
                new String[]{"", "10000", "1000000", "100000000", "10000000000", "100000000000"}, null);
        ncUnitZombieHpMult = addNumberControl(cUnit, "单体生命/防具倍率", "0.1x ~ 5亿x",
                false, true, 0.1, 500000000.0, 0.5, "x",
                new String[]{"继承", "10x", "1000x", "10万x", "1亿x"},
                new String[]{"", "10.0", "1000.0", "100000.0", "100000000.0"}, null);
        ncUnitZombieSpeedMult = addNumberControl(cUnit, "单体移速倍率", "0.1x ~ 600x",
                false, true, 0.1, 600.0, 0.25, "x",
                new String[]{"继承", "2x", "10x", "100x", "600x"},
                new String[]{"", "2.0", "10.0", "100.0", "600.0"}, null);
        ncUnitZombieDmgMult = addNumberControl(cUnit, "单体啃咬伤害倍率", "0.1x ~ 10亿x",
                false, true, 0.1, 1000000000.0, 0.5, "x",
                new String[]{"继承", "10x", "1000x", "10万x", "1亿x"},
                new String[]{"", "10.0", "1000.0", "100000.0", "100000000.0"}, null);

        LinearLayout zBtnRow = new LinearLayout(context);
        zBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        zBtnRow.setPadding(0, dp(8), 0, dp(4));
        Button btnSaveZ = makeActionButton("✓ 保存当前僵尸", COLOR_ACCENT_DARK, Color.WHITE);
        btnSaveZ.setOnClickListener(v -> saveCurrentZombieOverride(true));
        Button btnClearZ = makeActionButton("清除当前僵尸覆写", 0xFF332020, 0xFFFFAB91);
        btnClearZ.setOnClickListener(v -> clearCurrentZombieOverride());
        zBtnRow.addView(btnSaveZ, new LinearLayout.LayoutParams(0, dp(38), 1.15f));
        LinearLayout.LayoutParams zclp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        zclp.setMargins(dp(8), 0, 0, 0);
        zBtnRow.addView(btnClearZ, zclp);
        cUnit.addView(zBtnRow);

        tvZombieOverrideEmpty = makeNoteText("暂无单独覆写的僵尸。");
        cUnit.addView(tvZombieOverrideEmpty);

        HorizontalScrollView zChipScroll = new HorizontalScrollView(context);
        zChipScroll.setHorizontalScrollBarEnabled(false);
        zombieOverrideChipsBox = new LinearLayout(context);
        zombieOverrideChipsBox.setOrientation(LinearLayout.HORIZONTAL);
        zChipScroll.addView(zombieOverrideChipsBox);
        cUnit.addView(zChipScroll);

        panel.addView(cUnit);
        refreshZombieSpinnerFilter("");
        return panel;
    }

    // ==================== TAB 4: PRESETS & LIVE TOOLS ====================

    private LinearLayout buildTab4PresetsTools() {
        LinearLayout panel = makePanel();

        if (isInGame) {
            LinearLayout liveCard = makeCard("⚡ 局内即时战场控制", "无需重开，点击后立即作用于当前对局", COLOR_AMBER);

            LinearLayout row1 = makeRow(0, 4);
            addLiveToolBtn(row1, "☀️ +5000", 0xFF1F3B27, COLOR_AMBER, () -> {
                boolean ok = CustomConfigBridge.tryAddSun(5000L);
                Toast.makeText(context, ok ? "已增加 +5000 阳光" : "请先进入关卡内使用", Toast.LENGTH_SHORT).show();
            });
            addLiveToolBtn(row1, "☀️ +10万", 0xFF283E1E, 0xFFFFD54F, () -> {
                boolean ok = CustomConfigBridge.tryAddSun(100000L);
                Toast.makeText(context, ok ? "已增加 +10万 阳光" : "请先进入关卡内使用", Toast.LENGTH_SHORT).show();
            });
            addLiveToolBtn(row1, "☀️ +1000万", 0xFF3A3418, 0xFFFFE082, () -> {
                boolean ok = CustomConfigBridge.tryAddSun(10000000L);
                Toast.makeText(context, ok ? "已增加 +1000万 阳光" : "请先进入关卡内使用", Toast.LENGTH_SHORT).show();
            });
            liveCard.addView(row1);

            LinearLayout row2 = makeRow(4, 4);
            addLiveToolBtn(row2, "⏱️ 刷新全部冷却", 0xFF1B3438, COLOR_CYAN, () -> {
                boolean ok = CustomConfigBridge.tryRefreshCooldowns();
                Toast.makeText(context, ok ? "所有卡槽冷却已刷新" : "请先进入关卡内使用", Toast.LENGTH_SHORT).show();
            });
            addLiveToolBtn(row2, "⏭️ 立即下一波", 0xFF242D3E, 0xFF90CAF9, () -> {
                boolean ok = CustomConfigBridge.trySkipToNextWave();
                Toast.makeText(context, ok ? "下一波僵尸即将来袭！" : "请先进入关卡内使用", Toast.LENGTH_SHORT).show();
            });
            liveCard.addView(row2);

            LinearLayout row3 = makeRow(4, 4);
            addLiveToolBtn(row3, "💚 全体植物满血", 0xFF1A3A28, COLOR_ACCENT, () -> {
                boolean ok = CustomConfigBridge.tryHealAllPlants();
                Toast.makeText(context, ok ? "场上全部植物已恢复满血！" : "请先进入关卡内使用", Toast.LENGTH_SHORT).show();
            });
            addLiveToolBtn(row3, "💣 清空全场僵尸", 0xFF3A1F22, 0xFFFF8A80, () -> {
                boolean ok = CustomConfigBridge.tryKillAllZombies();
                Toast.makeText(context, ok ? "场上僵尸已清空！" : "请先进入关卡内使用", Toast.LENGTH_SHORT).show();
            });
            liveCard.addView(row3);

            LinearLayout row4 = makeRow(4, 0);
            addLiveToolBtn(row4, "🔄 保存并重开当前关卡", 0xFF1E3342, 0xFF81D4FA, () -> {
                collectViewsIntoConfig();
                CustomConfigBridge.saveAndApply(context, config, true);
                boolean ok = CustomConfigBridge.tryRestartLevel();
                Toast.makeText(context, ok ? "✓ 已保存并重新开始本关！" : "请先进入关卡内使用", Toast.LENGTH_SHORT).show();
                if (ok) dialog.dismiss();
            });
            liveCard.addView(row4);

            panel.addView(liveCard);
        }

        LinearLayout presetCard = makeCard("✨ 一键加载高阶玩法预设", "点击卡片立即填充全套配置，可继续微调后保存生效", COLOR_ACCENT);
        for (CustomConfigCatalog.PresetInfo preset : CustomConfigCatalog.PRESETS) {
            LinearLayout item = new LinearLayout(context);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(dp(11), dp(9), dp(11), dp(9));
            item.setBackground(makeRoundRect(COLOR_CHIP_BG, COLOR_BORDER, 10, 1f));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ilp.setMargins(0, 0, 0, dp(7));
            item.setLayoutParams(ilp);

            LinearLayout topRow = new LinearLayout(context);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView title = new TextView(context);
            title.setText(preset.title);
            title.setTextColor(COLOR_TEXT);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            title.setTypeface(null, Typeface.BOLD);
            topRow.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView badge = new TextView(context);
            badge.setText(preset.tag);
            badge.setTextColor(0xFF0A140E);
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            badge.setTypeface(null, Typeface.BOLD);
            badge.setPadding(dp(7), dp(2), dp(7), dp(2));
            badge.setBackground(makeRoundRect(preset.accentColor, preset.accentColor, 8, 0f));
            topRow.addView(badge);
            item.addView(topRow);

            TextView desc = new TextView(context);
            desc.setText(preset.desc);
            desc.setTextColor(COLOR_SUBTEXT);
            desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
            desc.setPadding(0, dp(3), 0, 0);
            item.addView(desc);

            item.setOnClickListener(v -> {
                config = CustomConfigCatalog.buildPreset(preset.id);
                bindConfigToViews();
                Toast.makeText(context, "已载入「" + preset.title + "」— 点击右下角保存并生效！", Toast.LENGTH_SHORT).show();
            });
            presetCard.addView(item);
        }
        panel.addView(presetCard);

        if (isInGame) {
            LinearLayout hubCard = makeCard("📦 资源包与存档管理", "切换本地导入的原版/改版资源包或管理独立存档", COLOR_SUBTEXT);
            Button btnHub = makeActionButton("🔄 打开资源包与存档大厅", 0xFF1A3224, COLOR_TEXT);
            btnHub.setBackground(makeRoundRect(0xFF1A3224, COLOR_BORDER_HI, 10, 1f));
            btnHub.setOnClickListener(v -> {
                dialog.dismiss();
                Intent intent = new Intent(context, ResourceImportActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(intent);
            });
            hubCard.addView(btnHub, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
            panel.addView(hubCard);
        }

        return panel;
    }

    // ==================== STATE BINDING ====================

    private void switchTab(int idx) {
        currentTab = idx;
        if (tvHeaderTitle != null) {
            tvHeaderTitle.setText(TAB_FULL_TITLES[idx]);
        }
        for (int i = 0; i < 5; i++) {
            tabPanels[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
            Button btn = tabButtons[i];
            if (btn != null) {
                boolean active = (i == idx);
                btn.setTextColor(active ? Color.WHITE : COLOR_SUBTEXT);
                btn.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
                btn.setBackground(makeRoundRect(
                        active ? COLOR_ACCENT_DARK : 0xFF122118,
                        active ? COLOR_ACCENT : COLOR_BORDER,
                        10, active ? 1.2f : 0.8f));
            }
        }
        if (mainScrollView != null) {
            mainScrollView.scrollTo(0, 0);
        }
        updateHeaderBadge();
    }

    private void updateHeaderBadge() {
        if (tvHeaderBadge == null || swEnabled == null) return;
        boolean on = swEnabled.isChecked();
        tvHeaderBadge.setText(on ? "⚡ 自定义已启用" : "原版数值模式");
        tvHeaderBadge.setTextColor(on ? 0xFF0A140E : COLOR_SUBTEXT);
        tvHeaderBadge.setBackground(makeRoundRect(
                on ? COLOR_ACCENT : 0xFF1A2D22,
                on ? COLOR_ACCENT : COLOR_BORDER, 10, 0f));
    }

    private void setPlantScope(boolean perUnit) {
        if (plantScopePerUnit && !perUnit) {
            saveCurrentPlantOverride(false);
        } else if (!plantScopePerUnit && perUnit) {
            flushCurrentGlobalPlantSlotToConfig();
        }
        plantScopePerUnit = perUnit;
        plantGlobalContainer.setVisibility(perUnit ? View.GONE : View.VISIBLE);
        plantUnitContainer.setVisibility(perUnit ? View.VISIBLE : View.GONE);

        btnScopeGlobal.setBackground(makeRoundRect(
                !perUnit ? COLOR_ACCENT_DARK : Color.TRANSPARENT,
                !perUnit ? COLOR_ACCENT : Color.TRANSPARENT, 9, !perUnit ? 1f : 0f));
        btnScopeGlobal.setTextColor(!perUnit ? Color.WHITE : COLOR_SUBTEXT);

        btnScopePerPlant.setBackground(makeRoundRect(
                perUnit ? COLOR_ACCENT_DARK : Color.TRANSPARENT,
                perUnit ? COLOR_ACCENT : Color.TRANSPARENT, 9, perUnit ? 1f : 0f));
        btnScopePerPlant.setTextColor(perUnit ? Color.WHITE : COLOR_SUBTEXT);

        refreshSlotSwitcherBadges();
        if (perUnit) {
            loadSelectedPlantToFields();
            refreshPlantOverrideChips();
        } else {
            loadCurrentGlobalPlantSlotFromConfig();
            updateGlobalPreview();
        }
    }

    private void setPlantActiveSlot(int newSlot) {
        if (newSlot == plantActiveSlot) return;
        if (plantScopePerUnit) {
            saveCurrentPlantOverride(false);
        } else {
            flushCurrentGlobalPlantSlotToConfig();
        }
        plantActiveSlot = newSlot;
        refreshSlotSwitcherBadges();
        if (plantScopePerUnit) {
            loadSelectedPlantToFields();
        } else {
            loadCurrentGlobalPlantSlotFromConfig();
        }
    }

    private void refreshSlotSwitcherBadges() {
        if (btnPlantSlot1 == null || btnPlantSlot2 == null) return;
        boolean s2 = (plantActiveSlot == 1);
        btnPlantSlot1.setBackground(makeRoundRect(
                !s2 ? COLOR_ACCENT_DARK : Color.TRANSPARENT,
                !s2 ? COLOR_ACCENT : Color.TRANSPARENT, 9, !s2 ? 1f : 0f));
        btnPlantSlot1.setTextColor(!s2 ? Color.WHITE : COLOR_SUBTEXT);

        boolean globalS2On = (swGlobalSlot2Enabled != null && swGlobalSlot2Enabled.isChecked())
                || (config != null && config.optBoolean("plantSlot2Enabled", false));
        JSONObject p2 = (config != null) ? config.optJSONObject("plantsSlot2") : null;
        int p2Count = (p2 != null) ? p2.length() : 0;
        String s2Label = "✨ 配置 2（叠加副配置）";
        if (globalS2On) s2Label = "✨ 配置 2（全局已开启）";
        else if (p2Count > 0) s2Label = "✨ 配置 2（" + p2Count + "株已叠加）";
        btnPlantSlot2.setText(s2Label);
        btnPlantSlot2.setBackground(makeRoundRect(
                s2 ? 0xFF5B2C6F : Color.TRANSPARENT,
                s2 ? COLOR_PURPLE : Color.TRANSPARENT, 9, s2 ? 1f : 0f));
        btnPlantSlot2.setTextColor(s2 ? Color.WHITE : COLOR_PURPLE);

        if (globalSlot2BannerBox != null) {
            globalSlot2BannerBox.setVisibility(s2 ? View.VISIBLE : View.GONE);
        }
        if (unitSlot2BannerBox != null) {
            unitSlot2BannerBox.setVisibility(s2 ? View.VISIBLE : View.GONE);
        }
    }

    private void addSlot2QuickTemplateBtn(LinearLayout row, String label, int tplId, boolean isUnit) {
        Button b = makePillButton(label, COLOR_CHIP_BG, COLOR_PURPLE, 11f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(6), 0);
        b.setOnClickListener(v -> applySlot2QuickTemplate(tplId, isUnit));
        row.addView(b, lp);
    }

    private void applySlot2QuickTemplate(int tplId, boolean isUnit) {
        try {
            if (isUnit) {
                JSONObject p2 = config.optJSONObject("plantsSlot2");
                if (p2 == null) { p2 = new JSONObject(); config.put("plantsSlot2", p2); }
                String key = String.valueOf(selectedPlantId);
                if (tplId == 99) {
                    p2.remove(key);
                } else if (tplId == 98) {
                    JSONObject p1 = config.optJSONObject("plants");
                    JSONObject src = (p1 != null) ? p1.optJSONObject(key) : null;
                    JSONObject copy = (src != null) ? new JSONObject(src.toString()) : new JSONObject();
                    copy.put("slotEnabled", 1);
                    p2.put(key, copy);
                } else {
                    p2.put(key, CustomConfigCatalog.buildSlot2Template(tplId));
                }
                loadSelectedPlantToFields();
                refreshPlantOverrideChips();
                refreshSlotSwitcherBadges();
            } else {
                if (tplId == 99) {
                    config.put("globalPlantSlot2", new JSONObject());
                    config.put("plantSlot2Enabled", false);
                } else if (tplId == 98) {
                    JSONObject copy = new JSONObject();
                    copy.put("damageMult", config.optDouble("plantDamageMult", 1.0));
                    copy.put("fireRateMult", config.optDouble("plantFireRateMult", 1.0));
                    copy.put("attackIntervalSec", config.optDouble("plantAttackIntervalSec", 0.0));
                    copy.put("fireRateScalePerShot", config.optDouble("plantFireRateScalePerShot", 1.0));
                    copy.put("fireRateAddPerShot", config.optDouble("plantFireRateAddPerShot", 0.0));
                    copy.put("maxFireRateMult", config.optDouble("plantMaxFireRateMult", 100.0));
                    copy.put("damageScalePerShot", config.optDouble("plantDamageScalePerShot", 1.0));
                    copy.put("damageAddPerShot", config.optDouble("plantDamageAddPerShot", 0.0));
                    copy.put("maxDamageMult", config.optDouble("plantMaxDamageMult", 500.0));
                    copy.put("growthTriggerMode", config.optInt("plantGrowthTriggerMode", 0));
                    copy.put("growthFormulaMode", config.optInt("plantGrowthFormulaMode", 0));
                    copy.put("fireRateBasePctPerStack", config.optDouble("plantFireRateBasePctPerStack", 0.0));
                    copy.put("damageBasePctPerStack", config.optDouble("plantDamageBasePctPerStack", 0.0));
                    copy.put("fireRateRefValue", config.optDouble("plantFireRateRefValue", 1.0));
                    copy.put("fireRateRefPctPerStack", config.optDouble("plantFireRateRefPctPerStack", 0.0));
                    copy.put("damageRefValue", config.optDouble("plantDamageRefValue", 1.0));
                    copy.put("damageRefPctPerStack", config.optDouble("plantDamageRefPctPerStack", 0.0));
                    copy.put("growthCooldownSec", config.optDouble("plantGrowthCooldownSec", 0.0));
                    copy.put("shotsPerStack", config.optInt("plantShotsPerStack", 1));
                    copy.put("multishotCount", config.optInt("plantMultishotCount", 1));
                    copy.put("pierceCount", config.optInt("plantPierceCount", 0));
                    copy.put("critChancePct", config.optInt("plantCritChancePct", 0));
                    copy.put("critDamageMult", config.optDouble("plantCritDamageMult", 2.0));
                    copy.put("splashRadius", config.optInt("plantSplashRadius", 0));
                    copy.put("splashDamagePct", config.optInt("plantSplashDamagePct", 50));
                    copy.put("bonusEffect", config.optInt("plantBonusEffect", 0));
                    copy.put("regenPerSec", config.optLong("plantRegenPerSec", 0L));
                    copy.put("explodeOnDeath", config.optBoolean("plantExplodeOnDeath", false) ? 1 : 0);
                    copy.put("slotEnabled", 1);
                    config.put("globalPlantSlot2", copy);
                    config.put("plantSlot2Enabled", true);
                } else {
                    config.put("globalPlantSlot2", CustomConfigCatalog.buildSlot2Template(tplId));
                    config.put("plantSlot2Enabled", true);
                }
                loadCurrentGlobalPlantSlotFromConfig();
                refreshSlotSwitcherBadges();
            }
            Toast.makeText(context, tplId == 99 ? "已清空叠加配置 2" : "✓ 已填充叠加配置 2 方案", Toast.LENGTH_SHORT).show();
        } catch (JSONException ignored) {}
    }

    private void loadCurrentGlobalPlantSlotFromConfig() {
        suppressEvents = true;
        try {
            swGlobalSlot2Enabled.setChecked(config.optBoolean("plantSlot2Enabled", false));
            if (plantActiveSlot == 0) {
                ncGlobalPlantCost.setDoubleValue(config.optDouble("plantCostMult", 1.0));
                ncGlobalPlantHp.setDoubleValue(config.optDouble("plantHpMult", 1.0));
                ncGlobalPlantDmg.setDoubleValue(config.optDouble("plantDamageMult", 1.0));
                ncGlobalPlantRate.setDoubleValue(config.optDouble("plantFireRateMult", 1.0));
                ncGlobalAttackInterval.setDoubleValue(config.optDouble("plantAttackIntervalSec", 0.0));

                ncGlobalRateScale.setDoubleValue(config.optDouble("plantFireRateScalePerShot", 1.0));
                ncGlobalRateAdd.setDoubleValue(config.optDouble("plantFireRateAddPerShot", 0.0));
                ncGlobalMaxRate.setDoubleValue(config.optDouble("plantMaxFireRateMult", 100.0));
                ncGlobalDmgScale.setDoubleValue(config.optDouble("plantDamageScalePerShot", 1.0));
                ncGlobalDmgAdd.setDoubleValue(config.optDouble("plantDamageAddPerShot", 0.0));
                ncGlobalMaxDmg.setDoubleValue(config.optDouble("plantMaxDamageMult", 500.0));
                spGlobalGrowthTrigger.setSelection(clampInt(config.optInt("plantGrowthTriggerMode", 0), 0, 3));
                spGlobalGrowthFormula.setSelection(clampInt(config.optInt("plantGrowthFormulaMode", 0), 0, 2));
                ncGlobalRateBasePct.setDoubleValue(config.optDouble("plantFireRateBasePctPerStack", 0.0));
                ncGlobalDmgBasePct.setDoubleValue(config.optDouble("plantDamageBasePctPerStack", 0.0));
                ncGlobalRateRefVal.setDoubleValue(config.optDouble("plantFireRateRefValue", 1.0));
                ncGlobalRateRefPct.setDoubleValue(config.optDouble("plantFireRateRefPctPerStack", 0.0));
                ncGlobalDmgRefVal.setDoubleValue(config.optDouble("plantDamageRefValue", 1.0));
                ncGlobalDmgRefPct.setDoubleValue(config.optDouble("plantDamageRefPctPerStack", 0.0));
                ncGlobalGrowthCd.setDoubleValue(config.optDouble("plantGrowthCooldownSec", 0.0));
                ncGlobalShotsPerStack.setIntValue(config.optInt("plantShotsPerStack", 1));

                ncGlobalMultishot.setIntValue(config.optInt("plantMultishotCount", 1));
                ncGlobalPierce.setIntValue(config.optInt("plantPierceCount", 0));
                ncGlobalCritChance.setIntValue(config.optInt("plantCritChancePct", 0));
                ncGlobalCritMult.setDoubleValue(config.optDouble("plantCritDamageMult", 2.0));
                ncGlobalSplashRad.setIntValue(config.optInt("plantSplashRadius", 0));
                ncGlobalSplashPct.setIntValue(config.optInt("plantSplashDamagePct", 50));
                spGlobalBonusEffect.setSelection(clampInt(config.optInt("plantBonusEffect", 0), 0, 5));
                ncGlobalRegen.setLongValue(config.optLong("plantRegenPerSec", 0L));
                swGlobalExplode.setChecked(config.optBoolean("plantExplodeOnDeath", false));
            } else {
                JSONObject g2 = config.optJSONObject("globalPlantSlot2");
                if (g2 == null) g2 = new JSONObject();
                ncGlobalPlantCost.setDoubleValue(1.0);
                ncGlobalPlantHp.setDoubleValue(1.0);
                double dm = g2.optDouble("damageMult", -1.0);
                ncGlobalPlantDmg.setDoubleValue(dm > 0.0 ? dm : 1.0);
                double fm = g2.optDouble("fireRateMult", -1.0);
                ncGlobalPlantRate.setDoubleValue(fm > 0.0 ? fm : 1.0);
                double ai = g2.optDouble("attackIntervalSec", -1.0);
                ncGlobalAttackInterval.setDoubleValue(ai >= 0.0 ? ai : 0.0);

                double rs = g2.optDouble("fireRateScalePerShot", -1.0);
                ncGlobalRateScale.setDoubleValue(rs >= 1.0 ? rs : 1.0);
                double ra = g2.optDouble("fireRateAddPerShot", -1.0);
                ncGlobalRateAdd.setDoubleValue(ra >= 0.0 ? ra : 0.0);
                double mr = g2.optDouble("maxFireRateMult", -1.0);
                ncGlobalMaxRate.setDoubleValue(mr >= 1.0 ? mr : 100.0);
                double ds = g2.optDouble("damageScalePerShot", -1.0);
                ncGlobalDmgScale.setDoubleValue(ds >= 1.0 ? ds : 1.0);
                double da = g2.optDouble("damageAddPerShot", -1.0);
                ncGlobalDmgAdd.setDoubleValue(da >= 0.0 ? da : 0.0);
                double md = g2.optDouble("maxDamageMult", -1.0);
                ncGlobalMaxDmg.setDoubleValue(md >= 1.0 ? md : 500.0);
                int gt = g2.optInt("growthTriggerMode", 0);
                spGlobalGrowthTrigger.setSelection(clampInt(gt >= 0 ? gt : 0, 0, 3));
                int gf = g2.optInt("growthFormulaMode", 0);
                spGlobalGrowthFormula.setSelection(clampInt(gf >= 0 ? gf : 0, 0, 2));
                double rbp = g2.optDouble("fireRateBasePctPerStack", -1.0);
                ncGlobalRateBasePct.setDoubleValue(rbp >= 0.0 ? rbp : 0.0);
                double dbp = g2.optDouble("damageBasePctPerStack", -1.0);
                ncGlobalDmgBasePct.setDoubleValue(dbp >= 0.0 ? dbp : 0.0);
                double rrv = g2.optDouble("fireRateRefValue", -1.0);
                ncGlobalRateRefVal.setDoubleValue(rrv >= 0.01 ? rrv : 1.0);
                double rrp = g2.optDouble("fireRateRefPctPerStack", -1.0);
                ncGlobalRateRefPct.setDoubleValue(rrp >= 0.0 ? rrp : 0.0);
                double drv = g2.optDouble("damageRefValue", -1.0);
                ncGlobalDmgRefVal.setDoubleValue(drv >= 0.01 ? drv : 1.0);
                double drp = g2.optDouble("damageRefPctPerStack", -1.0);
                ncGlobalDmgRefPct.setDoubleValue(drp >= 0.0 ? drp : 0.0);
                double gcd = g2.optDouble("growthCooldownSec", -1.0);
                ncGlobalGrowthCd.setDoubleValue(gcd >= 0.0 ? gcd : 0.0);
                int sps = g2.optInt("shotsPerStack", 0);
                ncGlobalShotsPerStack.setIntValue(sps > 0 ? sps : 1);

                int ms = g2.optInt("multishotCount", 0);
                ncGlobalMultishot.setIntValue(ms > 0 ? ms : 1);
                int pc = g2.optInt("pierceCount", -1);
                ncGlobalPierce.setIntValue(pc >= 0 ? pc : 0);
                int cc = g2.optInt("critChancePct", -1);
                ncGlobalCritChance.setIntValue(cc >= 0 ? cc : 0);
                double cm = g2.optDouble("critDamageMult", -1.0);
                ncGlobalCritMult.setDoubleValue(cm >= 1.5 ? cm : 2.0);
                int sr = g2.optInt("splashRadius", -1);
                ncGlobalSplashRad.setIntValue(sr >= 0 ? sr : 0);
                int sp = g2.optInt("splashDamagePct", -1);
                ncGlobalSplashPct.setIntValue(sp >= 0 ? sp : 50);
                int be = g2.optInt("bonusEffect", -1);
                spGlobalBonusEffect.setSelection(clampInt(be >= 0 ? be : 0, 0, 5));
                long rg = g2.optLong("regenPerSec", -1L);
                ncGlobalRegen.setLongValue(rg >= 0L ? rg : 0L);
                swGlobalExplode.setChecked(g2.optInt("explodeOnDeath", 0) == 1);
            }
        } finally {
            suppressEvents = false;
        }
        refreshGlobalAlgoVisibility();
        updateGlobalPreview();
    }

    private void flushCurrentGlobalPlantSlotToConfig() {
        try {
            config.put("plantSlot2Enabled", swGlobalSlot2Enabled != null && swGlobalSlot2Enabled.isChecked());
            double gAtkInt = ncGlobalAttackInterval.getDoubleOr(0.0);
            double clampedAtk = gAtkInt > 0.00001 ? Math.max(0.0001, Math.min(500.0, gAtkInt)) : 0.0;
            if (plantActiveSlot == 0) {
                config.put("plantCostMult", ncGlobalPlantCost.getDoubleOr(1.0));
                config.put("plantHpMult", ncGlobalPlantHp.getDoubleOr(1.0));
                config.put("plantDamageMult", ncGlobalPlantDmg.getDoubleOr(1.0));
                config.put("plantFireRateMult", ncGlobalPlantRate.getDoubleOr(1.0));
                config.put("plantAttackIntervalSec", clampedAtk);

                config.put("plantFireRateScalePerShot", ncGlobalRateScale.getDoubleOr(1.0));
                config.put("plantFireRateAddPerShot", ncGlobalRateAdd.getDoubleOr(0.0));
                config.put("plantMaxFireRateMult", ncGlobalMaxRate.getDoubleOr(100.0));
                config.put("plantDamageScalePerShot", ncGlobalDmgScale.getDoubleOr(1.0));
                config.put("plantDamageAddPerShot", ncGlobalDmgAdd.getDoubleOr(0.0));
                config.put("plantMaxDamageMult", ncGlobalMaxDmg.getDoubleOr(500.0));
                config.put("plantGrowthTriggerMode", clampInt(spGlobalGrowthTrigger.getSelectedItemPosition(), 0, 3));
                config.put("plantGrowthFormulaMode", clampInt(spGlobalGrowthFormula.getSelectedItemPosition(), 0, 2));
                config.put("plantFireRateBasePctPerStack", ncGlobalRateBasePct.getDoubleOr(0.0));
                config.put("plantDamageBasePctPerStack", ncGlobalDmgBasePct.getDoubleOr(0.0));
                config.put("plantFireRateRefValue", ncGlobalRateRefVal.getDoubleOr(1.0));
                config.put("plantFireRateRefPctPerStack", ncGlobalRateRefPct.getDoubleOr(0.0));
                config.put("plantDamageRefValue", ncGlobalDmgRefVal.getDoubleOr(1.0));
                config.put("plantDamageRefPctPerStack", ncGlobalDmgRefPct.getDoubleOr(0.0));
                config.put("plantGrowthCooldownSec", ncGlobalGrowthCd.getDoubleOr(0.0));
                config.put("plantShotsPerStack", ncGlobalShotsPerStack.getIntOr(1));

                config.put("plantMultishotCount", ncGlobalMultishot.getIntOr(1));
                config.put("plantPierceCount", ncGlobalPierce.getIntOr(0));
                config.put("plantCritChancePct", ncGlobalCritChance.getIntOr(0));
                config.put("plantCritDamageMult", ncGlobalCritMult.getDoubleOr(2.0));
                config.put("plantSplashRadius", ncGlobalSplashRad.getIntOr(0));
                config.put("plantSplashDamagePct", ncGlobalSplashPct.getIntOr(50));
                config.put("plantBonusEffect", spGlobalBonusEffect.getSelectedItemPosition());
                config.put("plantRegenPerSec", ncGlobalRegen.getLongOr(0L));
                config.put("plantExplodeOnDeath", swGlobalExplode.isChecked());
            } else {
                JSONObject g2 = new JSONObject();
                g2.put("cost", -1);
                g2.put("refreshTime", -1);
                g2.put("maxHealth", -1);
                g2.put("damageMult", ncGlobalPlantDmg.getDoubleOr(1.0));
                g2.put("fireRateMult", ncGlobalPlantRate.getDoubleOr(1.0));
                g2.put("attackIntervalSec", clampedAtk > 0.00001 ? clampedAtk : -1.0);
                g2.put("fireRateScalePerShot", ncGlobalRateScale.getDoubleOr(1.0));
                g2.put("fireRateAddPerShot", ncGlobalRateAdd.getDoubleOr(0.0));
                g2.put("maxFireRateMult", ncGlobalMaxRate.getDoubleOr(100.0));
                g2.put("damageScalePerShot", ncGlobalDmgScale.getDoubleOr(1.0));
                g2.put("damageAddPerShot", ncGlobalDmgAdd.getDoubleOr(0.0));
                g2.put("maxDamageMult", ncGlobalMaxDmg.getDoubleOr(500.0));
                g2.put("growthTriggerMode", clampInt(spGlobalGrowthTrigger.getSelectedItemPosition(), 0, 3));
                g2.put("growthFormulaMode", clampInt(spGlobalGrowthFormula.getSelectedItemPosition(), 0, 2));
                g2.put("fireRateBasePctPerStack", ncGlobalRateBasePct.getDoubleOr(0.0));
                g2.put("damageBasePctPerStack", ncGlobalDmgBasePct.getDoubleOr(0.0));
                g2.put("fireRateRefValue", ncGlobalRateRefVal.getDoubleOr(1.0));
                g2.put("fireRateRefPctPerStack", ncGlobalRateRefPct.getDoubleOr(0.0));
                g2.put("damageRefValue", ncGlobalDmgRefVal.getDoubleOr(1.0));
                g2.put("damageRefPctPerStack", ncGlobalDmgRefPct.getDoubleOr(0.0));
                g2.put("growthCooldownSec", ncGlobalGrowthCd.getDoubleOr(0.0));
                g2.put("shotsPerStack", ncGlobalShotsPerStack.getIntOr(1));
                g2.put("multishotCount", ncGlobalMultishot.getIntOr(1));
                g2.put("pierceCount", ncGlobalPierce.getIntOr(0));
                g2.put("critChancePct", ncGlobalCritChance.getIntOr(0));
                g2.put("critDamageMult", ncGlobalCritMult.getDoubleOr(2.0));
                g2.put("splashRadius", ncGlobalSplashRad.getIntOr(0));
                g2.put("splashDamagePct", ncGlobalSplashPct.getIntOr(50));
                g2.put("bonusEffect", spGlobalBonusEffect.getSelectedItemPosition());
                g2.put("regenPerSec", ncGlobalRegen.getLongOr(0L));
                g2.put("explodeOnDeath", swGlobalExplode.isChecked() ? 1 : 0);
                g2.put("slotEnabled", (swGlobalSlot2Enabled != null && swGlobalSlot2Enabled.isChecked()) ? 1 : 0);
                config.put("globalPlantSlot2", g2);
            }
        } catch (JSONException ignored) {}
    }

    private void addLaneMaskQuickBtn(LinearLayout row, String label, int mask) {
        Button b = makePillButton(label, COLOR_CHIP_BG, COLOR_CYAN, 11f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(6), 0);
        b.setOnClickListener(v -> {
            for (int r = 0; r < 6; r++) laneEnabledState[r] = (mask & (1 << r)) != 0;
            refreshLaneConfigVisuals();
        });
        row.addView(b, lp);
    }

    private void addLaneZombieQuickBtn(LinearLayout row, String label, int[] ids) {
        Button b = makePillButton(label, COLOR_CHIP_BG, COLOR_AMBER, 11f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(6), 0);
        b.setOnClickListener(v -> {
            Set<Integer> cur = laneZombieSets.get(activeEditLane);
            cur.clear();
            for (int id : ids) cur.add(id);
            refreshLaneConfigVisuals();
        });
        row.addView(b, lp);
    }

    private void refreshLaneConfigVisuals() {
        for (int r = 0; r < 6; r++) {
            boolean en = laneEnabledState[r];
            if (laneEnableButtons[r] != null) {
                laneEnableButtons[r].setText((en ? "✓ " : "✕ ") + (r + 1) + "路");
                laneEnableButtons[r].setTextColor(en ? Color.WHITE : COLOR_MUTED);
                laneEnableButtons[r].setBackground(makeRoundRect(
                        en ? COLOR_CHIP_ACTIVE : 0xFF1F1616,
                        en ? COLOR_ACCENT : COLOR_BORDER, 9, en ? 1.2f : 0.7f));
            }
            if (laneEditButtons[r] != null) {
                int zCnt = laneZombieSets.get(r).size();
                boolean active = (r == activeEditLane);
                laneEditButtons[r].setText(zCnt > 0 ? ((r + 1) + "路(" + zCnt + ")") : ((r + 1) + "路"));
                laneEditButtons[r].setTextColor(active ? Color.WHITE : (zCnt > 0 ? COLOR_AMBER : COLOR_SUBTEXT));
                laneEditButtons[r].setBackground(makeRoundRect(
                        active ? 0xFF5B2C6F : COLOR_CHIP_BG,
                        active ? COLOR_PURPLE : (zCnt > 0 ? COLOR_AMBER : COLOR_BORDER), 9, active ? 1.3f : 0.8f));
            }
        }
        Set<Integer> cur = laneZombieSets.get(activeEditLane);
        for (int zId : CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS) {
            Button b = laneZombieButtons.get(zId);
            if (b != null) {
                boolean checked = cur.contains(zId);
                CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.findZombie(zId);
                String shortName = (info != null ? info.name.replace("僵尸", "") : ("#" + zId));
                if (shortName.isEmpty()) shortName = "普通";
                b.setText(checked ? ("✓ " + shortName) : shortName);
                b.setTextColor(checked ? Color.WHITE : COLOR_SUBTEXT);
                b.setBackground(makeRoundRect(
                        checked ? COLOR_CHIP_ACTIVE : COLOR_CHIP_BG,
                        checked ? COLOR_AMBER : COLOR_BORDER, 9, checked ? 1.2f : 0.7f));
            }
        }
        if (tvLaneRuleSummary != null) {
            StringBuilder sb = new StringBuilder();
            sb.append("当前编辑：第 ").append(activeEditLane + 1).append(" 路");
            if (cur.isEmpty()) {
                sb.append("（未限定，跟随全局出怪池）");
            } else {
                sb.append(" 已指定 ").append(cur.size()).append(" 种僵尸");
            }
            StringBuilder customRows = new StringBuilder();
            for (int r = 0; r < 6; r++) {
                if (!laneZombieSets.get(r).isEmpty()) {
                    if (customRows.length() > 0) customRows.append(" ｜ ");
                    customRows.append(r + 1).append("路(").append(laneZombieSets.get(r).size()).append("种)");
                }
            }
            if (customRows.length() > 0) {
                sb.append("\n已单独配置僵尸的行路：").append(customRows);
            }
            tvLaneRuleSummary.setText(sb.toString());
        }
    }

    private void bindConfigToViews() {
        suppressEvents = true;
        try {
            // Tab 0
            swEnabled.setChecked(config.optBoolean("enabled", true));
            swShowPlantStackHud.setChecked(config.optBoolean("showPlantStackHud", true));
            int scaleMode = clampInt(config.optInt("displayScaleMode", 0), 0, CustomConfigCatalog.DISPLAY_SCALE_MODE_NAMES.length - 1);
            spRenderBackend.setSelection(clampInt(config.optInt("renderBackend", 0), 0, 1));
            spDisplayScaleMode.setSelection(scaleMode);
            tvDisplayScaleDesc.setText(CustomConfigCatalog.DISPLAY_SCALE_MODE_DESCS[scaleMode]);
            int sharpMode = clampInt(config.optInt("renderSharpness", 1), 0, CustomConfigCatalog.RENDER_SHARPNESS_NAMES.length - 1);
            spRenderSharpness.setSelection(sharpMode);
            tvSharpnessDesc.setText(CustomConfigCatalog.RENDER_SHARPNESS_DESCS[sharpMode]);
            spTargetFps.setSelection(findTargetFpsIndex(config.optInt("targetFps", 120)));
            spVsyncMode.setSelection(clampInt(config.optInt("vsyncMode", 0), 0, CustomConfigCatalog.VSYNC_MODE_NAMES.length - 1));
            swRenderInterpolation.setChecked(config.optBoolean("renderInterpolation", true));
            swShowFpsOverlay.setChecked(config.optBoolean("showFpsOverlay", true));
            int mode = clampInt(config.optInt("gameplayMode", 0), 0, CustomConfigCatalog.GAMEPLAY_MODE_NAMES.length - 1);
            spMode.setSelection(mode);
            tvModeDesc.setText(CustomConfigCatalog.GAMEPLAY_MODE_DESCS[mode]);
            ncGameSpeed.setDoubleValue(config.optDouble("gameSpeed", 1.0));
            swAutoCollect.setChecked(config.optBoolean("autoCollectSun", false));
            swNoCooldown.setChecked(config.optBoolean("noCooldown", false));
            ncCooldownMult.setDoubleValue(config.optDouble("cooldownMult", 1.0));

            // Tab 1 - Map, Pause, Per-lane rules
            int cMap = config.optInt("customMapBackground", -1);
            spCustomMap.setSelection((cMap >= 0 && cMap <= 5) ? (cMap + 1) : 0);
            boolean pausedNow = isInGame
                    ? CustomConfigBridge.tryIsPauseZombieSpawning(config.optBoolean("pauseZombieSpawning", false))
                    : config.optBoolean("pauseZombieSpawning", false);
            swPauseZombieSpawning.setChecked(pausedNow);
            int rowMask = clampInt(config.optInt("customSpawnRowMask", 63), 0, 63);
            for (int r = 0; r < 6; r++) {
                laneEnabledState[r] = (rowMask & (1 << r)) != 0;
                laneZombieSets.get(r).clear();
            }
            JSONObject rzt = config.optJSONObject("rowZombieTypes");
            if (rzt != null) {
                for (int r = 0; r < 6; r++) {
                    JSONArray arr = rzt.optJSONArray(String.valueOf(r));
                    if (arr != null) {
                        for (int k = 0; k < arr.length(); k++) {
                            int zid = arr.optInt(k, -1);
                            if (zid >= 0) laneZombieSets.get(r).add(zid);
                        }
                    }
                }
            }
            refreshLaneConfigVisuals();

            ncInitialSun.setLongValue(config.optLong("initialSun", -1L));
            swUnlimitedSun.setChecked(config.optBoolean("unlimitedSun", false));
            ncSunCap.setLongValue(config.optLong("sunCap", 9990L));
            ncSunValuePct.setLongValue(config.optLong("sunValuePercent", 100L));
            ncSunDropMult.setDoubleValue(config.optDouble("sunDropIntervalMult", 1.0));
            int slots = config.optInt("seedSlotsOverride", 0);
            spSeedSlots.setSelection((slots >= 6 && slots <= 10) ? (slots - 5) : 0);

            ncExactWaveCount.setIntValue(config.optInt("exactWaveCount", 0));
            ncWaveCountMult.setDoubleValue(config.optDouble("waveCountMult", 1.0));
            ncWaveDensityMult.setDoubleValue(config.optDouble("waveDensityMult", 1.0));
            ncFirstWaveDelay.setDoubleValue(config.optDouble("firstWaveDelayMult", 1.0));
            ncWaveIntervalMult.setDoubleValue(config.optDouble("waveIntervalMult", 1.0));
            int zPool = clampInt(config.optInt("zombieSpawnPoolMode", 0), 0, CustomConfigCatalog.ZOMBIE_POOL_NAMES.length - 1);
            spZombiePool.setSelection(zPool);
            tvZombiePoolDesc.setText(CustomConfigCatalog.ZOMBIE_POOL_DESCS[zPool]);
            customZombiePickerBox.setVisibility(zPool == 5 ? View.VISIBLE : View.GONE);
            selectedCustomZombies.clear();
            JSONArray czArr = config.optJSONArray("customZombieTypes");
            if (czArr != null) {
                for (int i = 0; i < czArr.length(); i++) {
                    selectedCustomZombies.add(czArr.optInt(i, -1));
                }
            }
            refreshCustomZombieGridVisuals();
            swFreePlantAnywhere.setChecked(config.optBoolean("freePlantAnywhere", false));
            swDisableFog.setChecked(config.optBoolean("disableFog", false));
            swDisableGraves.setChecked(config.optBoolean("disableGraves", false));
            swInfiniteMowers.setChecked(config.optBoolean("infiniteMowers", false));

            // Tab 2 - Global Plants (reset view to Slot 1 cleanly on full bind)
            plantActiveSlot = 0;
            swGlobalSlot2Enabled.setChecked(config.optBoolean("plantSlot2Enabled", false));
            ncGlobalPlantCost.setDoubleValue(config.optDouble("plantCostMult", 1.0));
            ncGlobalPlantHp.setDoubleValue(config.optDouble("plantHpMult", 1.0));
            ncGlobalPlantDmg.setDoubleValue(config.optDouble("plantDamageMult", 1.0));
            ncGlobalPlantRate.setDoubleValue(config.optDouble("plantFireRateMult", 1.0));
            ncGlobalAttackInterval.setDoubleValue(config.optDouble("plantAttackIntervalSec", 0.0));

            ncGlobalRateScale.setDoubleValue(config.optDouble("plantFireRateScalePerShot", 1.0));
            ncGlobalRateAdd.setDoubleValue(config.optDouble("plantFireRateAddPerShot", 0.0));
            ncGlobalMaxRate.setDoubleValue(config.optDouble("plantMaxFireRateMult", 100.0));
            ncGlobalDmgScale.setDoubleValue(config.optDouble("plantDamageScalePerShot", 1.0));
            ncGlobalDmgAdd.setDoubleValue(config.optDouble("plantDamageAddPerShot", 0.0));
            ncGlobalMaxDmg.setDoubleValue(config.optDouble("plantMaxDamageMult", 500.0));
            spGlobalGrowthTrigger.setSelection(clampInt(config.optInt("plantGrowthTriggerMode", 0), 0, 3));
            spGlobalGrowthFormula.setSelection(clampInt(config.optInt("plantGrowthFormulaMode", 0), 0, 2));
            ncGlobalRateBasePct.setDoubleValue(config.optDouble("plantFireRateBasePctPerStack", 0.0));
            ncGlobalDmgBasePct.setDoubleValue(config.optDouble("plantDamageBasePctPerStack", 0.0));
            ncGlobalRateRefVal.setDoubleValue(config.optDouble("plantFireRateRefValue", 1.0));
            ncGlobalRateRefPct.setDoubleValue(config.optDouble("plantFireRateRefPctPerStack", 0.0));
            ncGlobalDmgRefVal.setDoubleValue(config.optDouble("plantDamageRefValue", 1.0));
            ncGlobalDmgRefPct.setDoubleValue(config.optDouble("plantDamageRefPctPerStack", 0.0));
            ncGlobalGrowthCd.setDoubleValue(config.optDouble("plantGrowthCooldownSec", 0.0));
            ncGlobalShotsPerStack.setIntValue(config.optInt("plantShotsPerStack", 1));

            ncGlobalMultishot.setIntValue(config.optInt("plantMultishotCount", 1));
            ncGlobalPierce.setIntValue(config.optInt("plantPierceCount", 0));
            ncGlobalCritChance.setIntValue(config.optInt("plantCritChancePct", 0));
            ncGlobalCritMult.setDoubleValue(config.optDouble("plantCritDamageMult", 2.0));
            ncGlobalSplashRad.setIntValue(config.optInt("plantSplashRadius", 0));
            ncGlobalSplashPct.setIntValue(config.optInt("plantSplashDamagePct", 50));
            spGlobalBonusEffect.setSelection(clampInt(config.optInt("plantBonusEffect", 0), 0, 5));
            ncGlobalRegen.setLongValue(config.optLong("plantRegenPerSec", 0L));
            swGlobalExplode.setChecked(config.optBoolean("plantExplodeOnDeath", false));

            // Tab 3 - Zombies
            ncZombieHp.setDoubleValue(config.optDouble("zombieHpMult", 1.0));
            ncZombieSpeed.setDoubleValue(config.optDouble("zombieSpeedMult", 1.0));
            ncZombieDmg.setDoubleValue(config.optDouble("zombieDamageMult", 1.0));
        } finally {
            suppressEvents = false;
        }

        updateHeaderBadge();
        refreshSlotSwitcherBadges();
        refreshGlobalAlgoVisibility();
        updateGlobalPreview();
        loadSelectedPlantToFields();
        refreshPlantOverrideChips();
        loadSelectedZombieToFields();
        refreshZombieOverrideChips();
    }

    private void collectViewsIntoConfig() {
        // Flush whichever plant/zombie editor slot is active so edits are never lost
        if (plantScopePerUnit) {
            saveCurrentPlantOverride(false);
        } else {
            flushCurrentGlobalPlantSlotToConfig();
        }
        saveCurrentZombieOverride(false);

        try {
            config.put("enabled", swEnabled.isChecked());
            int scaleModeOut = spDisplayScaleMode.getSelectedItemPosition();
            config.put("displayScaleMode", scaleModeOut);
            config.put("stretchFullscreen", scaleModeOut == 3);
            config.put("renderBackend", spRenderBackend.getSelectedItemPosition());
            config.put("renderSharpness", spRenderSharpness.getSelectedItemPosition());
            int fpsIdx = spTargetFps.getSelectedItemPosition();
            int fpsVal = (fpsIdx >= 0 && fpsIdx < CustomConfigCatalog.TARGET_FPS_VALUES.length)
                    ? CustomConfigCatalog.TARGET_FPS_VALUES[fpsIdx] : 120;
            config.put("targetFps", fpsVal);
            config.put("vsyncMode", spVsyncMode.getSelectedItemPosition());
            config.put("renderInterpolation", swRenderInterpolation.isChecked());
            config.put("showFpsOverlay", swShowFpsOverlay.isChecked());
            config.put("showPlantStackHud", swShowPlantStackHud.isChecked());
            config.put("gameplayMode", spMode.getSelectedItemPosition());
            config.put("gameSpeed", ncGameSpeed.getDoubleOr(1.0));
            config.put("autoCollectSun", swAutoCollect.isChecked());
            config.put("noCooldown", swNoCooldown.isChecked());
            config.put("cooldownMult", ncCooldownMult.getDoubleOr(1.0));

            int mapSel = spCustomMap.getSelectedItemPosition();
            config.put("customMapBackground", mapSel <= 0 ? -1 : (mapSel - 1));
            int rowMask = 0;
            for (int r = 0; r < 6; r++) {
                if (laneEnabledState[r]) rowMask |= (1 << r);
            }
            config.put("customSpawnRowMask", rowMask);
            JSONObject rztOut = new JSONObject();
            for (int r = 0; r < 6; r++) {
                Set<Integer> s = laneZombieSets.get(r);
                if (!s.isEmpty()) {
                    JSONArray arr = new JSONArray();
                    for (int zId : CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS) {
                        if (s.contains(zId)) arr.put(zId);
                    }
                    if (arr.length() > 0) rztOut.put(String.valueOf(r), arr);
                }
            }
            config.put("rowZombieTypes", rztOut);
            config.put("pauseZombieSpawning", swPauseZombieSpawning.isChecked());

            config.put("initialSun", ncInitialSun.getLongOr(-1L));
            config.put("unlimitedSun", swUnlimitedSun.isChecked());
            config.put("sunCap", ncSunCap.getLongOr(9990L));
            config.put("sunValuePercent", ncSunValuePct.getLongOr(100L));
            config.put("sunDropIntervalMult", ncSunDropMult.getDoubleOr(1.0));
            int slotPos = spSeedSlots.getSelectedItemPosition();
            config.put("seedSlotsOverride", slotPos == 0 ? 0 : (slotPos + 5));

            config.put("exactWaveCount", ncExactWaveCount.getIntOr(0));
            config.put("waveCountMult", ncWaveCountMult.getDoubleOr(1.0));
            config.put("waveDensityMult", ncWaveDensityMult.getDoubleOr(1.0));
            config.put("firstWaveDelayMult", ncFirstWaveDelay.getDoubleOr(1.0));
            config.put("waveIntervalMult", ncWaveIntervalMult.getDoubleOr(1.0));
            config.put("zombieSpawnPoolMode", spZombiePool.getSelectedItemPosition());
            JSONArray czOut = new JSONArray();
            for (int zId : CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS) {
                if (selectedCustomZombies.contains(zId)) {
                    czOut.put(zId);
                }
            }
            config.put("customZombieTypes", czOut);
            config.put("freePlantAnywhere", swFreePlantAnywhere.isChecked());
            config.put("disableFog", swDisableFog.isChecked());
            config.put("disableGraves", swDisableGraves.isChecked());
            config.put("infiniteMowers", swInfiniteMowers.isChecked());

            config.put("plantSlot2Enabled", swGlobalSlot2Enabled != null && swGlobalSlot2Enabled.isChecked());
            if (config.optJSONObject("globalPlantSlot2") == null) {
                config.put("globalPlantSlot2", new JSONObject());
            }
            if (config.optJSONObject("plantsSlot2") == null) {
                config.put("plantsSlot2", new JSONObject());
            }
            if (plantActiveSlot == 0 && !plantScopePerUnit) {
                flushCurrentGlobalPlantSlotToConfig();
            }

            config.put("zombieHpMult", ncZombieHp.getDoubleOr(1.0));
            config.put("zombieSpeedMult", ncZombieSpeed.getDoubleOr(1.0));
            config.put("zombieDamageMult", ncZombieDmg.getDoubleOr(1.0));
        } catch (JSONException ignored) {}
    }

    private void addCustomZombieQuickBtn(LinearLayout row, String label, int[] ids) {
        Button b = makePillButton(label, COLOR_CHIP_BG, COLOR_CYAN, 11f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(6), 0);
        b.setOnClickListener(v -> {
            selectedCustomZombies.clear();
            for (int id : ids) selectedCustomZombies.add(id);
            refreshCustomZombieGridVisuals();
        });
        row.addView(b, lp);
    }

    private void refreshCustomZombieGridVisuals() {
        int count = 0;
        for (int zId : CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS) {
            boolean checked = selectedCustomZombies.contains(zId);
            if (checked) count++;
            Button b = customZombieButtons.get(zId);
            if (b != null) {
                CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.findZombie(zId);
                String shortName = (info != null ? info.name.replace("僵尸", "") : ("#" + zId));
                if (shortName.isEmpty()) shortName = "普通";
                b.setText(checked ? ("✓ " + shortName) : shortName);
                b.setTextColor(checked ? Color.WHITE : COLOR_SUBTEXT);
                b.setBackground(makeRoundRect(
                        checked ? COLOR_CHIP_ACTIVE : COLOR_CHIP_BG,
                        checked ? COLOR_ACCENT : COLOR_BORDER, 9, checked ? 1.2f : 0.7f));
            }
        }
        if (tvCustomZombieCount != null) {
            tvCustomZombieCount.setText(count > 0
                    ? ("已勾选 " + count + " 种出怪僵尸（未选地形合法怪时自动回退普通僵尸）：")
                    : "⚠️ 尚未勾选任何僵尸（请至少点选 1 种，否则默认出普通僵尸）：");
        }
    }

    // ==================== DYNAMIC FORMULA PREVIEW & ALGO VISIBILITY ====================

    private void addTriggerQuickBar(LinearLayout parent, Spinner targetSpinner, boolean isUnitMode) {
        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(2), 0, dp(6));

        String[] labels = isUnitMode
                ? new String[]{"继承", "💀 击杀叠层", "🎯 命中叠层", "☠️ 全场击杀", "🔥 开火轮次"}
                : new String[]{"💀 击杀叠层", "🎯 命中叠层", "☠️ 全场击杀", "🔥 开火轮次"};
        for (int i = 0; i < labels.length; i++) {
            final int pos = i;
            boolean primaryHighlight = (!isUnitMode && (i == 0 || i == 1)) || (isUnitMode && (i == 1 || i == 2));
            Button b = makePillButton(labels[i], COLOR_CHIP_BG, primaryHighlight ? COLOR_AMBER : COLOR_SUBTEXT, 11f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(6), 0);
            b.setOnClickListener(v -> targetSpinner.setSelection(pos));
            row.addView(b, lp);
        }
        hsv.addView(row);
        parent.addView(hsv);
    }

    private void refreshGlobalAlgoVisibility() {
        if (globalAlgoCompoundBox == null) return;
        int mode = clampInt(spGlobalGrowthFormula != null ? spGlobalGrowthFormula.getSelectedItemPosition() : 0, 0, 2);
        globalAlgoCompoundBox.setVisibility(mode == 0 ? View.VISIBLE : View.GONE);
        globalAlgoBasePctBox.setVisibility(mode == 1 ? View.VISIBLE : View.GONE);
        globalAlgoRefPctBox.setVisibility(mode == 2 ? View.VISIBLE : View.GONE);
    }

    private void refreshUnitAlgoVisibility() {
        if (unitAlgoCompoundBox == null) return;
        int unitSel = (spUnitGrowthFormula != null) ? spUnitGrowthFormula.getSelectedItemPosition() : 0;
        int globalMode = clampInt(spGlobalGrowthFormula != null ? spGlobalGrowthFormula.getSelectedItemPosition() : 0, 0, 2);
        int effMode = (unitSel <= 0) ? globalMode : clampInt(unitSel - 1, 0, 2);
        unitAlgoCompoundBox.setVisibility(effMode == 0 ? View.VISIBLE : View.GONE);
        unitAlgoBasePctBox.setVisibility(effMode == 1 ? View.VISIBLE : View.GONE);
        unitAlgoRefPctBox.setVisibility(effMode == 2 ? View.VISIBLE : View.GONE);
    }

    private static double computeDynamicMult(int formulaMode, double base, double scale, double add,
                                             double basePct, double refVal, double refPct, double max, int stacks) {
        double safeBase = Math.max(0.1, base);
        double safeMax = Math.max(safeBase, max);
        if (stacks <= 0) return safeBase;
        if (formulaMode == 1) {
            double step = safeBase * (Math.max(0.0, basePct) / 100.0);
            double val = safeBase + step * stacks;
            if (!Double.isFinite(val)) return safeMax;
            return Math.max(0.1, Math.min(safeMax, val));
        }
        if (formulaMode == 2) {
            double step = Math.max(0.0, refVal) * (Math.max(0.0, refPct) / 100.0);
            double val = safeBase + step * stacks;
            if (!Double.isFinite(val)) return safeMax;
            return Math.max(0.1, Math.min(safeMax, val));
        }
        double multPart = safeBase;
        if (scale > 1.0001) {
            double logTarget = Math.log(Math.max(safeMax + 10.0, 2.0) / Math.max(safeBase, 0.01));
            double maxSteps = logTarget / Math.log(scale);
            if (stacks > maxSteps + 2.0) {
                multPart = safeMax;
            } else {
                multPart = safeBase * Math.pow(scale, stacks);
            }
        }
        double addPart = (add > 0.0) ? (add * stacks) : 0.0;
        double val = multPart + addPart;
        if (!Double.isFinite(val)) return safeMax;
        return Math.max(0.1, Math.min(safeMax, val));
    }

    private static String formatCurveMult(double v) {
        if (!Double.isFinite(v)) return "∞";
        if (Math.abs(v) >= 10000.0) {
            return formatReadableCn(v);
        }
        if (Math.abs(v) >= 100.0) {
            return Long.toString(Math.round(v));
        }
        if (Math.abs(v - Math.rint(v)) < 0.005) {
            return Long.toString(Math.round(v));
        }
        return trimDecimalZeros(String.format(Locale.US, "%.2f", v));
    }

    private static String formatCurveLine(String icon, String label, int formulaMode, double base,
                                          double scale, double add, double basePct, double refVal, double refPct, double max) {
        double safeBase = Math.max(0.1, base);
        double safeMax = Math.max(safeBase, max);
        boolean hasGrowth;
        String stepDesc = "";
        if (formulaMode == 1) {
            hasGrowth = basePct > 0.0001;
            double step = safeBase * (Math.max(0.0, basePct) / 100.0);
            stepDesc = String.format(Locale.US, " [每层+原基础×%s%% = +%sx]",
                    formatCurveMult(basePct), formatCurveMult(step));
        } else if (formulaMode == 2) {
            hasGrowth = refVal > 0.0001 && refPct > 0.0001;
            double step = Math.max(0.0, refVal) * (Math.max(0.0, refPct) / 100.0);
            stepDesc = String.format(Locale.US, " [每层+%s×%s%% = +%sx]",
                    formatCurveMult(refVal), formatCurveMult(refPct), formatCurveMult(step));
        } else {
            hasGrowth = (scale > 1.0001 || add > 0.0001);
        }

        if (!hasGrowth) {
            return String.format(Locale.US, "%s %s：恒定 %sx（未开启动态叠层）", icon, label, formatCurveMult(safeBase));
        }
        int[] samples = {0, 1, 3, 6, 10};
        StringBuilder sb = new StringBuilder();
        sb.append(icon).append(' ').append(label).append(stepDesc).append("：");
        for (int i = 0; i < samples.length; i++) {
            double v = computeDynamicMult(formulaMode, safeBase, scale, add, basePct, refVal, refPct, safeMax, samples[i]);
            if (i > 0) sb.append(" → ");
            if (samples[i] == 0) {
                sb.append("初始 ").append(formatCurveMult(v)).append('x');
            } else {
                sb.append(samples[i]).append("层 ").append(formatCurveMult(v)).append('x');
            }
        }
        double v10 = computeDynamicMult(formulaMode, safeBase, scale, add, basePct, refVal, refPct, safeMax, 10);
        if (v10 >= safeMax - Math.max(0.01, safeMax * 1e-6)) {
            sb.append(" (触顶)");
        }
        return sb.toString();
    }

    private static String formatGrowthPaceLine(int triggerMode, int formulaMode, int shotsPerStack, double growthCd) {
        String cdNote = (growthCd > 0.005)
                ? String.format(Locale.US, "（冷却 ≥ %s 秒）", formatNumber(growthCd, false))
                : "（无冷却）";
        String algoTag = (formulaMode == 1) ? "原基础比例"
                : (formulaMode == 2 ? "参考值比例" : "当前值复利");
        if (triggerMode == 1) {
            return String.format(Locale.US, "🎯 触发：本株每命中僵尸 %d 次叠 1 层%s ｜ 算法：%s", shotsPerStack, cdNote, algoTag);
        } else if (triggerMode == 2) {
            return String.format(Locale.US, "☠️ 触发：全场每击杀 %d 只，全队同步叠 1 层%s ｜ 算法：%s", shotsPerStack, cdNote, algoTag);
        } else if (triggerMode == 3) {
            return String.format(Locale.US, "🔥 触发：本株每攻击 %d 轮叠 1 层%s ｜ 算法：%s", shotsPerStack, cdNote, algoTag);
        }
        return String.format(Locale.US, "💀 触发：本株每击杀 %d 只僵尸叠 1 层%s ｜ 算法：%s", shotsPerStack, cdNote, algoTag);
    }

    private static String formatAttackIntervalLine(double attackIntervalSec, int formulaMode, double rBase,
                                                   double rScale, double rAdd, double rBasePct, double rRefVal, double rRefPct, double rMax) {
        if (attackIntervalSec <= 0.00001) {
            return "";
        }
        double clamped = Math.max(0.0001, Math.min(500.0, attackIntervalSec));
        double cur10 = computeDynamicMult(formulaMode, rBase, rScale, rAdd, rBasePct, rRefVal, rRefPct, rMax, 10);
        double ratio10 = Math.max(1.0, cur10 / Math.max(0.1, rBase));
        double interval10 = Math.max(0.0001, clamped / ratio10);
        String clampedStr = (clamped < 0.01)
                ? String.format(Locale.US, "%.4fs", clamped)
                : (formatNumber(clamped, false) + "s");
        if (ratio10 <= 1.005) {
            double ratePerSec = 1.0 / clamped;
            String rateStr;
            if (ratePerSec >= 10000.0) {
                rateStr = formatReadableCn(ratePerSec);
            } else if (ratePerSec >= 100.0) {
                rateStr = Long.toString(Math.round(ratePerSec));
            } else if (ratePerSec < 0.1) {
                rateStr = trimDecimalZeros(String.format(Locale.US, "%.4f", ratePerSec));
            } else {
                rateStr = trimDecimalZeros(String.format(Locale.US, "%.2f", ratePerSec));
            }
            return String.format(Locale.US, "⏱️ 趣味攻击间隔：固定 %s（约 %s 发/秒）\n",
                    clampedStr, rateStr);
        }
        String interval10Str = (interval10 < 0.01)
                ? String.format(Locale.US, "%.4fs", interval10)
                : (trimDecimalZeros(String.format(Locale.US, "%.3f", interval10)) + "s");
        return String.format(Locale.US, "⏱️ 趣味攻击间隔：初始 %s → 10层加速至 %s\n",
                clampedStr, interval10Str);
    }

    private void updateGlobalPreview() {
        if (tvGlobalPreview == null) return;
        double rBase = ncGlobalPlantRate.getDoubleOr(1.0);
        double rScale = ncGlobalRateScale.getDoubleOr(1.0);
        double rAdd = ncGlobalRateAdd.getDoubleOr(0.0);
        double rBasePct = ncGlobalRateBasePct.getDoubleOr(0.0);
        double rRefVal = ncGlobalRateRefVal.getDoubleOr(1.0);
        double rRefPct = ncGlobalRateRefPct.getDoubleOr(0.0);
        double rMax = ncGlobalMaxRate.getDoubleOr(100.0);
        double atkInt = ncGlobalAttackInterval.getDoubleOr(0.0);

        double dBase = ncGlobalPlantDmg.getDoubleOr(1.0);
        double dScale = ncGlobalDmgScale.getDoubleOr(1.0);
        double dAdd = ncGlobalDmgAdd.getDoubleOr(0.0);
        double dBasePct = ncGlobalDmgBasePct.getDoubleOr(0.0);
        double dRefVal = ncGlobalDmgRefVal.getDoubleOr(1.0);
        double dRefPct = ncGlobalDmgRefPct.getDoubleOr(0.0);
        double dMax = ncGlobalMaxDmg.getDoubleOr(500.0);

        int triggerMode = clampInt(spGlobalGrowthTrigger != null ? spGlobalGrowthTrigger.getSelectedItemPosition() : 0, 0, 3);
        int formulaMode = clampInt(spGlobalGrowthFormula != null ? spGlobalGrowthFormula.getSelectedItemPosition() : 0, 0, 2);
        double growthCd = Math.max(0.0, ncGlobalGrowthCd.getDoubleOr(0.0));
        int shotsPerStack = Math.max(1, ncGlobalShotsPerStack.getIntOr(1));
        String pace = formatGrowthPaceLine(triggerMode, formulaMode, shotsPerStack, growthCd);
        String intLine = formatAttackIntervalLine(atkInt, formulaMode, rBase, rScale, rAdd, rBasePct, rRefVal, rRefPct, rMax);

        String slotHead = (plantActiveSlot == 1)
                ? "✨ 【全局配置 2（叠加副配置）】动态成长预览\n"
                : "📈 【全局配置 1（主配置）】动态成长实时预览\n";
        String dualNote = (swGlobalSlot2Enabled != null && swGlobalSlot2Enabled.isChecked())
                ? "\n✨ 双配置叠加已开启：配置 1 与 配置 2 同时在植物上并行生效！"
                : "";
        tvGlobalPreview.setText(slotHead
                + intLine
                + pace + "\n"
                + formatCurveLine("⚡", "攻速", formulaMode, rBase, rScale, rAdd, rBasePct, rRefVal, rRefPct, rMax) + "\n"
                + formatCurveLine("💥", "伤害", formulaMode, dBase, dScale, dAdd, dBasePct, dRefVal, dRefPct, dMax)
                + dualNote);
    }

    private void updateUnitPreview() {
        if (tvUnitPreview == null) return;
        double rBase = ncUnitPlantRate.isBlank() ? ncGlobalPlantRate.getDoubleOr(1.0) : ncUnitPlantRate.getDoubleOr(1.0);
        double rScale = ncUnitRateScale.isBlank() ? ncGlobalRateScale.getDoubleOr(1.0) : ncUnitRateScale.getDoubleOr(1.0);
        double rAdd = ncUnitRateAdd.isBlank() ? ncGlobalRateAdd.getDoubleOr(0.0) : ncUnitRateAdd.getDoubleOr(0.0);
        double rBasePct = ncUnitRateBasePct.isBlank() ? ncGlobalRateBasePct.getDoubleOr(0.0) : ncUnitRateBasePct.getDoubleOr(0.0);
        double rRefVal = ncUnitRateRefVal.isBlank() ? ncGlobalRateRefVal.getDoubleOr(1.0) : ncUnitRateRefVal.getDoubleOr(1.0);
        double rRefPct = ncUnitRateRefPct.isBlank() ? ncGlobalRateRefPct.getDoubleOr(0.0) : ncUnitRateRefPct.getDoubleOr(0.0);
        double rMax = ncUnitMaxRate.isBlank() ? ncGlobalMaxRate.getDoubleOr(100.0) : ncUnitMaxRate.getDoubleOr(100.0);
        double atkInt = ncUnitAttackInterval.isBlank() ? ncGlobalAttackInterval.getDoubleOr(0.0) : ncUnitAttackInterval.getDoubleOr(0.0);

        double dBase = ncUnitPlantDmg.isBlank() ? ncGlobalPlantDmg.getDoubleOr(1.0) : ncUnitPlantDmg.getDoubleOr(1.0);
        double dScale = ncUnitDmgScale.isBlank() ? ncGlobalDmgScale.getDoubleOr(1.0) : ncUnitDmgScale.getDoubleOr(1.0);
        double dAdd = ncUnitDmgAdd.isBlank() ? ncGlobalDmgAdd.getDoubleOr(0.0) : ncUnitDmgAdd.getDoubleOr(0.0);
        double dBasePct = ncUnitDmgBasePct.isBlank() ? ncGlobalDmgBasePct.getDoubleOr(0.0) : ncUnitDmgBasePct.getDoubleOr(0.0);
        double dRefVal = ncUnitDmgRefVal.isBlank() ? ncGlobalDmgRefVal.getDoubleOr(1.0) : ncUnitDmgRefVal.getDoubleOr(1.0);
        double dRefPct = ncUnitDmgRefPct.isBlank() ? ncGlobalDmgRefPct.getDoubleOr(0.0) : ncUnitDmgRefPct.getDoubleOr(0.0);
        double dMax = ncUnitMaxDmg.isBlank() ? ncGlobalMaxDmg.getDoubleOr(500.0) : ncUnitMaxDmg.getDoubleOr(500.0);

        int unitTriggerSel = (spUnitGrowthTrigger != null) ? spUnitGrowthTrigger.getSelectedItemPosition() : 0;
        int globalTrigger = clampInt(spGlobalGrowthTrigger != null ? spGlobalGrowthTrigger.getSelectedItemPosition() : 0, 0, 3);
        int triggerMode = (unitTriggerSel <= 0) ? globalTrigger : clampInt(unitTriggerSel - 1, 0, 3);

        int unitFormSel = (spUnitGrowthFormula != null) ? spUnitGrowthFormula.getSelectedItemPosition() : 0;
        int globalForm = clampInt(spGlobalGrowthFormula != null ? spGlobalGrowthFormula.getSelectedItemPosition() : 0, 0, 2);
        int formulaMode = (unitFormSel <= 0) ? globalForm : clampInt(unitFormSel - 1, 0, 2);

        double growthCd = Math.max(0.0, ncUnitGrowthCd.isBlank()
                ? ncGlobalGrowthCd.getDoubleOr(0.0) : ncUnitGrowthCd.getDoubleOr(0.0));
        int shotsPerStack = Math.max(1, ncUnitShotsPerStack.isBlank()
                ? ncGlobalShotsPerStack.getIntOr(1) : ncUnitShotsPerStack.getIntOr(1));
        String pace = formatGrowthPaceLine(triggerMode, formulaMode, shotsPerStack, growthCd);
        String intLine = formatAttackIntervalLine(atkInt, formulaMode, rBase, rScale, rAdd, rBasePct, rRefVal, rRefPct, rMax);

        CustomConfigCatalog.PlantInfo info = CustomConfigCatalog.findPlant(selectedPlantId);
        String name = (info != null) ? info.name : ("#" + selectedPlantId);
        String slotTag = (plantActiveSlot == 1) ? "【配置 2 · 叠加副配置】" : "【配置 1 · 主配置】";
        String dualNote = (plantActiveSlot == 1)
                ? "\n✨ 开启后将与「配置 1」同时在「" + name + "」上叠加（双独立叠层 + 攻速/伤害相乘 + 双特效共存）"
                : "";
        tvUnitPreview.setText("📈 「" + name + "」" + slotTag + "曲线预览\n"
                + intLine
                + pace + "\n"
                + formatCurveLine("⚡", "攻速", formulaMode, rBase, rScale, rAdd, rBasePct, rRefVal, rRefPct, rMax) + "\n"
                + formatCurveLine("💥", "伤害", formulaMode, dBase, dScale, dAdd, dBasePct, dRefVal, dRefPct, dMax)
                + dualNote);
    }

    // ==================== PER-PLANT & PER-ZOMBIE LOGIC ====================

    private void refreshPlantSpinnerFilter(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        filteredPlants.clear();
        List<String> labels = new ArrayList<>();
        int restorePos = 0;
        for (CustomConfigCatalog.PlantInfo p : CustomConfigCatalog.PLANTS) {
            if (q.isEmpty() || p.name.toLowerCase(Locale.ROOT).contains(q) || String.valueOf(p.id).equals(q)) {
                if (p.id == selectedPlantId) restorePos = filteredPlants.size();
                filteredPlants.add(p);
                labels.add(String.format(Locale.US, "#%02d  %s", p.id, p.name));
            }
        }
        if (filteredPlants.isEmpty()) {
            filteredPlants.add(CustomConfigCatalog.PLANTS[0]);
            labels.add("#00  豌豆射手 (无匹配)");
        }
        suppressEvents = true;
        try {
            ArrayAdapter<String> adapter = makeDarkAdapter(labels);
            spPlantUnit.setAdapter(adapter);
            spPlantUnit.setSelection(restorePos);
            selectedPlantId = filteredPlants.get(restorePos).id;
        } finally {
            suppressEvents = false;
        }
        loadSelectedPlantToFields();
    }

    private void loadSelectedPlantToFields() {
        CustomConfigCatalog.PlantInfo info = CustomConfigCatalog.findPlant(selectedPlantId);
        if (info == null) return;
        tvPlantRef.setText(String.format(Locale.US,
                "原版参考：阳光 %d  |  冷却 %.1f 秒  |  生命 %d",
                info.baseCost, info.baseCooldownSec, info.baseHp));

        String bucketKey = (plantActiveSlot == 1) ? "plantsSlot2" : "plants";
        JSONObject plants = config.optJSONObject(bucketKey);
        JSONObject ov = (plants != null) ? plants.optJSONObject(String.valueOf(info.id)) : null;

        suppressEvents = true;
        try {
            if (spUnitSlot2State != null) {
                int se = (ov != null) ? ov.optInt("slotEnabled", -1) : -1;
                spUnitSlot2State.setSelection(se == 0 ? 1 : (se == 1 ? 2 : 0));
            }
            setUnitLong(ncUnitPlantCost, ov, "cost", 0L);
            if (ov != null && ov.optInt("refreshTime", -1) >= 0) {
                ncUnitPlantCd.setDoubleValue(ov.optInt("refreshTime", 0) / 100.0);
            } else {
                ncUnitPlantCd.clear();
            }
            setUnitLong(ncUnitPlantHp, ov, "maxHealth", 1L);
            setUnitDouble(ncUnitPlantDmg, ov, "damageMult", 0.01);
            setUnitDouble(ncUnitPlantRate, ov, "fireRateMult", 0.01);
            setUnitDouble(ncUnitAttackInterval, ov, "attackIntervalSec", 0.0);

            setUnitDouble(ncUnitRateScale, ov, "fireRateScalePerShot", 0.99);
            setUnitDouble(ncUnitRateAdd, ov, "fireRateAddPerShot", 0.0);
            setUnitDouble(ncUnitMaxRate, ov, "maxFireRateMult", 0.99);
            setUnitDouble(ncUnitDmgScale, ov, "damageScalePerShot", 0.99);
            setUnitDouble(ncUnitDmgAdd, ov, "damageAddPerShot", 0.0);
            setUnitDouble(ncUnitMaxDmg, ov, "maxDamageMult", 0.99);
            int gTrig = (ov != null) ? ov.optInt("growthTriggerMode", -1) : -1;
            spUnitGrowthTrigger.setSelection(gTrig >= 0 && gTrig <= 3 ? (gTrig + 1) : 0);
            int gForm = (ov != null) ? ov.optInt("growthFormulaMode", -1) : -1;
            spUnitGrowthFormula.setSelection(gForm >= 0 && gForm <= 2 ? (gForm + 1) : 0);
            setUnitDouble(ncUnitRateBasePct, ov, "fireRateBasePctPerStack", 0.0);
            setUnitDouble(ncUnitDmgBasePct, ov, "damageBasePctPerStack", 0.0);
            setUnitDouble(ncUnitRateRefVal, ov, "fireRateRefValue", 0.01);
            setUnitDouble(ncUnitRateRefPct, ov, "fireRateRefPctPerStack", 0.0);
            setUnitDouble(ncUnitDmgRefVal, ov, "damageRefValue", 0.01);
            setUnitDouble(ncUnitDmgRefPct, ov, "damageRefPctPerStack", 0.0);
            setUnitDouble(ncUnitGrowthCd, ov, "growthCooldownSec", 0.0);
            setUnitInt(ncUnitShotsPerStack, ov, "shotsPerStack", 1);

            setUnitInt(ncUnitMultishot, ov, "multishotCount", 1);
            setUnitInt(ncUnitPierce, ov, "pierceCount", 0);
            setUnitInt(ncUnitCritChance, ov, "critChancePct", 0);
            setUnitDouble(ncUnitCritMult, ov, "critDamageMult", 1.0);
            setUnitInt(ncUnitSplashRad, ov, "splashRadius", 0);
            setUnitInt(ncUnitSplashPct, ov, "splashDamagePct", 0);
            int bonus = (ov != null) ? ov.optInt("bonusEffect", -1) : -1;
            spUnitBonusEffect.setSelection(bonus >= 0 && bonus <= 5 ? (bonus + 1) : 0);
            setUnitLong(ncUnitRegen, ov, "regenPerSec", 0L);
            int exp = (ov != null) ? ov.optInt("explodeOnDeath", -1) : -1;
            spUnitExplode.setSelection(exp == 0 ? 1 : (exp == 1 ? 2 : 0));
        } finally {
            suppressEvents = false;
        }
        refreshUnitAlgoVisibility();
        updateUnitPreview();
    }

    private void saveCurrentPlantOverride(boolean showToast) {
        CustomConfigCatalog.PlantInfo info = CustomConfigCatalog.findPlant(selectedPlantId);
        if (info == null) return;
        try {
            String bucketKey = (plantActiveSlot == 1) ? "plantsSlot2" : "plants";
            JSONObject plants = config.optJSONObject(bucketKey);
            if (plants == null) {
                plants = new JSONObject();
                config.put(bucketKey, plants);
            }

            long cost = ncUnitPlantCost.isBlank() ? -1L : ncUnitPlantCost.getLongOr(-1L);
            int refreshTime = ncUnitPlantCd.isBlank() ? -1 : clampInt((int) Math.round(ncUnitPlantCd.getDoubleOr(0.0) * 100.0), 0, 3000000);
            long maxHp = ncUnitPlantHp.isBlank() ? -1L : ncUnitPlantHp.getLongOr(-1L);
            double dmgMult = ncUnitPlantDmg.isBlank() ? -1.0 : ncUnitPlantDmg.getDoubleOr(-1.0);
            double rateMult = ncUnitPlantRate.isBlank() ? -1.0 : ncUnitPlantRate.getDoubleOr(-1.0);
            double atkInterval;
            if (ncUnitAttackInterval.isBlank()) {
                atkInterval = -1.0;
            } else {
                double rawInt = ncUnitAttackInterval.getDoubleOr(0.0);
                atkInterval = (rawInt > 0.00001) ? Math.max(0.0001, Math.min(500.0, rawInt)) : 0.0;
            }

            double rateScale = ncUnitRateScale.isBlank() ? -1.0 : ncUnitRateScale.getDoubleOr(-1.0);
            double rateAdd = ncUnitRateAdd.isBlank() ? -1.0 : ncUnitRateAdd.getDoubleOr(-1.0);
            double maxRate = ncUnitMaxRate.isBlank() ? -1.0 : ncUnitMaxRate.getDoubleOr(-1.0);
            double dmgScale = ncUnitDmgScale.isBlank() ? -1.0 : ncUnitDmgScale.getDoubleOr(-1.0);
            double dmgAdd = ncUnitDmgAdd.isBlank() ? -1.0 : ncUnitDmgAdd.getDoubleOr(-1.0);
            double maxDmg = ncUnitMaxDmg.isBlank() ? -1.0 : ncUnitMaxDmg.getDoubleOr(-1.0);
            int gTrigSel = spUnitGrowthTrigger.getSelectedItemPosition();
            int growthTrigger = gTrigSel <= 0 ? -1 : (gTrigSel - 1);
            int gFormSel = spUnitGrowthFormula.getSelectedItemPosition();
            int growthFormula = gFormSel <= 0 ? -1 : (gFormSel - 1);
            double rateBasePct = ncUnitRateBasePct.isBlank() ? -1.0 : ncUnitRateBasePct.getDoubleOr(-1.0);
            double dmgBasePct = ncUnitDmgBasePct.isBlank() ? -1.0 : ncUnitDmgBasePct.getDoubleOr(-1.0);
            double rateRefVal = ncUnitRateRefVal.isBlank() ? -1.0 : ncUnitRateRefVal.getDoubleOr(-1.0);
            double rateRefPct = ncUnitRateRefPct.isBlank() ? -1.0 : ncUnitRateRefPct.getDoubleOr(-1.0);
            double dmgRefVal = ncUnitDmgRefVal.isBlank() ? -1.0 : ncUnitDmgRefVal.getDoubleOr(-1.0);
            double dmgRefPct = ncUnitDmgRefPct.isBlank() ? -1.0 : ncUnitDmgRefPct.getDoubleOr(-1.0);
            double growthCd = ncUnitGrowthCd.isBlank() ? -1.0 : ncUnitGrowthCd.getDoubleOr(-1.0);
            int shotsPerStack = ncUnitShotsPerStack.isBlank() ? 0 : ncUnitShotsPerStack.getIntOr(0);

            int multishot = ncUnitMultishot.isBlank() ? 0 : ncUnitMultishot.getIntOr(0);
            int pierce = ncUnitPierce.isBlank() ? -1 : ncUnitPierce.getIntOr(-1);
            int critPct = ncUnitCritChance.isBlank() ? -1 : ncUnitCritChance.getIntOr(-1);
            double critMult = ncUnitCritMult.isBlank() ? -1.0 : ncUnitCritMult.getDoubleOr(-1.0);
            int splashRad = ncUnitSplashRad.isBlank() ? -1 : ncUnitSplashRad.getIntOr(-1);
            int splashPct = ncUnitSplashPct.isBlank() ? -1 : ncUnitSplashPct.getIntOr(-1);
            int bonusSel = spUnitBonusEffect.getSelectedItemPosition();
            int bonusEffect = bonusSel <= 0 ? -1 : (bonusSel - 1);
            long regen = ncUnitRegen.isBlank() ? -1L : ncUnitRegen.getLongOr(-1L);
            int expSel = spUnitExplode.getSelectedItemPosition();
            int explode = expSel == 1 ? 0 : (expSel == 2 ? 1 : -1);
            int slotEnSel = (plantActiveSlot == 1 && spUnitSlot2State != null) ? spUnitSlot2State.getSelectedItemPosition() : 0;
            int slotEnabled = (plantActiveSlot == 1) ? (slotEnSel == 1 ? 0 : (slotEnSel == 2 ? 1 : -1)) : -1;

            boolean anySet = cost >= 0 || refreshTime >= 0 || maxHp > 0 || dmgMult > 0 || rateMult > 0
                    || atkInterval >= 0.0
                    || rateScale >= 1.0 || rateAdd >= 0.0 || maxRate >= 1.0
                    || dmgScale >= 1.0 || dmgAdd >= 0.0 || maxDmg >= 1.0
                    || growthTrigger >= 0 || growthFormula >= 0
                    || rateBasePct >= 0.0 || dmgBasePct >= 0.0
                    || rateRefVal >= 0.01 || rateRefPct >= 0.0
                    || dmgRefVal >= 0.01 || dmgRefPct >= 0.0
                    || growthCd >= 0.0 || shotsPerStack > 0
                    || multishot > 0 || pierce >= 0 || critPct >= 0 || critMult >= 1.5
                    || splashRad >= 0 || splashPct >= 0 || bonusEffect >= 0 || regen >= 0 || explode >= 0
                    || slotEnabled >= 0;

            String key = String.valueOf(info.id);
            if (!anySet) {
                plants.remove(key);
                if (showToast) {
                    Toast.makeText(context, info.name + (plantActiveSlot == 1 ? " 配置 2 为空，已恢复继承" : " 各项均为留空，已恢复继承全局"), Toast.LENGTH_SHORT).show();
                }
            } else {
                JSONObject ov = new JSONObject();
                ov.put("cost", cost);
                ov.put("refreshTime", refreshTime);
                ov.put("maxHealth", maxHp);
                ov.put("damageMult", dmgMult);
                ov.put("fireRateMult", rateMult);
                ov.put("attackIntervalSec", atkInterval);
                ov.put("fireRateScalePerShot", rateScale);
                ov.put("fireRateAddPerShot", rateAdd);
                ov.put("maxFireRateMult", maxRate);
                ov.put("damageScalePerShot", dmgScale);
                ov.put("damageAddPerShot", dmgAdd);
                ov.put("maxDamageMult", maxDmg);
                ov.put("growthTriggerMode", growthTrigger);
                ov.put("growthFormulaMode", growthFormula);
                ov.put("fireRateBasePctPerStack", rateBasePct);
                ov.put("damageBasePctPerStack", dmgBasePct);
                ov.put("fireRateRefValue", rateRefVal);
                ov.put("fireRateRefPctPerStack", rateRefPct);
                ov.put("damageRefValue", dmgRefVal);
                ov.put("damageRefPctPerStack", dmgRefPct);
                ov.put("growthCooldownSec", growthCd);
                ov.put("shotsPerStack", shotsPerStack);
                ov.put("multishotCount", multishot);
                ov.put("pierceCount", pierce);
                ov.put("critChancePct", critPct);
                ov.put("critDamageMult", critMult);
                ov.put("splashRadius", splashRad);
                ov.put("splashDamagePct", splashPct);
                ov.put("bonusEffect", bonusEffect);
                ov.put("regenPerSec", regen);
                ov.put("explodeOnDeath", explode);
                ov.put("slotEnabled", slotEnabled);
                plants.put(key, ov);
                if (showToast) {
                    Toast.makeText(context, "✓ 已保存「" + info.name + "」" + (plantActiveSlot == 1 ? "叠加配置 2" : "主配置 1"), Toast.LENGTH_SHORT).show();
                }
            }
            refreshPlantOverrideChips();
            refreshSlotSwitcherBadges();
        } catch (JSONException ignored) {}
    }

    private void clearCurrentPlantOverride() {
        String bucketKey = (plantActiveSlot == 1) ? "plantsSlot2" : "plants";
        JSONObject plants = config.optJSONObject(bucketKey);
        if (plants != null) {
            plants.remove(String.valueOf(selectedPlantId));
        }
        loadSelectedPlantToFields();
        refreshPlantOverrideChips();
        refreshSlotSwitcherBadges();
        CustomConfigCatalog.PlantInfo info = CustomConfigCatalog.findPlant(selectedPlantId);
        Toast.makeText(context, "已清除" + (info != null ? "「" + info.name + "」" : "当前植物")
                + (plantActiveSlot == 1 ? "配置 2" : "配置 1"), Toast.LENGTH_SHORT).show();
    }

    private void refreshPlantOverrideChips() {
        if (plantOverrideChipsBox == null) return;
        plantOverrideChipsBox.removeAllViews();
        JSONObject p1 = config.optJSONObject("plants");
        JSONObject p2 = config.optJSONObject("plantsSlot2");
        Set<Integer> ids = new java.util.TreeSet<>();
        if (p1 != null) {
            Iterator<String> it = p1.keys();
            while (it.hasNext()) {
                try { ids.add(Integer.parseInt(it.next())); } catch (NumberFormatException ignored) {}
            }
        }
        if (p2 != null) {
            Iterator<String> it = p2.keys();
            while (it.hasNext()) {
                try { ids.add(Integer.parseInt(it.next())); } catch (NumberFormatException ignored) {}
            }
        }
        int count = 0;
        for (int id : ids) {
            String k = String.valueOf(id);
            boolean has1 = p1 != null && p1.has(k);
            boolean has2 = p2 != null && p2.has(k);
            CustomConfigCatalog.PlantInfo info = CustomConfigCatalog.findPlant(id);
            String name = info != null ? info.name : ("#" + id);
            String badge = (has1 && has2) ? ("🔥 " + name + " ①+②")
                    : (has2 ? ("✨ " + name + " ②") : ("🌱 " + name + " ①"));
            int strokeColor = (has1 && has2) ? COLOR_AMBER : (has2 ? COLOR_PURPLE : COLOR_ACCENT);
            Button chip = makePillButton(badge, COLOR_CHIP_ACTIVE, COLOR_TEXT, 11.5f);
            chip.setBackground(makeRoundRect(COLOR_CHIP_ACTIVE, strokeColor, 14, 1f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, dp(2), dp(6), dp(2));
            final int targetId = id;
            chip.setOnClickListener(v -> {
                saveCurrentPlantOverride(false);
                selectedPlantId = targetId;
                etPlantSearch.setText("");
                refreshPlantSpinnerFilter("");
            });
            plantOverrideChipsBox.addView(chip, lp);
            count++;
        }
        tvPlantOverrideEmpty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        if (btnScopePerPlant != null) {
            btnScopePerPlant.setText(count > 0
                    ? ("🎯 单体精调 (已改 " + count + " 种)")
                    : "🎯 单体精调（49种独立配置）");
        }
    }

    private void refreshZombieSpinnerFilter(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        filteredZombies.clear();
        List<String> labels = new ArrayList<>();
        int restorePos = 0;
        for (CustomConfigCatalog.ZombieInfo z : CustomConfigCatalog.ZOMBIES) {
            if (q.isEmpty() || z.name.toLowerCase(Locale.ROOT).contains(q) || String.valueOf(z.id).equals(q)) {
                if (z.id == selectedZombieId) restorePos = filteredZombies.size();
                filteredZombies.add(z);
                labels.add(String.format(Locale.US, "#%02d  %s", z.id, z.name));
            }
        }
        if (filteredZombies.isEmpty()) {
            filteredZombies.add(CustomConfigCatalog.ZOMBIES[0]);
            labels.add("#00  普通僵尸 (无匹配)");
        }
        suppressEvents = true;
        try {
            spZombieUnit.setAdapter(makeDarkAdapter(labels));
            spZombieUnit.setSelection(restorePos);
            selectedZombieId = filteredZombies.get(restorePos).id;
        } finally {
            suppressEvents = false;
        }
        loadSelectedZombieToFields();
    }

    private void loadSelectedZombieToFields() {
        CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.findZombie(selectedZombieId);
        if (info == null) return;
        tvZombieRef.setText(String.format(Locale.US,
                "原版参考：本体生命 %d  |  防具：%s", info.baseBodyHp, info.armorNote));

        JSONObject zombies = config.optJSONObject("zombies");
        JSONObject ov = (zombies != null) ? zombies.optJSONObject(String.valueOf(info.id)) : null;
        suppressEvents = true;
        try {
            setUnitLong(ncUnitZombieBodyHp, ov, "bodyHealth", 1L);
            setUnitDouble(ncUnitZombieHpMult, ov, "hpMult", 0.01);
            setUnitDouble(ncUnitZombieSpeedMult, ov, "speedMult", 0.01);
            setUnitDouble(ncUnitZombieDmgMult, ov, "damageMult", 0.01);
        } finally {
            suppressEvents = false;
        }
    }

    private void saveCurrentZombieOverride(boolean showToast) {
        CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.findZombie(selectedZombieId);
        if (info == null) return;
        try {
            JSONObject zombies = config.optJSONObject("zombies");
            if (zombies == null) {
                zombies = new JSONObject();
                config.put("zombies", zombies);
            }
            long bodyHp = ncUnitZombieBodyHp.isBlank() ? -1L : ncUnitZombieBodyHp.getLongOr(-1L);
            double hpMult = ncUnitZombieHpMult.isBlank() ? -1.0 : ncUnitZombieHpMult.getDoubleOr(-1.0);
            double spdMult = ncUnitZombieSpeedMult.isBlank() ? -1.0 : ncUnitZombieSpeedMult.getDoubleOr(-1.0);
            double dmgMult = ncUnitZombieDmgMult.isBlank() ? -1.0 : ncUnitZombieDmgMult.getDoubleOr(-1.0);

            String key = String.valueOf(info.id);
            if (bodyHp <= 0 && hpMult <= 0 && spdMult <= 0 && dmgMult <= 0) {
                zombies.remove(key);
                if (showToast) {
                    Toast.makeText(context, info.name + " 已恢复继承全局", Toast.LENGTH_SHORT).show();
                }
            } else {
                JSONObject ov = new JSONObject();
                ov.put("bodyHealth", bodyHp);
                ov.put("hpMult", hpMult);
                ov.put("speedMult", spdMult);
                ov.put("damageMult", dmgMult);
                zombies.put(key, ov);
                if (showToast) {
                    Toast.makeText(context, "✓ 已保存「" + info.name + "」单体配置", Toast.LENGTH_SHORT).show();
                }
            }
            refreshZombieOverrideChips();
        } catch (JSONException ignored) {}
    }

    private void clearCurrentZombieOverride() {
        JSONObject zombies = config.optJSONObject("zombies");
        if (zombies != null) {
            zombies.remove(String.valueOf(selectedZombieId));
        }
        loadSelectedZombieToFields();
        refreshZombieOverrideChips();
        CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.findZombie(selectedZombieId);
        Toast.makeText(context, "已清除" + (info != null ? "「" + info.name + "」" : "当前僵尸") + "覆写", Toast.LENGTH_SHORT).show();
    }

    private void refreshZombieOverrideChips() {
        if (zombieOverrideChipsBox == null) return;
        zombieOverrideChipsBox.removeAllViews();
        JSONObject zombies = config.optJSONObject("zombies");
        int count = 0;
        if (zombies != null) {
            Iterator<String> it = zombies.keys();
            while (it.hasNext()) {
                String k = it.next();
                int id;
                try { id = Integer.parseInt(k); } catch (NumberFormatException e) { continue; }
                CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.findZombie(id);
                String name = info != null ? info.name : ("#" + id);
                Button chip = makePillButton("🧟 " + name, 0xFF33281A, COLOR_AMBER, 11.5f);
                chip.setBackground(makeRoundRect(0xFF33281A, COLOR_AMBER, 14, 1f));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, dp(2), dp(6), dp(2));
                final int targetId = id;
                chip.setOnClickListener(v -> {
                    saveCurrentZombieOverride(false);
                    selectedZombieId = targetId;
                    etZombieSearch.setText("");
                    refreshZombieSpinnerFilter("");
                });
                zombieOverrideChipsBox.addView(chip, lp);
                count++;
            }
        }
        tvZombieOverrideEmpty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
    }

    // ==================== REUSABLE MODERN CONTROLS ====================

    private final class NumberControl {
        final EditText input;
        final TextView magnitudeHint;
        final boolean isInteger;
        final boolean allowBlank;
        final double minVal;
        final double maxVal;
        final double step;
        final Runnable onChange;
        final List<Button> chips = new ArrayList<>();
        final List<String> chipRawVals = new ArrayList<>();

        NumberControl(EditText input, TextView magnitudeHint, boolean isInteger, boolean allowBlank,
                      double minVal, double maxVal, double step, Runnable onChange) {
            this.input = input;
            this.magnitudeHint = magnitudeHint;
            this.isInteger = isInteger;
            this.allowBlank = allowBlank;
            this.minVal = minVal;
            this.maxVal = maxVal;
            this.step = step;
            this.onChange = onChange;
        }

        boolean isBlank() {
            String s = input.getText().toString().trim();
            return s.isEmpty();
        }

        void clear() {
            input.setText("");
            refreshChipHighlight();
            refreshMagnitudeHint();
        }

        void setLongValue(long v) {
            long lo = Math.round(minVal);
            long hi = Math.round(maxVal);
            long clamped = clampLong(v, lo, hi);
            input.setText(Long.toString(clamped));
            refreshChipHighlight();
            refreshMagnitudeHint();
        }

        void setIntValue(int v) {
            setLongValue(v);
        }

        void setDoubleValue(double v) {
            if (Double.isNaN(v) || Double.isInfinite(v)) v = minVal;
            double clamped = Math.max(minVal, Math.min(maxVal, v));
            input.setText(formatNumber(clamped, isInteger));
            refreshChipHighlight();
            refreshMagnitudeHint();
        }

        long getLongOr(long fallback) {
            String s = input.getText().toString().trim();
            if (s.isEmpty()) return fallback;
            long lo = Math.round(minVal);
            long hi = Math.round(maxVal);
            if (isInteger && s.indexOf('.') < 0 && s.indexOf('e') < 0 && s.indexOf('E') < 0) {
                try {
                    return clampLong(Long.parseLong(s), lo, hi);
                } catch (NumberFormatException ignored) {
                    // Fall through to double parsing so huge numeric input clamps cleanly to hi
                }
            }
            try {
                double v = Double.parseDouble(s);
                if (Double.isNaN(v) || Double.isInfinite(v)) return fallback;
                double clamped = Math.max(minVal, Math.min(maxVal, v));
                return clampLong(Math.round(clamped), lo, hi);
            } catch (NumberFormatException e) {
                return fallback;
            }
        }

        int getIntOr(int fallback) {
            String s = input.getText().toString().trim();
            if (s.isEmpty()) return fallback;
            long v = getLongOr(fallback);
            if (v > Integer.MAX_VALUE) return Integer.MAX_VALUE;
            if (v < Integer.MIN_VALUE) return Integer.MIN_VALUE;
            return (int) v;
        }

        double getDoubleOr(double fallback) {
            String s = input.getText().toString().trim();
            if (s.isEmpty()) return fallback;
            try {
                double v = Double.parseDouble(s);
                if (Double.isNaN(v) || Double.isInfinite(v)) return fallback;
                return Math.max(minVal, Math.min(maxVal, v));
            } catch (NumberFormatException e) {
                return fallback;
            }
        }

        void stepBy(double delta) {
            if (Double.isNaN(delta) || Double.isInfinite(delta)) return;
            double cur = isBlank() ? Math.max(minVal, Math.min(maxVal, 1.0)) : getDoubleOr(minVal);
            if (Double.isNaN(cur) || Double.isInfinite(cur)) cur = minVal;
            double effDelta = delta;
            double absCur = Math.abs(cur);
            if (absCur >= Math.max(1000.0, Math.abs(step) * 20.0)) {
                double sign = delta < 0.0 ? -1.0 : 1.0;
                effDelta = sign * Math.max(Math.abs(delta), nicePow10Step(absCur));
            }
            double next = cur + effDelta;
            if (Double.isNaN(next) || Double.isInfinite(next)) {
                next = delta < 0.0 ? minVal : maxVal;
            }
            next = Math.max(minVal, Math.min(maxVal, next));
            if (isInteger) {
                next = Math.rint(next);
            } else if (Math.abs(next) < 1e12) {
                next = Math.round(next * 10000.0) / 10000.0;
            } else {
                next = Math.rint(next);
            }
            next = Math.max(minVal, Math.min(maxVal, next));
            input.setText(formatNumber(next, isInteger));
            refreshChipHighlight();
            refreshMagnitudeHint();
            if (onChange != null) onChange.run();
        }

        void refreshMagnitudeHint() {
            if (magnitudeHint == null) return;
            String s = input.getText().toString().trim();
            if (s.isEmpty()) {
                magnitudeHint.setVisibility(View.GONE);
                return;
            }
            try {
                double v = Double.parseDouble(s);
                if (Double.isFinite(v) && Math.abs(v) >= 10000.0) {
                    magnitudeHint.setText("≈ " + formatReadableCn(v));
                    magnitudeHint.setVisibility(View.VISIBLE);
                    return;
                }
            } catch (NumberFormatException ignored) {}
            magnitudeHint.setVisibility(View.GONE);
        }

        void refreshChipHighlight() {
            String cur = input.getText().toString().trim();
            Double curNum = null;
            if (!cur.isEmpty()) {
                try {
                    double parsed = Double.parseDouble(cur);
                    if (Double.isFinite(parsed)) curNum = parsed;
                } catch (NumberFormatException ignored) {}
            }
            for (int i = 0; i < chips.size(); i++) {
                String raw = chipRawVals.get(i);
                boolean matched;
                if (raw.isEmpty()) {
                    matched = cur.isEmpty();
                } else if (curNum != null) {
                    try {
                        double chipNum = Double.parseDouble(raw);
                        matched = Double.isFinite(chipNum)
                                && Math.abs(curNum - chipNum) <= Math.max(0.00005, Math.abs(chipNum) * 1e-6);
                    } catch (NumberFormatException e) {
                        matched = false;
                    }
                } else {
                    matched = false;
                }
                Button b = chips.get(i);
                b.setBackground(makeRoundRect(
                        matched ? COLOR_CHIP_ACTIVE : COLOR_CHIP_BG,
                        matched ? COLOR_ACCENT : COLOR_BORDER, 14, matched ? 1.1f : 0.7f));
                b.setTextColor(matched ? Color.WHITE : COLOR_SUBTEXT);
            }
        }
    }

    private NumberControl addNumberControl(LinearLayout parent, String title, String hint,
                                           boolean isInteger, boolean allowBlank,
                                           double minVal, double maxVal, double step, String unitSuffix,
                                           String[] chipLabels, String[] chipValues,
                                           Runnable onChange) {
        LinearLayout block = new LinearLayout(context);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(0, dp(5), 0, dp(7));

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout labelCol = new LinearLayout(context);
        labelCol.setOrientation(LinearLayout.VERTICAL);
        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(COLOR_TEXT);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        labelCol.addView(tvTitle);
        if (hint != null && !hint.isEmpty()) {
            TextView tvHint = new TextView(context);
            tvHint.setText(hint);
            tvHint.setTextColor(COLOR_MUTED);
            tvHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            labelCol.addView(tvHint);
        }
        topRow.addView(labelCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Stepper + Exact Input Group + Live Chinese Magnitude Badge
        LinearLayout rightCol = new LinearLayout(context);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setGravity(Gravity.END);

        LinearLayout stepper = new LinearLayout(context);
        stepper.setOrientation(LinearLayout.HORIZONTAL);
        stepper.setGravity(Gravity.CENTER_VERTICAL);

        Button btnMinus = makeStepButton("−");
        EditText et = new EditText(context);
        et.setTextColor(COLOR_TEXT);
        et.setHintTextColor(COLOR_MUTED);
        et.setHint(allowBlank ? "继承" : "0");
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, maxVal >= 100000000.0 ? 12.2f : 13.0f);
        et.setGravity(Gravity.CENTER);
        et.setSingleLine(true);
        int inputType = InputType.TYPE_CLASS_NUMBER;
        if (!isInteger) inputType |= InputType.TYPE_NUMBER_FLAG_DECIMAL;
        if (minVal < 0) inputType |= InputType.TYPE_NUMBER_FLAG_SIGNED;
        et.setInputType(inputType);
        int hPad = maxVal >= 100000000.0 ? dp(4) : dp(6);
        et.setPadding(hPad, dp(4), hPad, dp(4));
        et.setBackground(makeRoundRect(COLOR_INPUT_BG, COLOR_BORDER_HI, 8, 1f));

        Button btnPlus = makeStepButton("+");

        int etWidthDp = (maxVal >= 1000000.0) ? 122 : (maxVal >= 10000.0 ? 96 : 78);
        stepper.addView(btnMinus, new LinearLayout.LayoutParams(dp(30), dp(32)));
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(dp(etWidthDp), dp(32));
        etLp.setMargins(dp(4), 0, dp(4), 0);
        stepper.addView(et, etLp);
        stepper.addView(btnPlus, new LinearLayout.LayoutParams(dp(30), dp(32)));

        if (unitSuffix != null && !unitSuffix.isEmpty()) {
            TextView tvU = new TextView(context);
            tvU.setText(unitSuffix);
            tvU.setTextColor(COLOR_SUBTEXT);
            tvU.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            tvU.setPadding(dp(4), 0, 0, 0);
            stepper.addView(tvU);
        }

        rightCol.addView(stepper);

        TextView tvMagHint = new TextView(context);
        tvMagHint.setTextColor(0xFF80CBC4);
        tvMagHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        tvMagHint.setTypeface(null, Typeface.BOLD);
        tvMagHint.setGravity(Gravity.END);
        tvMagHint.setPadding(0, dp(2), dp(2), 0);
        tvMagHint.setVisibility(View.GONE);
        rightCol.addView(tvMagHint);

        topRow.addView(rightCol);
        block.addView(topRow);

        NumberControl nc = new NumberControl(et, tvMagHint, isInteger, allowBlank, minVal, maxVal, step, onChange);
        btnMinus.setOnClickListener(v -> nc.stepBy(-step));
        btnPlus.setOnClickListener(v -> nc.stepBy(step));
        et.addTextChangedListener(new SimpleTextWatcher(() -> {
            nc.refreshMagnitudeHint();
            if (suppressEvents) return;
            nc.refreshChipHighlight();
            if (onChange != null) onChange.run();
        }));

        if (chipLabels != null && chipValues != null && chipLabels.length > 0) {
            HorizontalScrollView hsv = new HorizontalScrollView(context);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout chipRow = new LinearLayout(context);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            chipRow.setPadding(0, dp(5), 0, 0);

            for (int i = 0; i < chipLabels.length; i++) {
                final String val = chipValues[i];
                Button chip = makePillButton(chipLabels[i], COLOR_CHIP_BG, COLOR_SUBTEXT, 11);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.setMargins(0, 0, dp(5), 0);
                chip.setOnClickListener(v -> {
                    et.setText(val);
                    nc.refreshChipHighlight();
                    nc.refreshMagnitudeHint();
                    if (onChange != null) onChange.run();
                });
                nc.chips.add(chip);
                nc.chipRawVals.add(val);
                chipRow.addView(chip, clp);
            }
            hsv.addView(chipRow);
            block.addView(hsv);
        }

        parent.addView(block);
        return nc;
    }

    // ==================== UI FACTORY HELPERS ====================

    private LinearLayout makePanel() {
        LinearLayout p = new LinearLayout(context);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(0, 0, 0, dp(8));
        return p;
    }

    private LinearLayout makeCard(String title, String subtitle, int accentColor) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.setBackground(makeRoundRect(COLOR_CARD, COLOR_BORDER, 13, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(lp);

        LinearLayout titleBar = new LinearLayout(context);
        titleBar.setOrientation(LinearLayout.HORIZONTAL);
        titleBar.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(context);
        dot.setBackground(makeRoundRect(accentColor, accentColor, 3, 0f));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(4), dp(15));
        dlp.setMargins(0, 0, dp(7), 0);
        titleBar.addView(dot, dlp);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextColor(accentColor);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        titleBar.addView(tvTitle);
        card.addView(titleBar);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView tvSub = new TextView(context);
            tvSub.setText(subtitle);
            tvSub.setTextColor(COLOR_MUTED);
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
            tvSub.setPadding(dp(11), dp(2), 0, dp(6));
            card.addView(tvSub);
        } else {
            View sp = new View(context);
            card.addView(sp, new LinearLayout.LayoutParams(1, dp(4)));
        }
        return card;
    }

    private Switch addSwitchRow(LinearLayout parent, String title, String subtitle) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextColor(COLOR_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f);
        tv.setTypeface(null, Typeface.BOLD);
        col.addView(tv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(context);
            sub.setText(subtitle);
            sub.setTextColor(COLOR_MUTED);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.6f);
            col.addView(sub);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(context);
        sw.setPadding(dp(8), 0, 0, 0);
        row.addView(sw);
        parent.addView(row);
        return sw;
    }

    private Spinner addSpinnerRow(LinearLayout parent, String label, String[] items) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextColor(COLOR_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, dp(5), 0, dp(4));
        parent.addView(tv);

        Spinner sp = makeStyledSpinner();
        List<String> list = new ArrayList<>();
        for (String s : items) list.add(s);
        sp.setAdapter(makeDarkAdapter(list));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        lp.setMargins(0, 0, 0, dp(4));
        parent.addView(sp, lp);
        return sp;
    }

    private Spinner makeStyledSpinner() {
        Spinner sp = new Spinner(context, Spinner.MODE_DIALOG);
        sp.setBackground(makeRoundRect(COLOR_INPUT_BG, COLOR_BORDER_HI, 9, 1f));
        sp.setPadding(dp(10), dp(4), dp(10), dp(4));
        return sp;
    }

    private ArrayAdapter<String> makeDarkAdapter(List<String> items) {
        return new ArrayAdapter<String>(context, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(COLOR_TEXT);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                tv.setPadding(dp(4), dp(4), dp(4), dp(4));
                return tv;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(position, convertView, parent);
                tv.setTextColor(0xFF1B2E22);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                tv.setPadding(dp(16), dp(12), dp(16), dp(12));
                return tv;
            }
        };
    }

    private EditText makeSearchInput(String hint) {
        EditText et = new EditText(context);
        et.setHint(hint);
        et.setTextColor(COLOR_TEXT);
        et.setHintTextColor(COLOR_MUTED);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        et.setSingleLine(true);
        et.setPadding(dp(10), dp(8), dp(10), dp(8));
        et.setBackground(makeRoundRect(COLOR_INPUT_BG, COLOR_BORDER, 9, 1f));
        return et;
    }

    private TextView makePreviewBanner() {
        TextView tv = new TextView(context);
        tv.setTextColor(0xFFFFECB3);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        tv.setLineSpacing(dp(3), 1f);
        tv.setPadding(dp(10), dp(8), dp(10), dp(8));
        tv.setBackground(makeRoundRect(COLOR_CARD_HERO, COLOR_AMBER, 10, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(2));
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeNoteText(String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(COLOR_SUBTEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        tv.setPadding(dp(2), dp(3), dp(2), dp(4));
        return tv;
    }

    private Button makeStepButton(String label) {
        Button b = new Button(context);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(COLOR_TEXT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(null, Typeface.BOLD);
        b.setPadding(0, 0, 0, 0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setBackground(makeRoundRect(COLOR_CHIP_BG, COLOR_BORDER, 8, 1f));
        return b;
    }

    private Button makePillButton(String text, int bgColor, int textColor, float textSp) {
        Button b = new Button(context);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        b.setPadding(dp(10), dp(4), dp(10), dp(4));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setBackground(makeRoundRect(bgColor, COLOR_BORDER, 14, bgColor == Color.TRANSPARENT ? 0f : 0.8f));
        return b;
    }

    private Button makeActionButton(String text, int bgColor, int textColor) {
        Button b = new Button(context);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(textColor);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setBackground(makeRoundRect(bgColor, COLOR_BORDER, 10, 1f));
        return b;
    }

    private LinearLayout makeRow(int topDp, int bottomDp) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(topDp), 0, dp(bottomDp));
        return row;
    }

    private void addLiveToolBtn(LinearLayout row, String label, int bgColor, int textColor, Runnable action) {
        Button b = makeActionButton(label, bgColor, textColor);
        b.setTypeface(null, Typeface.BOLD);
        b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        if (row.getChildCount() > 0) lp.setMargins(dp(8), 0, 0, 0);
        row.addView(b, lp);
    }

    private void setUnitInt(NumberControl nc, JSONObject ov, String key, int minValid) {
        if (ov != null && ov.has(key)) {
            int val = ov.optInt(key, -1);
            if (val >= minValid) {
                nc.setIntValue(val);
                return;
            }
        }
        nc.clear();
    }

    private void setUnitLong(NumberControl nc, JSONObject ov, String key, long minValid) {
        if (ov != null && ov.has(key)) {
            long val = ov.optLong(key, -1L);
            if (val >= minValid) {
                nc.setLongValue(val);
                return;
            }
        }
        nc.clear();
    }

    private void setUnitDouble(NumberControl nc, JSONObject ov, String key, double minValid) {
        if (ov != null && ov.has(key)) {
            double val = ov.optDouble(key, -1.0);
            if (Double.isFinite(val) && val >= minValid) {
                nc.setDoubleValue(val);
                return;
            }
        }
        nc.clear();
    }

    private static String trimDecimalZeros(String s) {
        if (s.indexOf('.') >= 0) {
            int end = s.length();
            while (end > 0 && s.charAt(end - 1) == '0') end--;
            if (end > 0 && s.charAt(end - 1) == '.') end--;
            s = s.substring(0, end);
        }
        return "-0".equals(s) ? "0" : s;
    }

    private static String formatNumber(double v, boolean isInteger) {
        if (!Double.isFinite(v)) return "0";
        if (isInteger) return Long.toString(Math.round(v));
        double abs = Math.abs(v);
        if (abs < 1e-9) return "0";
        if (abs >= 1e7) {
            if (Math.abs(v - Math.rint(v)) < 1e-4) {
                return String.format(Locale.US, "%.0f", v);
            }
            return trimDecimalZeros(String.format(Locale.US, "%.2f", v));
        }
        if (abs < 0.1) {
            return trimDecimalZeros(String.format(Locale.US, "%.4f", v));
        }
        if (Math.abs(v - Math.rint(v)) < 0.0005) {
            if (abs >= 1000.0) {
                return String.format(Locale.US, "%.0f", v);
            }
            return String.format(Locale.US, "%.1f", v);
        }
        return trimDecimalZeros(String.format(Locale.US, "%.4f", v));
    }

    private static String formatReadableCn(double v) {
        if (!Double.isFinite(v)) return "0";
        String sign = v < 0.0 ? "-" : "";
        double abs = Math.abs(v);
        if (abs >= 1e12) {
            return sign + trimDecimalZeros(String.format(Locale.US, "%.2f", abs / 1e12)) + "万亿";
        }
        if (abs >= 1e8) {
            return sign + trimDecimalZeros(String.format(Locale.US, "%.2f", abs / 1e8)) + "亿";
        }
        if (abs >= 1e4) {
            return sign + trimDecimalZeros(String.format(Locale.US, "%.2f", abs / 1e4)) + "万";
        }
        if (Math.abs(abs - Math.rint(abs)) < 0.005) {
            return sign + Long.toString(Math.round(abs));
        }
        return sign + trimDecimalZeros(String.format(Locale.US, "%.2f", abs));
    }

    private static double nicePow10Step(double cur) {
        double a = Math.abs(cur);
        if (!Double.isFinite(a) || a < 10.0) return 1.0;
        double exp = Math.floor(Math.log10(a / 10.0));
        return Math.pow(10.0, exp);
    }

    private GradientDrawable makeRoundRect(int fillColor, int strokeColor, int radiusDp, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0f && strokeColor != Color.TRANSPARENT) {
            d.setStroke(Math.max(1, (int) (strokeDp * context.getResources().getDisplayMetrics().density)), strokeColor);
        }
        return d;
    }

    private int dp(int v) {
        return Math.round(v * context.getResources().getDisplayMetrics().density);
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static int findTargetFpsIndex(int targetFps) {
        int[] vals = CustomConfigCatalog.TARGET_FPS_VALUES;
        for (int i = 0; i < vals.length; i++) {
            if (vals[i] == targetFps) return i;
        }
        if (targetFps <= 0) return vals.length - 1;
        int bestIdx = 2; // 120 FPS default
        int bestDiff = Integer.MAX_VALUE;
        for (int i = 0; i < vals.length; i++) {
            if (vals[i] <= 0) continue;
            int d = Math.abs(vals[i] - targetFps);
            if (d < bestDiff) {
                bestDiff = d;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    private String detectDisplayRefreshSummary() {
        try {
            android.view.Display display = null;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                display = context.getDisplay();
            }
            if (display == null) {
                android.view.WindowManager wm = (android.view.WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
                if (wm != null) display = wm.getDefaultDisplay();
            }
            if (display == null) return "";
            float curHz = display.getRefreshRate();
            float maxHz = curHz;
            android.view.Display.Mode curMode = display.getMode();
            android.view.Display.Mode[] modes = display.getSupportedModes();
            if (curMode != null && modes != null) {
                int cw = curMode.getPhysicalWidth();
                int ch = curMode.getPhysicalHeight();
                for (android.view.Display.Mode m : modes) {
                    if (m.getPhysicalWidth() == cw && m.getPhysicalHeight() == ch && m.getRefreshRate() > maxHz) {
                        maxHz = m.getRefreshRate();
                    }
                }
            }
            return String.format(java.util.Locale.US,
                    "屏幕检测：当前 %.0f Hz / 最高支持 %.0f Hz（已启用安卓高刷自动请求 + GL 顶点合批加速）",
                    curHz, maxHz);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static long clampLong(long v, long lo, long hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static final class SimpleTextWatcher implements TextWatcher {
        private final Runnable callback;
        SimpleTextWatcher(Runnable callback) { this.callback = callback; }
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        @Override public void afterTextChanged(Editable s) { callback.run(); }
    }
}
