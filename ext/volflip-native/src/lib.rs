//! The tiny Rust bridge between NSH's TSX UI and the Android platform
//! library (`android/src/zone/shuzhi/volflip/PlatformBridge.java`). It only
//! forwards JSON action calls over JNI and asks for runtime permissions
//! through NSH's own permission API.

use nsh_core::prelude::*;

/// What the TSX UI imports from `volflip-native`.
#[native_module("volflip-native")]
fn native(registry: &mut Registry) {
    registry.module::<Bridge>();
}

/// The platform bridge.
#[module]
pub struct Bridge;

// Platform bridge calls.
#[module]
impl Bridge {
    /// Calls one action on the Android platform bridge and returns its JSON reply.
    ///
    /// On targets other than Android, `src/platform-stub.ts` stands in for this
    /// module (`nsh.json` `resolve.alias`), so the web preview never reaches here.
    pub fn call(action: String, payload: String) -> String {
        #[cfg(target_os = "android")]
        {
            android::call(&action, &payload)
        }
        #[cfg(not(target_os = "android"))]
        {
            let _ = (action, payload);
            "{\"ok\":false,\"error\":\"android-only\"}".to_owned()
        }
    }

    /// Asks Android for a runtime permission: `"bluetooth"` or `"notifications"`.
    pub async fn request_permission(kind: String) -> bool {
        #[cfg(target_os = "android")]
        {
            android::request_permission(&kind).await
        }
        #[cfg(not(target_os = "android"))]
        {
            let _ = kind;
            false
        }
    }

    /// Asks for the Nearby devices permission group (connect, scan and advertise).
    pub async fn request_nearby() -> bool {
        #[cfg(target_os = "android")]
        {
            android::request_permissions(&[
                "android.permission.BLUETOOTH_CONNECT",
                "android.permission.BLUETOOTH_SCAN",
                "android.permission.BLUETOOTH_ADVERTISE",
            ])
            .await
        }
        #[cfg(not(target_os = "android"))]
        {
            false
        }
    }
}

#[cfg(target_os = "android")]
mod android {
    use nsh::jni::{
        objects::{JClass, JObject, JString, JValue},
    };
    use nsh::permissions::{self, Permission};

    const BRIDGE_CLASS: &str = "zone.shuzhi.volflip.PlatformBridge";

    pub fn call(action: &str, payload: &str) -> String {
        let result = nsh::with_env(|env| -> nsh::jni::errors::Result<String> {
            // The UI polls this bridge several times a second on the engine
            // thread, which has no Java stack frame to release local refs:
            // push a local frame per call so the JNI local-ref table stays flat.
            env.with_local_frame(16, |env| {
                let context = unsafe {
                    JObject::from_raw(ndk_context::android_context().context().cast())
                };
                let loader = env
                    .call_method(&context, "getClassLoader", "()Ljava/lang/ClassLoader;", &[])?
                    .l()?;
                let class_name = env.new_string(BRIDGE_CLASS)?;
                let class = env
                    .call_method(
                        &loader,
                        "loadClass",
                        "(Ljava/lang/String;)Ljava/lang/Class;",
                        &[JValue::Object(&class_name)],
                    )?
                    .l()?;
                let action = env.new_string(action)?;
                let payload = env.new_string(payload)?;
                let value = env
                    .call_static_method(
                        &JClass::from(class),
                        "call",
                        "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;",
                        &[JValue::Object(&action), JValue::Object(&payload)],
                    )?
                    .l()?;
                let text: String = env.get_string(&JString::from(value))?.into();
                Ok(text)
            })
        });
        match result {
            Ok(text) => text,
            Err(error) => {
                eprintln!("volflip bridge error: {error}");
                "{\"ok\":false,\"error\":\"bridge_error\"}".to_owned()
            }
        }
    }

    pub async fn request_permission(kind: &str) -> bool {
        let name = match kind {
            "notifications" => "android.permission.POST_NOTIFICATIONS",
            "scan" => "android.permission.BLUETOOTH_SCAN",
            "advertise" => "android.permission.BLUETOOTH_ADVERTISE",
            _ => "android.permission.BLUETOOTH_CONNECT",
        };
        request_permissions(&[name]).await
    }

    pub async fn request_permissions(names: &[&str]) -> bool {
        let states = match permissions::states(names) {
            Ok(states) => states,
            Err(error) => {
                eprintln!("volflip permission state failed: {error}");
                return false;
            }
        };
        let mut pending = Vec::new();
        for (name, state) in names.iter().zip(states.iter()) {
            match state {
                Permission::Granted => {}
                Permission::Undeclared => return false,
                _ => pending.push(*name),
            }
        }
        if pending.is_empty() {
            return true;
        }
        match permissions::request(&pending).await {
            Ok(answers) => answers.iter().all(|state| *state == Permission::Granted),
            Err(error) => {
                eprintln!("volflip permission request failed: {error}");
                false
            }
        }
    }
}
