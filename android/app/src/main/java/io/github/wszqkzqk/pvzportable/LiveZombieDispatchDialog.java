/*
 * Lightweight floating in-game Live Zombie Dispatch / Clear / Pause controller.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public final class LiveZombieDispatchDialog {
    private static int lastRowIdx = 0; // 0 = random, 1..6 = row 0..5
    private static int lastZombiePos = 0;
    private static int lastCount = 5;

    private LiveZombieDispatchDialog() {}

    public static void show(Context context, Runnable onDismiss) {
        final float d = context.getResources().getDisplayMetrics().density;
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(true);

        LinearLayout shell = new LinearLayout(context);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));
        shell.setBackground(makeRect(0xF00B1610, 0xFF3E8E5A, 14 * d, 1.2f * d));

        // Header
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(context);
        title.setText("🧟 实时派遣与清场控制台");
        title.setTextColor(0xFFF0FDF4);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setTypeface(null, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnClose = makePill(context, "✕", 0xFF1A3224, 0xFF9AC4AA, d);
        btnClose.setOnClickListener(v -> dialog.dismiss());
        header.addView(btnClose);
        shell.addView(header);

        ScrollView sc = new ScrollView(context);
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, Math.round(8 * d), 0, Math.round(4 * d));
        sc.addView(body);
        shell.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Row selector
        body.addView(makeLabel(context, "1. 选择派遣哪一路", d));
        Spinner spRow = makeSpinner(context, CustomConfigCatalog.DISPATCH_ROW_NAMES, d);
        spRow.setSelection(Math.max(0, Math.min(CustomConfigCatalog.DISPATCH_ROW_NAMES.length - 1, lastRowIdx)));
        body.addView(spRow, makeRowLp(d));

        // Quick row chips
        HorizontalScrollView rowHsv = new HorizontalScrollView(context);
        rowHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout rowChips = new LinearLayout(context);
        rowChips.setOrientation(LinearLayout.HORIZONTAL);
        String[] shortRows = {"随机", "1路", "2路", "3路", "4路", "5路", "6路"};
        for (int i = 0; i < shortRows.length; i++) {
            final int idx = i;
            Button b = makePill(context, shortRows[i], 0xFF1A3224, 0xFF4DD0E1, d);
            b.setOnClickListener(v -> spRow.setSelection(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, Math.round(5 * d), 0);
            rowChips.addView(b, lp);
        }
        rowHsv.addView(rowChips);
        body.addView(rowHsv, makeMarginLp(d, 0, 4, 0, 8));

        // Zombie selector
        body.addView(makeLabel(context, "2. 选择派遣的具体僵尸", d));
        List<String> zLabels = new ArrayList<>();
        final int[] zIds = CustomConfigCatalog.SPAWNABLE_ZOMBIE_IDS;
        for (int zId : zIds) {
            CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.findZombie(zId);
            zLabels.add(info != null ? ("#" + zId + " " + info.name) : ("#" + zId));
        }
        Spinner spZombie = makeSpinner(context, zLabels.toArray(new String[0]), d);
        spZombie.setSelection(Math.max(0, Math.min(zIds.length - 1, lastZombiePos)));
        body.addView(spZombie, makeRowLp(d));

        // Quick popular zombie chips
        HorizontalScrollView zHsv = new HorizontalScrollView(context);
        zHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout zChips = new LinearLayout(context);
        zChips.setOrientation(LinearLayout.HORIZONTAL);
        int[] hotZIds = {0, 2, 4, 7, 12, 16, 22, 23, 32};
        String[] hotNames = {"普通", "路障", "铁桶", "橄榄", "冰车", "气球", "投篮", "巨人", "红眼"};
        for (int i = 0; i < hotZIds.length; i++) {
            final int targetId = hotZIds[i];
            Button b = makePill(context, hotNames[i], 0xFF1A3224, 0xFFFFB74D, d);
            b.setOnClickListener(v -> {
                for (int k = 0; k < zIds.length; k++) {
                    if (zIds[k] == targetId) {
                        spZombie.setSelection(k);
                        break;
                    }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, Math.round(5 * d), 0);
            zChips.addView(b, lp);
        }
        zHsv.addView(zChips);
        body.addView(zHsv, makeMarginLp(d, 0, 4, 0, 8));

        // Count selector
        body.addView(makeLabel(context, "3. 派遣数量（1 ~ 10000 只）", d));
        LinearLayout countRow = new LinearLayout(context);
        countRow.setOrientation(LinearLayout.HORIZONTAL);
        countRow.setGravity(Gravity.CENTER_VERTICAL);

        EditText etCount = new EditText(context);
        etCount.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCount.setText(String.valueOf(lastCount));
        etCount.setTextColor(0xFFF0FDF4);
        etCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        etCount.setGravity(Gravity.CENTER);
        etCount.setSingleLine(true);
        etCount.setBackground(makeRect(0xFF0A140E, 0xFF3E8E5A, 8 * d, 1f * d));
        etCount.setPadding(Math.round(8 * d), Math.round(5 * d), Math.round(8 * d), Math.round(5 * d));
        countRow.addView(etCount, new LinearLayout.LayoutParams(Math.round(84 * d), Math.round(34 * d)));

        HorizontalScrollView countHsv = new HorizontalScrollView(context);
        countHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout countPills = new LinearLayout(context);
        countPills.setOrientation(LinearLayout.HORIZONTAL);
        countPills.setGravity(Gravity.CENTER_VERTICAL);
        int[] quickCounts = {1, 5, 20, 100, 500, 2000};
        for (int qc : quickCounts) {
            Button b = makePill(context, qc + "只", 0xFF1A3224, 0xFFF0FDF4, d);
            b.setOnClickListener(v -> etCount.setText(String.valueOf(qc)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(32 * d));
            lp.setMargins(Math.round(5 * d), 0, 0, 0);
            countPills.addView(b, lp);
        }
        countHsv.addView(countPills);
        countRow.addView(countHsv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(countRow, makeMarginLp(d, 0, 2, 0, 10));

        // Primary Dispatch + Pause Toggle Row
        LinearLayout actRow1 = new LinearLayout(context);
        actRow1.setOrientation(LinearLayout.HORIZONTAL);

        Button btnSpawn = makeActionBtn(context, "🧟 立即派遣", 0xFF1E8449, Color.WHITE, d);
        btnSpawn.setOnClickListener(v -> {
            int rowSel = spRow.getSelectedItemPosition();
            int row = (rowSel <= 0) ? -1 : (rowSel - 1);
            int zPos = Math.max(0, Math.min(zIds.length - 1, spZombie.getSelectedItemPosition()));
            int zId = zIds[zPos];
            int cnt = 1;
            try {
                String rawCnt = etCount.getText().toString().trim();
                long parsed = Long.parseLong(rawCnt);
                cnt = (int) Math.max(1L, Math.min(10000L, parsed));
            } catch (Exception ignored) {
                try {
                    double dVal = Double.parseDouble(etCount.getText().toString().trim());
                    if (Double.isFinite(dVal)) {
                        cnt = (int) Math.max(1L, Math.min(10000L, Math.round(dVal)));
                    }
                } catch (Exception ignored2) {}
            }
            lastRowIdx = rowSel;
            lastZombiePos = zPos;
            lastCount = cnt;
            CustomConfigBridge.trySpawnZombies(row, zId, cnt);
            CustomConfigCatalog.ZombieInfo info = CustomConfigCatalog.findZombie(zId);
            String rowTxt = (row < 0) ? "随机路" : ("第" + (row + 1) + "路");
            Toast.makeText(context, "✓ 已向" + rowTxt + "派遣 " + cnt + " 只" + (info != null ? info.name : "僵尸"), Toast.LENGTH_SHORT).show();
        });
        actRow1.addView(btnSpawn, new LinearLayout.LayoutParams(0, Math.round(40 * d), 1.2f));

        final boolean[] isPaused = {CustomConfigBridge.tryIsPauseZombieSpawning(false)};
        Button btnPause = makeActionBtn(context, "", 0xFF3E2D12, 0xFFFFD54F, d);
        Runnable refreshPauseBtn = () -> {
            if (isPaused[0]) {
                btnPause.setText("▶ 恢复自动刷怪");
                btnPause.setBackground(makeRect(0xFF1D3B28, 0xFF2ECC71, 10 * d, 1f * d));
                btnPause.setTextColor(0xFFA5F3C4);
            } else {
                btnPause.setText("⏸ 暂停自动刷怪");
                btnPause.setBackground(makeRect(0xFF3E2D12, 0xFFFFB74D, 10 * d, 1f * d));
                btnPause.setTextColor(0xFFFFE082);
            }
        };
        refreshPauseBtn.run();
        btnPause.setOnClickListener(v -> {
            isPaused[0] = !isPaused[0];
            CustomConfigBridge.trySetPauseZombieSpawning(isPaused[0]);
            refreshPauseBtn.run();
            Toast.makeText(context, isPaused[0] ? "⏸ 已暂停自动波次派遣（可继续手动派遣）" : "▶ 已恢复自动波次派遣", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, Math.round(40 * d), 1.1f);
        plp.setMargins(Math.round(8 * d), 0, 0, 0);
        actRow1.addView(btnPause, plp);
        body.addView(actRow1, makeMarginLp(d, 0, 0, 0, 8));

        // Clear Lane + Clear All Row
        LinearLayout actRow2 = new LinearLayout(context);
        actRow2.setOrientation(LinearLayout.HORIZONTAL);

        Button btnClearRow = makeActionBtn(context, "🧹 清除选中路僵尸", 0xFF263544, 0xFF81D4FA, d);
        btnClearRow.setOnClickListener(v -> {
            int rowSel = spRow.getSelectedItemPosition();
            int row = (rowSel <= 0) ? -1 : (rowSel - 1);
            CustomConfigBridge.tryClearZombiesInRow(row);
            Toast.makeText(context, row < 0 ? "🧹 已清除全场所有僵尸" : ("🧹 已清除第 " + (row + 1) + " 路僵尸"), Toast.LENGTH_SHORT).show();
        });
        actRow2.addView(btnClearRow, new LinearLayout.LayoutParams(0, Math.round(38 * d), 1f));

        Button btnClearAll = makeActionBtn(context, "💥 清除全场僵尸", 0xFF421D1D, 0xFFFFAB91, d);
        btnClearAll.setOnClickListener(v -> {
            CustomConfigBridge.tryClearZombiesInRow(-1);
            Toast.makeText(context, "💥 已实时清除全场所有僵尸", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, Math.round(38 * d), 1f);
        clp.setMargins(Math.round(8 * d), 0, 0, 0);
        actRow2.addView(btnClearAll, clp);
        body.addView(actRow2);

        dialog.setContentView(shell);
        dialog.setOnDismissListener(di -> {
            if (onDismiss != null) onDismiss.run();
        });

        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            DisplayMetrics dm = context.getResources().getDisplayMetrics();
            int width = Math.min(Math.round(dm.widthPixels * 0.86f), Math.round(440 * d));
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.y = Math.round(14 * d);
            w.setAttributes(lp);
        }
        dialog.show();
    }

    private static TextView makeLabel(Context c, String text, float d) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextColor(0xFF9AC4AA);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, Math.round(2 * d), 0, Math.round(3 * d));
        return tv;
    }

    private static Spinner makeSpinner(Context c, String[] items, float d) {
        Spinner sp = new Spinner(c, Spinner.MODE_DIALOG);
        sp.setBackground(makeRect(0xFF0A140E, 0xFF3E8E5A, 8 * d, 1f * d));
        sp.setPadding(Math.round(10 * d), Math.round(4 * d), Math.round(10 * d), Math.round(4 * d));
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(c, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(0xFFF0FDF4);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                return tv;
            }
            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(position, convertView, parent);
                tv.setTextColor(0xFF1B2E22);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                tv.setPadding(Math.round(16 * d), Math.round(11 * d), Math.round(16 * d), Math.round(11 * d));
                return tv;
            }
        };
        sp.setAdapter(adapter);
        return sp;
    }

    private static Button makePill(Context c, String text, int bg, int fg, float d) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(fg);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.2f);
        b.setPadding(Math.round(9 * d), Math.round(3 * d), Math.round(9 * d), Math.round(3 * d));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setBackground(makeRect(bg, 0xFF244330, 12 * d, 0.8f * d));
        return b;
    }

    private static Button makeActionBtn(Context c, String text, int bg, int fg, float d) {
        Button b = new Button(c);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(fg);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.8f);
        b.setTypeface(null, Typeface.BOLD);
        b.setPadding(Math.round(8 * d), Math.round(5 * d), Math.round(8 * d), Math.round(5 * d));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setBackground(makeRect(bg, 0xFF3E8E5A, 10 * d, 1f * d));
        return b;
    }

    private static LinearLayout.LayoutParams makeRowLp(float d) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(38 * d));
    }

    private static LinearLayout.LayoutParams makeMarginLp(float d, int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Math.round(l * d), Math.round(t * d), Math.round(r * d), Math.round(b * d));
        return lp;
    }

    private static GradientDrawable makeRect(int fill, int stroke, float radiusPx, float strokePx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        g.setStroke(Math.max(1, Math.round(strokePx)), stroke);
        return g;
    }
}
