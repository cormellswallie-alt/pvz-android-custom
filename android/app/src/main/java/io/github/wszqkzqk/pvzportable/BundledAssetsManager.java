/*
 * Auto-extracts bundled default configuration and optional packaged game assets from APK assets.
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
    private static final String RESOURCES_ASSET_DIR = "game_resources";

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

        // 2. If APK contains bundled game_resources/main.pak and external resources are missing, auto-extract
        if (!hasGameResources(extDir) && hasBundledGameResources(am)) {
            Log.i(TAG, "Bundled game resources detected in APK assets; extracting...");
            if (copyAssetTree(am, RESOURCES_ASSET_DIR, extDir)) {
                result.extractedBundledGameResources = hasGameResources(extDir);
                Log.i(TAG, "Bundled game resources extracted: " + result.extractedBundledGameResources);
            }
        }

        // 3. Auto-generate Chinese/Steam GOTY compatibility XML override if needed
        if (hasGameResources(extDir)) {
            CompatOverrideGenerator.Result compat = CompatOverrideGenerator.generateIfNeeded(extDir, false);
            result.generatedCompatOverrides = compat.generated;
        }

        return result;
    }

    public static boolean hasGameResources(File dir) {
        if (dir == null || !dir.isDirectory()) return false;
        File pak = new File(dir, "main.pak");
        File props = new File(dir, "properties");
        return pak.exists() && props.isDirectory();
    }

    public static boolean hasBundledGameResources(AssetManager am) {
        try {
            String[] entries = am.list(RESOURCES_ASSET_DIR);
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
