// Derived from @capacitor-firebase/crashlytics 9.0.0 (Apache-2.0, Copyright Robin Genz and the Capawesome contributors),
// modified for Tauri 2 (see NOTICE).
package com.org408.tauri.firebase.crashlytics;

import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.google.firebase.crashlytics.CustomKeysAndValues;
import org.json.JSONException;
import org.json.JSONObject;

public class FirebaseCrashlytics {

    public void crash(String message) {
        // Capacitor throws on the calling thread. Tauri catches what a command throws, so the app would go on: throw from the
        // main thread's message loop instead, where nothing catches it, and Crashlytics's uncaught exception handler reports it.
        new Handler(Looper.getMainLooper()).post(() -> {
            throw new RuntimeException(message);
        });
    }

    public void setCustomKey(String key, String type, PluginCall call) {
        // Not call.getInt etc.: they drop a whole number above the int range
        Object value = call.get("value");
        switch (type) {
            case "long":
                check(value instanceof Integer || value instanceof Long);
                getFirebaseCrashlyticsInstance().setCustomKey(key, ((Number) value).longValue());
                break;
            case "int":
                check(value instanceof Integer);
                getFirebaseCrashlyticsInstance().setCustomKey(key, (Integer) value);
                break;
            case "boolean":
                check(value instanceof Boolean);
                getFirebaseCrashlyticsInstance().setCustomKey(key, (Boolean) value);
                break;
            case "float":
                check(value instanceof Number);
                getFirebaseCrashlyticsInstance().setCustomKey(key, ((Number) value).floatValue());
                break;
            case "double":
                check(value instanceof Number);
                getFirebaseCrashlyticsInstance().setCustomKey(key, ((Number) value).doubleValue());
                break;
            default:
                check(value instanceof String);
                getFirebaseCrashlyticsInstance().setCustomKey(key, (String) value);
        }
    }

    private static void check(boolean valid) {
        if (!valid) {
            throw new IllegalArgumentException(FirebaseCrashlyticsPlugin.ERROR_VALUE_INVALID);
        }
    }

    public void setUserId(String userId) {
        getFirebaseCrashlyticsInstance().setUserId(userId);
    }

    public void log(String message) {
        getFirebaseCrashlyticsInstance().log(message);
    }

    public void setEnabled(Boolean enabled) {
        getFirebaseCrashlyticsInstance().setCrashlyticsCollectionEnabled(enabled);
    }

    public boolean didCrashOnPreviousExecution() {
        return getFirebaseCrashlyticsInstance().didCrashOnPreviousExecution();
    }

    public void sendUnsentReports() {
        getFirebaseCrashlyticsInstance().sendUnsentReports();
    }

    public void deleteUnsentReports() {
        getFirebaseCrashlyticsInstance().deleteUnsentReports();
    }

    public void recordException(String message, JSArray stacktrace, @Nullable JSArray keysAndValues) {
        Throwable throwable = getJavaScriptException(message, stacktrace);
        if (keysAndValues == null) {
            getFirebaseCrashlyticsInstance().recordException(throwable);
        } else {
            CustomKeysAndValues customKeysAndValues = getCustomKeysAndValues(keysAndValues);
            getFirebaseCrashlyticsInstance().recordException(throwable, customKeysAndValues);
        }
    }

    @NonNull
    private CustomKeysAndValues getCustomKeysAndValues(@NonNull JSArray keysAndValues) {
        CustomKeysAndValues.Builder builder = new CustomKeysAndValues.Builder();
        for (int i = 0; i < keysAndValues.length(); i++) {
            // One try per entry: an invalid one is skipped and the rest are recorded
            try {
                JSONObject object = keysAndValues.getJSONObject(i);
                String type = object.getString("type");
                String key = object.getString("key");
                Object value = getValueForType(type, object);

                if (value != null) {
                    addCustomKeyToBuilder(builder, key, type, value);
                }
            } catch (JSONException error) {
                System.err.println("An entry of keysAndValues was skipped: " + error.getMessage());
            }
        }

        return builder.build();
    }

    private Object getValueForType(String type, JSONObject object) throws JSONException {
        switch (type) {
            case "long":
                return object.getLong("value");
            case "int":
                return object.getInt("value");
            case "boolean":
                return object.getBoolean("value");
            case "float":
                return (float) object.getDouble("value");
            case "double":
                return object.getDouble("value");
            default:
                return object.getString("value");
        }
    }

    private void addCustomKeyToBuilder(CustomKeysAndValues.Builder builder, String key, String type, Object value) {
        if (value instanceof Long) {
            builder.putLong(key, (Long) value);
        } else if (value instanceof Integer) {
            builder.putInt(key, (Integer) value);
        } else if (value instanceof Boolean) {
            builder.putBoolean(key, (Boolean) value);
        } else if (value instanceof Float) {
            builder.putFloat(key, (Float) value);
        } else if (value instanceof Double) {
            builder.putDouble(key, (Double) value);
        } else if (value instanceof String) {
            builder.putString(key, (String) value);
        }
    }

    private com.google.firebase.crashlytics.FirebaseCrashlytics getFirebaseCrashlyticsInstance() {
        return com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance();
    }

    private JavaScriptException getJavaScriptException(String message, JSArray stacktrace) {
        if (stacktrace == null) {
            return new JavaScriptException(message);
        }

        try {
            return new JavaScriptException(message, stacktrace);
        } catch (JSONException error) {
            System.err.println("Stacktrace is not parsable! " + error.getMessage());
            return new JavaScriptException(message);
        }
    }
}
