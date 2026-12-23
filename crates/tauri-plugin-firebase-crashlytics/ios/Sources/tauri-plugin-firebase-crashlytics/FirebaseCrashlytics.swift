// Derived from @capacitor-firebase/crashlytics 9.0.0 (Apache-2.0, Copyright Robin Genz and the Capawesome contributors),
// modified for Tauri 2 (see NOTICE).
import Foundation
import FirebaseCore
import FirebaseCrashlytics

@objc public class FirebaseCrashlytics: NSObject {
    override init() {
        if FirebaseApp.app() == nil {
            guard FirebaseOptions.defaultOptions() != nil else {
                NSLog("%@", "[FirebaseCrashlytics] Firebase was not configured: GoogleService-Info.plist is missing from the app bundle.")
                return
            }
            FirebaseApp.configure()
        }
    }

    @objc public func crash(_ message: String) {
        fatalError(message)
    }

    /// Sets the custom key. Returns false when the value does not have the given type (nothing is set then).
    func setCustomKey(_ key: String, _ type: String, _ call: PluginCall) -> Bool {
        guard let rawValue = call.options["value"], !(rawValue is NSNull) else {
            return false
        }
        let typedValue: Any?
        switch type {
        case "long":
            typedValue = call.getInt("value")
        case "int":
            typedValue = call.getInt("value").flatMap { Int32(exactly: $0) }.map { Int($0) }
        case "boolean":
            typedValue = call.getBool("value")
        case "float":
            typedValue = call.getFloat("value")
        case "double":
            typedValue = call.getDouble("value")
        default:
            typedValue = call.getString("value")
        }
        // NEVER use "value is Bool" here. It is also true for the numbers 0 and 1.
        let isBoolean = CFGetTypeID(rawValue as CFTypeRef) == CFBooleanGetTypeID()
        guard let value = typedValue, isBoolean == (type == "boolean") else {
            return false
        }
        Crashlytics.crashlytics().setCustomValue(value, forKey: key)
        return true
    }

    @objc func log(_ message: String) {
        Crashlytics.crashlytics().log(message)
    }

    @objc func setUserID(_ userId: String) {
        Crashlytics.crashlytics().setUserID(userId)
    }

    @objc func setEnabled(_ enabled: Bool) {
        Crashlytics.crashlytics().setCrashlyticsCollectionEnabled(enabled)
    }

    @objc func isEnabled() -> Bool {
        return Crashlytics.crashlytics().isCrashlyticsCollectionEnabled()
    }

    @objc func didCrashOnPreviousExecution() -> Bool {
        return Crashlytics.crashlytics().didCrashDuringPreviousExecution()
    }

    @objc func sendUnsentReports() {
        Crashlytics.crashlytics().sendUnsentReports()
    }

    @objc func deleteUnsentReports() {
        Crashlytics.crashlytics().deleteUnsentReports()
    }

    func recordException(_ message: String, _ domain: String, _ code: Int, _ keysAndValues: [JSObject] = []) {
        let userInfo = [NSLocalizedDescriptionKey: message]
        let error = NSError(domain: domain, code: code, userInfo: userInfo)

        var additionalInformation: [String: Any] = [:]
        for keyAndValue in keysAndValues {
            // An invalid entry is skipped and the rest are recorded
            guard let key = keyAndValue["key"] as? String, let value = keyAndValue["value"] else {
                continue
            }
            additionalInformation[key] = value
        }

        Crashlytics.crashlytics().record(error: error, userInfo: additionalInformation)
    }

    func recordExceptionWithStacktrace(_ message: String, _ stacktrace: [JSObject]) {
        let name = "Uncaught JavaScript exception"
        let error = ExceptionModel(name: name, reason: message)

        var customFrames: [StackFrame] = []
        for stackFrame in stacktrace {
            let functionName = (stackFrame["functionName"] as? String) ?? "(anonymous function)"
            let fileName = (stackFrame["fileName"] as? String) ?? "(unknown file)"
            let line = (stackFrame["lineNumber"] as? Int) ?? -1

            let customFrame = StackFrame(symbol: functionName, file: fileName, line: line)
            customFrames.append(customFrame)
        }
        error.stackTrace = customFrames

        Crashlytics.crashlytics().record(exceptionModel: error)
    }
}
