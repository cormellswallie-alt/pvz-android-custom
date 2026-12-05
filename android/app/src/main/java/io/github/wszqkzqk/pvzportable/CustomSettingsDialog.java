/*
 * In-game and pre-launch Custom Gameplay & Unit Stats Settings Dialog.
 * Uses pure Android framework widgets so it renders reliably in both SDLActivity and AppCompatActivity.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

public final class CustomSettingsDialog {
    private static final int COLOR_BG = 0xF5142419;
    private static final int COLOR_CARD = 0xFF1D3324;
    private static final int COLOR_CARD_BORDER = 0xFF2F543B;
    private static final int COLOR_ACCENT = 0xFF4CAF50;
    private static final int COLOR_ACCENT_DARK = 0xFF2E7D32;
    private static final int COLOR_WARN = 0xFFFFB74D;
    private static final int COLOR_DANGER = 0xFFC62828;
    private static final int COLOR_TEXT = 0xFFF1F8E9;
    private static final int COLOR_SUBTEXT = 0xFFA5D6A7;
    private static final int COLOR_INPUT_BG = 0xFF102015;

    private final Context context;
    private final boolean isInGame;
    private final Runnable onDismissCallback;

    private Dialog dialog;
    private JSONObject config;
    private int currentTab = 0;

    private final Button[] tabButtons = new Button[4];
    private final LinearLayout[] tabPanels = new LinearLayout[4];

    // Tab 0 controls
    private Switch swEnabled;
    private Spinner spMode;
    private TextView tvModeDesc;
    private EditText etInitialSun;
    private SeekBar sbGameSpeed;
    private TextView tvGameSpeed;
    private Switch swAutoCollect;
    private Switch swNoCooldown;
    private Switch swStretchFullscreen;
    private SeekBar sbCooldownMult;
    private TextView tvCooldownMult;
    private SeekBar sbSunDropMult;
    private TextView tvSunDropMult;
    private SeekBar sbSunValuePct;
    private TextView tvSunValuePct;
    private Spinner spSeedSlots;
    private SeekBar sbWaveDensity;
    private TextView tvWaveDensity;
    private SeekBar sbWaveCount;
    private TextView tvWaveCount;

    // Tab 1 (Plants) controls
    private SeekBar sbPlantCost;
    private TextView tvPlantCost;
    private SeekBar sbPlantHp;
    private TextView tvPlantHp;
    private SeekBar sbPlantDmg;
    private TextView tvPlantDmg;
    private SeekBar sbPlantRate;
    private TextView tvPlantRate;
    private Spinner spPlantUnit;
    private TextView tvPlantRef;
    private EditText etPlantCost;
    private EditText etPlantCooldown;
    private EditText etPlantHp;
    private EditText etPlantDmgMult;
    private EditText etPlantRateMult;
    private TextView tvPlantOverrideSummary;

    // Tab 2 (Zombies) controls
    private SeekBar sbZombieHp;
    private TextView tvZombieHp;
    private SeekBar sbZombieSpeed;
    private TextView tvZombieSpeed;
    private SeekBar sbZombieDmg;
    private TextView tvZombieDmg;
    private Spinner spZombieUnit;
    private TextView tvZombieRef;
    private EditText etZombieBodyHp;
    private EditText etZombieHpMult;
    private EditText etZombieSpeedMult;
    private EditText etZombieDmgMult;
    private TextView tvZombieOverrideSummary;

    // Tab 3 (Presets & Summary)
    private TextView tvConfigSummary;

    private boolean suppressListeners = false;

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
        dialog = new Dialog(context, android.R.style.Theme_Black_NoTitleBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(makeRoundedBg(COLOR_BG, COLOR_CARD_BORDER, dp(14), dp(1)));
        root.setPadding(dp(12), dp(10), dp(12), dp(10));

        // Header
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(context);
        title.setText("⚙ PvZ 自定义玩法与数值设置");
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(title, titleLp);

        swEnabled = new Switch(context);
        swEnabled.setText("启用自定义 ");
        swEnabled.setTextColor(COLOR_WARN);
        swEnabled.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        swEnabled.setOnCheckedChangeListener((b, checked) -> {
            if (!suppressListeners) putSafe("enabled", checked);
        });
        header.addView(swEnabled);
        root.addView(header);

        // Tabs bar
        LinearLayout tabBar = new LinearLayout(context);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tabBarLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tabBarLp.topMargin = dp(8);
        tabBarLp.bottomMargin = dp(8);
        String[] tabTitles = {"🎮 玩法与关卡", "🌱 植物数值", "🧟 僵尸数值", "⚡ 预设与工具"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            Button btn = new Button(context);
            btn.setText(tabTitles[i]);
            btn.setAllCaps(false);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            btn.setPadding(dp(4), dp(6), dp(4), dp(6));
            btn.setMinHeight(0);
            btn.setMinimumHeight(dp(34));
            btn.setOnClickListener(v -> selectTab(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            tabBar.addView(btn, lp);
            tabButtons[i] = btn;
        }
        root.addView(tabBar, tabBarLp);

        // Scrollable body holding 4 panels
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        LinearLayout bodyHost = new LinearLayout(context);
        bodyHost.setOrientation(LinearLayout.VERTICAL);

        tabPanels[0] = buildLevelTab();
        tabPanels[1] = buildPlantTab();
        tabPanels[2] = buildZombieTab();
        tabPanels[3] = buildPresetTab();
        for (LinearLayout panel : tabPanels) {
            bodyHost.addView(panel, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        scroll.addView(bodyHost);
        root.addView(scroll, scrollLp);

        // Footer bar
        LinearLayout footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(8);

        Button btnReset = makeActionButton("恢复原版默认", COLOR_DANGER);
        btnReset.setOnClickListener(v -> {
            config = CustomConfigBridge.createDefaultConfig();
            putSafe("enabled", false);
            bindConfigToViews();
            Toast.makeText(context, "已恢复原版默认（点击保存生效）", Toast.LENGTH_SHORT).show();
        });

        Button btnCancel = makeActionButton("取消", 0xFF455A64);
        btnCancel.setOnClickListener(v -> dialog.dismiss());

        Button btnSave = makeActionButton("保存并生效", COLOR_ACCENT_DARK);
        btnSave.setOnClickListener(v -> {
            collectPendingInputs();
            boolean ok = CustomConfigBridge.saveAndApply(context, config, isInGame);
            String msg = ok
                    ? (isInGame ? "配置已保存并热更新生效！（初始阳光/卡槽/波次将在下一关生效）" : "配置已保存，启动游戏后自动生效！")
                    : "配置已写入磁盘";
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show();
            dialog.dismiss();
        });

        LinearLayout.LayoutParams fLp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        fLp1.setMargins(0, 0, dp(4), 0);
        LinearLayout.LayoutParams fLp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f);
        fLp2.setMargins(dp(4), 0, dp(4), 0);
        LinearLayout.LayoutParams fLp3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f);
        fLp3.setMargins(dp(4), 0, 0, 0);
        footer.addView(btnReset, fLp1);
        footer.addView(btnCancel, fLp2);
        footer.addView(btnSave, fLp3);
        root.addView(footer, footerLp);

        dialog.setContentView(root);
        dialog.setOnDismissListener(d -> {
            if (onDismissCallback != null) onDismissCallback.run();
        });

        Window w = dialog.getWindow();
        if (w != null) {
            DisplayMetrics dm = context.getResources().getDisplayMetrics();
            int width = (int) (dm.widthPixels * 0.92f);
            int height = (int) (dm.heightPixels * 0.90f);
            w.setLayout(width, height);
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        bindConfigToViews();
        selectTab(0);
        dialog.show();
    }

    private LinearLayout buildLevelTab() {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);

        // Card 1: Gameplay Mode
        LinearLayout modeCard = makeCard("玩法类型");
        spMode = makeSpinner(CustomConfigCatalog.GAMEPLAY_MODE_NAMES);
        spMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                tvModeDesc.setText(CustomConfigCatalog.GAMEPLAY_MODE_DESCS[pos]);
                if (!suppressListeners) putSafe("gameplayMode", pos);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        modeCard.addView(spMode);
        tvModeDesc = makeSubText("");
        tvModeDesc.setPadding(0, dp(4), 0, 0);
        modeCard.addView(tvModeDesc);
        panel.addView(modeCard);

        // Card 2: Real-time rhythm & QoL
        LinearLayout rhythmCard = makeCard("节奏与便捷开关（局内保存即刻生效）");
        tvGameSpeed = makeLabel("");
        sbGameSpeed = makeSeekBar(14, p -> {
            double val = 0.5 + p * 0.25;
            tvGameSpeed.setText(String.format(Locale.US, "游戏倍速：%.2fx", val));
            if (!suppressListeners) putSafe("gameSpeed", val);
        });
        rhythmCard.addView(tvGameSpeed);
        rhythmCard.addView(sbGameSpeed);

        swStretchFullscreen = makeSwitch("全屏铺满显示（去除手机左右黑边）", checked -> {
            if (!suppressListeners) putSafe("stretchFullscreen", checked);
        });
        swAutoCollect = makeSwitch("自动收集阳光与金币", checked -> {
            if (!suppressListeners) putSafe("autoCollectSun", checked);
        });
        swNoCooldown = makeSwitch("植物无冷却（立即刷新）", checked -> {
            if (!suppressListeners) putSafe("noCooldown", checked);
        });
        rhythmCard.addView(swStretchFullscreen);
        rhythmCard.addView(swAutoCollect);
        rhythmCard.addView(swNoCooldown);

        tvCooldownMult = makeLabel("");
        sbCooldownMult = makeSeekBar(29, p -> {
            double val = 0.1 + p * 0.1;
            tvCooldownMult.setText(String.format(Locale.US, "冷却时间倍率：%.1fx（越小越快）", val));
            if (!suppressListeners) putSafe("cooldownMult", val);
        });
        rhythmCard.addView(tvCooldownMult);
        rhythmCard.addView(sbCooldownMult);

        tvSunValuePct = makeLabel("");
        sbSunValuePct = makeSeekBar(14, p -> {
            int pct = 50 + p * 25;
            tvSunValuePct.setText(String.format(Locale.US, "单个阳光收益：%d%%（普通阳光=%d）", pct, Math.round(25 * pct / 100.0)));
            if (!suppressListeners) putSafe("sunValuePercent", pct);
        });
        rhythmCard.addView(tvSunValuePct);
        rhythmCard.addView(sbSunValuePct);

        tvSunDropMult = makeLabel("");
        sbSunDropMult = makeSeekBar(28, p -> {
            double val = 0.2 + p * 0.1;
            tvSunDropMult.setText(String.format(Locale.US, "天降阳光间隔倍率：%.1fx（越小掉得越快）", val));
            if (!suppressListeners) putSafe("sunDropIntervalMult", val);
        });
        rhythmCard.addView(tvSunDropMult);
        rhythmCard.addView(sbSunDropMult);
        panel.addView(rhythmCard);

        // Card 3: Level start parameters
        LinearLayout levelCard = makeCard("关卡开局与波次参数（新开/重开关卡生效）");
        levelCard.addView(makeLabel("初始阳光（留空或填 -1 使用原版默认，范围 0~9990）："));
        etInitialSun = makeNumberInput("原版默认 (-1)", true);
        levelCard.addView(etInitialSun);

        LinearLayout sunPresets = new LinearLayout(context);
        sunPresets.setOrientation(LinearLayout.HORIZONTAL);
        int[] quickSuns = {-1, 150, 500, 2000, 9990};
        String[] quickLabels = {"原版", "150", "500", "2000", "9990"};
        for (int i = 0; i < quickSuns.length; i++) {
            final int val = quickSuns[i];
            Button b = makeSmallChip(quickLabels[i]);
            b.setOnClickListener(v -> {
                etInitialSun.setText(val < 0 ? "" : String.valueOf(val));
                putSafe("initialSun", val);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(2), dp(4), dp(2), dp(6));
            sunPresets.addView(b, lp);
        }
        levelCard.addView(sunPresets);

        levelCard.addView(makeLabel("卡槽数量覆盖："));
        String[] slotItems = {"跟随原版存档", "6 卡槽", "7 卡槽", "8 卡槽", "9 卡槽", "10 卡槽"};
        spSeedSlots = makeSpinner(slotItems);
        spSeedSlots.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (!suppressListeners) putSafe("seedSlotsOverride", pos == 0 ? 0 : (pos + 5));
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        levelCard.addView(spSeedSlots);

        tvWaveDensity = makeLabel("");
        sbWaveDensity = makeSeekBar(37, p -> {
            double val = 0.3 + p * 0.1;
            tvWaveDensity.setText(String.format(Locale.US, "刷怪密度倍率：%.1fx", val));
            if (!suppressListeners) putSafe("waveDensityMult", val);
        });
        levelCard.addView(tvWaveDensity);
        levelCard.addView(sbWaveDensity);

        tvWaveCount = makeLabel("");
        sbWaveCount = makeSeekBar(15, p -> {
            double val = 0.5 + p * 0.1;
            tvWaveCount.setText(String.format(Locale.US, "关卡总波数倍率：%.1fx", val));
            if (!suppressListeners) putSafe("waveCountMult", val);
        });
        levelCard.addView(tvWaveCount);
        levelCard.addView(sbWaveCount);
        panel.addView(levelCard);

        return panel;
    }

    private LinearLayout buildPlantTab() {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);

        LinearLayout globalCard = makeCard("全局植物数值倍率");
        tvPlantCost = makeLabel("");
        sbPlantCost = makeSeekBar(30, p -> {
            double val = p * 0.1;
            tvPlantCost.setText(String.format(Locale.US, "全局阳光花费倍率：%.1fx", val));
            if (!suppressListeners) putSafe("plantCostMult", val);
        });
        globalCard.addView(tvPlantCost);
        globalCard.addView(sbPlantCost);

        tvPlantHp = makeLabel("");
        sbPlantHp = makeSeekBar(49, p -> {
            double val = 0.2 + p * 0.2;
            tvPlantHp.setText(String.format(Locale.US, "全局植物生命倍率：%.1fx（新种植生效）", val));
            if (!suppressListeners) putSafe("plantHpMult", val);
        });
        globalCard.addView(tvPlantHp);
        globalCard.addView(sbPlantHp);

        tvPlantDmg = makeLabel("");
        sbPlantDmg = makeSeekBar(49, p -> {
            double val = 0.2 + p * 0.2;
            tvPlantDmg.setText(String.format(Locale.US, "全局植物攻击伤害倍率：%.1fx（实时生效）", val));
            if (!suppressListeners) putSafe("plantDamageMult", val);
        });
        globalCard.addView(tvPlantDmg);
        globalCard.addView(sbPlantDmg);

        tvPlantRate = makeLabel("");
        sbPlantRate = makeSeekBar(24, p -> {
            double val = 0.2 + p * 0.2;
            tvPlantRate.setText(String.format(Locale.US, "全局植物射速倍率：%.1fx（实时生效，越大越快）", val));
            if (!suppressListeners) putSafe("plantFireRateMult", val);
        });
        globalCard.addView(tvPlantRate);
        globalCard.addView(sbPlantRate);
        panel.addView(globalCard);

        // Per-plant override card
        LinearLayout unitCard = makeCard("单个植物独立数值覆盖（优先级高于全局倍率）");
        spPlantUnit = makeSpinner(buildPlantSpinnerItems());
        spPlantUnit.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                loadSelectedPlantFields(pos);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        unitCard.addView(spPlantUnit);

        tvPlantRef = makeSubText("");
        tvPlantRef.setPadding(0, dp(4), 0, dp(6));
        unitCard.addView(tvPlantRef);

        etPlantCost = addLabeledField(unitCard, "阳光花费（留空跟随全局）", false);
        etPlantCooldown = addLabeledField(unitCard, "冷却时间 / 秒（如 5.0，留空跟随全局）", true);
        etPlantHp = addLabeledField(unitCard, "最大生命值（如 600，留空跟随全局）", false);
        etPlantDmgMult = addLabeledField(unitCard, "攻击伤害倍率（如 2.5，留空跟随全局）", true);
        etPlantRateMult = addLabeledField(unitCard, "攻速倍率（如 2.0，留空跟随全局）", true);

        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnApplyPlant = makeActionButton("应用该植物修改", COLOR_ACCENT_DARK);
        btnApplyPlant.setOnClickListener(v -> {
            applyCurrentPlantOverride();
            refreshPlantSpinnerLabels();
            updateOverrideSummaries();
            Toast.makeText(context, "已记录该植物数值覆盖（点底部“保存并生效”写入游戏）", Toast.LENGTH_SHORT).show();
        });
        Button btnClearPlant = makeActionButton("清除该植物覆盖", 0xFF546E7A);
        btnClearPlant.setOnClickListener(v -> {
            int idx = spPlantUnit.getSelectedItemPosition();
            JSONObject plants = config.optJSONObject("plants");
            if (plants != null) plants.remove(String.valueOf(idx));
            loadSelectedPlantFields(idx);
            refreshPlantSpinnerLabels();
            updateOverrideSummaries();
            Toast.makeText(context, "已恢复该植物为全局默认", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMargins(0, dp(6), dp(4), 0);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.setMargins(dp(4), dp(6), 0, 0);
        btnRow.addView(btnApplyPlant, lp1);
        btnRow.addView(btnClearPlant, lp2);
        unitCard.addView(btnRow);

        tvPlantOverrideSummary = makeSubText("");
        tvPlantOverrideSummary.setPadding(0, dp(8), 0, 0);
        unitCard.addView(tvPlantOverrideSummary);
        panel.addView(unitCard);

        return panel;
    }

    private LinearLayout buildZombieTab() {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);

        LinearLayout globalCard = makeCard("全局僵尸数值倍率");
        tvZombieHp = makeLabel("");
        sbZombieHp = makeSeekBar(49, p -> {
            double val = 0.2 + p * 0.2;
            tvZombieHp.setText(String.format(Locale.US, "全局僵尸生命/防具倍率：%.1fx（新出场生效）", val));
            if (!suppressListeners) putSafe("zombieHpMult", val);
        });
        globalCard.addView(tvZombieHp);
        globalCard.addView(sbZombieHp);

        tvZombieSpeed = makeLabel("");
        sbZombieSpeed = makeSeekBar(19, p -> {
            double val = 0.2 + p * 0.2;
            tvZombieSpeed.setText(String.format(Locale.US, "全局僵尸移速倍率：%.1fx（新出场生效）", val));
            if (!suppressListeners) putSafe("zombieSpeedMult", val);
        });
        globalCard.addView(tvZombieSpeed);
        globalCard.addView(sbZombieSpeed);

        tvZombieDmg = makeLabel("");
        sbZombieDmg = makeSeekBar(49, p -> {
            double val = 0.2 + p * 0.2;
            tvZombieDmg.setText(String.format(Locale.US, "全局僵尸啃咬伤害倍率：%.1fx（实时生效）", val));
            if (!suppressListeners) putSafe("zombieDamageMult", val);
        });
        globalCard.addView(tvZombieDmg);
        globalCard.addView(sbZombieDmg);
        panel.addView(globalCard);

        // Per-zombie override card
        LinearLayout unitCard = makeCard("单个僵尸独立数值覆盖（优先级高于全局倍率）");
        spZombieUnit = makeSpinner(buildZombieSpinnerItems());
        spZombieUnit.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                loadSelectedZombieFields(pos);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        unitCard.addView(spZombieUnit);

        tvZombieRef = makeSubText("");
        tvZombieRef.setPadding(0, dp(4), 0, dp(6));
        unitCard.addView(tvZombieRef);

        etZombieBodyHp = addLabeledField(unitCard, "本体生命值（如 500，留空跟随全局）", false);
        etZombieHpMult = addLabeledField(unitCard, "生命/防具倍率（如 2.0，留空跟随全局）", true);
        etZombieSpeedMult = addLabeledField(unitCard, "移动速度倍率（如 1.5，留空跟随全局）", true);
        etZombieDmgMult = addLabeledField(unitCard, "啃咬伤害倍率（如 3.0，留空跟随全局）", true);

        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnApplyZombie = makeActionButton("应用该僵尸修改", COLOR_ACCENT_DARK);
        btnApplyZombie.setOnClickListener(v -> {
            applyCurrentZombieOverride();
            refreshZombieSpinnerLabels();
            updateOverrideSummaries();
            Toast.makeText(context, "已记录该僵尸数值覆盖（点底部“保存并生效”写入游戏）", Toast.LENGTH_SHORT).show();
        });
        Button btnClearZombie = makeActionButton("清除该僵尸覆盖", 0xFF546E7A);
        btnClearZombie.setOnClickListener(v -> {
            int idx = spZombieUnit.getSelectedItemPosition();
            JSONObject zombies = config.optJSONObject("zombies");
            if (zombies != null) zombies.remove(String.valueOf(idx));
            loadSelectedZombieFields(idx);
            refreshZombieSpinnerLabels();
            updateOverrideSummaries();
            Toast.makeText(context, "已恢复该僵尸为全局默认", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMargins(0, dp(6), dp(4), 0);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.setMargins(dp(4), dp(6), 0, 0);
        btnRow.addView(btnApplyZombie, lp1);
        btnRow.addView(btnClearZombie, lp2);
        unitCard.addView(btnRow);

        tvZombieOverrideSummary = makeSubText("");
        tvZombieOverrideSummary.setPadding(0, dp(8), 0, 0);
        unitCard.addView(tvZombieOverrideSummary);
        panel.addView(unitCard);

        return panel;
    }

    private LinearLayout buildPresetTab() {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);

        LinearLayout presetCard = makeCard("一键玩法预设（套用后可去其他页微调，最后点保存生效）");
        String[] presetLabels = {
            "0. 纯净原版默认（关闭全部自定义）",
            "1. 休闲爽玩（500阳光 + 1.5x倍速 + 自动收集 + 半CD + 1.5x伤害）",
            "2. 随机盲盒狂欢（种植随机变身 + 自动收集 + 9卡槽）",
            "3. 狂暴极速 2x（双倍阳光 + 1.8x攻速 + 1.5x尸潮）",
            "4. 极限尸潮地狱（2x刷怪 + 1.5x波数 + 僵尸全面加强）"
        };
        for (int i = 0; i < presetLabels.length; i++) {
            final int pid = i;
            Button btn = makeActionButton(presetLabels[i], i == 0 ? 0xFF455A64 : COLOR_ACCENT_DARK);
            btn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            btn.setPadding(dp(12), dp(8), dp(12), dp(8));
            btn.setOnClickListener(v -> {
                config = CustomConfigCatalog.buildPreset(pid);
                bindConfigToViews();
                Toast.makeText(context, "已加载预设，点击底部“保存并生效”即可应用", Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(4);
            presetCard.addView(btn, lp);
        }
        panel.addView(presetCard);

        if (isInGame) {
            LinearLayout toolCard = makeCard("局内即时调试工具（立即作用于当前对局）");
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            Button bSun500 = makeActionButton("+500 阳光", 0xFFEF6C00);
            bSun500.setOnClickListener(v -> {
                CustomConfigBridge.tryAddSun(500);
                Toast.makeText(context, "已发送 +500 阳光", Toast.LENGTH_SHORT).show();
            });
            Button bSun2000 = makeActionButton("+2000 阳光", 0xFFE65100);
            bSun2000.setOnClickListener(v -> {
                CustomConfigBridge.tryAddSun(2000);
                Toast.makeText(context, "已发送 +2000 阳光", Toast.LENGTH_SHORT).show();
            });
            Button bRefresh = makeActionButton("刷新全卡槽冷却", 0xFF00838F);
            bRefresh.setOnClickListener(v -> {
                CustomConfigBridge.tryRefreshCooldowns();
                Toast.makeText(context, "已刷新全部卡槽冷却", Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), dp(4), dp(3), 0);
            row.addView(bSun500, lp);
            row.addView(bSun2000, lp);
            row.addView(bRefresh, lp);
            toolCard.addView(row);

            String activePackLabel = (context instanceof PvZPortableActivity)
                    ? ((PvZPortableActivity) context).getActivePackDisplayName()
                    : "当前资源包";
            Button bResMgr = makeActionButton("🔄 切换资源包 / 打开 V3.0 管理大厅（当前：" + activePackLabel + "）", 0xFF37474F);
            bResMgr.setOnClickListener(v -> {
                dialog.dismiss();
                if (context instanceof PvZPortableActivity) {
                    ((PvZPortableActivity) context).openPackSwitcherAndExitGame();
                } else {
                    Intent intent = new Intent(context, ResourceImportActivity.class);
                    intent.putExtra(ResourceImportActivity.EXTRA_FORCE_LOBBY, true);
                    context.startActivity(intent);
                }
            });
            LinearLayout.LayoutParams resLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            resLp.topMargin = dp(8);
            toolCard.addView(bResMgr, resLp);
            panel.addView(toolCard);
        }

        LinearLayout infoCard = makeCard("配置文件与当前摘要");
        tvConfigSummary = makeSubText("");
        infoCard.addView(tvConfigSummary);
        panel.addView(infoCard);

        return panel;
    }

    private void selectTab(int index) {
        currentTab = index;
        for (int i = 0; i < 4; i++) {
            tabPanels[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
            tabButtons[i].setBackground(makeRoundedBg(
                    i == index ? COLOR_ACCENT_DARK : 0xFF223629,
                    i == index ? COLOR_ACCENT : COLOR_CARD_BORDER,
                    dp(8), dp(1)));
            tabButtons[i].setTextColor(i == index ? Color.WHITE : COLOR_SUBTEXT);
        }
        if (index == 3) {
            updateConfigSummary();
        }
    }

    private void bindConfigToViews() {
        suppressListeners = true;
        try {
            swEnabled.setChecked(config.optBoolean("enabled", true));
            int mode = clamp(config.optInt("gameplayMode", 0), 0, CustomConfigCatalog.GAMEPLAY_MODE_NAMES.length - 1);
            spMode.setSelection(mode);
            tvModeDesc.setText(CustomConfigCatalog.GAMEPLAY_MODE_DESCS[mode]);

            int initSun = config.optInt("initialSun", -1);
            etInitialSun.setText(initSun < 0 ? "" : String.valueOf(initSun));

            setSeekByFloat(sbGameSpeed, config.optDouble("gameSpeed", 1.0), 0.5, 0.25);
            tvGameSpeed.setText(String.format(Locale.US, "游戏倍速：%.2fx", config.optDouble("gameSpeed", 1.0)));

            swStretchFullscreen.setChecked(config.optBoolean("stretchFullscreen", true));
            swAutoCollect.setChecked(config.optBoolean("autoCollectSun", false));
            swNoCooldown.setChecked(config.optBoolean("noCooldown", false));

            double cdMult = config.optDouble("cooldownMult", 1.0);
            setSeekByFloat(sbCooldownMult, cdMult, 0.1, 0.1);
            tvCooldownMult.setText(String.format(Locale.US, "冷却时间倍率：%.1fx（越小越快）", cdMult));

            int sunPct = config.optInt("sunValuePercent", 100);
            sbSunValuePct.setProgress(clamp((sunPct - 50) / 25, 0, sbSunValuePct.getMax()));
            tvSunValuePct.setText(String.format(Locale.US, "单个阳光收益：%d%%（普通阳光=%d）", sunPct, Math.round(25 * sunPct / 100.0)));

            double sunDrop = config.optDouble("sunDropIntervalMult", 1.0);
            setSeekByFloat(sbSunDropMult, sunDrop, 0.2, 0.1);
            tvSunDropMult.setText(String.format(Locale.US, "天降阳光间隔倍率：%.1fx（越小掉得越快）", sunDrop));

            int slots = config.optInt("seedSlotsOverride", 0);
            spSeedSlots.setSelection(slots >= 6 && slots <= 10 ? (slots - 5) : 0);

            double waveDen = config.optDouble("waveDensityMult", 1.0);
            setSeekByFloat(sbWaveDensity, waveDen, 0.3, 0.1);
            tvWaveDensity.setText(String.format(Locale.US, "刷怪密度倍率：%.1fx", waveDen));

            double waveCnt = config.optDouble("waveCountMult", 1.0);
            setSeekByFloat(sbWaveCount, waveCnt, 0.5, 0.1);
            tvWaveCount.setText(String.format(Locale.US, "关卡总波数倍率：%.1fx", waveCnt));

            double pCost = config.optDouble("plantCostMult", 1.0);
            setSeekByFloat(sbPlantCost, pCost, 0.0, 0.1);
            tvPlantCost.setText(String.format(Locale.US, "全局阳光花费倍率：%.1fx", pCost));

            double pHp = config.optDouble("plantHpMult", 1.0);
            setSeekByFloat(sbPlantHp, pHp, 0.2, 0.2);
            tvPlantHp.setText(String.format(Locale.US, "全局植物生命倍率：%.1fx（新种植生效）", pHp));

            double pDmg = config.optDouble("plantDamageMult", 1.0);
            setSeekByFloat(sbPlantDmg, pDmg, 0.2, 0.2);
            tvPlantDmg.setText(String.format(Locale.US, "全局植物攻击伤害倍率：%.1fx（实时生效）", pDmg));

            double pRate = config.optDouble("plantFireRateMult", 1.0);
            setSeekByFloat(sbPlantRate, pRate, 0.2, 0.2);
            tvPlantRate.setText(String.format(Locale.US, "全局植物射速倍率：%.1fx（实时生效，越大越快）", pRate));

            double zHp = config.optDouble("zombieHpMult", 1.0);
            setSeekByFloat(sbZombieHp, zHp, 0.2, 0.2);
            tvZombieHp.setText(String.format(Locale.US, "全局僵尸生命/防具倍率：%.1fx（新出场生效）", zHp));

            double zSpd = config.optDouble("zombieSpeedMult", 1.0);
            setSeekByFloat(sbZombieSpeed, zSpd, 0.2, 0.2);
            tvZombieSpeed.setText(String.format(Locale.US, "全局僵尸移速倍率：%.1fx（新出场生效）", zSpd));

            double zDmg = config.optDouble("zombieDamageMult", 1.0);
            setSeekByFloat(sbZombieDmg, zDmg, 0.2, 0.2);
            tvZombieDmg.setText(String.format(Locale.US, "全局僵尸啃咬伤害倍率：%.1fx（实时生效）", zDmg));

            refreshPlantSpinnerLabels();
            refreshZombieSpinnerLabels();
            loadSelectedPlantFields(spPlantUnit.getSelectedItemPosition());
            loadSelectedZombieFields(spZombieUnit.getSelectedItemPosition());
            updateOverrideSummaries();
            updateConfigSummary();
        } finally {
            suppressListeners = false;
        }
    }

    private void collectPendingInputs() {
        String sunStr = etInitialSun.getText().toString().trim();
        if (sunStr.isEmpty()) {
            putSafe("initialSun", -1);
        } else {
            try {
                int v = Integer.parseInt(sunStr);
                putSafe("initialSun", v < 0 ? -1 : clamp(v, 0, 9990));
            } catch (NumberFormatException ignored) {}
        }
        // Also capture any unsaved edit in currently displayed plant/zombie fields if user typed something
        if (currentTab == 1) applyCurrentPlantOverride();
        if (currentTab == 2) applyCurrentZombieOverride();
    }

    private void loadSelectedPlantFields(int idx) {
        if (idx < 0 || idx >= CustomConfigCatalog.PLANTS.length) return;
        CustomConfigCatalog.PlantInfo info = CustomConfigCatalog.PLANTS[idx];
        tvPlantRef.setText(String.format(Locale.US, "原版参考：阳光 %d | 冷却 %.1f秒 | 生命 %d",
                info.baseCost, info.baseCooldownSec, info.baseHp));
        JSONObject plants = config.optJSONObject("plants");
        JSONObject ov = plants != null ? plants.optJSONObject(String.valueOf(idx)) : null;
        if (ov == null) {
            etPlantCost.setText("");
            etPlantCooldown.setText("");
            etPlantHp.setText("");
            etPlantDmgMult.setText("");
            etPlantRateMult.setText("");
        } else {
            int cost = ov.optInt("cost", -1);
            int ref = ov.optInt("refreshTime", -1);
            int hp = ov.optInt("maxHealth", -1);
            double dm = ov.optDouble("damageMult", -1.0);
            double fm = ov.optDouble("fireRateMult", -1.0);
            etPlantCost.setText(cost >= 0 ? String.valueOf(cost) : "");
            etPlantCooldown.setText(ref >= 0 ? String.format(Locale.US, "%.1f", ref / 100.0) : "");
            etPlantHp.setText(hp > 0 ? String.valueOf(hp) : "");
            etPlantDmgMult.setText(dm > 0 ? String.format(Locale.US, "%.2f", dm) : "");
            etPlantRateMult.setText(fm > 0 ? String.format(Locale.US, "%.2f", fm) : "");
        }
    }

    private void applyCurrentPlantOverride() {
        int idx = spPlantUnit.getSelectedItemPosition();
        int cost = parseIntOrDefault(etPlantCost.getText().toString(), -1);
        double cdSec = parseDoubleOrDefault(etPlantCooldown.getText().toString(), -1.0);
        int refresh = cdSec >= 0 ? (int) Math.round(cdSec * 100.0) : -1;
        int hp = parseIntOrDefault(etPlantHp.getText().toString(), -1);
        double dmg = parseDoubleOrDefault(etPlantDmgMult.getText().toString(), -1.0);
        double rate = parseDoubleOrDefault(etPlantRateMult.getText().toString(), -1.0);

        JSONObject plants = config.optJSONObject("plants");
        if (plants == null) {
            plants = new JSONObject();
            putSafe("plants", plants);
        }
        if (cost < 0 && refresh < 0 && hp <= 0 && dmg <= 0 && rate <= 0) {
            plants.remove(String.valueOf(idx));
            return;
        }
        try {
            JSONObject ov = new JSONObject();
            ov.put("cost", cost >= 0 ? clamp(cost, 0, 5000) : -1);
            ov.put("refreshTime", refresh >= 0 ? clamp(refresh, 0, 30000) : -1);
            ov.put("maxHealth", hp > 0 ? clamp(hp, 10, 50000) : -1);
            ov.put("damageMult", dmg > 0 ? clampDouble(dmg, 0.1, 10.0) : -1.0);
            ov.put("fireRateMult", rate > 0 ? clampDouble(rate, 0.2, 5.0) : -1.0);
            plants.put(String.valueOf(idx), ov);
        } catch (JSONException ignored) {}
    }

    private void loadSelectedZombieFields(int idx) {
        if (idx < 0 || idx >= CustomConfigCatalog.ZOMBIES.length) return;
        CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.ZOMBIES[idx];
        tvZombieRef.setText(String.format(Locale.US, "原版参考：本体生命 %d | %s",
                info.baseBodyHp, info.armorNote));
        JSONObject zombies = config.optJSONObject("zombies");
        JSONObject ov = zombies != null ? zombies.optJSONObject(String.valueOf(idx)) : null;
        if (ov == null) {
            etZombieBodyHp.setText("");
            etZombieHpMult.setText("");
            etZombieSpeedMult.setText("");
            etZombieDmgMult.setText("");
        } else {
            int bhp = ov.optInt("bodyHealth", -1);
            double hm = ov.optDouble("hpMult", -1.0);
            double sm = ov.optDouble("speedMult", -1.0);
            double dm = ov.optDouble("damageMult", -1.0);
            etZombieBodyHp.setText(bhp > 0 ? String.valueOf(bhp) : "");
            etZombieHpMult.setText(hm > 0 ? String.format(Locale.US, "%.2f", hm) : "");
            etZombieSpeedMult.setText(sm > 0 ? String.format(Locale.US, "%.2f", sm) : "");
            etZombieDmgMult.setText(dm > 0 ? String.format(Locale.US, "%.2f", dm) : "");
        }
    }

    private void applyCurrentZombieOverride() {
        int idx = spZombieUnit.getSelectedItemPosition();
        int bhp = parseIntOrDefault(etZombieBodyHp.getText().toString(), -1);
        double hm = parseDoubleOrDefault(etZombieHpMult.getText().toString(), -1.0);
        double sm = parseDoubleOrDefault(etZombieSpeedMult.getText().toString(), -1.0);
        double dm = parseDoubleOrDefault(etZombieDmgMult.getText().toString(), -1.0);

        JSONObject zombies = config.optJSONObject("zombies");
        if (zombies == null) {
            zombies = new JSONObject();
            putSafe("zombies", zombies);
        }
        if (bhp <= 0 && hm <= 0 && sm <= 0 && dm <= 0) {
            zombies.remove(String.valueOf(idx));
            return;
        }
        try {
            JSONObject ov = new JSONObject();
            ov.put("bodyHealth", bhp > 0 ? clamp(bhp, 10, 100000) : -1);
            ov.put("hpMult", hm > 0 ? clampDouble(hm, 0.1, 10.0) : -1.0);
            ov.put("speedMult", sm > 0 ? clampDouble(sm, 0.2, 4.0) : -1.0);
            ov.put("damageMult", dm > 0 ? clampDouble(dm, 0.1, 10.0) : -1.0);
            zombies.put(String.valueOf(idx), ov);
        } catch (JSONException ignored) {}
    }

    private String[] buildPlantSpinnerItems() {
        JSONObject plants = config != null ? config.optJSONObject("plants") : null;
        String[] items = new String[CustomConfigCatalog.PLANTS.length];
        for (int i = 0; i < CustomConfigCatalog.PLANTS.length; i++) {
            CustomConfigCatalog.PlantInfo info = CustomConfigCatalog.PLANTS[i];
            boolean hasOv = plants != null && plants.has(String.valueOf(i));
            items[i] = (hasOv ? "★ " : "") + info.id + ". " + info.name;
        }
        return items;
    }

    private String[] buildZombieSpinnerItems() {
        JSONObject zombies = config != null ? config.optJSONObject("zombies") : null;
        String[] items = new String[CustomConfigCatalog.ZOMBIES.length];
        for (int i = 0; i < CustomConfigCatalog.ZOMBIES.length; i++) {
            CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.ZOMBIES[i];
            boolean hasOv = zombies != null && zombies.has(String.valueOf(i));
            items[i] = (hasOv ? "★ " : "") + info.id + ". " + info.name;
        }
        return items;
    }

    private void refreshPlantSpinnerLabels() {
        int sel = Math.max(0, spPlantUnit.getSelectedItemPosition());
        spPlantUnit.setAdapter(makeSpinnerAdapter(buildPlantSpinnerItems()));
        spPlantUnit.setSelection(sel);
    }

    private void refreshZombieSpinnerLabels() {
        int sel = Math.max(0, spZombieUnit.getSelectedItemPosition());
        spZombieUnit.setAdapter(makeSpinnerAdapter(buildZombieSpinnerItems()));
        spZombieUnit.setSelection(sel);
    }

    private void updateOverrideSummaries() {
        JSONObject plants = config.optJSONObject("plants");
        List<String> pList = new ArrayList<>();
        if (plants != null) {
            Iterator<String> it = plants.keys();
            while (it.hasNext()) {
                String k = it.next();
                int idx = parseIntOrDefault(k, -1);
                if (idx >= 0 && idx < CustomConfigCatalog.PLANTS.length) {
                    pList.add(CustomConfigCatalog.PLANTS[idx].name);
                }
            }
        }
        tvPlantOverrideSummary.setText(pList.isEmpty()
                ? "当前未设置任何单体植物覆盖（全部植物使用全局倍率）"
                : "已单独自定义植物 (" + pList.size() + ")：" + joinStrings(pList));

        JSONObject zombies = config.optJSONObject("zombies");
        List<String> zList = new ArrayList<>();
        if (zombies != null) {
            Iterator<String> it = zombies.keys();
            while (it.hasNext()) {
                String k = it.next();
                int idx = parseIntOrDefault(k, -1);
                if (idx >= 0 && idx < CustomConfigCatalog.ZOMBIES.length) {
                    zList.add(CustomConfigCatalog.ZOMBIES[idx].name);
                }
            }
        }
        tvZombieOverrideSummary.setText(zList.isEmpty()
                ? "当前未设置任何单体僵尸覆盖（全部僵尸使用全局倍率）"
                : "已单独自定义僵尸 (" + zList.size() + ")：" + joinStrings(zList));
    }

    private void updateConfigSummary() {
        int mode = clamp(config.optInt("gameplayMode", 0), 0, CustomConfigCatalog.GAMEPLAY_MODE_NAMES.length - 1);
        int pCount = config.optJSONObject("plants") != null ? config.optJSONObject("plants").length() : 0;
        int zCount = config.optJSONObject("zombies") != null ? config.optJSONObject("zombies").length() : 0;
        String text = "配置文件路径：\n" + CustomConfigBridge.getConfigFile(context).getAbsolutePath() + "\n\n"
                + "状态：" + (config.optBoolean("enabled", true) ? "已启用" : "已关闭（纯原版）") + "\n"
                + "玩法模式：" + CustomConfigCatalog.GAMEPLAY_MODE_NAMES[mode] + "\n"
                + String.format(Locale.US, "倍速：%.2fx | 初始阳光：%s | 刷怪密度：%.1fx | 波数：%.1fx\n",
                    config.optDouble("gameSpeed", 1.0),
                    config.optInt("initialSun", -1) < 0 ? "原版" : String.valueOf(config.optInt("initialSun", -1)),
                    config.optDouble("waveDensityMult", 1.0),
                    config.optDouble("waveCountMult", 1.0))
                + String.format(Locale.US, "植物全局：花费%.1fx / 生命%.1fx / 伤害%.1fx / 射速%.1fx（单体覆盖 %d 项）\n",
                    config.optDouble("plantCostMult", 1.0),
                    config.optDouble("plantHpMult", 1.0),
                    config.optDouble("plantDamageMult", 1.0),
                    config.optDouble("plantFireRateMult", 1.0),
                    pCount)
                + String.format(Locale.US, "僵尸全局：生命%.1fx / 移速%.1fx / 啃咬%.1fx（单体覆盖 %d 项）",
                    config.optDouble("zombieHpMult", 1.0),
                    config.optDouble("zombieSpeedMult", 1.0),
                    config.optDouble("zombieDamageMult", 1.0),
                    zCount);
        tvConfigSummary.setText(text);
    }

    // ---- UI Helper builders ----

    private LinearLayout makeCard(String titleText) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeRoundedBg(COLOR_CARD, COLOR_CARD_BORDER, dp(10), dp(1)));
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);

        TextView tv = new TextView(context);
        tv.setText(titleText);
        tv.setTextColor(COLOR_WARN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, 0, 0, dp(6));
        card.addView(tv);
        return card;
    }

    private TextView makeLabel(String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(COLOR_TEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setPadding(0, dp(4), 0, dp(2));
        return tv;
    }

    private TextView makeSubText(String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextColor(COLOR_SUBTEXT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        return tv;
    }

    private Switch makeSwitch(String text, SwitchListener listener) {
        Switch sw = new Switch(context);
        sw.setText(text);
        sw.setTextColor(COLOR_TEXT);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sw.setPadding(0, dp(6), 0, dp(6));
        sw.setOnCheckedChangeListener((b, checked) -> listener.onChange(checked));
        return sw;
    }

    private SeekBar makeSeekBar(int max, ProgressListener listener) {
        SeekBar sb = new SeekBar(context);
        sb.setMax(max);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                listener.onProgress(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        return sb;
    }

    private Spinner makeSpinner(String[] items) {
        Spinner sp = new Spinner(context);
        sp.setBackground(makeRoundedBg(COLOR_INPUT_BG, COLOR_CARD_BORDER, dp(6), dp(1)));
        sp.setPadding(dp(8), dp(6), dp(8), dp(6));
        sp.setAdapter(makeSpinnerAdapter(items));
        return sp;
    }

    private ArrayAdapter<String> makeSpinnerAdapter(String[] items) {
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(context, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                if (v instanceof TextView) {
                    ((TextView) v).setTextColor(COLOR_TEXT);
                    ((TextView) v).setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                }
                return v;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View v = super.getDropDownView(position, convertView, parent);
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    tv.setTextColor(Color.WHITE);
                    tv.setBackgroundColor(0xFF1A2E20);
                    tv.setPadding(dp(12), dp(10), dp(12), dp(10));
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                }
                return v;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return adapter;
    }

    private EditText makeNumberInput(String hint, boolean allowDecimalOrSigned) {
        EditText et = new EditText(context);
        et.setHint(hint);
        et.setHintTextColor(0xFF78909C);
        et.setTextColor(COLOR_TEXT);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        et.setSingleLine(true);
        et.setInputType(allowDecimalOrSigned
                ? (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED)
                : InputType.TYPE_CLASS_NUMBER);
        et.setBackground(makeRoundedBg(COLOR_INPUT_BG, COLOR_CARD_BORDER, dp(6), dp(1)));
        et.setPadding(dp(10), dp(7), dp(10), dp(7));
        return et;
    }

    private EditText addLabeledField(LinearLayout parent, String label, boolean decimal) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(4);

        TextView tv = makeLabel(label);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
        EditText et = makeNumberInput("默认", decimal);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        row.addView(tv, tlp);
        row.addView(et, elp);
        parent.addView(row, rlp);
        return et;
    }

    private Button makeActionButton(String text, int bgColor) {
        Button b = new Button(context);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setBackground(makeRoundedBg(bgColor, 0x55FFFFFF, dp(8), dp(1)));
        b.setMinHeight(0);
        b.setMinimumHeight(dp(36));
        b.setPadding(dp(8), dp(6), dp(8), dp(6));
        return b;
    }

    private Button makeSmallChip(String text) {
        Button b = new Button(context);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(COLOR_TEXT);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        b.setBackground(makeRoundedBg(0xFF264531, COLOR_CARD_BORDER, dp(6), dp(1)));
        b.setMinHeight(0);
        b.setMinimumHeight(dp(30));
        b.setPadding(dp(4), dp(4), dp(4), dp(4));
        return b;
    }

    private GradientDrawable makeRoundedBg(int fillColor, int strokeColor, int radiusPx, int strokePx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0) gd.setStroke(strokePx, strokeColor);
        return gd;
    }

    private void putSafe(String key, Object val) {
        try {
            config.put(key, val);
        } catch (JSONException ignored) {}
    }

    private void setSeekByFloat(SeekBar sb, double value, double min, double step) {
        int pos = (int) Math.round((value - min) / step);
        sb.setProgress(clamp(pos, 0, sb.getMax()));
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, context.getResources().getDisplayMetrics());
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clampDouble(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int parseIntOrDefault(String s, int def) {
        if (s == null || s.trim().isEmpty()) return def;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double parseDoubleOrDefault(String s, double def) {
        if (s == null || s.trim().isEmpty()) return def;
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static String joinStrings(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append("、");
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    private interface SwitchListener {
        void onChange(boolean checked);
    }

    private interface ProgressListener {
        void onProgress(int progress);
    }
}
