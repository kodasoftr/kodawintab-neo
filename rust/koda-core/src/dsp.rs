use std::f32::consts::PI;

/// Low-pass + One-Euro adaptive filter for sub-pixel stylus smoothing without lag.
#[derive(Debug, Clone, Copy)]
pub struct OneEuroFilter {
    pub min_cutoff: f32,
    pub beta: f32,
    pub d_cutoff: f32,
    prev_x: f32,
    prev_dx: f32,
    initialized: bool,
}

impl OneEuroFilter {
    pub fn new(min_cutoff: f32, beta: f32) -> Self {
        Self {
            min_cutoff,
            beta,
            d_cutoff: 1.0,
            prev_x: 0.0,
            prev_dx: 0.0,
            initialized: false,
        }
    }

    fn alpha(cutoff: f32, dt: f32) -> f32 {
        let tau = 1.0 / (2.0 * PI * cutoff.max(0.01));
        1.0 / (1.0 + tau / dt.max(0.0005))
    }

    pub fn filter(&mut self, value: f32, dt_sec: f32) -> f32 {
        if !self.initialized {
            self.initialized = true;
            self.prev_x = value;
            self.prev_dx = 0.0;
            return value;
        }
        let dt = dt_sec.max(0.0005);
        let dx = (value - self.prev_x) / dt;
        let a_d = Self::alpha(self.d_cutoff, dt);
        let edx = a_d * dx + (1.0 - a_d) * self.prev_dx;
        let cutoff = self.min_cutoff + self.beta * edx.abs();
        let a = Self::alpha(cutoff, dt);
        let out = a * value + (1.0 - a) * self.prev_x;
        self.prev_x = out;
        self.prev_dx = edx;
        out
    }
}
