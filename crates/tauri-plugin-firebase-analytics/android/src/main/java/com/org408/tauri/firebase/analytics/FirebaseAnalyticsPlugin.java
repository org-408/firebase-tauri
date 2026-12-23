// Derived from @capacitor-firebase/analytics 9.0.0 (Apache-2.0, Copyright Robin Genz and the Capawesome contributors),
// modified for Tauri 2 (see NOTICE).
package com.org408.tauri.firebase.analytics;

import android.os.Bundle;
import androidx.annotation.Nullable;
import android.util.Log;
import app.tauri.plugin.Plugin;
import android.app.Activity;
import android.webkit.WebView;
import app.tauri.annotation.Command;
import app.tauri.annotation.TauriPlugin;
import app.tauri.plugin.Invoke;
import java.util.HashMap;
import java.util.Map;

@TauriPlugin
public class FirebaseAnalyticsPlugin extends Plugin {

    public static final String TAG = "FirebaseAnalytics";
    public static final String ERROR_KEY_MISSING = "key must be provided.";
    public static final String ERROR_ENABLED_MISSING = "enabled must be provided.";
    public static final String ERROR_NAME_MISSING = "name must be provided.";
    public static final String ERROR_CONSENT_TYPE_MISSING = "At least one consent type must be provided.";
    public static final String ERROR_CONSENT_STATUS_INVALID = "The consent status must be GRANTED or DENIED.";
    private FirebaseAnalytics implementation;

    private final Activity activity;

    public FirebaseAnalyticsPlugin(Activity activity) {
        super(activity);
        this.activity = activity;
    }

    @Override
    public void load(WebView webView) {
        implementation = new FirebaseAnalytics(activity);
    }

    @Command
    public void getAppInstanceId(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        try {
            implementation.getAppInstanceId(
                new GetAppInstanceIdCallback() {
                    @Override
                    public void success(@Nullable String appInstanceId) {
                        JSObject result = new JSObject();
                        if (appInstanceId != null) {
                            result.put("appInstanceId", appInstanceId);
                        }
                        call.resolve(result);
                    }

                    @Override
                    public void error(String message) {
                        call.reject(message);
                    }
                }
            );
        } catch (Exception exception) {
            Log.e(TAG, exception.getMessage(), exception);
            call.reject(exception.getMessage());
        }
    }

    @Command
    public void setConsent(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        try {
            Map<String, com.google.firebase.analytics.FirebaseAnalytics.ConsentType> consentTypesByOptionName = new HashMap<>();
            consentTypesByOptionName.put("adPersonalization", com.google.firebase.analytics.FirebaseAnalytics.ConsentType.AD_PERSONALIZATION);
            consentTypesByOptionName.put("adStorage", com.google.firebase.analytics.FirebaseAnalytics.ConsentType.AD_STORAGE);
            consentTypesByOptionName.put("adUserData", com.google.firebase.analytics.FirebaseAnalytics.ConsentType.AD_USER_DATA);
            consentTypesByOptionName.put("analyticsStorage", com.google.firebase.analytics.FirebaseAnalytics.ConsentType.ANALYTICS_STORAGE);
            // The Android SDK has no such consent types. They are checked, but not passed on.
            consentTypesByOptionName.put("functionalityStorage", null);
            consentTypesByOptionName.put("personalizationStorage", null);
            consentTypesByOptionName.put("securityStorage", null);
            boolean anyProvided = false;
            for (String key : consentTypesByOptionName.keySet()) {
                if (call.has(key)) {
                    anyProvided = true;
                    break;
                }
            }
            if (!anyProvided) {
                call.reject(ERROR_CONSENT_TYPE_MISSING);
                return;
            }
            Map<
                com.google.firebase.analytics.FirebaseAnalytics.ConsentType,
                com.google.firebase.analytics.FirebaseAnalytics.ConsentStatus
            > consentSettings = new HashMap<>();
            for (Map.Entry<String, com.google.firebase.analytics.FirebaseAnalytics.ConsentType> entry : consentTypesByOptionName.entrySet()) {
                String key = entry.getKey();
                if (!call.has(key)) {
                    continue;
                }
                com.google.firebase.analytics.FirebaseAnalytics.ConsentStatus consentStatus = FirebaseAnalyticsHelper.mapStringToConsentStatus(
                    call.getString(key, null)
                );
                if (consentStatus == null) {
                    call.reject(ERROR_CONSENT_STATUS_INVALID);
                    return;
                }
                if (entry.getValue() != null) {
                    consentSettings.put(entry.getValue(), consentStatus);
                }
            }
            implementation.setConsent(consentSettings);
            call.resolve();
        } catch (Exception exception) {
            Log.e(TAG, exception.getMessage(), exception);
            call.reject(exception.getMessage());
        }
    }

