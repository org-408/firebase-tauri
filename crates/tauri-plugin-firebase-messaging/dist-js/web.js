// Derived from @capacitor-firebase/messaging 9.0.0 (Apache-2.0, Copyright Robin Genz and the Capawesome contributors),
// modified for Tauri 2 (see NOTICE).
import { WebPlugin } from './web-plugin.js';
import { deleteToken, getMessaging, getToken, isSupported as isSupportedInWeb, onMessage, onRegistered, onUnregistered, register, unregister, } from 'firebase/messaging';
export class FirebaseMessagingWeb extends WebPlugin {
    static notificationReceivedEvent = 'notificationReceived';
    static registeredEvent = 'registered';
    static unregisteredEvent = 'unregistered';
    constructor() {
        super();
        isSupportedInWeb().then((supported) => {
            if (!supported) {
                return;
            }
            const messaging = getMessaging();
            onMessage(messaging, (payload) => this.handleNotificationReceived(payload));
        });
    }
    async checkPermissions() {
        const isSupported = await isSupportedInWeb();
        if (!isSupported) {
            return { receive: 'denied' };
        }
        const receive = this.convertNotificationPermissionToPermissionState(Notification.permission);
        return { receive };
    }
    async requestPermissions() {
        const isSupported = await isSupportedInWeb();
        if (!isSupported) {
            return { receive: 'denied' };
        }
        const notificationPermission = await Notification.requestPermission();
        const receive = this.convertNotificationPermissionToPermissionState(notificationPermission);
        return { receive };
    }
    async isAvailable() {
        const isAvailable = await isSupportedInWeb();
        return {
            isAvailable,
        };
    }
    async isSupported() {
        const isSupported = await isSupportedInWeb();
        return { isSupported };
    }
    async register(options) {
        const messaging = getMessaging();
        // The SDK rejects `register()` if no `onRegistered` handler is set.
        this.subscribeToRegistrationEvents(messaging);
        await register(messaging, {
            vapidKey: options?.vapidKey,
            serviceWorkerRegistration: options?.serviceWorkerRegistration,
        });
    }
    async unregister() {
        const messaging = getMessaging();
        this.subscribeToRegistrationEvents(messaging);
        await unregister(messaging);
    }
    async getToken(options) {
        const messaging = getMessaging();
        const token = await getToken(messaging, {
            vapidKey: options?.vapidKey,
            serviceWorkerRegistration: options?.serviceWorkerRegistration,
        });
        return { token };
    }
    async deleteToken() {
        const messaging = getMessaging();
        await deleteToken(messaging);
    }
    async getDeliveredNotifications() {
        this.throwUnimplementedError();
    }
    async removeDeliveredNotifications(_options) {
        this.throwUnimplementedError();
    }
    async removeAllDeliveredNotifications() {
        this.throwUnimplementedError();
    }
    async completeNotification(_options) {
        this.throwUnimplementedError();
    }
    async subscribeToTopic(_options) {
        this.throwUnimplementedError();
    }
    async unsubscribeFromTopic(_options) {
        this.throwUnimplementedError();
    }
    async createChannel(_options) {
        this.throwUnimplementedError();
    }
    async deleteChannel(_options) {
        this.throwUnimplementedError();
    }
    async listChannels() {
        this.throwUnimplementedError();
    }
    handleRegistered(installationId) {
        const event = {
            installationId,
        };
        this.notifyListeners(FirebaseMessagingWeb.registeredEvent, event, true);
    }
    handleUnregistered(installationId) {
        const event = {
            installationId,
        };
        this.notifyListeners(FirebaseMessagingWeb.unregisteredEvent, event, true);
    }
    handleNotificationReceived(messagePayload) {
        const notification = this.createNotificationResult(messagePayload);
        const event = { notification };
        this.notifyListeners(FirebaseMessagingWeb.notificationReceivedEvent, event);
    }
    createNotificationResult(messagePayload) {
        return {
            body: messagePayload.notification?.body,
            data: messagePayload.data,
            id: messagePayload.messageId,
            image: messagePayload.notification?.image,
            title: messagePayload.notification?.title,
        };
    }
    convertNotificationPermissionToPermissionState(permission) {
        let state = 'prompt';
        switch (permission) {
            case 'granted':
                state = 'granted';
                break;
            case 'denied':
                state = 'denied';
                break;
        }
        return state;
    }
    subscribeToRegistrationEvents(messaging) {
        onRegistered(messaging, (installationId) => this.handleRegistered(installationId));
        onUnregistered(messaging, (installationId) => this.handleUnregistered(installationId));
    }
    throwUnimplementedError() {
        throw this.unimplemented('Not implemented on web.');
    }
}
