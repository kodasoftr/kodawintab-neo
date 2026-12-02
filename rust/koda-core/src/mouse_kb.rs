#[derive(Debug, Clone, Copy, Default)]
pub struct MouseReport {
    pub buttons: u8,
    pub dx: f32,
    pub dy: f32,
    pub wheel: i8,
}

pub fn decode_boot_mouse(buf: &[u8], dpi: u16, base_sens: f32) -> Option<MouseReport> {
    if buf.len() < 3 {
        return None;
    }
    let scale = (dpi as f32 / 1000.0) * base_sens;
    let dx = (buf[1] as i8) as f32 * scale;
    let dy = (buf[2] as i8) as f32 * scale;
    let wheel = if buf.len() >= 4 { buf[3] as i8 } else { 0 };
    Some(MouseReport {
        buttons: buf[0],
        dx,
        dy,
        wheel,
    })
}
