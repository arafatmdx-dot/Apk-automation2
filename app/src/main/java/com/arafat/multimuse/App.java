package com.arafat.multimuse;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/** Locks the app again each time it leaves the screen. */
public class App extends Application implements Application.ActivityLifecycleCallbacks {
    static boolean unlocked = false;
    /** Set just before opening the file picker, so that choosing a file does not lock the app. */
    static boolean skipNextLock = false;
    private int started = 0;

    @Override public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
    }
    @Override public void onActivityStarted(Activity a) { started++; }
    @Override public void onActivityStopped(Activity a) {
        started--;
        if (started == 0) {
            if (skipNextLock) skipNextLock = false;
            else unlocked = false;
        }
    }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityResumed(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}
}
