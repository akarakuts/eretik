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

/**
 * JNI to libheretic.so: queue save/load on the game thread.
 */
public final class SaveLoadNative {

    static final int SLOT_COUNT = 6;
    static final int AUTO_SLOT = 48;
    static final String FILE_PREFIX = "hticsav";
    static final String FILE_SUFFIX = ".hsg";

    private SaveLoadNative() {}

    public static native boolean canSave();

    public static native boolean saveSlot(int slot);

    public static native boolean loadSlot(int slot);

    public static native boolean saveAuto();

    public static native boolean loadAuto();

    public static native void setPaused(boolean paused);

    static String fileName(int slot) {
        return FILE_PREFIX + slot + FILE_SUFFIX;
    }
}
