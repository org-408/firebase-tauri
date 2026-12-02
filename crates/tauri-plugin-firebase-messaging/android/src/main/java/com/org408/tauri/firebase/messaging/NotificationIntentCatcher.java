package com.org408.tauri.firebase.messaging;

import android.app.Activity;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import androidx.activity.ComponentActivity;

/**
 * Catches the intents that Tauri hands to a plugin only after the plugin is loaded.
 *
 * When Android kills the app's process but keeps its task, a tap on a notification starts the process again: the activity is
 * recreated with its OLD launch intent and the tap arrives afterwards in `onNewIntent`, before Tauri has loaded any plugin, so
 * the plugin never sees it (and `Activity.getIntent()` still returns the old one). A content provider is created before
 * everything else in the process, so it can watch the activity from the start and hold the intent until the plugin loads.
 */
public class NotificationIntentCatcher extends ContentProvider {

    @Override
    public boolean onCreate() {
        android.content.Context context = getContext();
        Application application = context == null ? null : (Application) context.getApplicationContext();
        if (application == null) {
            return true;
        }
        application.registerActivityLifecycleCallbacks(
            new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                    // A restored activity carries the intent of an earlier tap: do not report that one again
                    FirebaseMessagingPlugin.launchIntentIsStale = savedInstanceState != null;
                    if (activity instanceof ComponentActivity) {
                        ((ComponentActivity) activity).addOnNewIntentListener(FirebaseMessagingPlugin::captureIntent);
                    }
                }

                @Override public void onActivityStarted(Activity activity) {}
                @Override public void onActivityResumed(Activity activity) {}
                @Override public void onActivityPaused(Activity activity) {}
                @Override public void onActivityStopped(Activity activity) {}
                @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}
                @Override public void onActivityDestroyed(Activity activity) {}
            }
        );
        return true;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) { return null; }
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
