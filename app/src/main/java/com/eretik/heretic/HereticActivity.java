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

import android.content.pm.ActivityInfo;
import android.os.Bundle;

import org.libsdl.app.SDLActivity;

import java.io.File;

/**
 * Heretic (Crispy Heretic) launcher activity.
 *
 * IWAD resolution order: internal files → app external files dir → bundled
 * asset (shareware {@code heretic1.wad} when present in the APK).
 * A retail {@code heretic.wad} may still be dropped into
 * {@code /sdcard/Android/data/com.eretik.heretic/files/}.
 */
public class HereticActivity extends SDLActivity {

    private static final String[] LIBRARIES = {
            "SDL2",
            "SDL2_mixer",
            "SDL2_net",
            "heretic"
    };

    @Override
    protected String[] getLibraries() {
        return LIBRARIES;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        IwadLocator.ensureIwad(this);
        GamepadConfig.apply(getFilesDir());
        super.onCreate(savedInstanceState);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        TouchControls.setup(this);
    }

    // SDL otherwise picks portrait from the window size when the AVD boots upright.
    @Override
    public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    File saveDir() {
        File dir = new File(getFilesDir(), "savegames");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    @Override
    protected void onPause() {
        SaveLoadPanel.hide();
        SaveLoadNative.saveAuto();
        super.onPause();
    }

    @Override
    protected String[] getArguments() {
        File files = getFilesDir();
        File saveDir = saveDir();

        File iwad = IwadLocator.find(files);
        if (iwad == null) {
            // Engine will show a clean "IWAD not found" message.
            iwad = new File(files, IwadLocator.IWAD_NAMES[0]);
        }

        return new String[]{
                "-iwad", iwad.getAbsolutePath(),
                "-config", new File(files, "default.cfg").getAbsolutePath(),
                "-extraconfig", new File(files, "extra.cfg").getAbsolutePath(),
                "-savedir", saveDir.getAbsolutePath()
        };
    }
}
