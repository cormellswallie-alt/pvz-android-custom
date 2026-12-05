/*
 * Auto-extracts bundled default configuration, migrates v0.2.0 legacy resources into V3.0 packs/,
 * and retains compatibility with legacy single-pack assets/game_resources/.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class BundledAssetsManager {
    private static final String TAG = "PvzBundledAssets";
    private static final String DEFAULTS_ASSET_DIR = "pvz_defaults";
    private static final String LEGACY_RESOURCES_ASSET_DIR = "game_resources";

    private BundledAssetsManager() {}

    public static final class EnsureResult {
        public boolean extractedDefaultConfig;
        public boolean extractedBundledGameResources;
        public boolean generatedCompatOverrides;
    }

    public static EnsureResult ensureDefaultsAndBundledResources(Context context) {
        EnsureResult result = new EnsureResult();
        File extDir = context.getExternalFilesDir(null);
        if (extDir == null) return result;
        if (!extDir.exists()) extDir.mkdirs();

        AssetManager am = context.getAssets();

        // 1. Ensure default custom_gameplay.json is deployed on first launch
        File configFile = new File(extDir, CustomConfigBridge.CONFIG_FILENAME);
        if (!configFile.exists()) {
            if (copySingleAsset(am, DEFAULTS_ASSET_DIR + "/" + CustomConfigBridge.CONFIG_FILENAME, configFile)) {
                result.extractedDefaultConfig = true;
                Log.i(TAG, "Deployed bundled default custom_gameplay.json");
            }
        }

        // 2. Migrate any v0.2.0 root resources into packs/
        ResourcePackManager.migrateLegacyIfNeeded(context);

        // 3. Backward-compatibility: if APK uses legacy game_resources/ and no multi-pack manifest exists
        if (!ResourcePackManager.hasBundledPacks(context) && hasLegacyBundledGameResources(am)) {
            File pack1Dir = ResourcePackManager.getPackDir(context, "pack1");
            if (pack1Dir != null && !ResourcePackManager.hasValidPackFiles(pack1Dir)) {
                Log.i(TAG, "Legacy bundled game_resources detected; extracting into packs/pack1...");
                if (copyAssetTree(am, LEGACY_RESOURCES_ASSET_DIR, pack1Dir)) {
                    result.extractedBundledGameResources = ResourcePackManager.hasValidPackFiles(pack1Dir);
                    if (result.extractedBundledGameResources) {
                        CompatOverrideGenerator.Result compat = CompatOverrideGenerator.generateIfNeeded(pack1Dir, false);
                        result.generatedCompatOverrides = compat.generated;
                        ResourcePackManager.saveCustomImportMeta(context, "pack1", "内置资源包", pack1Dir);
                    }
                }
            }
        }

        return result;
    }

    public static boolean hasGameResources(File dir) {
        return ResourcePackManager.hasValidPackFiles(dir);
    }

    public static boolean hasLegacyBundledGameResources(AssetManager am) {
        try {
            String[] entries = am.list(LEGACY_RESOURCES_ASSET_DIR);
            if (entries == null) return false;
            boolean hasPak = false;
            boolean hasProps = false;
            for (String e : entries) {
                if ("main.pak".equalsIgnoreCase(e)) hasPak = true;
                if ("properties".equalsIgnoreCase(e)) hasProps = true;
            }
            return hasPak && hasProps;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean copyAssetTree(AssetManager am, String assetPath, File destDir) {
        try {
            String[] list = am.list(assetPath);
            if (list == null || list.length == 0) {
                return false;
            }
            if (!destDir.exists()) destDir.mkdirs();
            for (String name : list) {
                if ("README.txt".equals(name)) continue;
                String childAsset = assetPath + "/" + name;
                String targetName = "Properties".equals(name) ? "properties" : name;
                String[] sub = am.list(childAsset);
                if (sub != null && sub.length > 0) {
                    copyAssetTree(am, childAsset, new File(destDir, targetName));
                } else {
                    copySingleAsset(am, childAsset, new File(destDir, targetName));
                }
            }
            return true;
        } catch (IOException e) {
            Log.e(TAG, "Failed extracting asset tree " + assetPath, e);
            return false;
        }
    }

    private static boolean copySingleAsset(AssetManager am, String assetPath, File outFile) {
        File parent = outFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        try (InputStream in = am.open(assetPath);
             FileOutputStream out = new FileOutputStream(outFile)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.flush();
            return true;
        } catch (IOException e) {
            Log.w(TAG, "Failed copying asset " + assetPath + ": " + e.getMessage());
            return false;
        }
    }
}
