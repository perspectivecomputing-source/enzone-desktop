import Foundation
import LocalAuthentication

/// Exit codes read by MacTouchId. Keep them in sync with TouchIdOutcomes.
private enum Exit: Int32 {
    case success = 0
    case failed = 1
    case unavailable = 2
    case cancelled = 3
    case usePin = 4
}

/// Presents the system Touch ID sheet and exits. `dispatchMain` keeps the run
/// loop alive so the sheet can appear; waiting on a semaphore on this thread
/// would deadlock because the reply is delivered back to it.
let args = CommandLine.arguments
guard args.count >= 2 else {
    fputs("usage: EnzoneTouchId probe|prompt [reason]\n", stderr)
    exit(Exit.failed.rawValue)
}

let context = LAContext()
context.localizedFallbackTitle = "Use PIN"
context.localizedCancelTitle = "Cancel"

var policyError: NSError?
let canUseBiometrics = context.canEvaluatePolicy(
    .deviceOwnerAuthenticationWithBiometrics,
    error: &policyError
)

if args[1] == "probe" {
    exit(canUseBiometrics ? Exit.success.rawValue : Exit.unavailable.rawValue)
}

guard args[1] == "prompt" else {
    fputs("expected probe or prompt\n", stderr)
    exit(Exit.failed.rawValue)
}

guard canUseBiometrics else {
    exit(Exit.unavailable.rawValue)
}

let typed = args.dropFirst(2).joined(separator: " ")
let reason = typed.isEmpty ? "Unlock your profile" : typed

context.evaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, localizedReason: reason) { success, error in
    if success {
        exit(Exit.success.rawValue)
    }
    let code = (error as NSError?)?.code ?? LAError.authenticationFailed.rawValue
    switch code {
    case LAError.userFallback.rawValue, LAError.biometryLockout.rawValue:
        exit(Exit.usePin.rawValue)
    case LAError.userCancel.rawValue, LAError.appCancel.rawValue, LAError.systemCancel.rawValue:
        exit(Exit.cancelled.rawValue)
    case LAError.biometryNotAvailable.rawValue, LAError.biometryNotEnrolled.rawValue, LAError.passcodeNotSet.rawValue:
        exit(Exit.unavailable.rawValue)
    default:
        let message = (error as NSError?)?.localizedDescription ?? "Touch ID failed"
        fputs(message + "\n", stderr)
        exit(Exit.failed.rawValue)
    }
}

dispatchMain()
