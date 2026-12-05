/*
 * V3.0 Launcher Lobby: Multi-Resource-Pack Selector, Shared Save Manager & Custom Gameplay Hub.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.documentfile.provider.DocumentFile;

import org.json.JSONObject;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ResourceImportActivity extends AppCompatActivity {
    private static final String TAG = "ResImportV3";
    private static final int BUFFER_SIZE = 65536;

    public static final String EXTRA_FORCE_LOBBY = "pvz_force_lobby";
    public static final String EXTRA_FROM_GAME = "pvz_from_game";

    private File extDir;
    private LinearLayout packListContainer;
    private LinearLayout progressContainer;
    private TextView progressDetailText;
    private ProgressBar progressBar;
    private CheckBox cbSkipLobby;
    private TextView statusText;
    private TextView checklistText;
    private TextView customSummaryText;
    private TextView importSectionTitle;
    private Button btnPickZip;
    private Button btnPickDir;
    private Button btnFixCompat;
    private Button btnCleanInactive;
    private Button btnExportSave;
    private Button btnImportSaveZip;
    private Button btnImportSaveDir;
    private Button btnCustomSettings;
    private Button btnLaunchGame;

    private List<ResourcePackManager.PackInfo> currentPacks = new ArrayList<>();
    private ResourcePackManager.PackInfo activePack;
    private boolean isWorking = false;

    private final ActivityResultLauncher<String[]> zipPicker =
        registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) importFromZip(uri);
        });

    private final ActivityResultLauncher<Uri> dirPicker =
        registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri != null) importFromDirectory(uri);
        });

    private final ActivityResultLauncher<String> saveExporter =
        registerForActivityResult(new ActivityResultContracts.CreateDocument("application/zip"), uri -> {
            if (uri != null) exportSaveData(uri);
        });

    private final ActivityResultLauncher<String[]> saveZipImporter =
        registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) importSaveDataFromZip(uri);
        });

    private final ActivityResultLauncher<Uri> saveDirImporter =
        registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri != null) importSaveDataFromDir(uri);
        });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        extDir = ResourcePackManager.getExtDir(this);

        // Quick-launch bypass if user enabled "skip lobby" and wasn't redirected via shortcut/in-game
        Intent in = getIntent();
        boolean forceLobby = (in != null && (in.getBooleanExtra(EXTRA_FORCE_LOBBY, false)
                || in.getBooleanExtra(EXTRA_FROM_GAME, false)
                || Intent.ACTION_VIEW.equals(in.getAction())));
        if (!forceLobby) {
            ResourcePackManager.AppPackState st = ResourcePackManager.loadState(this);
            if (st.skipLobbyOnLaunch && st.hasUserChosen) {
                ResourcePackManager.PackInfo ap = ResourcePackManager.getActivePack(this);
                if (ap != null && ap.extracted && !ap.needsReextract) {
                    launchGameActivity(ap);
                    return;
                }
            }
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_resource_import);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        packListContainer  = findViewById(R.id.pack_list_container);
        progressContainer  = findViewById(R.id.progress_container);
        progressDetailText = findViewById(R.id.progress_detail_text);
        progressBar        = findViewById(R.id.progress_bar);
        cbSkipLobby        = findViewById(R.id.cb_skip_lobby);
        statusText         = findViewById(R.id.status_text);
        checklistText      = findViewById(R.id.checklist_text);
        customSummaryText  = findViewById(R.id.custom_summary_text);
        importSectionTitle = findViewById(R.id.import_section_title);
        btnPickZip         = findViewById(R.id.btn_pick_zip);
        btnPickDir         = findViewById(R.id.btn_pick_dir);
        btnFixCompat       = findViewById(R.id.btn_fix_compat);
        btnCleanInactive   = findViewById(R.id.btn_clean_inactive);
        btnExportSave      = findViewById(R.id.btn_export_save);
        btnImportSaveZip   = findViewById(R.id.btn_import_save_zip);
        btnImportSaveDir   = findViewById(R.id.btn_import_save_dir);
        btnCustomSettings  = findViewById(R.id.btn_custom_settings);
        btnLaunchGame      = findViewById(R.id.btn_launch_game);

        btnPickZip.setOnClickListener(v ->
            zipPicker.launch(new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"})
        );
        btnPickDir.setOnClickListener(v -> dirPicker.launch(null));
        btnFixCompat.setOnClickListener(v -> runManualCompatFix());
        btnCleanInactive.setOnClickListener(v -> runCleanInactiveBundled());
        btnExportSave.setOnClickListener(v -> saveExporter.launch("pvz-custom-savedata.zip"));
        btnImportSaveZip.setOnClickListener(v ->
            saveZipImporter.launch(new String[]{"application/zip", "application/x-zip-compressed"})
        );
        btnImportSaveDir.setOnClickListener(v -> saveDirImporter.launch(null));
        btnCustomSettings.setOnClickListener(v ->
            CustomSettingsDialog.show(this, false, this::refreshStatus)
        );
        btnLaunchGame.setOnClickListener(v -> onLaunchClicked());

        cbSkipLobby.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (buttonView.isPressed()) {
                ResourcePackManager.setSkipLobbyOnLaunch(this, isChecked);
            }
        });

        // Deploy built-in default custom config & migrate any v0.2.0 resources on background thread
        setWorking(true, getString(R.string.status_extracting), true);
        new Thread(() -> {
            BundledAssetsManager.EnsureResult res = BundledAssetsManager.ensureDefaultsAndBundledResources(this);
            runOnUiThread(() -> {
                setWorking(false, null, false);
                if (res.extractedBundledGameResources) {
                    Toast.makeText(this, "已自动释放内置游戏资源！", Toast.LENGTH_SHORT).show();
                } else if (res.extractedDefaultConfig) {
                    Toast.makeText(this, "已初始化 V3.0 默认自定义玩法配置", Toast.LENGTH_SHORT).show();
                }
                refreshStatus();
            });
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isWorking) {
            refreshStatus();
        }
    }

    private boolean hasSaveData() {
        if (extDir == null) return false;
        File save = new File(extDir, "userdata");
        return save.isDirectory() && save.list() != null && save.list().length > 0;
    }

    private void refreshStatus() {
        if (extDir == null) return;
        currentPacks = ResourcePackManager.listPacks(this);
        activePack = null;
        for (ResourcePackManager.PackInfo p : currentPacks) {
            if (p.isActive) {
                activePack = p;
                break;
            }
        }
        if (activePack == null && !currentPacks.isEmpty()) {
            activePack = currentPacks.get(0);
        }

        ResourcePackManager.AppPackState st = ResourcePackManager.loadState(this);
        cbSkipLobby.setChecked(st.skipLobbyOnLaunch);

        renderPackCards();

        boolean packReadyOnDisk = activePack != null && activePack.extracted && !activePack.needsReextract;
        boolean packBundledCanExtract = activePack != null && activePack.bundled;
        boolean canLaunch = packReadyOnDisk || packBundledCanExtract;

        if (packReadyOnDisk) {
            statusText.setText(getString(R.string.status_ready));
            statusText.setTextColor(0xFFA5D6A7);
            btnLaunchGame.setText("▶ 使用【" + activePack.name + "】启动游戏");
            btnLaunchGame.setEnabled(!isWorking);
            btnLaunchGame.setAlpha(isWorking ? 0.55f : 1.0f);
        } else if (packBundledCanExtract) {
            statusText.setText(getString(R.string.status_bundled_ready));
            statusText.setTextColor(0xFF81D4FA);
            btnLaunchGame.setText("▶ 释放并启动【" + activePack.name + "】");
            btnLaunchGame.setEnabled(!isWorking);
            btnLaunchGame.setAlpha(isWorking ? 0.55f : 1.0f);
        } else {
            statusText.setText(getString(R.string.status_missing));
            statusText.setTextColor(0xFFFFCC80);
            btnLaunchGame.setText(getString(R.string.btn_launch_game));
            btnLaunchGame.setEnabled(false);
            btnLaunchGame.setAlpha(0.45f);
        }

        if (activePack != null) {
            importSectionTitle.setText("导入 / 替换自定义资源（写入：" + activePack.name + "）");
        }

        File activeDir = activePack != null ? ResourcePackManager.getPackDir(this, activePack.id) : null;
        boolean hasPak = activeDir != null && new File(activeDir, "main.pak").isFile();
        boolean hasProps = activeDir != null && new File(activeDir, "properties").isDirectory();
        boolean hasCompat = activeDir != null && new File(new File(activeDir, "properties"), "pvz-portable.xml").isFile();
        boolean hasConfig = CustomConfigBridge.getConfigFile(this).exists();
        boolean hasSaves = hasSaveData();

        String activeLabel = activePack != null ? activePack.name : "未选择";
        String editionStr = (activePack != null && activePack.detectedEdition != null && !activePack.detectedEdition.isEmpty())
                ? activePack.detectedEdition
                : (packBundledCanExtract ? "APK 内置（首次启动自动释放）" : "待导入");

        String checklist =
            "🎯 当前激活：" + activeLabel + "（" + editionStr + "）\n"
            + (hasConfig ? "✅" : "⚪") + " 自定义玩法配置（custom_gameplay.json）\n"
            + ((hasPak || (activePack != null && activePack.extracted)) ? "✅" : (packBundledCanExtract ? "📦" : "❌"))
            + " 核心资源包" + (hasPak ? " main.pak（已释放）" : (packBundledCanExtract ? "（APK 已内置，按需释放）" : "（未导入）")) + "\n"
            + (hasProps ? "✅" : (packBundledCanExtract ? "📦" : "❌")) + " 属性目录 properties/\n"
            + (hasCompat ? "✅" : "ℹ") + " 中文/年度版兼容补丁 pvz-portable.xml"
            + (hasCompat ? "（已生效）" : "（需要时自动生成）") + "\n"
            + (hasSaves ? "✅" : "ℹ") + " 共享存档目录 userdata/"
            + (hasSaves ? "（跨资源包自动共享）" : "（开局后自动创建，跨资源包共享）");
        checklistText.setText(checklist);

        // Update live custom gameplay summary
        JSONObject cfg = CustomConfigBridge.loadConfig(this, false);
        boolean enabled = cfg.optBoolean("enabled", true);
        int mode = Math.max(0, Math.min(cfg.optInt("gameplayMode", 0), CustomConfigCatalog.GAMEPLAY_MODE_NAMES.length - 1));
        int pCount = cfg.optJSONObject("plants") != null ? cfg.optJSONObject("plants").length() : 0;
        int zCount = cfg.optJSONObject("zombies") != null ? cfg.optJSONObject("zombies").length() : 0;
        String summary = String.format(Locale.US,
            "当前状态：%s | 模式：%s\n倍速 %.2fx · 自动收阳光：%s · 无冷却：%s · 植物单体改 %d 项 · 僵尸单体改 %d 项\n（局内点右下角 ⚙ 自定义 悬浮按钮可实时修改或切换资源包）",
            enabled ? "已启用自定义" : "纯净原版",
            CustomConfigCatalog.GAMEPLAY_MODE_NAMES[mode],
            cfg.optDouble("gameSpeed", 1.0),
            cfg.optBoolean("autoCollectSun", false) ? "开" : "关",
            cfg.optBoolean("noCooldown", false) ? "开" : "关",
            pCount, zCount);
        customSummaryText.setText(summary);

        boolean canCompat = !isWorking && activePack != null && activePack.extracted;
        btnFixCompat.setEnabled(canCompat);
        btnFixCompat.setAlpha(canCompat ? 1.0f : 0.45f);

        int inactiveCleanable = ResourcePackManager.countExtractedBundledInactive(this);
        boolean canClean = !isWorking && inactiveCleanable > 0;
        btnCleanInactive.setEnabled(canClean);
        btnCleanInactive.setAlpha(canClean ? 1.0f : 0.45f);
        btnCleanInactive.setText(inactiveCleanable > 0
                ? ("🧹 清理非当前包 (" + inactiveCleanable + ")")
                : getString(R.string.btn_clean_inactive));

        btnExportSave.setEnabled(!isWorking && hasSaves);
        btnExportSave.setAlpha((!isWorking && hasSaves) ? 1.0f : 0.45f);
    }

    private void renderPackCards() {
        packListContainer.removeAllViews();
        final float d = getResources().getDisplayMetrics().density;

        for (ResourcePackManager.PackInfo pack : currentPacks) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(pack.isActive ? R.drawable.bg_pack_card_selected : R.drawable.bg_pack_card);
            int padH = Math.round(12 * d);
            int padV = Math.round(10 * d);
            card.setPadding(padH, padV, padH, padV);

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = Math.round(8 * d);

            // Top row: radio icon + name + badge pill
            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView titleTv = new TextView(this);
            titleTv.setText((pack.isActive ? "🟢 " : "⚪ ") + pack.name);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            titleTv.setTypeface(null, Typeface.BOLD);
            titleTv.setTextColor(pack.isActive ? 0xFFFFFFFF : 0xFFE0F2F1);
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            topRow.addView(titleTv, titleLp);

            TextView badgeTv = new TextView(this);
            String badgeLabel;
            int badgeBgColor;
            if (pack.isActive) {
                badgeLabel = "当前启用";
                badgeBgColor = 0xFF2E7D32;
            } else if (pack.extracted && !pack.needsReextract) {
                badgeLabel = "已就绪 · 秒切";
                badgeBgColor = 0xFF1565C0;
            } else if (pack.bundled) {
                badgeLabel = pack.tag != null && !pack.tag.isEmpty() ? pack.tag : "APK 内置";
                badgeBgColor = 0xFF455A64;
            } else {
                badgeLabel = "空槽位";
                badgeBgColor = 0xFF37474F;
            }
            badgeTv.setText(badgeLabel);
            badgeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            badgeTv.setTextColor(Color.WHITE);
            badgeTv.setPadding(Math.round(8 * d), Math.round(2 * d), Math.round(8 * d), Math.round(2 * d));
            GradientDrawable pill = new GradientDrawable();
            pill.setColor(badgeBgColor);
            pill.setCornerRadius(10 * d);
            badgeTv.setBackground(pill);
            topRow.addView(badgeTv);

            card.addView(topRow);

            // Subtitle & size/status line
            TextView subTv = new TextView(this);
            StringBuilder sub = new StringBuilder();
            if (pack.subtitle != null && !pack.subtitle.isEmpty()) {
                sub.append(pack.subtitle);
            }
            if (pack.detectedEdition != null && !pack.detectedEdition.isEmpty()
                    && !sub.toString().contains(pack.detectedEdition)) {
                if (sub.length() > 0) sub.append(" · ");
                sub.append(pack.detectedEdition);
            }
            long sz = pack.extracted ? pack.diskSizeBytes : pack.bundledSizeBytes;
            if (sz > 0) {
                if (sub.length() > 0) sub.append(" · ");
                sub.append(ResourcePackManager.formatSizeMb(sz));
            }
            subTv.setText(sub.toString());
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            subTv.setTextColor(pack.isActive ? 0xFFC8E6C9 : 0xFFB0BEC5);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = Math.round(4 * d);
            card.addView(subTv, subLp);

            // Status hint line
            TextView hintTv = new TextView(this);
            if (pack.extracted && !pack.needsReextract) {
                hintTv.setText("⚡ 已释放到本地，可立即启动" + (pack.hasCompatXml ? " · 已启用中文/年度版兼容补丁" : ""));
                hintTv.setTextColor(0xFFA5D6A7);
            } else if (pack.bundled) {
                hintTv.setText(pack.needsReextract
                        ? "🔄 APK 内置包已更新，点击自动刷新释放"
                        : "📦 已内置于 APK，点击切换时自动按需释放");
                hintTv.setTextColor(0xFF81D4FA);
            } else {
                hintTv.setText("📥 点击选中此槽位，再通过下方按钮导入 ZIP 或目录");
                hintTv.setTextColor(0xFFFFCC80);
            }
            hintTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hintLp.topMargin = Math.round(3 * d);
            card.addView(hintTv, hintLp);

            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(v -> {
                if (!isWorking) {
                    onPackCardClicked(pack);
                }
            });

            packListContainer.addView(card, cardLp);
        }
    }

    private void onPackCardClicked(ResourcePackManager.PackInfo pack) {
        if (pack == null) return;

        // If bundled and not extracted (or needs re-extract), extract smoothly now and select
        if (pack.bundled && (!pack.extracted || pack.needsReextract)) {
            extractAndActivatePack(pack, false);
            return;
        }

        boolean cacheCleared = ResourcePackManager.activatePackAndClearCacheIfChanged(this, pack.id);
        refreshStatus();

        if (pack.extracted) {
            String msg = "已切换至【" + pack.name + "】"
                    + (cacheCleared ? "（已自动清理渲染缓存，存档已共享保留）" : "");
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "已选中空槽位【" + pack.name + "】，请点击下方导入资源包", Toast.LENGTH_SHORT).show();
        }
    }

    private void onLaunchClicked() {
        if (activePack == null || isWorking) return;

        if (activePack.bundled && (!activePack.extracted || activePack.needsReextract)) {
            extractAndActivatePack(activePack, true);
            return;
        }

        if (!activePack.extracted) {
            Toast.makeText(this, "当前槽位未导入资源，请先导入或切换至已内置资源包", Toast.LENGTH_SHORT).show();
            return;
        }

        ResourcePackManager.activatePackAndClearCacheIfChanged(this, activePack.id);
        launchGameActivity(activePack);
    }

    private void extractAndActivatePack(ResourcePackManager.PackInfo pack, boolean launchAfter) {
        setWorking(true, "正在释放内置资源包【" + pack.name + "】…", false);
        new Thread(() -> {
            boolean ok = ResourcePackManager.ensurePackReady(this, pack.id, (copied, total, currentFile) -> {
                int pct = total > 0 ? (int) Math.min(100, (copied * 100L) / total) : 0;
                String detail = String.format(Locale.US,
                        "正在释放【%s】… %d%% (%s / %s)",
                        pack.name, pct,
                        ResourcePackManager.formatSizeMb(copied),
                        ResourcePackManager.formatSizeMb(total));
                runOnUiThread(() -> {
                    progressBar.setIndeterminate(false);
                    progressBar.setProgress(pct);
                    progressDetailText.setText(detail);
                });
            });

            boolean cacheCleared = false;
            if (ok) {
                cacheCleared = ResourcePackManager.activatePackAndClearCacheIfChanged(this, pack.id);
            }
            final boolean finalCleared = cacheCleared;
            runOnUiThread(() -> {
                setWorking(false, null, false);
                if (!ok) {
                    Toast.makeText(this, "释放资源包【" + pack.name + "】失败，请检查设备剩余存储空间", Toast.LENGTH_LONG).show();
                    refreshStatus();
                    return;
                }
                refreshStatus();
                if (launchAfter) {
                    launchGameActivity(activePack != null ? activePack : pack);
                } else {
                    String msg = "【" + pack.name + "】释放完成并已切换"
                            + (finalCleared ? "（已自动清理缓存，存档共享保留）" : "");
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void launchGameActivity(ResourcePackManager.PackInfo pack) {
        File packDir = ResourcePackManager.getPackDir(this, pack.id);
        if (!ResourcePackManager.hasValidPackFiles(packDir)) {
            Toast.makeText(this, "资源包文件不完整，请重新释放或导入", Toast.LENGTH_LONG).show();
            return;
        }
        // Ensure any lingering :game process from a previous pack is terminated cleanly
        ResourcePackManager.killGameProcessIfRunning(this);

        Intent intent = new Intent(this, PvZPortableActivity.class);
        intent.putExtra(PvZPortableActivity.EXTRA_PACK_ID, pack.id);
        intent.putExtra(PvZPortableActivity.EXTRA_PACK_NAME, pack.name);
        intent.putExtra(PvZPortableActivity.EXTRA_RES_DIR, packDir.getAbsolutePath());
        intent.putExtra(PvZPortableActivity.EXTRA_SAVE_DIR, extDir.getAbsolutePath());
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

    private void runManualCompatFix() {
        if (activePack == null || !activePack.extracted) return;
        File targetDir = ResourcePackManager.getPackDir(this, activePack.id);
        setWorking(true, "正在检测并生成【" + activePack.name + "】兼容补丁…", true);
        new Thread(() -> {
            CompatOverrideGenerator.Result r = CompatOverrideGenerator.generateIfNeeded(targetDir, true);
            runOnUiThread(() -> {
                setWorking(false, null, false);
                Toast.makeText(this, r.message, Toast.LENGTH_LONG).show();
                refreshStatus();
            });
        }).start();
    }

    private void runCleanInactiveBundled() {
        setWorking(true, "正在清理未启用的内置包缓存…", true);
        new Thread(() -> {
            long freed = ResourcePackManager.clearInactiveBundledExtractions(this);
            runOnUiThread(() -> {
                setWorking(false, null, false);
                if (freed > 0) {
                    Toast.makeText(this, "已清理未启用内置包，释放 " + ResourcePackManager.formatSizeMb(freed)
                            + " 空间（切换时随时自动再释放）", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "当前没有可清理的非当前内置包", Toast.LENGTH_SHORT).show();
                }
                refreshStatus();
            });
        }).start();
    }

    private void importFromZip(Uri uri) {
        final String slotId = (activePack != null) ? activePack.id : "pack1";
        final String slotName = (activePack != null) ? activePack.name : "资源包 1";
        final File targetDir = ResourcePackManager.getPackDir(this, slotId);
        if (targetDir == null) return;

        setWorking(true, "正在导入 ZIP 资源到【" + slotName + "】…", true);
        new Thread(() -> {
            try {
                ResourcePackManager.deleteRecursive(targetDir);
                targetDir.mkdirs();

                try (InputStream is = getContentResolver().openInputStream(uri);
                     ZipInputStream zis = new ZipInputStream(is)) {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        if (entry.isDirectory()) {
                            zis.closeEntry();
                            continue;
                        }
                        String name = normalizeResourceRelativePath(stripCommonPrefix(entry.getName()));
                        if (name == null || name.isEmpty() || name.contains("..")) {
                            zis.closeEntry();
                            continue;
                        }

                        File outFile = new File(targetDir, name);
                        File parent = outFile.getParentFile();
                        if (parent != null && !parent.exists()) parent.mkdirs();

                        try (OutputStream os = new BufferedOutputStream(new FileOutputStream(outFile), BUFFER_SIZE)) {
                            byte[] buf = new byte[BUFFER_SIZE];
                            int len;
                            while ((len = zis.read(buf)) > 0) os.write(buf, 0, len);
                        }
                        zis.closeEntry();
                    }
                }

                CompatOverrideGenerator.Result compat = CompatOverrideGenerator.generateIfNeeded(targetDir, true);
                ResourcePackManager.saveCustomImportMeta(this, slotId, slotName, targetDir);
                ResourcePackManager.activatePackAndClearCacheIfChanged(this, slotId);

                runOnUiThread(() -> {
                    String msg = getString(R.string.import_success)
                            + (compat.generated ? "\n" + compat.message : "");
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                    refreshStatus();
                });
            } catch (IOException e) {
                Log.e(TAG, "ZIP import failed", e);
                runOnUiThread(() -> {
                    Toast.makeText(this, getString(R.string.import_failed, e.getMessage()), Toast.LENGTH_LONG).show();
                    refreshStatus();
                });
            } finally {
                runOnUiThread(() -> setWorking(false, null, false));
            }
        }).start();
    }

    private String stripCommonPrefix(String name) {
        name = name.replace('\\', '/').replaceAll("^/+", "");
        if (isKnownTopLevel(name)) return name;
        int slash = name.indexOf('/');
        if (slash > 0 && slash < name.length() - 1) {
            return name.substring(slash + 1);
        }
        return name;
    }

    private static boolean isKnownTopLevel(String name) {
        String low = name.toLowerCase(Locale.ROOT);
        return low.equals("main.pak") || low.startsWith("properties/")
                || low.startsWith("data/") || low.startsWith("images/")
                || low.startsWith("particles/") || low.startsWith("reanim/")
                || low.startsWith("sounds/") || low.startsWith("compiled/")
                || low.startsWith("music/");
    }

    private static String normalizeResourceRelativePath(String path) {
        if (path == null) return null;
        if ("main.pak".equalsIgnoreCase(path)) return "main.pak";
        if (path.regionMatches(true, 0, "properties/", 0, 11)) {
            return "properties/" + path.substring(11);
        }
        return path;
    }

    private void importFromDirectory(Uri treeUri) {
        final String slotId = (activePack != null) ? activePack.id : "pack1";
        final String slotName = (activePack != null) ? activePack.name : "资源包 1";
        final File targetDir = ResourcePackManager.getPackDir(this, slotId);
        if (targetDir == null) return;

        setWorking(true, "正在从文件夹导入资源到【" + slotName + "】…", true);
        new Thread(() -> {
            try {
                DocumentFile root = DocumentFile.fromTreeUri(this, treeUri);
                if (root == null) throw new IOException("无法打开所选目录");

                DocumentFile sourceDir = root;
                if (findFileIgnoreCase(root, "main.pak") == null && findFileIgnoreCase(root, "properties") == null) {
                    for (DocumentFile child : root.listFiles()) {
                        if (child.isDirectory() && (findFileIgnoreCase(child, "main.pak") != null
                                || findFileIgnoreCase(child, "properties") != null)) {
                            sourceDir = child;
                            break;
                        }
                    }
                }

                ResourcePackManager.deleteRecursive(targetDir);
                targetDir.mkdirs();

                copyDocumentTree(sourceDir, targetDir, true);
                CompatOverrideGenerator.Result compat = CompatOverrideGenerator.generateIfNeeded(targetDir, true);
                ResourcePackManager.saveCustomImportMeta(this, slotId, slotName, targetDir);
                ResourcePackManager.activatePackAndClearCacheIfChanged(this, slotId);

                runOnUiThread(() -> {
                    String msg = getString(R.string.import_success)
                            + (compat.generated ? "\n" + compat.message : "");
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                    refreshStatus();
                });
            } catch (IOException e) {
                Log.e(TAG, "Directory import failed", e);
                runOnUiThread(() -> {
                    Toast.makeText(this, getString(R.string.import_failed, e.getMessage()), Toast.LENGTH_LONG).show();
                    refreshStatus();
                });
            } finally {
                runOnUiThread(() -> setWorking(false, null, false));
            }
        }).start();
    }

    private static DocumentFile findFileIgnoreCase(DocumentFile dir, String targetName) {
        DocumentFile exact = dir.findFile(targetName);
        if (exact != null) return exact;
        for (DocumentFile f : dir.listFiles()) {
            if (f.getName() != null && targetName.equalsIgnoreCase(f.getName())) {
                return f;
            }
        }
        return null;
    }

    private void copyDocumentTree(DocumentFile src, File destDir, boolean isRootLevel) throws IOException {
        if (!destDir.exists()) destDir.mkdirs();
        for (DocumentFile child : src.listFiles()) {
            String name = child.getName();
            if (name == null) continue;
            if (isRootLevel) {
                if ("main.pak".equalsIgnoreCase(name)) name = "main.pak";
                else if ("properties".equalsIgnoreCase(name)) name = "properties";
            }
            if (child.isDirectory()) {
                copyDocumentTree(child, new File(destDir, name), false);
            } else {
                File outFile = new File(destDir, name);
                try (InputStream is = getContentResolver().openInputStream(child.getUri());
                     OutputStream os = new BufferedOutputStream(new FileOutputStream(outFile), BUFFER_SIZE)) {
                    if (is == null) continue;
                    byte[] buf = new byte[BUFFER_SIZE];
                    int len;
                    while ((len = is.read(buf)) > 0) os.write(buf, 0, len);
                }
            }
        }
    }

    private void exportSaveData(Uri destUri) {
        setWorking(true, "正在导出共享存档备份…", true);
        new Thread(() -> {
            File saveDir = new File(extDir, "userdata");
            if (!saveDir.isDirectory()) {
                runOnUiThread(() -> {
                    Toast.makeText(this, R.string.no_save_data, Toast.LENGTH_SHORT).show();
                    setWorking(false, null, false);
                });
                return;
            }
            try (OutputStream os = getContentResolver().openOutputStream(destUri);
                 java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(os)) {
                addDirToZip(zos, saveDir, "userdata/");
                runOnUiThread(() -> {
                    Toast.makeText(this, R.string.export_success, Toast.LENGTH_SHORT).show();
                    refreshStatus();
                });
            } catch (IOException e) {
                Log.e(TAG, "Save export failed", e);
                runOnUiThread(() ->
                    Toast.makeText(this, getString(R.string.export_failed, e.getMessage()), Toast.LENGTH_LONG).show()
                );
            } finally {
                runOnUiThread(() -> setWorking(false, null, false));
            }
        }).start();
    }

    private void addDirToZip(java.util.zip.ZipOutputStream zos, File dir, String prefix) throws IOException {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                addDirToZip(zos, f, prefix + f.getName() + "/");
            } else {
                zos.putNextEntry(new ZipEntry(prefix + f.getName()));
                try (InputStream is = new java.io.FileInputStream(f)) {
                    byte[] buf = new byte[BUFFER_SIZE];
                    int len;
                    while ((len = is.read(buf)) > 0) zos.write(buf, 0, len);
                }
                zos.closeEntry();
            }
        }
    }

    private void importSaveDataFromDir(Uri treeUri) {
        setWorking(true, "正在导入共享存档…", true);
        new Thread(() -> {
            try {
                DocumentFile root = DocumentFile.fromTreeUri(this, treeUri);
                if (root == null) throw new IOException("无法打开所选目录");

                DocumentFile sourceDir = root;
                File destDir = new File(extDir, "userdata");
                if (!"userdata".equalsIgnoreCase(root.getName())) {
                    DocumentFile nested = findFileIgnoreCase(root, "userdata");
                    if (nested != null && nested.isDirectory()) {
                        sourceDir = nested;
                    }
                }

                copyDocumentTree(sourceDir, destDir, false);
                runOnUiThread(() -> {
                    Toast.makeText(this, R.string.save_import_success, Toast.LENGTH_SHORT).show();
                    refreshStatus();
                });
            } catch (IOException e) {
                Log.e(TAG, "Save directory import failed", e);
                runOnUiThread(() -> {
                    Toast.makeText(this, getString(R.string.import_failed, e.getMessage()), Toast.LENGTH_LONG).show();
                    refreshStatus();
                });
            } finally {
                runOnUiThread(() -> setWorking(false, null, false));
            }
        }).start();
    }

    private void importSaveDataFromZip(Uri uri) {
        setWorking(true, "正在从 ZIP 恢复共享存档…", true);
        new Thread(() -> {
            try (InputStream is = getContentResolver().openInputStream(uri);
                 ZipInputStream zis = new ZipInputStream(is)) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.isDirectory()) { zis.closeEntry(); continue; }
                    String name = entry.getName().replace('\\', '/').replaceAll("^/+", "");
                    if (!name.startsWith("userdata/")) name = "userdata/" + name;
                    File outFile = new File(extDir, name);
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    try (OutputStream os = new BufferedOutputStream(new FileOutputStream(outFile), BUFFER_SIZE)) {
                        byte[] buf = new byte[BUFFER_SIZE];
                        int len;
                        while ((len = zis.read(buf)) > 0) os.write(buf, 0, len);
                    }
                    zis.closeEntry();
                }
                runOnUiThread(() -> {
                    Toast.makeText(this, R.string.save_import_success, Toast.LENGTH_SHORT).show();
                    refreshStatus();
                });
            } catch (IOException e) {
                Log.e(TAG, "Save import failed", e);
                runOnUiThread(() ->
                    Toast.makeText(this, getString(R.string.import_failed, e.getMessage()), Toast.LENGTH_LONG).show()
                );
            } finally {
                runOnUiThread(() -> setWorking(false, null, false));
            }
        }).start();
    }

    private void setWorking(boolean working, String message, boolean indeterminate) {
        isWorking = working;
        progressContainer.setVisibility(working ? View.VISIBLE : View.GONE);
        if (working) {
            progressBar.setIndeterminate(indeterminate);
            if (!indeterminate) progressBar.setProgress(0);
            if (message != null) progressDetailText.setText(message);
        }
        btnPickZip.setEnabled(!working);
        btnPickDir.setEnabled(!working);
        btnFixCompat.setEnabled(!working && activePack != null && activePack.extracted);
        btnCleanInactive.setEnabled(!working && ResourcePackManager.countExtractedBundledInactive(this) > 0);
        btnExportSave.setEnabled(!working && hasSaveData());
        btnImportSaveZip.setEnabled(!working);
        btnImportSaveDir.setEnabled(!working);
        btnCustomSettings.setEnabled(!working);
        btnLaunchGame.setEnabled(!working && activePack != null && activePack.isAvailable());
        cbSkipLobby.setEnabled(!working);
    }
}
