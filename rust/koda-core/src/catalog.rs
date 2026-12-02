pub struct TabletHardwareSpec {
    pub vid: u16,
    pub pid: u16,
    pub name: &'static str,
    pub is_pen_display: bool,
    pub max_pressure: i32,
}

pub static HARDWARE_CATALOG: &[TabletHardwareSpec] = &[
    TabletHardwareSpec { vid: 0x056A, pid: 0x03F0, name: "Wacom Intuos Pro (Pro Pen 3)", is_pen_display: false, max_pressure: 8191 },
    TabletHardwareSpec { vid: 0x056A, pid: 0x03B0, name: "Wacom Cintiq Pro 22 / 27", is_pen_display: true, max_pressure: 8191 },
    TabletHardwareSpec { vid: 0x256C, pid: 0x0064, name: "Huion Inspiroy PenTech 4.0 (16K)", is_pen_display: false, max_pressure: 16383 },
    TabletHardwareSpec { vid: 0x256C, pid: 0x006E, name: "Huion Kamvas 16 Gen 3 (16K)", is_pen_display: true, max_pressure: 16383 },
    TabletHardwareSpec { vid: 0x28BD, pid: 0x0935, name: "XP-Pen Deco Pro Gen 2 (16K)", is_pen_display: false, max_pressure: 16383 },
    TabletHardwareSpec { vid: 0x28BD, pid: 0x094A, name: "XP-Pen Artist Pro 16 Gen 2 (16K)", is_pen_display: true, max_pressure: 16383 },
    TabletHardwareSpec { vid: 0x28BD, pid: 0x0905, name: "Ugee S640", is_pen_display: false, max_pressure: 8191 },
];

pub fn lookup_or_universal(vid: u16, pid: u16) -> &'static str {
    HARDWARE_CATALOG
        .iter()
        .find(|spec| spec.vid == vid && spec.pid == pid)
        .map(|s| s.name)
        .unwrap_or("Koda Drive Mesa Universal")
}
