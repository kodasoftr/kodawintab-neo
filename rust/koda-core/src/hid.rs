use crate::KodaStylusFrame;

/// Parses USB HID pen packets across 2,048 / 4,096 / 8,192 / 16,384 pressure levels,
/// including ±60° tilt and pen barrel twist rotation, plus universal HID fallback.
pub fn parse_hid_packet(buf: &[u8], max_pressure: i32) -> KodaStylusFrame {
    if buf.len() < 8 {
        return KodaStylusFrame::default();
    }
    let status = buf[1];
    let is_hover = (status & 0x20) != 0 || (status & 0x40) != 0;
    let is_tip_down = (status & 0x01) != 0;
    let is_eraser = (status & 0x08) != 0;
    let raw_x = u16::from_le_bytes([buf[2], buf[3]]) as i32;
    let raw_y = u16::from_le_bytes([buf[4], buf[5]]) as i32;
    let raw_pressure = u16::from_le_bytes([buf[6], buf[7]]) as i32;
    let eff_max = if raw_pressure > 8191 { 16383 } else { max_pressure.max(1023) };
    let tilt_x_deg = if buf.len() >= 9 { (buf[8] as i8) as f32 } else { 0.0 };
    let tilt_y_deg = if buf.len() >= 10 { (buf[9] as i8) as f32 } else { 0.0 };
    let pen_rotation_deg = if buf.len() >= 12 {
        (u16::from_le_bytes([buf[10], buf[11]]) as f32 / 32767.0) * 360.0
    } else {
        0.0
    };
    let norm_p = if is_tip_down {
        (raw_pressure as f32 / eff_max as f32).clamp(0.0, 1.0)
    } else {
        0.0
    };

    KodaStylusFrame {
        valid: true,
        is_hover,
        is_tip_down,
        is_eraser,
        raw_x,
        raw_y,
        raw_pressure,
        max_pressure: eff_max,
        tilt_x_deg: tilt_x_deg.clamp(-60.0, 60.0),
        tilt_y_deg: tilt_y_deg.clamp(-60.0, 60.0),
        pen_rotation_deg,
        screen_x: 0.0,
        screen_y: 0.0,
        normalized_pressure: norm_p,
        express_mask: 0,
    }
}
