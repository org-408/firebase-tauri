// Derived from @capacitor-firebase/messaging 9.0.0 (Apache-2.0, Copyright Robin Genz and the Capawesome contributors),
// modified for Tauri 2 (see NOTICE).
package com.org408.tauri.firebase.messaging;

import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import java.util.List;

public class FirebaseMessaging {

    private final Activity activity;
    private NotificationManager notificationManager;

    public FirebaseMessaging(Activity activity) {
        this.activity = activity;
        this.notificationManager = (NotificationManager) activity.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    public void getToken(final GetTokenResultCallback resultCallback) {
        getFirebaseMessagingInstance().setAutoInitEnabled(true);
        getFirebaseMessagingInstance()
            .getToken()
            .addOnCompleteListener(task -> {
                if (!task.isSuccessful()) {
                    Exception exception = task.getException();
                    Log.w(FirebaseMessagingPlugin.TAG, "Fetching FCM registration token failed", exception);
                    resultCallback.error(exception.getMessage());
                    return;
                }

                String token = task.getResult();
                resultCallback.success(token);
            });
    }

    /** Calls `callback` when the token is deleted */
    public void deleteToken(@NonNull EmptyResultCallback callback) {
        getFirebaseMessagingInstance()
            .deleteToken()
            .addOnSuccessListener(unused -> {
                callback.success();
            })
            .addOnFailureListener(exception -> {
                callback.error(exception);
            });
    }

    public StatusBarNotification[] getDeliveredNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return notificationManager.getActiveNotifications();
        } else {
            return new StatusBarNotification[] {};
        }
    }

    public void removeDeliveredNotifications(List<String> tags, List<String> ids) {
        for (int i = 0; i < tags.size(); i++) {
            try {
                String tag = tags.get(i);
                int id = Integer.parseInt(ids.get(i));
                notificationManager.cancel(tag, id);
            } catch (NumberFormatException exception) {
                Log.w(FirebaseMessagingPlugin.TAG, "removeDeliveredNotifications failed", exception);
            }
        }
    }

    public void removeAllDeliveredNotifications() {
        notificationManager.cancelAll();
    }

    public boolean isAvailable() {
        int status = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity);
        return status == ConnectionResult.SUCCESS;
    }

    public void register(@NonNull EmptyResultCallback callback) {
        getFirebaseMessagingInstance()
            .register()
            .addOnCompleteListener(task -> {
                if (!task.isSuccessful()) {
                    callback.error(task.getException());
                    return;
                }
                callback.success();
            });
    }

    public void unregister(@NonNull EmptyResultCallback callback) {
        getFirebaseMessagingInstance()
            .unregister()
            .addOnCompleteListener(task -> {
                if (!task.isSuccessful()) {
                    callback.error(task.getException());
                    return;
                }
                callback.success();
            });
    }

    public void subscribeToTopic(String topic, @NonNull EmptyResultCallback callback) {
        getFirebaseMessagingInstance()
            .subscribeToTopic(topic)
            .addOnSuccessListener(unused -> {
                callback.success();
            })
            .addOnFailureListener(exception -> {
                callback.error(exception);
            });
    }

    public void unsubscribeFromTopic(String topic, @NonNull EmptyResultCallback callback) {
        getFirebaseMessagingInstance()
            .unsubscribeFromTopic(topic)
            .addOnSuccessListener(unused -> {
                callback.success();
            })
            .addOnFailureListener(exception -> {
                callback.error(exception);
            });
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    public void createChannel(NotificationChannel notificationChannel) {
        notificationManager.createNotificationChannel(notificationChannel);
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    public void deleteChannelById(String id) {
        notificationManager.deleteNotificationChannel(id);
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    public List<NotificationChannel> getNotificationChannels() {
        return notificationManager.getNotificationChannels();
    }

    private com.google.firebase.messaging.FirebaseMessaging getFirebaseMessagingInstance() {
        return com.google.firebase.messaging.FirebaseMessaging.getInstance();
    }
}
