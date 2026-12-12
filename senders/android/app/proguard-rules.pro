# NanoHTTPD and OkHttp need no extra rules; kotlinx.serialization is used through its JSON tree API only.

# ML Kit (QR markers) finds its parts through registrars named in its manifest; R8 must not strip them,
# or BarcodeScanning.getClient() fails in release builds only.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_barcode_bundled.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.firebase.components.** { *; }
