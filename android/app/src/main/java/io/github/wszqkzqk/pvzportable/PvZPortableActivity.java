/*
 * Copyright (C) 2026 Zhou Qiankang <wszqkzqk@qq.com>
 *
 * SPDX-License-Identifier: LGPL-3.0-or-later
 *
 * V3.0 Android Game Activity running in isolated :game process with dynamic -resdir / -savedir
 * support so multiple resource packs can be freely switched with zero stale native state.
 */

package io.github.wszqkzqk.pvzportable;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONObject;
import org.libsdl.app.SDLActivity;

import java.io.File;

public class PvZPortableActivity extends SDLActivity {
    private static final String TAG = "PvZPortable";
    public static final String EXTRA_PACK_ID = "pvz_pack_id";
    public static final String EXTRA_PACK_NAME = "pvz_pack_name";
    public static final String EXTRA_RES_DIR = "pvz_res_dir";
    public static final String EXTRA_SAVE_DIR = "pvz_save_dir";

    private OnBackInvokedCallback mBackCallback;
    private SurfaceHolder.Callback mRefreshSurfaceCallback;
    private float mDesiredSurfaceHz = 120.0f;
    private File mActiveResDir;
    private File mActiveSaveDir;
    private String mActivePackId;
    private String mActivePackName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        File extDir = getExternalFilesDir(null);
        if (extDir != null && !extDir.exists()) extDir.mkdirs();

        // Ensure default custom config & legacy migration
        BundledAssetsManager.ensureDefaultsAndBundledResources(this);

        // Resolve active resource pack directory (-resdir) and shared save directory (-savedir)
        Intent intent = getIntent();
        String extraRes = intent != null ? intent.getStringExtra(EXTRA_RES_DIR) : null;
        String extraSave = intent != null ? intent.getStringExtra(EXTRA_SAVE_DIR) : null;
        mActivePackId = intent != null ? intent.getStringExtra(EXTRA_PACK_ID) : null;
        mActivePackName = intent != null ? intent.getStringExtra(EXTRA_PACK_NAME) : null;

        mActiveSaveDir = (extraSave != null && !extraSave.isEmpty()) ? new File(extraSave) : extDir;
        if (extraRes != null && !extraRes.isEmpty()) {
            mActiveResDir = new File(extraRes);
        } else {
            ResourcePackManager.PackInfo active = ResourcePackManager.getActivePack(this);
            if (active != null) {
                mActivePackId = active.id;
                mActivePackName = active.name;
                mActiveResDir = ResourcePackManager.getPackDir(this, active.id);
            }
        }

        if (!ResourcePackManager.hasValidPackFiles(mActiveResDir)) {
            super.onCreate(savedInstanceState);
            Intent lobby = new Intent(this, ResourceImportActivity.class);
            lobby.putExtra(ResourceImportActivity.EXTRA_FORCE_LOBBY, true);
            startActivity(lobby);
            finish();
            return;
        }

        if (mActivePackId != null && !mActivePackId.isEmpty()) {
            ResourcePackManager.markPackLaunched(this, mActivePackId);
        }

        Log.i(TAG, "Launching pack [" + mActivePackId + " / " + mActivePackName + "] resdir="
                + mActiveResDir.getAbsolutePath() + " savedir="
                + (mActiveSaveDir != null ? mActiveSaveDir.getAbsolutePath() : "null"));

