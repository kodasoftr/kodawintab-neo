pub mod boot_intro;
pub mod studio_app;

use egui::Context;
use studio_app::KodaStudioApp;

pub struct KodaGpuContext {
    pub egui_ctx: Context,
    pub app: KodaStudioApp,
}

impl KodaGpuContext {
    pub fn new() -> Self {
        Self {
            egui_ctx: Context::default(),
            app: KodaStudioApp::default(),
        }
    }

    pub fn render_frame(&mut self, width: f32, height: f32, dt_sec: f32) {
        let mut raw_input = egui::RawInput::default();
        raw_input.screen_rect = Some(egui::Rect::from_min_size(
            egui::Pos2::ZERO,
            egui::vec2(width.max(320.0), height.max(320.0)),
        ));
        raw_input.predicted_dt = dt_sec.clamp(0.002, 0.1);
        self.egui_ctx.run(raw_input, |ctx| {
            self.app.ui(ctx, dt_sec);
        });
    }
}

#[no_mangle]
pub extern "C" fn koda_ui_create() -> *mut KodaGpuContext {
    Box::into_raw(Box::new(KodaGpuContext::new()))
}

#[no_mangle]
pub unsafe extern "C" fn koda_ui_destroy(ptr: *mut KodaGpuContext) {
    if !ptr.is_null() {
        drop(Box::from_raw(ptr));
    }
}
