// Derived from @capacitor-firebase/analytics 9.0.0 (Apache-2.0, Copyright Robin Genz and the Capawesome contributors),
// modified for Tauri 2 (see NOTICE).
import { WebPlugin } from './web-plugin.js';
import { getAnalytics, logEvent, setAnalyticsCollectionEnabled, setConsent, setUserId, setUserProperties, } from 'firebase/analytics';
import { ConsentStatus } from './definitions.js';
export class FirebaseAnalyticsWeb extends WebPlugin {
    static errorConsentStatusInvalid = 'The consent status must be GRANTED or DENIED.';
    static errorConsentTypeMissing = 'At least one consent type must be provided.';
    async getAppInstanceId() {
        throw this.unimplemented('Not implemented on web.');
    }
    async setConsent(options) {
        const consentSettings = this.createConsentSettings(options);
        setConsent(consentSettings);
    }
    async setUserId(options) {
        const analytics = getAnalytics();
        setUserId(analytics, options.userId);
    }
    async setUserProperty(options) {
        const analytics = getAnalytics();
        setUserProperties(analytics, {
            [options.key]: options.value,
        });
    }
    async setCurrentScreen(options) {
        const analytics = getAnalytics();
        logEvent(analytics, 'screen_view', {
            firebase_screen: options.screenName || undefined,
            firebase_screen_class: options.screenClassOverride || undefined,
        });
    }
    async logEvent(options) {
        const analytics = getAnalytics();
        logEvent(analytics, options.name, options.params);
    }
    async logTransaction(_options) {
        throw this.unimplemented('Not implemented on web.');
    }
    async setSessionTimeoutDuration(_options) {
        throw this.unimplemented('Not implemented on web.');
    }
    async setEnabled(_options) {
        const analytics = getAnalytics();
        setAnalyticsCollectionEnabled(analytics, _options.enabled);
    }
    async isEnabled() {
        const enabled = window['ga-disable-analyticsId'] === true;
        return {
            enabled,
        };
    }
    async resetAnalyticsData() {
        throw this.unimplemented('Not implemented on web.');
    }
    async initiateOnDeviceConversionMeasurementWithEmailAddress(_options) {
        throw this.unimplemented('Not implemented on web.');
    }
    async initiateOnDeviceConversionMeasurementWithPhoneNumber(_options) {
        throw this.unimplemented('Not implemented on web.');
    }
    async initiateOnDeviceConversionMeasurementWithHashedEmailAddress(_options) {
        throw this.unimplemented('Not implemented on web.');
    }
    async initiateOnDeviceConversionMeasurementWithHashedPhoneNumber(_options) {
        throw this.unimplemented('Not implemented on web.');
    }
    createConsentSettings(options) {
        const consentStatusesBySdkKey = {
            ad_personalization: options.adPersonalization,
            ad_storage: options.adStorage,
            ad_user_data: options.adUserData,
            analytics_storage: options.analyticsStorage,
            functionality_storage: options.functionalityStorage,
            personalization_storage: options.personalizationStorage,
            security_storage: options.securityStorage,
        };
        if (Object.values(consentStatusesBySdkKey).every((status) => status === undefined)) {
            throw new Error(FirebaseAnalyticsWeb.errorConsentTypeMissing);
        }
        const consentSettings = {};
        for (const [consentType, consentStatus] of Object.entries(consentStatusesBySdkKey)) {
            if (consentStatus === undefined) {
                continue;
            }
            if (consentStatus !== ConsentStatus.Granted && consentStatus !== ConsentStatus.Denied) {
                throw new Error(FirebaseAnalyticsWeb.errorConsentStatusInvalid);
            }
            consentSettings[consentType] =
                consentStatus === ConsentStatus.Granted ? 'granted' : 'denied';
        }
        return consentSettings;
    }
}