        super.onCreate(savedInstanceState);
        enableDisplayCutoutFullscreen();
        hideSystemUI();
        applyPreferredRefreshRateFromConfig();
        attachRefreshRateSurfaceHook();
        setupImeLayoutAdjustment();
        setupCustomFloatingButton();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            mBackCallback = this::dispatchBackToSdl;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                mBackCallback
            );
        }
    }

    @Override
    protected String[] getArguments() {
        if (mActiveResDir != null && mActiveSaveDir != null) {
            return new String[] {
                "-resdir", mActiveResDir.getAbsolutePath(),
                "-savedir", mActiveSaveDir.getAbsolutePath()
            };
        }
        return new String[0];
    }

    /**
     * Cleanly navigates back to the V3.0 pack selector lobby (main process)
     * and shuts down this :game process so switching resource packs boots a pristine engine.
     */
    public void openPackSwitcherAndExitGame() {
        Intent intent = new Intent(this, ResourceImportActivity.class);
        intent.putExtra(ResourceImportActivity.EXTRA_FORCE_LOBBY, true);
        intent.putExtra(ResourceImportActivity.EXTRA_FROM_GAME, true);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        finish();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(0);
        }, 180);
    }

    public String getActivePackDisplayName() {
        return (mActivePackName != null && !mActivePackName.isEmpty()) ? mActivePackName : "当前资源包";
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyPreferredRefreshRateFromConfig();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemUI();
            applyPreferredRefreshRateFromConfig();
        }
    }

    @Override
    public void onBackPressed() {
        dispatchBackToSdl();
    }

    @Override
    protected void onDestroy() {
        if (mRefreshSurfaceCallback != null && mSurface != null && mSurface.getHolder() != null) {
            mSurface.getHolder().removeCallback(mRefreshSurfaceCallback);
            mRefreshSurfaceCallback = null;
        }
        if (mBackCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(mBackCallback);
            mBackCallback = null;
        }
        super.onDestroy();
    }

    private Display getCurrentDisplaySafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Display d = getDisplay();
            if (d != null) return d;
        }
        WindowManager wm = getWindowManager();
        return wm != null ? wm.getDefaultDisplay() : null;
    }

    private void applyPreferredRefreshRateFromConfig() {
        try {
            JSONObject cfg = CustomConfigBridge.loadConfig(this, false);
            applyPreferredRefreshRate(cfg.optInt("targetFps", 120));
        } catch (Throwable t) {
            applyPreferredRefreshRate(120);
        }
    }

    public void applyPreferredRefreshRate(int targetFps) {
        try {
            Window window = getWindow();
            Display display = getCurrentDisplaySafely();
            if (window == null || display == null) return;

            Display.Mode current = display.getMode();
            Display.Mode[] modes = display.getSupportedModes();
            Display.Mode bestMode = current;
            float maxRate = current != null ? current.getRefreshRate() : 60.0f;

            if (current != null && modes != null && modes.length > 0) {
                int curW = current.getPhysicalWidth();
                int curH = current.getPhysicalHeight();
                for (Display.Mode m : modes) {
                    if (m.getPhysicalWidth() == curW && m.getPhysicalHeight() == curH) {
                        if (m.getRefreshRate() > maxRate) {
                            maxRate = m.getRefreshRate();
                        }
                    }
                }

                // Target highest Hz for unlimited (0) or >= maxRate; else lowest supported Hz >= targetFps
                boolean wantMax = (targetFps <= 0) || (targetFps >= Math.round(maxRate));
                Display.Mode candidate = null;
                for (Display.Mode m : modes) {
                    if (m.getPhysicalWidth() != curW || m.getPhysicalHeight() != curH) continue;
                    float r = m.getRefreshRate();
                    if (wantMax) {
                        if (candidate == null || r > candidate.getRefreshRate()) {
                            candidate = m;
                        }
                    } else {
                        if (r >= targetFps - 1.5f) {
                            if (candidate == null || r < candidate.getRefreshRate()) {
                                candidate = m;
                            }
                        }
                    }
                }
                if (candidate == null) {
                    for (Display.Mode m : modes) {
                        if (m.getPhysicalWidth() != curW || m.getPhysicalHeight() != curH) continue;
                        if (candidate == null || m.getRefreshRate() > candidate.getRefreshRate()) {
                            candidate = m;
                        }
                    }
                }
                if (candidate != null) {
                    bestMode = candidate;
                }
            }

            float chosenHz = bestMode != null ? bestMode.getRefreshRate() : maxRate;
            mDesiredSurfaceHz = chosenHz;

            WindowManager.LayoutParams lp = window.getAttributes();
            boolean changed = false;
            if (bestMode != null && lp.preferredDisplayModeId != bestMode.getModeId()) {
                lp.preferredDisplayModeId = bestMode.getModeId();
                changed = true;
            }
            if (Math.abs(lp.preferredRefreshRate - chosenHz) > 0.5f) {
                lp.preferredRefreshRate = chosenHz;
                changed = true;
            }
            if (changed) {
                window.setAttributes(lp);
                Log.i(TAG, "Requested high refresh rate mode: " + chosenHz + "Hz (targetFps=" + targetFps + ")");
            }

            applySurfaceFrameRate(chosenHz);
        } catch (Throwable t) {
            Log.w(TAG, "applyPreferredRefreshRate failed: " + t.getMessage());
        }
    }

    private void attachRefreshRateSurfaceHook() {
        if (mSurface == null || mSurface.getHolder() == null) return;
        if (mRefreshSurfaceCallback != null) return;
        mRefreshSurfaceCallback = new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder holder) {
                applySurfaceFrameRate(mDesiredSurfaceHz);
            }
            @Override
            public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
                applySurfaceFrameRate(mDesiredSurfaceHz);
            }
            @Override
            public void surfaceDestroyed(SurfaceHolder holder) {}
        };
        mSurface.getHolder().addCallback(mRefreshSurfaceCallback);
    }

    private void applySurfaceFrameRate(float desiredHz) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        try {
            if (mSurface == null || mSurface.getHolder() == null) return;
            Surface s = mSurface.getHolder().getSurface();
            if (s == null || !s.isValid()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                s.setFrameRate(desiredHz, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT, Surface.CHANGE_FRAME_RATE_ALWAYS);
            } else {
                s.setFrameRate(desiredHz, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
            }
        } catch (Throwable t) {
            Log.d(TAG, "Surface.setFrameRate skipped: " + t.getMessage());
        }
    }

    private void setupCustomFloatingButton() {
        if (mLayout == null) return;
        final float density = getResources().getDisplayMetrics().density;
        final int padH = Math.round(10 * density);
        final int padV = Math.round(6 * density);

        TextView btn = new TextView(this);
        btn.setText("⚙ 自定义");
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(padH, padV, padH, padV);
        btn.setAlpha(0.82f);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC1B5E20);
        bg.setCornerRadius(16 * density);
        bg.setStroke(Math.round(1 * density), 0xCCA5D6A7);
        btn.setBackground(bg);
        btn.setElevation(8 * density);

        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
            RelativeLayout.LayoutParams.WRAP_CONTENT,
            RelativeLayout.LayoutParams.WRAP_CONTENT
        );
        lp.addRule(RelativeLayout.ALIGN_PARENT_END);
        lp.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
        lp.setMargins(0, 0, Math.round(14 * density), Math.round(14 * density));

        final float touchSlop = 8 * density;
        btn.setOnTouchListener(new View.OnTouchListener() {
            private float downRawX, downRawY;
            private float dX, dY;
            private boolean dragging = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        dX = v.getX() - downRawX;
                        dY = v.getY() - downRawY;
                        dragging = false;
                        v.setAlpha(1.0f);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = Math.abs(event.getRawX() - downRawX);
                        float dy = Math.abs(event.getRawY() - downRawY);
                        if (!dragging && (dx > touchSlop || dy > touchSlop)) {
                            dragging = true;
                        }
                        if (dragging && mLayout != null) {
                            float maxX = Math.max(0f, mLayout.getWidth() - v.getWidth());
                            float maxY = Math.max(0f, mLayout.getHeight() - v.getHeight());
                            float nx = Math.max(0f, Math.min(maxX, event.getRawX() + dX));
                            float ny = Math.max(0f, Math.min(maxY, event.getRawY() + dY));
                            v.setX(nx);
                            v.setY(ny);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.setAlpha(0.82f);
                        if (!dragging) {
                            CustomSettingsDialog.show(PvZPortableActivity.this, true, PvZPortableActivity.this::hideSystemUI);
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        v.setAlpha(0.82f);
                        return true;
                    default:
                        return false;
                }
            }
        });

        mLayout.addView(btn, lp);

        // Secondary compact floating pill for 1-tap Live Zombie Dispatch / Pause / Clear
        TextView spawnBtn = new TextView(this);
        spawnBtn.setText("🧟 派遣");
        spawnBtn.setTextColor(Color.WHITE);
        spawnBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        spawnBtn.setGravity(Gravity.CENTER);
        spawnBtn.setPadding(padH, padV, padH, padV);
        spawnBtn.setAlpha(0.82f);

        GradientDrawable spawnBg = new GradientDrawable();
        spawnBg.setColor(0xCC4A2511);
        spawnBg.setCornerRadius(16 * density);
        spawnBg.setStroke(Math.round(1 * density), 0xCCFFB74D);
        spawnBtn.setBackground(spawnBg);
        spawnBtn.setElevation(8 * density);

        RelativeLayout.LayoutParams slp = new RelativeLayout.LayoutParams(
            RelativeLayout.LayoutParams.WRAP_CONTENT,
            RelativeLayout.LayoutParams.WRAP_CONTENT
        );
        slp.addRule(RelativeLayout.ALIGN_PARENT_END);
        slp.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
        slp.setMargins(0, 0, Math.round(14 * density), Math.round(54 * density));

        spawnBtn.setOnTouchListener(new View.OnTouchListener() {
            private float downRawX, downRawY;
            private float dX, dY;
            private boolean dragging = false;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        dX = v.getX() - downRawX;
                        dY = v.getY() - downRawY;
                        dragging = false;
                        v.setAlpha(1.0f);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = Math.abs(event.getRawX() - downRawX);
                        float dy = Math.abs(event.getRawY() - downRawY);
                        if (!dragging && (dx > touchSlop || dy > touchSlop)) {
                            dragging = true;
                        }
                        if (dragging && mLayout != null) {
                            float maxX = Math.max(0f, mLayout.getWidth() - v.getWidth());
                            float maxY = Math.max(0f, mLayout.getHeight() - v.getHeight());
                            float nx = Math.max(0f, Math.min(maxX, event.getRawX() + dX));
                            float ny = Math.max(0f, Math.min(maxY, event.getRawY() + dY));
                            v.setX(nx);
                            v.setY(ny);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.setAlpha(0.82f);
                        if (!dragging) {
                            LiveZombieDispatchDialog.show(PvZPortableActivity.this, PvZPortableActivity.this::hideSystemUI);
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        v.setAlpha(0.82f);
                        return true;
                    default:
                        return false;
                }
            }
        });

        mLayout.addView(spawnBtn, slp);
    }

    private void dispatchBackToSdl() {
        SDLActivity.onNativeKeyDown(KeyEvent.KEYCODE_BACK);
        SDLActivity.onNativeKeyUp(KeyEvent.KEYCODE_BACK);
    }

    private void enableDisplayCutoutFullscreen() {
        Window window = getWindow();
        if (window == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            window.setAttributes(lp);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(lp);
        }
    }

    private void hideSystemUI() {
        enableDisplayCutoutFullscreen();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Window window = getWindow();
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void setupImeLayoutAdjustment() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
            View content = findViewById(android.R.id.content);
            content.setOnApplyWindowInsetsListener((v, insets) -> {
                int shift = 0;
                if (insets.isVisible(WindowInsets.Type.ime()) && mTextEdit != null) {
                    int imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
                    View dummyEdit = mTextEdit;
                    if (dummyEdit.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
                        RelativeLayout.LayoutParams p = (RelativeLayout.LayoutParams) dummyEdit.getLayoutParams();
                        shift = Math.max(0, p.topMargin + p.height - (v.getHeight() - imeBottom));
                    }
                }
                mLayout.setTranslationY(-shift);
                return v.onApplyWindowInsets(insets);
            });
        } else {
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
        }
    }

    @Override
    protected String[] getLibraries() {
        return new String[]{"main"};
    }

    @Override
    public void setRequestedOrientation(int requestedOrientation) {
        if (requestedOrientation == android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
        }
        super.setRequestedOrientation(requestedOrientation);
    }
}
