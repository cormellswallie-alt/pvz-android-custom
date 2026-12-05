/*
 * V3.0 Multi-Resource-Pack Manager for PvZ Android Custom Edition.
 * Supports up to N (default 3) bundled or user-imported resource packs under packs/<id>/,
 * on-demand extraction with real-time progress, shared userdata/ saves, automatic engine
 * cache64/cache32 invalidation on switch, and clean :game process lifecycle management.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import android.app.ActivityManager;
import android.content.Context;
import android.content.res.AssetManager;
import android.os.Process;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ResourcePackManager {
    private static final String TAG = "PvzPackMgr";
    public static final String ASSETS_PACKS_ROOT = "resource_packs";
    public static final String ASSETS_MANIFEST = ASSETS_PACKS_ROOT + "/packs.json";
    public static final String PACKS_DIR_NAME = "packs";
    public static final String STATE_FILE_NAME = "state.json";
    public static final String PACK_META_FILE = ".pack_meta.json";
    private static final int BUFFER_SIZE = 65536;

    private ResourcePackManager() {}

    public interface ProgressListener {
        void onProgress(long copiedBytes, long totalBytes, String currentFile);
    }

    public static final class PackInfo {
        public String id;
        public String name;
        public String subtitle;
        public String tag;
        public boolean bundled;
        public long bundledSizeBytes;
        public String bundledFingerprint;
        public boolean extracted;
        public boolean needsReextract;
        public long diskSizeBytes;
        public String detectedEdition;
        public boolean hasCompatXml;
        public boolean isActive;
        public boolean isCustomImported;

        public boolean isAvailable() {
            return extracted || bundled;
        }
    }

    public static final class AppPackState {
        public String activePackId = "";
        public String lastLaunchedPackId = "";
        public boolean skipLobbyOnLaunch = false;
        public boolean hasUserChosen = false;
    }

    public static File getExtDir(Context context) {
        File dir = context.getExternalFilesDir(null);
        if (dir != null && !dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File getPacksRootDir(Context context) {
        File ext = getExtDir(context);
        if (ext == null) return null;
        File dir = new File(ext, PACKS_DIR_NAME);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File getPackDir(Context context, String packId) {
        File root = getPacksRootDir(context);
        if (root == null || packId == null || packId.isEmpty()) return null;
        return new File(root, sanitizeId(packId));
    }

    public static String sanitizeId(String id) {
        if (id == null) return "pack1";
        String s = id.replaceAll("[^a-zA-Z0-9_\\-]", "_");
        return s.isEmpty() ? "pack1" : s;
    }

    public static boolean hasValidPackFiles(File dir) {
        if (dir == null || !dir.isDirectory()) return false;
        File props = new File(dir, "properties");
        if (!props.isDirectory()) return false;
        File pak = new File(dir, "main.pak");
        if (pak.isFile() && pak.length() > 0) return true;
        // Support unpacked/loose resource packs
        return new File(dir, "images").isDirectory()
                || new File(dir, "reanim").isDirectory()
                || new File(dir, "compiled").isDirectory();
    }

    public static AppPackState loadState(Context context) {
        AppPackState state = new AppPackState();
        File root = getPacksRootDir(context);
        if (root == null) return state;
        File file = new File(root, STATE_FILE_NAME);
        if (!file.isFile()) return state;
        try {
            JSONObject obj = new JSONObject(readFileUtf8(file));
            state.activePackId = obj.optString("activePackId", "");
            state.lastLaunchedPackId = obj.optString("lastLaunchedPackId", "");
            state.skipLobbyOnLaunch = obj.optBoolean("skipLobbyOnLaunch", false);
            state.hasUserChosen = obj.optBoolean("hasUserChosen", false);
        } catch (Exception e) {
            Log.w(TAG, "Failed reading pack state.json: " + e.getMessage());
        }
        return state;
    }

    public static void saveState(Context context, AppPackState state) {
        File root = getPacksRootDir(context);
        if (root == null || state == null) return;
        JSONObject obj = new JSONObject();
        try {
            obj.put("activePackId", state.activePackId != null ? state.activePackId : "");
            obj.put("lastLaunchedPackId", state.lastLaunchedPackId != null ? state.lastLaunchedPackId : "");
            obj.put("skipLobbyOnLaunch", state.skipLobbyOnLaunch);
            obj.put("hasUserChosen", state.hasUserChosen);
            writeFileUtf8Atomic(new File(root, STATE_FILE_NAME), obj.toString(2));
        } catch (Exception e) {
            Log.e(TAG, "Failed writing pack state.json", e);
        }
    }

    public static boolean hasBundledPacks(Context context) {
        return !readBundledManifest(context.getAssets()).isEmpty();
    }

    private static List<PackInfo> readBundledManifest(AssetManager am) {
        List<PackInfo> list = new ArrayList<>();
        try (InputStream is = am.open(ASSETS_MANIFEST)) {
            String json = readStreamUtf8(is);
            JSONObject root = new JSONObject(json);
            JSONArray arr = root.optJSONArray("packs");
            if (arr == null) return list;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "").trim();
                if (id.isEmpty()) continue;
                if (!hasBundledPackAssets(am, id)) continue;
                PackInfo info = new PackInfo();
                info.id = sanitizeId(id);
                info.name = o.optString("name", "资源包 " + (i + 1));
                info.subtitle = o.optString("subtitle", "内置资源包");
                info.tag = o.optString("tag", "内置包 " + (i + 1));
                info.bundled = true;
                info.bundledSizeBytes = o.optLong("sizeBytes", 0L);
                info.bundledFingerprint = o.optString("fingerprint", "");
                list.add(info);
            }
        } catch (IOException | JSONException ignored) {
            // No bundled multi-pack manifest in this APK build
        }
        return list;
    }

    private static String readBundledDefaultPackId(AssetManager am) {
        try (InputStream is = am.open(ASSETS_MANIFEST)) {
            JSONObject root = new JSONObject(readStreamUtf8(is));
            return sanitizeId(root.optString("defaultPackId", ""));
        } catch (Exception ignored) {
            return "";
        }
    }

    private static boolean hasBundledPackAssets(AssetManager am, String packId) {
        try {
            String[] entries = am.list(ASSETS_PACKS_ROOT + "/" + packId);
            if (entries == null || entries.length == 0) return false;
            boolean hasProps = false;
            boolean hasData = false;
            for (String e : entries) {
                if ("properties".equalsIgnoreCase(e)) hasProps = true;
                if ("main.pak".equalsIgnoreCase(e) || "images".equalsIgnoreCase(e)
                        || "reanim".equalsIgnoreCase(e) || "compiled".equalsIgnoreCase(e)) {
                    hasData = true;
                }
            }
            return hasProps && hasData;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Migrates v0.2.0 root-level resources (extDir/main.pak + extDir/properties/) into packs/.
     */
    public static void migrateLegacyIfNeeded(Context context) {
        File extDir = getExtDir(context);
        if (extDir == null) return;
        if (!hasValidPackFiles(extDir)) return;

        boolean hasBundled = hasBundledPacks(context);
        String targetId = hasBundled ? "legacy_v2" : "pack1";
        File targetDir = getPackDir(context, targetId);
        if (targetDir == null || hasValidPackFiles(targetDir)) return;

        Log.i(TAG, "Migrating legacy v0.2.0 resources from root into packs/" + targetId);
        if (!targetDir.exists()) targetDir.mkdirs();

        String[] knownItems = {
            "main.pak", "properties", "images", "reanim", "particles", "sounds", "data", "compiled", "music"
        };
        for (String item : knownItems) {
            File src = new File(extDir, item);
            if (!src.exists()) continue;
            File dst = new File(targetDir, item);
            if (!src.renameTo(dst)) {
                try {
                    copyFileOrDir(src, dst);
                    deleteRecursive(src);
                } catch (IOException e) {
                    Log.w(TAG, "Failed migrating " + item + ": " + e.getMessage());
                }
            }
        }

        if (hasValidPackFiles(targetDir)) {
            CompatOverrideGenerator.generateIfNeeded(targetDir, false);
            CompatOverrideGenerator.EditionInfo ed = CompatOverrideGenerator.detectEdition(targetDir);
            writePackMeta(targetDir, targetId,
                    hasBundled ? "旧版已导入资源" : "资源包 1（已从旧版迁移）",
                    ed.label, false, "", ed.label, true);
            AppPackState state = loadState(context);
            if (state.activePackId == null || state.activePackId.isEmpty()) {
                state.activePackId = targetId;
                saveState(context, state);
            }
        }
    }

    public static List<PackInfo> listPacks(Context context) {
        AssetManager am = context.getAssets();
        Map<String, PackInfo> map = new LinkedHashMap<>();

        List<PackInfo> bundled = readBundledManifest(am);
        if (!bundled.isEmpty()) {
            for (PackInfo p : bundled) {
                map.put(p.id, p);
            }
        } else {
            // Clean APK: provide 3 ready-to-import slots so users can manage up to 3 editions freely
            map.put("pack1", makeDefaultSlot("pack1", "资源包 1 · 槽位一", "推荐导入：中文年度版 / 常用主力版本", "槽位 1"));
            map.put("pack2", makeDefaultSlot("pack2", "资源包 2 · 槽位二", "推荐导入：英文原版 1.2.0.1073 / 备选版本", "槽位 2"));
            map.put("pack3", makeDefaultSlot("pack3", "资源包 3 · 槽位三", "推荐导入：Steam 年度版 / 第三套改版资源", "槽位 3"));
        }

        // Discover any additional installed packs on disk (e.g. legacy_v2)
        File packsRoot = getPacksRootDir(context);
        if (packsRoot != null && packsRoot.isDirectory()) {
            File[] dirs = packsRoot.listFiles();
            if (dirs != null) {
                for (File d : dirs) {
                    if (!d.isDirectory()) continue;
                    String id = d.getName();
                    if (!map.containsKey(id) && hasValidPackFiles(d)) {
                        PackInfo extra = new PackInfo();
                        extra.id = id;
                        extra.name = "legacy_v2".equals(id) ? "旧版已导入资源" : ("自定义资源包 (" + id + ")");
                        extra.subtitle = "本地已导入资源";
                        extra.tag = "本地";
                        extra.bundled = false;
                        extra.isCustomImported = true;
                        map.put(id, extra);
                    }
                }
            }
        }

        // Enrich each pack with on-disk status & metadata
        for (PackInfo p : map.values()) {
            File dir = getPackDir(context, p.id);
            boolean validOnDisk = hasValidPackFiles(dir);
            JSONObject meta = readPackMeta(dir);
            p.extracted = validOnDisk;
            p.hasCompatXml = dir != null && new File(new File(dir, "properties"), "pvz-portable.xml").isFile();
            if (validOnDisk) {
                p.diskSizeBytes = computeDirSize(dir);
            }
            if (meta != null) {
                String metaName = meta.optString("name", "");
                String metaSub = meta.optString("subtitle", "");
                String metaEd = meta.optString("detectedEdition", "");
                boolean metaCustom = meta.optBoolean("customImported", false);
                String metaFp = meta.optString("fingerprint", "");

                if (!p.bundled && !metaName.isEmpty()) p.name = metaName;
                if (!p.bundled && !metaSub.isEmpty()) p.subtitle = metaSub;
                if (!metaEd.isEmpty()) p.detectedEdition = metaEd;
                p.isCustomImported = metaCustom;

                if (p.bundled && !metaCustom) {
                    // Check if bundled APK asset fingerprint was updated
                    if (p.bundledFingerprint != null && !p.bundledFingerprint.isEmpty()
                            && !p.bundledFingerprint.equals(metaFp)) {
                        p.needsReextract = true;
                    }
                }
            } else if (p.bundled && validOnDisk) {
                // Disk files exist without valid meta marker (e.g. interrupted extraction)
                p.needsReextract = true;
            }
            if (validOnDisk && (p.detectedEdition == null || p.detectedEdition.isEmpty())) {
                p.detectedEdition = CompatOverrideGenerator.detectEdition(dir).label;
            }
        }

        // Resolve active pack
        AppPackState state = loadState(context);
        String activeId = state.activePackId;
        if (activeId == null || activeId.isEmpty() || !map.containsKey(activeId)) {
            String defId = readBundledDefaultPackId(am);
            if (!defId.isEmpty() && map.containsKey(defId)) {
                activeId = defId;
            } else {
                // Pick first available pack, or first slot
                for (PackInfo p : map.values()) {
                    if (p.isAvailable()) {
                        activeId = p.id;
                        break;
                    }
                }
                if ((activeId == null || activeId.isEmpty()) && !map.isEmpty()) {
                    activeId = map.keySet().iterator().next();
                }
            }
            state.activePackId = activeId != null ? activeId : "";
            saveState(context, state);
        }

        for (PackInfo p : map.values()) {
            p.isActive = p.id.equals(activeId);
        }

        return new ArrayList<>(map.values());
    }

    private static PackInfo makeDefaultSlot(String id, String name, String subtitle, String tag) {
        PackInfo p = new PackInfo();
        p.id = id;
        p.name = name;
        p.subtitle = subtitle;
        p.tag = tag;
        p.bundled = false;
        return p;
    }

    public static PackInfo getActivePack(Context context) {
        List<PackInfo> packs = listPacks(context);
        for (PackInfo p : packs) {
            if (p.isActive) return p;
        }
        return packs.isEmpty() ? null : packs.get(0);
    }

    public static File getActivePackDir(Context context) {
        PackInfo active = getActivePack(context);
        if (active == null) return null;
        File dir = getPackDir(context, active.id);
        return hasValidPackFiles(dir) ? dir : null;
    }

    /**
     * Ensures the specified pack is extracted to disk and has compat XML ready.
     */
    public static boolean ensurePackReady(Context context, String packId, ProgressListener listener) {
        PackInfo target = null;
        for (PackInfo p : listPacks(context)) {
            if (p.id.equals(packId)) {
                target = p;
                break;
            }
        }
        if (target == null) return false;
        File packDir = getPackDir(context, target.id);
        if (packDir == null) return false;

        if (target.bundled && (!target.extracted || target.needsReextract)) {
            Log.i(TAG, "Extracting bundled pack " + target.id + " (" + target.name + ")");
            deleteRecursive(packDir);
            packDir.mkdirs();

            long totalBytes = target.bundledSizeBytes > 0 ? target.bundledSizeBytes : 1L;
            long[] copiedCounter = new long[]{0L};
            boolean ok = copyAssetTreeWithProgress(
                    context.getAssets(),
                    ASSETS_PACKS_ROOT + "/" + target.id,
                    packDir,
                    copiedCounter,
                    totalBytes,
                    listener);
            if (!ok || !hasValidPackFiles(packDir)) {
                Log.e(TAG, "Bundled pack extraction incomplete for " + target.id);
                return false;
            }
            CompatOverrideGenerator.generateIfNeeded(packDir, false);
            CompatOverrideGenerator.EditionInfo ed = CompatOverrideGenerator.detectEdition(packDir);
            writePackMeta(packDir, target.id, target.name, target.subtitle,
                    true, target.bundledFingerprint, ed.label, false);
            return true;
        }

        if (hasValidPackFiles(packDir)) {
            CompatOverrideGenerator.generateIfNeeded(packDir, false);
            return true;
        }
        return false;
    }

    /**
     * Marks packId as active and clears engine compiled cache64/cache32 if switching packs.
     * Shared userdata/ saves and custom_gameplay.json are ALWAYS preserved.
     *
     * @return true if engine cache was cleared due to switching packs.
     */
    public static boolean activatePackAndClearCacheIfChanged(Context context, String packId) {
        AppPackState state = loadState(context);
        boolean changedFromActive = state.activePackId != null
                && !state.activePackId.isEmpty()
                && !state.activePackId.equals(packId);
        boolean changedFromLaunched = state.lastLaunchedPackId != null
                && !state.lastLaunchedPackId.isEmpty()
                && !state.lastLaunchedPackId.equals(packId);

        boolean cleared = false;
        if (changedFromActive || changedFromLaunched) {
            clearEngineCache(getExtDir(context));
            cleared = true;
            Log.i(TAG, "Pack switched (" + state.activePackId + " -> " + packId + "), cleared cache64/cache32");
        }

        state.activePackId = packId;
        state.hasUserChosen = true;
        saveState(context, state);
        return cleared;
    }

    public static void markPackLaunched(Context context, String packId) {
        AppPackState state = loadState(context);
        if (state.lastLaunchedPackId != null
                && !state.lastLaunchedPackId.isEmpty()
                && !state.lastLaunchedPackId.equals(packId)) {
            clearEngineCache(getExtDir(context));
        }
        state.activePackId = packId;
        state.lastLaunchedPackId = packId;
        saveState(context, state);
    }

    public static void setSkipLobbyOnLaunch(Context context, boolean skip) {
        AppPackState state = loadState(context);
        state.skipLobbyOnLaunch = skip;
        saveState(context, state);
    }

    public static void saveCustomImportMeta(Context context, String packId, String displayName, File packDir) {
        CompatOverrideGenerator.EditionInfo ed = CompatOverrideGenerator.detectEdition(packDir);
        String name = (displayName != null && !displayName.trim().isEmpty()) ? displayName.trim() : ("已导入 · " + packId);
        writePackMeta(packDir, packId, name, ed.label, false, "custom_" + System.currentTimeMillis(), ed.label, true);
        // Clear engine cache since pack contents changed
        clearEngineCache(getExtDir(context));
    }

    /**
     * Removes extracted copies of bundled packs that are not currently active to reclaim storage.
     */
    public static long clearInactiveBundledExtractions(Context context) {
        long freed = 0L;
        for (PackInfo p : listPacks(context)) {
            if (p.bundled && !p.isActive && p.extracted && !p.isCustomImported) {
                File dir = getPackDir(context, p.id);
                if (dir != null && dir.exists()) {
                    freed += computeDirSize(dir);
                    deleteRecursive(dir);
                }
            }
        }
        return freed;
    }

    public static int countExtractedBundledInactive(Context context) {
        int count = 0;
        for (PackInfo p : listPacks(context)) {
            if (p.bundled && !p.isActive && p.extracted && !p.isCustomImported) {
                count++;
            }
        }
        return count;
    }

    public static void clearEngineCache(File extDir) {
        if (extDir == null) return;
        deleteRecursive(new File(extDir, "cache64"));
        deleteRecursive(new File(extDir, "cache32"));
    }

    /**
     * Terminates any lingering :game process so SDL3/libmain.so boots cleanly with the new -resdir.
     */
    public static void killGameProcessIfRunning(Context context) {
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return;
            List<ActivityManager.RunningAppProcessInfo> procs = am.getRunningAppProcesses();
            if (procs == null) return;
            String target = context.getPackageName() + ":game";
            for (ActivityManager.RunningAppProcessInfo info : procs) {
                if (target.equals(info.processName) && info.pid != Process.myPid()) {
                    Log.i(TAG, "Terminating previous :game process pid=" + info.pid);
                    Process.killProcess(info.pid);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "killGameProcessIfRunning skipped: " + e.getMessage());
        }
    }

    public static String formatSizeMb(long bytes) {
        if (bytes <= 0) return "0 MB";
        double mb = bytes / (1024.0 * 1024.0);
        if (mb < 1.0) {
            return String.format(Locale.US, "%.0f KB", bytes / 1024.0);
        }
        return String.format(Locale.US, "%.1f MB", mb);
    }

    public static void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        file.delete();
    }

    private static boolean copyAssetTreeWithProgress(
            AssetManager am, String assetPath, File destDir,
            long[] copiedCounter, long totalBytes, ProgressListener listener) {
        try {
            String[] list = am.list(assetPath);
            if (list == null || list.length == 0) return false;
            if (!destDir.exists()) destDir.mkdirs();
            for (String name : list) {
                if ("README.txt".equals(name)) continue;
                String childAsset = assetPath + "/" + name;
                String targetName = "Properties".equals(name) ? "properties"
                        : ("Main.pak".equalsIgnoreCase(name) ? "main.pak" : name);
                String[] sub = am.list(childAsset);
                if (sub != null && sub.length > 0) {
                    if (!copyAssetTreeWithProgress(am, childAsset, new File(destDir, targetName),
                            copiedCounter, totalBytes, listener)) {
                        return false;
                    }
                } else {
                    if (!copySingleAssetWithProgress(am, childAsset, new File(destDir, targetName),
                            copiedCounter, totalBytes, listener)) {
                        return false;
                    }
                }
            }
            return true;
        } catch (IOException e) {
            Log.e(TAG, "copyAssetTreeWithProgress failed: " + assetPath, e);
            return false;
        }
    }

    private static boolean copySingleAssetWithProgress(
            AssetManager am, String assetPath, File outFile,
            long[] copiedCounter, long totalBytes, ProgressListener listener) {
        File parent = outFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        long lastReport = 0L;
        try (InputStream in = am.open(assetPath);
             OutputStream out = new BufferedOutputStream(new FileOutputStream(outFile), BUFFER_SIZE)) {
            byte[] buf = new byte[BUFFER_SIZE];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                copiedCounter[0] += n;
                if (listener != null && (copiedCounter[0] - lastReport >= 512 * 1024 || copiedCounter[0] >= totalBytes)) {
                    lastReport = copiedCounter[0];
                    listener.onProgress(copiedCounter[0], totalBytes, outFile.getName());
                }
            }
            out.flush();
            if (listener != null) {
                listener.onProgress(copiedCounter[0], totalBytes, outFile.getName());
            }
            return true;
        } catch (IOException e) {
            Log.e(TAG, "copySingleAssetWithProgress failed: " + assetPath, e);
            return false;
        }
    }

    private static void writePackMeta(File packDir, String id, String name, String subtitle,
                                      boolean bundled, String fingerprint, String detectedEdition,
                                      boolean customImported) {
        JSONObject obj = new JSONObject();
        try {
            obj.put("id", id);
            obj.put("name", name != null ? name : id);
            obj.put("subtitle", subtitle != null ? subtitle : "");
            obj.put("bundled", bundled);
            obj.put("fingerprint", fingerprint != null ? fingerprint : "");
            obj.put("detectedEdition", detectedEdition != null ? detectedEdition : "");
            obj.put("customImported", customImported);
            obj.put("installedAt", System.currentTimeMillis());
            writeFileUtf8Atomic(new File(packDir, PACK_META_FILE), obj.toString(2));
        } catch (Exception e) {
            Log.w(TAG, "Failed writing pack meta: " + e.getMessage());
        }
    }

    private static JSONObject readPackMeta(File packDir) {
        if (packDir == null) return null;
        File f = new File(packDir, PACK_META_FILE);
        if (!f.isFile()) return null;
        try {
            return new JSONObject(readFileUtf8(f));
        } catch (Exception e) {
            return null;
        }
    }

    private static long computeDirSize(File dir) {
        if (dir == null || !dir.exists()) return 0L;
        if (dir.isFile()) return dir.length();
        long sum = 0L;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) sum += computeDirSize(f);
        }
        return sum;
    }

    private static void copyFileOrDir(File src, File dst) throws IOException {
        if (src.isDirectory()) {
            if (!dst.exists()) dst.mkdirs();
            File[] children = src.listFiles();
            if (children != null) {
                for (File c : children) {
                    copyFileOrDir(c, new File(dst, c.getName()));
                }
            }
        } else {
            File parent = dst.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (InputStream in = new FileInputStream(src);
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(dst), BUFFER_SIZE)) {
                byte[] buf = new byte[BUFFER_SIZE];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
            }
        }
    }

    private static String readFileUtf8(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file)) {
            return readStreamUtf8(fis);
        }
    }

    private static String readStreamUtf8(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void writeFileUtf8Atomic(File target, String content) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        File tmp = new File(parent, target.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
            fos.flush();
        }
        if (!tmp.renameTo(target)) {
            try (FileOutputStream fos = new FileOutputStream(target)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            tmp.delete();
        }
    }
}
