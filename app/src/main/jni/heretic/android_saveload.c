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

// JNI save/load for the Android slot panel.
// Requests are applied on the game thread via --wrap=G_Ticker so G_DoSaveGame
// / G_LoadGame never race the archive. Auto-slot is index 48 (hticsav48.hsg),
// outside the six on-screen slots (ticcmd only encodes slots 0–7).

#include "doomdef.h"

#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include <SDL.h>

#define AUTO_SLOT 48
#define WAIT_MS 800

enum
{
    OP_NONE = 0,
    OP_SAVE = 1,
    OP_LOAD = 2
};

extern int savegameslot;
extern char savedescription[32];
extern boolean paused;
extern boolean MenuActive;

void G_DoSaveGame(void);
void __real_G_Ticker(void);

static SDL_mutex *lock;
static SDL_cond *cond;
static int pending_op;
static int pending_slot;
static int pending_ok;

static void ensure_sync(void)
{
    if (lock == NULL)
    {
        lock = SDL_CreateMutex();
        cond = SDL_CreateCond();
    }
}

static int can_save_now(void)
{
    return gamestate == GS_LEVEL && usergame && !demoplayback && !netgame;
}

static void make_slot_name(char *buf, size_t buflen)
{
    memset(buf, 0, buflen);
    snprintf(buf, buflen, "E%dM%d", gameepisode, gamemap);
}

static void apply_save(int slot)
{
    int old_page;
    char name[SAVESTRINGSIZE];

    if (!can_save_now())
    {
        pending_ok = 0;
        return;
    }

    old_page = savepage;
    savepage = 0;
    make_slot_name(name, sizeof(name));
    savegameslot = slot;
    memset(savedescription, 0, sizeof(savedescription));
    strncpy(savedescription, name, sizeof(savedescription) - 1);
    G_DoSaveGame();
    savepage = old_page;
    pending_ok = 1;
}

static void apply_load(int slot)
{
    int old_page;
    char *filename;

    FILE *fp;

    old_page = savepage;
    savepage = 0;
    filename = SV_Filename(slot);
    savepage = old_page;
    fp = fopen(filename, "rb");
    if (fp == NULL)
    {
        free(filename);
        pending_ok = 0;
        return;
    }
    fclose(fp);
    G_LoadGame(filename);
    free(filename);
    pending_ok = 1;
}

void __wrap_G_Ticker(void)
{
    ensure_sync();
    SDL_LockMutex(lock);
    if (pending_op == OP_SAVE)
    {
        apply_save(pending_slot);
        pending_op = OP_NONE;
        SDL_CondSignal(cond);
    }
    else if (pending_op == OP_LOAD)
    {
        apply_load(pending_slot);
        pending_op = OP_NONE;
        SDL_CondSignal(cond);
    }
    SDL_UnlockMutex(lock);
    __real_G_Ticker();
}

static int request_op(int op, int slot)
{
    int rc;

    ensure_sync();
    SDL_LockMutex(lock);
    pending_op = op;
    pending_slot = slot;
    pending_ok = 0;
    rc = SDL_CondWaitTimeout(cond, lock, WAIT_MS);
    pending_op = OP_NONE;
    SDL_UnlockMutex(lock);
    return rc == 0 && pending_ok;
}

JNIEXPORT jboolean JNICALL
Java_com_eretik_heretic_SaveLoadNative_canSave(JNIEnv *env, jclass cls)
{
    (void)env;
    (void)cls;
    return can_save_now() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_eretik_heretic_SaveLoadNative_saveSlot(JNIEnv *env, jclass cls, jint slot)
{
    (void)env;
    (void)cls;
    if (slot < 0)
    {
        return JNI_FALSE;
    }
    return request_op(OP_SAVE, (int)slot) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_eretik_heretic_SaveLoadNative_loadSlot(JNIEnv *env, jclass cls, jint slot)
{
    (void)env;
    (void)cls;
    if (slot < 0)
    {
        return JNI_FALSE;
    }
    return request_op(OP_LOAD, (int)slot) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_eretik_heretic_SaveLoadNative_saveAuto(JNIEnv *env, jclass cls)
{
    (void)env;
    (void)cls;
    if (!can_save_now())
    {
        return JNI_FALSE;
    }
    return request_op(OP_SAVE, AUTO_SLOT) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_eretik_heretic_SaveLoadNative_loadAuto(JNIEnv *env, jclass cls)
{
    (void)env;
    (void)cls;
    return request_op(OP_LOAD, AUTO_SLOT) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_eretik_heretic_SaveLoadNative_setPaused(JNIEnv *env, jclass cls, jboolean pause)
{
    (void)env;
    (void)cls;
    if (pause)
    {
        paused = true;
    }
    else if (!MenuActive)
    {
        paused = false;
    }
}
