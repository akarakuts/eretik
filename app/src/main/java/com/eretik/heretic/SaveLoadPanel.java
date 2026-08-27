// Eretik — Heretic port for Android
// Copyright (C) 2026 Aleksey Karakuts
//
// This program is free software; you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation; either version 2 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License along
// with this program; if not, see <https://www.gnu.org/licenses/>.

package com.eretik.heretic;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.text.DateFormat;
import java.util.Date;

/**
 * Full-screen save/load slot panel over the SDL surface.
 * Slot names come from the first 24 bytes of {@code hticsavN.hsg}.
 */
final class SaveLoadPanel extends LinearLayout {

    enum Kind { SAVE, LOAD }

    private static final int SAVE_STRING_SIZE = 24;
    private static final int BG = 0xE0101218;
    private static final int ROW_BG = 0x40FFFFFF;
    private static final int ROW_DISABLED = 0x20FFFFFF;
    private static final int ACCENT = 0xFFE8C090;

    private static SaveLoadPanel visible;

    private final Activity activity;
    private final File saveDir;
    private final Kind kind;
    private final DateFormat dateFormat;

    static void show(Activity activity, File saveDir, Kind kind) {
        hide();
        View content = SDLActivity.getContentView();
        if (!(content instanceof RelativeLayout) || saveDir == null) {
            return;
        }
        SaveLoadPanel panel = new SaveLoadPanel(activity, saveDir, kind);
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        ((RelativeLayout) content).addView(panel, lp);
        visible = panel;
        SaveLoadNative.setPaused(true);
    }

    static void hide() {
        if (visible == null) {
            return;
        }
        ViewGroup parent = (ViewGroup) visible.getParent();
        if (parent != null) {
            parent.removeView(visible);
        }
        visible = null;
        SaveLoadNative.setPaused(false);
    }

    private SaveLoadPanel(Activity activity, File saveDir, Kind kind) {
        super(activity);
        this.activity = activity;
        this.saveDir = saveDir;
        this.kind = kind;
        this.dateFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        setOrientation(VERTICAL);
        setBackgroundColor(BG);
        setClickable(true);
        int pad = dp(12);
        setPadding(pad, pad, pad, pad);
        rebuild();
    }

    private void rebuild() {
        removeAllViews();
        boolean canSave = SaveLoadNative.canSave();

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(
                kind == Kind.SAVE ? "Сохранить" : "Загрузить",
                20, true);
        header.addView(title, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        TextView close = label("Закрыть", 16, true);
        close.setTextColor(ACCENT);
        close.setPadding(dp(12), dp(8), 0, dp(8));
        close.setClickable(true);
        close.setOnClickListener(v -> hide());
        header.addView(close);
        addView(header);

        if (kind == Kind.SAVE && !canSave) {
            TextView hint = label("Сохранять можно только во время игры на уровне", 13, false);
            hint.setPadding(0, 0, 0, dp(6));
            addView(hint);
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(VERTICAL);
        scroll.addView(list, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(scroll, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (kind == Kind.LOAD) {
            File auto = new File(saveDir, SaveLoadNative.fileName(SaveLoadNative.AUTO_SLOT));
            if (auto.isFile() && auto.length() > SAVE_STRING_SIZE) {
                list.addView(row("Продолжить", describe(auto), true, v -> {
                    boolean ok = SaveLoadNative.loadAuto();
                    hide();
                    if (!ok) {
                        toast("Не удалось загрузить");
                    }
                }));
            }
        }

        for (int i = 0; i < SaveLoadNative.SLOT_COUNT; i++) {
            final int slot = i;
            File file = new File(saveDir, SaveLoadNative.fileName(slot));
            boolean occupied = file.isFile() && file.length() > SAVE_STRING_SIZE;
            String caption = "Слот " + (slot + 1);
            String detail = occupied ? describe(file) : "Пусто";

            if (kind == Kind.SAVE) {
                boolean enabled = canSave;
                list.addView(row(caption, detail, enabled, v -> {
                    if (occupied) {
                        confirmOverwrite(slot);
                    } else {
                        doSave(slot);
                    }
                }));
            } else {
                list.addView(row(caption, detail, occupied, v -> {
                    boolean ok = SaveLoadNative.loadSlot(slot);
                    hide();
                    if (!ok) {
                        toast("Не удалось загрузить");
                    }
                }));
            }
        }
    }

    private void confirmOverwrite(int slot) {
        new AlertDialog.Builder(activity)
                .setMessage("Перезаписать слот " + (slot + 1) + "?")
                .setPositiveButton("Да", (d, w) -> doSave(slot))
                .setNegativeButton("Нет", null)
                .show();
    }

    private void doSave(int slot) {
        boolean ok = SaveLoadNative.saveSlot(slot);
        hide();
        if (!ok) {
            toast("Не удалось сохранить");
        }
    }

    private View row(String title, String detail, boolean enabled, OnClickListener click) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(enabled ? ROW_BG : ROW_DISABLED);
        int padH = dp(12);
        int padV = dp(8);
        row.setPadding(padH, padV, padH, padV);
        row.setMinimumHeight(dp(48));
        row.setEnabled(enabled);
        row.setClickable(enabled);
        if (enabled) {
            row.setOnClickListener(click);
        }
        TextView t = label(title, 15, true);
        TextView d = label(detail, 13, false);
        d.setGravity(Gravity.END);
        d.setMaxLines(1);
        d.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(t, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        row.addView(d, new LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        LayoutParams lp = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(4);
        row.setLayoutParams(lp);
        return row;
    }

    private TextView label(String text, int sp, boolean bold) {
        TextView v = new TextView(activity);
        v.setText(text);
        v.setTextColor(Color.WHITE);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTypeface(Typeface.SANS_SERIF, bold ? Typeface.BOLD : Typeface.NORMAL);
        v.setGravity(Gravity.START);
        return v;
    }

    private String describe(File file) {
        String name = readDescription(file);
        String when = dateFormat.format(new Date(file.lastModified()));
        if (name.isEmpty()) {
            return when;
        }
        return name + "  ·  " + when;
    }

    private static String readDescription(File file) {
        byte[] buf = new byte[SAVE_STRING_SIZE];
        try (FileInputStream in = new FileInputStream(file)) {
            int n = in.read(buf);
            if (n <= 0) {
                return "";
            }
            int end = 0;
            while (end < n && buf[end] != 0) {
                end++;
            }
            return new String(buf, 0, end, Charset.forName("US-ASCII")).trim();
        } catch (IOException e) {
            return "";
        }
    }

    private void toast(String msg) {
        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }
}
