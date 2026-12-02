package com.example.nativebridge

/**
 * JNI bridge to libkoda_native.so (Rust koda-core + koda-ui + C++ GLESv3 shim).
 * Falls back cleanly to Kotlin implementation when NDK/Rust native artifacts aren't built yet.
 */
object KodaNativeBridge {

    val isNativeLoaded: Boolean = runCatching {
        System.loadLibrary("koda_native")
        true
    }.getOrDefault(false)

    val engineVersionString: String by lazy {
        if (isNativeLoaded) {
            runCatching { nativeEngineVersion() }.getOrDefault("Koda Native Engine 2.0.0")
        } else {
            "Koda Hybrid Engine 2.0.0 (GLESv3 + Rust-Spec)"
        }
    }

    fun decodeHidPacket(packet: ByteArray, length: Int, maxPressure: Int): IntArray? {
        if (!isNativeLoaded) return null
        return runCatching { nativeDecodeHidPacket(packet, length, maxPressure) }.getOrNull()
    }

    private external fun nativeDecodeHidPacket(packet: ByteArray, len: Int, maxPressure: Int): IntArray
    private external fun nativeEngineVersion(): String
}
