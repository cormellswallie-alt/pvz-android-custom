/*
 * JNI + Disk persistence bridge for PvZ Android Custom Gameplay Settings.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import android.content.Context;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class CustomConfigBridge {
    private static final String TAG = "PvzCustomConfig";
    public static final String CONFIG_FILENAME = "custom_gameplay.json";

    private CustomConfigBridge() {}

    // Native JNI methods exported from libmain.so
    public static native boolean nativeApplyConfigJson(String jsonStr);
    public static native String nativeGetConfigJson();
    public static native void nativeAddSun(int amount);
    public static native void nativeRefreshCooldowns();

    public static File getConfigFile(Context context) {
        File dir = context.getExternalFilesDir(null);
        if (dir != null && !dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, CONFIG_FILENAME);
    }

    public static JSONObject createDefaultConfig() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("enabled", true);
            obj.put("stretchFullscreen", true);
            obj.put("gameplayMode", 0);
            obj.put("initialSun", -1);
            obj.put("gameSpeed", 1.0);
            obj.put("autoCollectSun", false);
            obj.put("noCooldown", false);
            obj.put("cooldownMult", 1.0);
            obj.put("sunDropIntervalMult", 1.0);
            obj.put("sunValuePercent", 100);
            obj.put("seedSlotsOverride", 0);
            obj.put("waveDensityMult", 1.0);
            obj.put("waveCountMult", 1.0);

            obj.put("plantCostMult", 1.0);
            obj.put("plantHpMult", 1.0);
            obj.put("plantDamageMult", 1.0);
            obj.put("plantFireRateMult", 1.0);

            obj.put("zombieHpMult", 1.0);
            obj.put("zombieSpeedMult", 1.0);
            obj.put("zombieDamageMult", 1.0);

            obj.put("plants", new JSONObject());
            obj.put("zombies", new JSONObject());
        } catch (JSONException ignored) {}
        return obj;
    }

    public static JSONObject loadConfig(Context context, boolean tryNativeFirst) {
        if (tryNativeFirst) {
            try {
                String nativeJson = nativeGetConfigJson();
                if (nativeJson != null && !nativeJson.trim().isEmpty()) {
                    return ensureAllKeys(new JSONObject(nativeJson));
                }
            } catch (UnsatisfiedLinkError | JSONException e) {
                Log.d(TAG, "Native config read unavailable, falling back to disk: " + e.getMessage());
            }
        }

        File file = getConfigFile(context);
        if (file.exists() && file.isFile()) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                return ensureAllKeys(new JSONObject(sb.toString()));
            } catch (IOException | JSONException e) {
                Log.w(TAG, "Failed to read custom config file: " + e.getMessage());
            }
        }
        return createDefaultConfig();
    }

    public static boolean saveAndApply(Context context, JSONObject config, boolean applyToNative) {
        JSONObject normalized = ensureAllKeys(config);
        String jsonStr;
        try {
            jsonStr = normalized.toString(2);
        } catch (JSONException e) {
            jsonStr = normalized.toString();
        }

        boolean diskOk = false;
        File file = getConfigFile(context);
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(jsonStr.getBytes(StandardCharsets.UTF_8));
            fos.flush();
            diskOk = true;
        } catch (IOException e) {
            Log.e(TAG, "Failed to write custom config file", e);
        }

        boolean nativeOk = true;
        if (applyToNative) {
            try {
                nativeOk = nativeApplyConfigJson(jsonStr);
            } catch (UnsatisfiedLinkError e) {
                Log.d(TAG, "Native apply skipped (engine not loaded): " + e.getMessage());
            }
        }
        return diskOk && nativeOk;
    }

    public static boolean tryAddSun(int amount) {
        try {
            nativeAddSun(amount);
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static boolean tryRefreshCooldowns() {
        try {
            nativeRefreshCooldowns();
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    private static JSONObject ensureAllKeys(JSONObject src) {
        JSONObject def = createDefaultConfig();
        if (src == null) return def;
        try {
            JSONObject out = new JSONObject(def.toString());
            java.util.Iterator<String> it = src.keys();
            while (it.hasNext()) {
                String k = it.next();
                out.put(k, src.get(k));
            }
            if (out.optJSONObject("plants") == null) out.put("plants", new JSONObject());
            if (out.optJSONObject("zombies") == null) out.put("zombies", new JSONObject());
            return out;
        } catch (JSONException e) {
            return def;
        }
    }
}
