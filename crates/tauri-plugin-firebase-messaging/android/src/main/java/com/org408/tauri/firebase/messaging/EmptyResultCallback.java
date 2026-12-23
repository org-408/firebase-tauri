// Derived from @capacitor-firebase/messaging 9.0.0 (Apache-2.0, Copyright Robin Genz and the Capawesome contributors),
// modified for Tauri 2 (see NOTICE).
package com.org408.tauri.firebase.messaging;

import androidx.annotation.NonNull;

public interface EmptyResultCallback {
    void success();

    void error(@NonNull Exception exception);
}
