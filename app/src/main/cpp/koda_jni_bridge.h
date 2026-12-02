#pragma once
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct KodaDecodedFrame {
    int32_t valid;
    int32_t raw_x;
    int32_t raw_y;
    int32_t raw_pressure;
    int32_t max_pressure;
    float tilt_x_deg;
    float tilt_y_deg;
    float pen_rotation_deg;
} KodaDecodedFrame;

void koda_decode_hid_packet_native(const uint8_t* data, int32_t len, int32_t max_pressure, KodaDecodedFrame* out_frame);

#ifdef __cplusplus
}
#endif
