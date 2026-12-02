pub mod hid;
pub mod matrix;
pub mod dsp;
pub mod mouse_kb;
pub mod catalog;

#[repr(C)]
#[derive(Debug, Clone, Copy, Default)]
pub struct KodaStylusFrame {
    pub valid: bool,
    pub is_hover: bool,
    pub is_tip_down: bool,
    pub is_eraser: bool,
    pub raw_x: i32,
    pub raw_y: i32,
    pub raw_pressure: i32,
    pub max_pressure: i32,
    pub tilt_x_deg: f32,
    pub tilt_y_deg: f32,
    pub pen_rotation_deg: f32,
    pub screen_x: f32,
    pub screen_y: f32,
    pub normalized_pressure: f32,
    pub express_mask: u32,
}

#[no_mangle]
pub extern "C" fn koda_core_version() -> u32 {
    0x020000
}
