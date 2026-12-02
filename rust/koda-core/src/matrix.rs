/// 2x3 Affine coordinate matrix for active area, aspect lock, manual/auto rotation, and X/Y inversion.
#[derive(Debug, Clone, Copy)]
pub struct AffineMatrix2x3 {
    pub a: f32,
    pub b: f32,
    pub tx: f32,
    pub c: f32,
    pub d: f32,
    pub ty: f32,
    pub screen_w: f32,
    pub screen_h: f32,
}

impl AffineMatrix2x3 {
    pub fn transform(&self, rx: f32, ry: f32) -> (f32, f32) {
        let sx = (self.a * rx + self.b * ry + self.tx).clamp(0.0, self.screen_w);
        let sy = (self.c * rx + self.d * ry + self.ty).clamp(0.0, self.screen_h);
        (sx, sy)
    }
}
