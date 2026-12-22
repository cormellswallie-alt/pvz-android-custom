/*
 * JNI + Disk persistence bridge for PvZ Android Custom Gameplay Settings.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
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
    public static native boolean nativeUsingVulkan();
    public static native boolean nativeApplyConfigJson(String jsonStr);
    public static native String nativeGetConfigJson();
    public static native void nativeAddSun(long amount);
    public static native void nativeRefreshCooldowns();
    public static native void nativeSkipToNextWave();
    public static native void nativeKillAllZombies();
    public static native void nativeClearZombiesInRow(int row);
    public static native void nativeSpawnZombies(int row, int zombieType, int count);
    public static native void nativeSetPauseZombieSpawning(boolean paused);
    public static native boolean nativeIsPauseZombieSpawning();
    public static native void nativeHealAllPlants();
    public static native void nativeRestartLevel();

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
            obj.put("stretchFullscreen", false);
            obj.put("displayScaleMode", 0);
            obj.put("renderBackend", 0);
            obj.put("renderSharpness", 1);
            obj.put("targetFps", 120);
            obj.put("vsyncMode", 0);
            obj.put("renderInterpolation", true);
            obj.put("showFpsOverlay", true);
            obj.put("gameplayMode", 0);

            // Level & economy rules
            obj.put("initialSun", -1);
            obj.put("unlimitedSun", false);
            obj.put("sunCap", 9990);
            obj.put("gameSpeed", 1.0);
            obj.put("autoCollectSun", false);
            obj.put("noCooldown", false);
            obj.put("cooldownMult", 1.0);
            obj.put("sunDropIntervalMult", 1.0);
            obj.put("sunValuePercent", 100);
            obj.put("seedSlotsOverride", 0);

            // Detailed level rules
            obj.put("exactWaveCount", 0);
            obj.put("waveCountMult", 1.0);
            obj.put("waveDensityMult", 1.0);
            obj.put("firstWaveDelayMult", 1.0);
            obj.put("waveIntervalMult", 1.0);
            obj.put("zombieSpawnPoolMode", 0);
            obj.put("customZombieTypes", new JSONArray());
            obj.put("customMapBackground", -1);
            obj.put("customSpawnRowMask", 63);
            obj.put("rowZombieTypes", new JSONObject());
            obj.put("pauseZombieSpawning", false);
            obj.put("showPlantStackHud", true);
            obj.put("freePlantAnywhere", false);
            obj.put("disableFog", false);
            obj.put("disableGraves", false);
            obj.put("infiniteMowers", false);

            // Global plant base stats
            obj.put("plantCostMult", 1.0);
            obj.put("plantHpMult", 1.0);
            obj.put("plantDamageMult", 1.0);
            obj.put("plantFireRateMult", 1.0);
            obj.put("plantAttackIntervalSec", 0.0);

            // Global plant advanced mechanics
            obj.put("plantFireRateScalePerShot", 1.0);
            obj.put("plantFireRateAddPerShot", 0.0);
            obj.put("plantMaxFireRateMult", 100.0);
            obj.put("plantDamageScalePerShot", 1.0);
            obj.put("plantDamageAddPerShot", 0.0);
            obj.put("plantMaxDamageMult", 500.0);
            obj.put("plantGrowthTriggerMode", 0);
            obj.put("plantGrowthFormulaMode", 0);
            obj.put("plantFireRateBasePctPerStack", 0.0);
            obj.put("plantDamageBasePctPerStack", 0.0);
            obj.put("plantFireRateRefValue", 1.0);
            obj.put("plantFireRateRefPctPerStack", 0.0);
            obj.put("plantDamageRefValue", 1.0);
            obj.put("plantDamageRefPctPerStack", 0.0);
            obj.put("plantGrowthCooldownSec", 0.0);
            obj.put("plantShotsPerStack", 1);
            obj.put("plantCritChancePct", 0);
            obj.put("plantCritDamageMult", 2.0);
            obj.put("plantMultishotCount", 1);
            obj.put("plantPierceCount", 0);
            obj.put("plantSplashRadius", 0);
            obj.put("plantSplashDamagePct", 50);
            obj.put("plantBonusEffect", 0);
            obj.put("plantRegenPerSec", 0);
            obj.put("plantExplodeOnDeath", false);

            // Global zombie stats
            obj.put("zombieHpMult", 1.0);
            obj.put("zombieSpeedMult", 1.0);
            obj.put("zombieDamageMult", 1.0);
            obj.put("plantSlot2Enabled", false);
            obj.put("globalPlantSlot2", new JSONObject());

            obj.put("plants", new JSONObject());
            obj.put("plantsSlot2", new JSONObject());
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

    public static boolean tryAddSun(long amount) {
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

    public static boolean trySkipToNextWave() {
        try {
            nativeSkipToNextWave();
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static boolean tryKillAllZombies() {
        try {
            nativeKillAllZombies();
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static boolean tryClearZombiesInRow(int row) {
        try {
            nativeClearZombiesInRow(row);
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static boolean trySpawnZombies(int row, int zombieType, int count) {
        try {
            nativeSpawnZombies(row, zombieType, count);
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static boolean trySetPauseZombieSpawning(boolean paused) {
        try {
            nativeSetPauseZombieSpawning(paused);
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static boolean tryIsPauseZombieSpawning(boolean fallback) {
        try {
            return nativeIsPauseZombieSpawning();
        } catch (UnsatisfiedLinkError e) {
            return fallback;
        }
    }

    public static boolean tryHealAllPlants() {
        try {
            nativeHealAllPlants();
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static boolean tryRestartLevel() {
        try {
            nativeRestartLevel();
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    public static JSONObject ensureAllKeys(JSONObject src) {
        JSONObject def = createDefaultConfig();
        if (src == null) return def;
        try {
            JSONObject out = new JSONObject(def.toString());
            java.util.Iterator<String> it = src.keys();
            while (it.hasNext()) {
                String k = it.next();
                out.put(k, src.get(k));
            }
            if (!src.has("displayScaleMode") && src.has("stretchFullscreen") && !src.optBoolean("stretchFullscreen", true)) {
                out.put("displayScaleMode", 2);
            }
            out.put("stretchFullscreen", out.optInt("displayScaleMode", 0) == 3);
            if (out.optJSONArray("customZombieTypes") == null) out.put("customZombieTypes", new JSONArray());
            if (out.optJSONObject("rowZombieTypes") == null) out.put("rowZombieTypes", new JSONObject());
            if (out.optJSONObject("globalPlantSlot2") == null) out.put("globalPlantSlot2", new JSONObject());
            if (out.optJSONObject("plants") == null) out.put("plants", new JSONObject());
            if (out.optJSONObject("plantsSlot2") == null) out.put("plantsSlot2", new JSONObject());
            if (out.optJSONObject("zombies") == null) out.put("zombies", new JSONObject());
            return out;
        } catch (JSONException e) {
            return def;
        }
    }
}
