use egui::{Color32, Rounding, Stroke};
use crate::boot_intro::BootIntroState;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum StudioTab {
    Engine,
    Mesa,
    Hub,
    PenDisplay,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum EngineModeChoice {
    OwnEngine,
    PrivilegedAdb,
}

pub struct KodaStudioApp {
    pub boot_intro: BootIntroState,
    pub tab: StudioTab,
    pub engine_mode: EngineModeChoice,
    pub active_pressure_levels: u32,
    pub unrestricted_multi_device: bool,
    pub otg_pd_role_idx: usize,
    pub target_hz: f32,
}

impl Default for KodaStudioApp {
    fn default() -> Self {
        Self {
            boot_intro: BootIntroState::default(),
            tab: StudioTab::Engine,
            engine_mode: EngineModeChoice::OwnEngine,
            active_pressure_levels: 16384,
            unrestricted_multi_device: true,
            otg_pd_role_idx: 1,
            target_hz: 120.0,
        }
    }
}

impl KodaStudioApp {
    pub fn ui(&mut self, ctx: &egui::Context, dt_sec: f32) {
        if self.boot_intro.is_active() {
            self.boot_intro.paint(ctx, dt_sec);
            return;
        }

        let mut visuals = egui::Visuals::dark();
        visuals.panel_fill = Color32::from_rgb(11, 13, 18);
        visuals.widgets.noninteractive.bg_fill = Color32::from_rgb(19, 23, 34);
        visuals.widgets.noninteractive.bg_stroke = Stroke::new(1.0, Color32::from_rgb(38, 46, 66));
        visuals.widgets.inactive.rounding = Rounding::same(10.0);
        ctx.set_visuals(visuals);

        egui::TopBottomPanel::top("koda_top_nav").show(ctx, |ui| {
            ui.horizontal(|ui| {
                ui.selectable_value(&mut self.tab, StudioTab::Engine, "ENGINE");
                ui.selectable_value(&mut self.tab, StudioTab::Mesa, "MESA");
                ui.selectable_value(&mut self.tab, StudioTab::Hub, "HUB");
                ui.selectable_value(&mut self.tab, StudioTab::PenDisplay, "PEN DISPLAY");
            });
        });

        egui::CentralPanel::default().show(ctx, |ui| {
            ui.heading(format!("Koda Studio · {:?}", self.tab));
            ui.label(format!("Pressão suportada: {} níveis · Multi-USB Irrestrito: {}", self.active_pressure_levels, self.unrestricted_multi_device));
            ui.label(format!("2º Monitor Sync Target: {:.0} Hz", self.target_hz));
        });
    }
}
