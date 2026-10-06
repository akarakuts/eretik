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

import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Seeds the engine config files with gamepad settings that cannot be
 * changed from any in-game menu. The engine reads these files once at
 * startup ({@code M_LoadDefaults}) and rewrites them on exit
 * ({@code M_SaveDefaults}), so this must run before SDL starts.
 *
 * Crispy Heretic only opens a gamepad when {@code use_joystick} and
 * {@code use_gamepad} are 1 and {@code joystick_guid} is non-empty
 * (see {@code i_joystick.c}). A placeholder GUID matches no device, so the
 * engine falls back to the first SDL_GameController-compatible gamepad and
 * then saves the real GUID back. When no gamepad is connected the engine
 * just prints "No gamepad found" and runs without it.
 *
 * Virtual button indices follow SDL_GameControllerButton:
 * 0=A 1=B 2=X 3=Y 4=Back 6=Start 7=L3 8=R3 9=LB 10=RB,
 * 11..14=D-pad Up/Down/Left/Right. Axes follow SDL_GameControllerAxis:
 * 0=LeftX 1=LeftY 2=RightX 3=RightY.
 */
final class GamepadConfig {

    private static final String TAG = "Heretic";

    /** Non-empty GUID that matches nothing, forcing "first gamepad found". */
    private static final String PLACEHOLDER_GUID =
            "00000000000000000000000000000000";

    private static final class Rule {
        final String key;
        final String value;
        /**
         * Replace an existing value only while it still equals this engine
         * default; {@code null} forces the value unconditionally. Values a
         * user may have edited by hand are left alone.
         */
        final String onlyIfDefault;
        final boolean quoted;

        Rule(String key, String value, String onlyIfDefault, boolean quoted) {
            this.key = key;
            this.value = value;
            this.onlyIfDefault = onlyIfDefault;
            this.quoted = quoted;
        }
    }

    // default.cfg: only the master switch lives here; the four basic
    // buttons already default to fire=A, strafe=B, speed=X, use=Y.
    private static final Rule[] MAIN_RULES = {
            new Rule("use_joystick", "1", null, false),
    };

    // extra.cfg
    private static final Rule[] EXTRA_RULES = {
            new Rule("use_gamepad", "1", null, false),
            new Rule("use_analog", "1", null, false),
            new Rule("joystick_guid", PLACEHOLDER_GUID, "", true),
            // Twin-stick layout: left stick moves and strafes,
            // right stick turns and looks up/down.
            new Rule("joystick_x_axis", "2", "0", false),
            new Rule("joystick_strafe_axis", "0", "-1", false),
            new Rule("joystick_look_axis", "3", "-1", false),
            new Rule("joyb_menu_activate", "6", "-1", false),
            new Rule("joyb_toggle_automap", "4", "-1", false),
            new Rule("joyb_prevweapon", "9", "-1", false),
            new Rule("joyb_nextweapon", "10", "-1", false),
            new Rule("joyb_useartifact", "11", "-1", false),
            new Rule("joyb_invleft", "13", "-1", false),
            new Rule("joyb_invright", "14", "-1", false),
            new Rule("joyb_flyup", "7", "-1", false),
            new Rule("joyb_flydown", "8", "-1", false),
    };

    private GamepadConfig() {}

    /** Applies the gamepad rules to default.cfg and extra.cfg in filesDir. */
    static void apply(File filesDir) {
        try {
            applyRules(new File(filesDir, "default.cfg"), MAIN_RULES);
            applyRules(new File(filesDir, "extra.cfg"), EXTRA_RULES);
        } catch (IOException e) {
            // Seeding is best-effort; the game must start anyway.
            Log.w(TAG, "Failed to seed gamepad config", e);
        }
    }

    private static void applyRules(File file, Rule[] rules) throws IOException {
        List<String> lines = new ArrayList<>();
        if (file.isFile()) {
            lines = readLines(file);
        }

        boolean[] handled = new boolean[rules.length];
        boolean changed = false;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String trimmed = line.trim();
            int split = firstWhitespace(trimmed);
            if (split <= 0) {
                continue;
            }
            String key = trimmed.substring(0, split);
            String existing = unquote(trimmed.substring(split).trim());

            for (int r = 0; r < rules.length; r++) {
                Rule rule = rules[r];
                if (handled[r] || !rule.key.equals(key)) {
                    continue;
                }
                handled[r] = true;
                if ((rule.onlyIfDefault == null
                        || rule.onlyIfDefault.equals(existing))
                        && !rule.value.equals(existing)) {
                    lines.set(i, format(rule));
                    changed = true;
                }
                break;
            }
        }

        for (int r = 0; r < rules.length; r++) {
            if (!handled[r]) {
                lines.add(format(rules[r]));
                changed = true;
            }
        }

        if (changed) {
            writeLines(file, lines);
            Log.i(TAG, "Updated gamepad settings in " + file.getName());
        }
    }

    private static List<String> readLines(File file) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }
        return lines;
    }

    private static void writeLines(File file, List<String> lines)
            throws IOException {
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(file), StandardCharsets.UTF_8))) {
            for (String line : lines) {
                writer.print(line);
                writer.print('\n');
            }
        }
    }

    private static int firstWhitespace(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static String unquote(String s) {
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    private static String format(Rule rule) {
        String value = rule.quoted ? "\"" + rule.value + "\"" : rule.value;
        return rule.key + "\t" + value;
    }
}
