use egui::{Align2, Color32, FontId, Pos2, Rect, Stroke, Vec2};

pub struct BootIntroState {
    pub elapsed_sec: f32,
    pub duration_sec: f32,
    pub dismissed: bool,
}

impl Default for BootIntroState {
    fn default() -> Self {
        Self {
            elapsed_sec: 0.0,
            duration_sec: 1.8,
            dismissed: false,
        }
    }
}

impl BootIntroState {
    pub fn is_active(&self) -> bool {
        !self.dismissed && self.elapsed_sec < self.duration_sec
    }

    pub fn paint(&mut self, ctx: &egui::Context, dt_sec: f32) {
        self.elapsed_sec += dt_sec.max(0.004);
        let t = (self.elapsed_sec / self.duration_sec).clamp(0.0, 1.0);
        let fade = if t > 0.78 { ((1.0 - t) / 0.22).clamp(0.0, 1.0) } else { 1.0 };
        let alpha = (fade * 255.0) as u8;

        egui::CentralPanel::default()
            .frame(egui::Frame::none().fill(Color32::from_rgb(11, 13, 18)))
            .show(ctx, |ui| {
                let rect: Rect = ui.max_rect();
                let center: Pos2 = rect.center();
                let p = ui.painter();

                p.text(
                    Pos2::new(center.x, center.y - 10.0),
                    Align2::CENTER_CENTER,
                    "kodasoft®",
                    FontId::proportional(38.0),
                    Color32::from_rgba_unmultiplied(245, 247, 252, alpha),
                );
                p.text(
                    Pos2::new(center.x, center.y + 24.0),
                    Align2::CENTER_CENTER,
                    "brasil",
                    FontId::proportional(15.0),
                    Color32::from_rgba_unmultiplied(0, 229, 255, alpha),
                );

                let half_w = 96.0 * t;
                p.line_segment(
                    [Pos2::new(center.x - half_w, center.y + 44.0), Pos2::new(center.x + half_w, center.y + 44.0)],
                    Stroke::new(2.0, Color32::from_rgba_unmultiplied(0, 229, 255, alpha)),
                );

                if ui.rect_contains_pointer(rect) && ui.input(|i| i.pointer.any_pressed()) {
                    self.dismissed = true;
                }
            });
    }
}