    @Command
    public void setUserId(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        try {
            String userId = call.getString("userId", null);
            implementation.setUserId(userId);
            call.resolve();
        } catch (Exception exception) {
            Log.e(TAG, exception.getMessage(), exception);
            call.reject(exception.getMessage());
        }
    }

    @Command
    public void setUserProperty(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        try {
            String key = call.getString("key");
            if (key == null) {
                call.reject(ERROR_KEY_MISSING);
                return;
            }
            String value = call.getString("value", null);
            implementation.setUserProperty(key, value);
            call.resolve();
        } catch (Exception exception) {
            Log.e(TAG, exception.getMessage(), exception);
            call.reject(exception.getMessage());
        }
    }

    @Command
    public void setCurrentScreen(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        try {
            String screenName = call.getString("screenName", null);
            String screenClassOverride = call.getString("screenClassOverride", null);
            implementation.setCurrentScreen(screenName, screenClassOverride);
            call.resolve();
        } catch (Exception exception) {
            Log.e(TAG, exception.getMessage(), exception);
            call.reject(exception.getMessage());
        }
    }

    @Command
    public void logEvent(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        try {
            String name = call.getString("name");
            if (name == null) {
                call.reject(ERROR_NAME_MISSING);
                return;
            }
            JSObject params = call.getObject("params");
            implementation.logEvent(name, params);
            call.resolve();
        } catch (Exception exception) {
            Log.e(TAG, exception.getMessage(), exception);
            call.reject(exception.getMessage());
        }
    }

    @Command
    public void setSessionTimeoutDuration(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        try {
            int duration = call.getInt("duration", 1800);
            implementation.setSessionTimeoutDuration(duration);
            call.resolve();
        } catch (Exception exception) {
            Log.e(TAG, exception.getMessage(), exception);
            call.reject(exception.getMessage());
        }
    }

    @Command
    public void setEnabled(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        try {
            Boolean enabled = call.getBoolean("enabled");
            if (enabled == null) {
                call.reject(ERROR_ENABLED_MISSING);
                return;
            }
            implementation.setEnabled(enabled);
            call.resolve();
        } catch (Exception exception) {
            Log.e(TAG, exception.getMessage(), exception);
            call.reject(exception.getMessage());
        }
    }

    @Command
    public void isEnabled(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        call.unimplemented("This method is not implemented on this platform.");
    }

    @Command
    public void resetAnalyticsData(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        try {
            implementation.resetAnalyticsData();
            call.resolve();
        } catch (Exception exception) {
            Log.e(TAG, exception.getMessage(), exception);
            call.reject(exception.getMessage());
        }
    }

    @Command
    public void logTransaction(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        call.unimplemented("This method is not implemented on this platform.");
    }

    @Command
    public void initiateOnDeviceConversionMeasurementWithEmailAddress(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        call.unimplemented("This method is not implemented on this platform.");
    }

    @Command
    public void initiateOnDeviceConversionMeasurementWithPhoneNumber(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        call.unimplemented("This method is not implemented on this platform.");
    }

    @Command
    public void initiateOnDeviceConversionMeasurementWithHashedEmailAddress(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        call.unimplemented("This method is not implemented on this platform.");
    }

    @Command
    public void initiateOnDeviceConversionMeasurementWithHashedPhoneNumber(Invoke invoke) {
        PluginCall call = new PluginCall(invoke);
        call.unimplemented("This method is not implemented on this platform.");
    }
}
