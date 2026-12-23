// Derived from @capacitor-firebase/crashlytics 9.0.0 (Apache-2.0, Copyright Robin Genz and the Capawesome contributors),
// modified for Tauri 2 (see NOTICE).
import { WebPlugin } from './web-plugin.js';
// The Crashlytics Web SDK is in preview. With a namespace import, the build
// of an app keeps working if Firebase removes one of the functions.
import * as firebaseCrashlytics from 'firebase/crashlytics';
export class FirebaseCrashlyticsWeb extends WebPlugin {
    async crash() {
        throw this.unimplemented('Not implemented on web.');
    }
    async setCustomKey(_options) {
        throw this.unimplemented('Not implemented on web.');
    }
    async setUserId(_options) {
        throw this.unimplemented('Not implemented on web.');
    }
    async log(options) {
        firebaseCrashlytics.log(firebaseCrashlytics.getCrashlytics(), options.message);
    }
    async setEnabled(_options) {
        throw this.unimplemented('Not implemented on web.');
    }
    async isEnabled() {
        throw this.unimplemented('Not implemented on web.');
    }
    async didCrashOnPreviousExecution() {
        throw this.unimplemented('Not implemented on web.');
    }
    async sendUnsentReports() {
        throw this.unimplemented('Not implemented on web.');
    }
    async deleteUnsentReports() {
        throw this.unimplemented('Not implemented on web.');
    }
    async recordException(options) {
        firebaseCrashlytics.recordError(firebaseCrashlytics.getCrashlytics(), this.createError(options), this.createAttributes(options.keysAndValues));
    }
    createAttributes(keysAndValues = []) {
        const attributes = {};
        for (const { key, value } of keysAndValues) {
            attributes[key] = value;
        }
        return attributes;
    }
    createError({ message, stacktrace }) {
        const error = new Error(message);
        if (stacktrace?.length) {
            const lines = stacktrace.map((frame) => this.createStackLine(frame));
            error.stack = [String(error), ...lines].join('\n');
        }
        return error;
    }
    createStackLine({ functionName, fileName, lineNumber, columnNumber }) {
        const location = [fileName ?? '<anonymous>', lineNumber, columnNumber]
            .filter((part) => part !== undefined)
            .join(':');
        // The line has the format of a stack trace of Chrome.
        return functionName ? `    at ${functionName} (${location})` : `    at ${location}`;
    }
}
