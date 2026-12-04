/*
 * Localized Chinese Resource, Save & Custom Gameplay Manager Activity.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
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
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ResourceImportActivity extends AppCompatActivity {
    private static final String TAG = "ResImport";
    private static final int BUFFER_SIZE = 16384;

    private File gameDir;
    private TextView statusText;
    private TextView checklistText;
    private TextView customSummaryText;
    private ProgressBar progressBar;
    private Button btnPickZip;
    private Button btnPickDir;
    private Button btnFixCompat;
    private Button btnExportSave;
    private Button btnImportSaveZip;
    private Button btnImportSaveDir;
    private Button btnCustomSettings;
    private Button btnLaunchGame;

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
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_resource_import);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        gameDir = getExternalFilesDir(null);
        if (gameDir != null && !gameDir.exists()) gameDir.mkdirs();

        statusText        = findViewById(R.id.status_text);
        checklistText     = findViewById(R.id.checklist_text);
        customSummaryText = findViewById(R.id.custom_summary_text);
        progressBar       = findViewById(R.id.progress_bar);
        btnPickZip        = findViewById(R.id.btn_pick_zip);
        btnPickDir        = findViewById(R.id.btn_pick_dir);
        btnFixCompat      = findViewById(R.id.btn_fix_compat);
        btnExportSave     = findViewById(R.id.btn_export_save);
        btnImportSaveZip  = findViewById(R.id.btn_import_save_zip);
        btnImportSaveDir  = findViewById(R.id.btn_import_save_dir);
        btnCustomSettings = findViewById(R.id.btn_custom_settings);
        btnLaunchGame     = findViewById(R.id.btn_launch_game);

        btnPickZip.setOnClickListener(v ->
            zipPicker.launch(new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"})
        );
        btnPickDir.setOnClickListener(v -> dirPicker.launch(null));
        btnFixCompat.setOnClickListener(v -> runManualCompatFix());
        btnExportSave.setOnClickListener(v -> saveExporter.launch("pvz-custom-savedata.zip"));
        btnImportSaveZip.setOnClickListener(v ->
            saveZipImporter.launch(new String[]{"application/zip", "application/x-zip-compressed"})
        );
        btnImportSaveDir.setOnClickListener(v -> saveDirImporter.launch(null));
        btnCustomSettings.setOnClickListener(v ->
            CustomSettingsDialog.show(this, false, this::refreshStatus)
        );
        btnLaunchGame.setOnClickListener(v -> launchGame());

        // Deploy built-in default custom config & any bundled game_resources/ on background thread
        setWorking(true);
        statusText.setText(R.string.status_extracting);
        new Thread(() -> {
            BundledAssetsManager.EnsureResult res = BundledAssetsManager.ensureDefaultsAndBundledResources(this);
            runOnUiThread(() -> {
                setWorking(false);
                if (res.extractedBundledGameResources) {
                    Toast.makeText(this, "已自动释放 APK 内置游戏资源，可以直接开始游戏！", Toast.LENGTH_LONG).show();
                } else if (res.extractedDefaultConfig) {
                    Toast.makeText(this, "已自动释放内置默认自定义玩法配置", Toast.LENGTH_SHORT).show();
                }
                refreshStatus();
            });
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private boolean hasResources() {
        return BundledAssetsManager.hasGameResources(gameDir);
    }

    private boolean hasSaveData() {
        if (gameDir == null) return false;
        File save = new File(gameDir, "userdata");
        return save.isDirectory() && save.list() != null && save.list().length > 0;
    }

    private void refreshStatus() {
        if (gameDir == null) return;
        boolean hasPak = new File(gameDir, "main.pak").exists();
        boolean hasProps = new File(gameDir, "properties").isDirectory();
        boolean hasCompat = new File(new File(gameDir, "properties"), "pvz-portable.xml").exists();
        boolean hasConfig = CustomConfigBridge.getConfigFile(this).exists();
        boolean ready = hasPak && hasProps;

        if (ready) {
            statusText.setText(R.string.status_ready);
            statusText.setTextColor(0xFFA5D6A7);
            btnLaunchGame.setEnabled(true);
            btnLaunchGame.setAlpha(1.0f);
        } else {
            statusText.setText(R.string.status_missing);
            statusText.setTextColor(0xFFFFCC80);
            btnLaunchGame.setEnabled(false);
            btnLaunchGame.setAlpha(0.45f);
        }

        String checklist =
            (hasConfig ? "✅" : "⚪") + " 自定义玩法配置（内置默认 custom_gameplay.json）\n"
            + (hasPak ? "✅" : "❌") + " 核心资源包 main.pak\n"
            + (hasProps ? "✅" : "❌") + " 属性配置目录 properties/\n"
            + (hasCompat ? "✅" : "ℹ") + " 中文/年度版文本兼容补丁 pvz-portable.xml"
            + (hasCompat ? "（已生效）" : "（导入中文/Steam版后自动生成）");
        checklistText.setText(checklist);

        // Update live custom gameplay summary
        JSONObject cfg = CustomConfigBridge.loadConfig(this, false);
        boolean enabled = cfg.optBoolean("enabled", true);
        int mode = Math.max(0, Math.min(cfg.optInt("gameplayMode", 0), CustomConfigCatalog.GAMEPLAY_MODE_NAMES.length - 1));
        int pCount = cfg.optJSONObject("plants") != null ? cfg.optJSONObject("plants").length() : 0;
        int zCount = cfg.optJSONObject("zombies") != null ? cfg.optJSONObject("zombies").length() : 0;
        String summary = String.format(Locale.US,
            "当前状态：%s | 模式：%s\n倍速 %.2fx · 自动收阳光：%s · 无冷却：%s · 植物单体改 %d 项 · 僵尸单体改 %d 项\n（游戏内可随时点右下角 ⚙ 自定义 悬浮按钮实时修改）",
            enabled ? "已启用自定义" : "纯净原版",
            CustomConfigCatalog.GAMEPLAY_MODE_NAMES[mode],
            cfg.optDouble("gameSpeed", 1.0),
            cfg.optBoolean("autoCollectSun", false) ? "开" : "关",
            cfg.optBoolean("noCooldown", false) ? "开" : "关",
            pCount, zCount);
        customSummaryText.setText(summary);

        btnFixCompat.setEnabled(hasPak);
        btnFixCompat.setAlpha(hasPak ? 1.0f : 0.45f);
        btnExportSave.setEnabled(hasSaveData());
        btnExportSave.setAlpha(hasSaveData() ? 1.0f : 0.45f);
        progressBar.setVisibility(View.GONE);
    }

    private void runManualCompatFix() {
        setWorking(true);
        new Thread(() -> {
            CompatOverrideGenerator.Result r = CompatOverrideGenerator.generateIfNeeded(gameDir, true);
            runOnUiThread(() -> {
                setWorking(false);
                Toast.makeText(this, r.message, Toast.LENGTH_LONG).show();
                refreshStatus();
            });
        }).start();
    }

    private void launchGame() {
        Intent intent = new Intent(this, PvZPortableActivity.class);
        startActivity(intent);
        finish();
    }

    private void importFromZip(Uri uri) {
        setWorking(true);
        new Thread(() -> {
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

                    File outFile = new File(gameDir, name);
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();

                    try (OutputStream os = new BufferedOutputStream(new FileOutputStream(outFile), BUFFER_SIZE)) {
                        byte[] buf = new byte[BUFFER_SIZE];
                        int len;
                        while ((len = zis.read(buf)) > 0) os.write(buf, 0, len);
                    }
                    zis.closeEntry();
                }

                CompatOverrideGenerator.Result compat = CompatOverrideGenerator.generateIfNeeded(gameDir, true);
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
                runOnUiThread(() -> setWorking(false));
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
                || low.startsWith("sounds/") || low.startsWith("compiled/");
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
        setWorking(true);
        new Thread(() -> {
            try {
                DocumentFile root = DocumentFile.fromTreeUri(this, treeUri);
                if (root == null) throw new IOException("无法打开所选目录");

                DocumentFile sourceDir = root;
                if (findFileIgnoreCase(root, "main.pak") == null) {
                    for (DocumentFile child : root.listFiles()) {
                        if (child.isDirectory() && findFileIgnoreCase(child, "main.pak") != null) {
                            sourceDir = child;
                            break;
                        }
                    }
                }

                copyDocumentTree(sourceDir, gameDir, true);
                CompatOverrideGenerator.Result compat = CompatOverrideGenerator.generateIfNeeded(gameDir, true);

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
                runOnUiThread(() -> setWorking(false));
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
        setWorking(true);
        new Thread(() -> {
            File saveDir = new File(gameDir, "userdata");
            if (!saveDir.isDirectory()) {
                runOnUiThread(() -> {
                    Toast.makeText(this, R.string.no_save_data, Toast.LENGTH_SHORT).show();
                    setWorking(false);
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
                runOnUiThread(() -> setWorking(false));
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
        setWorking(true);
        new Thread(() -> {
            try {
                DocumentFile root = DocumentFile.fromTreeUri(this, treeUri);
                if (root == null) throw new IOException("无法打开所选目录");

                DocumentFile sourceDir = root;
                File destDir = new File(gameDir, "userdata");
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
                runOnUiThread(() -> setWorking(false));
            }
        }).start();
    }

    private void importSaveDataFromZip(Uri uri) {
        setWorking(true);
        new Thread(() -> {
            try (InputStream is = getContentResolver().openInputStream(uri);
                 ZipInputStream zis = new ZipInputStream(is)) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    if (entry.isDirectory()) { zis.closeEntry(); continue; }
                    String name = entry.getName().replace('\\', '/').replaceAll("^/+", "");
                    if (!name.startsWith("userdata/")) name = "userdata/" + name;
                    File outFile = new File(gameDir, name);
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
                runOnUiThread(() -> setWorking(false));
            }
        }).start();
    }

    private void setWorking(boolean working) {
        progressBar.setVisibility(working ? View.VISIBLE : View.GONE);
        btnPickZip.setEnabled(!working);
        btnPickDir.setEnabled(!working);
        btnFixCompat.setEnabled(!working && new File(gameDir, "main.pak").exists());
        btnExportSave.setEnabled(!working && hasSaveData());
        btnImportSaveZip.setEnabled(!working);
        btnImportSaveDir.setEnabled(!working);
        btnCustomSettings.setEnabled(!working);
        btnLaunchGame.setEnabled(!working && hasResources());
    }
}
