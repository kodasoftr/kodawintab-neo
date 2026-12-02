#include "koda_jni_bridge.h"
#include <jni.h>
#include <algorithm>
#include <cstdint>

void koda_decode_hid_packet_native(const uint8_t* data, int32_t len, int32_t max_pressure, KodaDecodedFrame* out_frame) {
    if (!data || !out_frame || len < 8) {
        if (out_frame) out_frame->valid = 0;
        return;
    }
    const int32_t raw_x = static_cast<int32_t>(data[2]) | (static_cast<int32_t>(data[3]) << 8);
    const int32_t raw_y = static_cast<int32_t>(data[4]) | (static_cast<int32_t>(data[5]) << 8);
    const int32_t raw_p = static_cast<int32_t>(data[6]) | (static_cast<int32_t>(data[7]) << 8);
    const int32_t eff_max = (raw_p > 8191) ? 16383 : std::max<int32_t>(max_pressure, 1023);
    const float tilt_x = (len >= 9) ? static_cast<float>(static_cast<int8_t>(data[8])) : 0.0f;
    const float tilt_y = (len >= 10) ? static_cast<float>(static_cast<int8_t>(data[9])) : 0.0f;
    const float rot_deg = (len >= 12)
        ? (static_cast<float>(static_cast<uint16_t>(data[10]) | (static_cast<uint16_t>(data[11]) << 8)) / 32767.0f) * 360.0f
        : 0.0f;

    out_frame->valid = 1;
    out_frame->raw_x = raw_x;
    out_frame->raw_y = raw_y;
    out_frame->raw_pressure = raw_p;
    out_frame->max_pressure = eff_max;
    out_frame->tilt_x_deg = std::clamp(tilt_x, -60.0f, 60.0f);
    out_frame->tilt_y_deg = std::clamp(tilt_y, -60.0f, 60.0f);
    out_frame->pen_rotation_deg = rot_deg;
}

extern "C" JNIEXPORT jintArray JNICALL
Java_com_example_nativebridge_KodaNativeBridge_nativeDecodeHidPacket(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray packet,
    jint len,
    jint maxPressure
) {
    jint out[7] = {0, 0, 0, 0, maxPressure, 0, 0};
    if (packet && len >= 8) {
        jbyte buf[64]{};
        const jsize copyLen = std::min<jsize>(len, 64);
        env->GetByteArrayRegion(packet, 0, copyLen, buf);
        KodaDecodedFrame f{};
        koda_decode_hid_packet_native(reinterpret_cast<const uint8_t*>(buf), copyLen, maxPressure, &f);
        out[0] = f.valid;
        out[1] = f.raw_x;
        out[2] = f.raw_y;
        out[3] = f.raw_pressure;
        out[4] = f.max_pressure;
        out[5] = static_cast<jint>(f.tilt_x_deg * 100.0f);
        out[6] = static_cast<jint>(f.tilt_y_deg * 100.0f);
    }
    jintArray res = env->NewIntArray(7);
    if (res) env->SetIntArrayRegion(res, 0, 7, out);
    return res;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_nativebridge_KodaNativeBridge_nativeEngineVersion(
    JNIEnv* env,
    jobject /* thiz */
) {
    return env->NewStringUTF("Koda Native Engine C++/Rust 2.0.0 (16K HID + GLESv3)");
}
