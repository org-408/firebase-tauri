// Derived from @capacitor-firebase/messaging 9.0.0 (Apache-2.0, Copyright Robin Genz and the Capawesome contributors),
// modified for Tauri 2 (see NOTICE).
import { WebPlugin } from './web-plugin.js';
import type { MessagePayload } from 'firebase/messaging';
import type { Messaging } from 'firebase/messaging';
import {
  deleteToken,
  getMessaging,
  getToken,
  isSupported as isSupportedInWeb,
  onMessage,
  onRegistered,
  onUnregistered,
  register,
  unregister,
} from 'firebase/messaging';

import type {
  CompleteNotificationOptions,
  CreateChannelOptions,
  DeleteChannelOptions,
  FirebaseMessagingPlugin,
  GetDeliveredNotificationsResult,
  GetTokenOptions,
  GetTokenResult,
  IsAvailableResult,
  IsSupportedResult,
  ListChannelsResult,
  Notification as MessagingNotification,
  NotificationReceivedEvent,
  PermissionState,
  PermissionStatus,
  RegisterOptions,
  RegisteredEvent,
  RemoveDeliveredNotificationsOptions,
  SubscribeToTopicOptions,
  UnregisteredEvent,
  UnsubscribeFromTopicOptions,
} from './definitions.js';

export class FirebaseMessagingWeb extends WebPlugin implements FirebaseMessagingPlugin {
  public static readonly notificationReceivedEvent = 'notificationReceived';
  public static readonly registeredEvent = 'registered';
  public static readonly unregisteredEvent = 'unregistered';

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

  public async checkPermissions(): Promise<PermissionStatus> {
    const isSupported = await isSupportedInWeb();
    if (!isSupported) {
      return { receive: 'denied' };
    }
    const receive = this.convertNotificationPermissionToPermissionState(Notification.permission);
    return { receive };
  }

  public async requestPermissions(): Promise<PermissionStatus> {
    const isSupported = await isSupportedInWeb();
    if (!isSupported) {
      return { receive: 'denied' };
    }
    const notificationPermission = await Notification.requestPermission();
    const receive = this.convertNotificationPermissionToPermissionState(notificationPermission);
    return { receive };
  }

  public async isAvailable(): Promise<IsAvailableResult> {
    const isAvailable = await isSupportedInWeb();
    return {
      isAvailable,
    };
  }

  public async isSupported(): Promise<IsSupportedResult> {
    const isSupported = await isSupportedInWeb();
    return { isSupported };
  }

  public async register(options?: RegisterOptions): Promise<void> {
    const messaging = getMessaging();
    // The SDK rejects `register()` if no `onRegistered` handler is set.
    this.subscribeToRegistrationEvents(messaging);
    await register(messaging, {
      vapidKey: options?.vapidKey,
      serviceWorkerRegistration: options?.serviceWorkerRegistration,
    });
  }

  public async unregister(): Promise<void> {
    const messaging = getMessaging();
    this.subscribeToRegistrationEvents(messaging);
    await unregister(messaging);
  }

  public async getToken(options?: GetTokenOptions): Promise<GetTokenResult> {
    const messaging = getMessaging();
    const token = await getToken(messaging, {
      vapidKey: options?.vapidKey,
      serviceWorkerRegistration: options?.serviceWorkerRegistration,
    });
    return { token };
  }

  public async deleteToken(): Promise<void> {
    const messaging = getMessaging();
    await deleteToken(messaging);
  }

  public async getDeliveredNotifications(): Promise<GetDeliveredNotificationsResult> {
    this.throwUnimplementedError();
  }

  public async removeDeliveredNotifications(_options: RemoveDeliveredNotificationsOptions): Promise<void> {
    this.throwUnimplementedError();
  }

  public async removeAllDeliveredNotifications(): Promise<void> {
    this.throwUnimplementedError();
  }

  public async completeNotification(_options: CompleteNotificationOptions): Promise<void> {
    this.throwUnimplementedError();
  }

  public async subscribeToTopic(_options: SubscribeToTopicOptions): Promise<void> {
    this.throwUnimplementedError();
  }

  public async unsubscribeFromTopic(_options: UnsubscribeFromTopicOptions): Promise<void> {
    this.throwUnimplementedError();
  }

  public async createChannel(_options: CreateChannelOptions): Promise<void> {
    this.throwUnimplementedError();
  }

  public async deleteChannel(_options: DeleteChannelOptions): Promise<void> {
    this.throwUnimplementedError();
  }

  public async listChannels(): Promise<ListChannelsResult> {
    this.throwUnimplementedError();
  }

  private handleRegistered(installationId: string): void {
    const event: RegisteredEvent = {
      installationId,
    };
    this.notifyListeners(FirebaseMessagingWeb.registeredEvent, event, true);
  }

  private handleUnregistered(installationId: string): void {
    const event: UnregisteredEvent = {
      installationId,
    };
    this.notifyListeners(FirebaseMessagingWeb.unregisteredEvent, event, true);
  }

  private handleNotificationReceived(messagePayload: MessagePayload): void {
    const notification = this.createNotificationResult(messagePayload);
    const event: NotificationReceivedEvent = { notification };
    this.notifyListeners(FirebaseMessagingWeb.notificationReceivedEvent, event);
  }

  private createNotificationResult(messagePayload: MessagePayload): MessagingNotification {
    return {
      body: messagePayload.notification?.body,
      data: messagePayload.data,
      id: messagePayload.messageId,
      image: messagePayload.notification?.image,
      title: messagePayload.notification?.title,
    };
  }

  private convertNotificationPermissionToPermissionState(permission: NotificationPermission): PermissionState {
    let state: PermissionState = 'prompt';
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

  private subscribeToRegistrationEvents(messaging: Messaging): void {
    onRegistered(messaging, (installationId) => this.handleRegistered(installationId));
    onUnregistered(messaging, (installationId) => this.handleUnregistered(installationId));
  }

  private throwUnimplementedError(): never {
    throw this.unimplemented('Not implemented on web.');
  }
}
