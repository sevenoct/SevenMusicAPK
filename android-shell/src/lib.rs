
//! Stage 1 of Seven for Android: a bare eframe window. It only proves that the toolchain
//! (NDK, cargo-apk, eframe's Android backend) builds and starts on a phone. The real app
//! is brought over from `seven.patch` in later stages.

use eframe::egui;
use winit::platform::android::activity::AndroidApp;

struct Shell {
    taps: u32,
}

impl eframe::App for Shell {
    fn ui(&mut self, ui: &mut egui::Ui, _frame: &mut eframe::Frame) {
        ui.vertical_centered(|ui| {
            ui.add_space(120.0);
            ui.heading("Seven");
            ui.label("Android, stage 1: the toolchain works.");
            ui.add_space(24.0);
            if ui.button("Tap me").clicked() {
                self.taps += 1;
            }
            ui.label(format!("Taps: {}", self.taps));
        });
    }
}

#[unsafe(no_mangle)]
fn android_main(app: AndroidApp) {
    android_logger::init_once(android_logger::Config::default().with_max_level(log::LevelFilter::Info));
    let options = eframe::NativeOptions { android_app: Some(app), ..Default::default() };
    if let Err(e) = eframe::run_native("Seven", options, Box::new(|_cc| Ok(Box::new(Shell { taps: 0 })))) {
        log::error!("Seven shell stopped: {e}");
    }
}
