package dannypx.foe.utils;

import net.minecraft.client.Minecraft;

/// A HUD's size, never so small that its letters are cut: at less than one screen pixel per text pixel whole rows of a
/// letter have nowhere to go and are left out, so that's as small as it's drawn. A HUD set clearly smaller gets
/// FOE+'s small letters there instead (three quarters as big), and that's where the sliders and the wheel end.
public final class HudScale {
    private HudScale() {}

    /// The smallest a HUD is drawn: one screen pixel per text pixel.
    static final double SMALLEST_SCREEN_PIXELS = 1.0;
    /// The smallest it can be set to: under this it wouldn't get any smaller.
    static final double SMALLEST_SET = 0.8;

    /// The smallest scale a HUD can be set to at the current GUI scale (a whole 0.05 step, at least `settingMin`):
    /// scrolling stops there, so scrolling back up makes it bigger straight away.
    public static float smallest(float settingMin) {
        Minecraft mc = Minecraft.getInstance();
        double gui = mc == null || mc.getWindow() == null ? 1.0 : mc.getWindow().getGuiScale();
        float floor = gui <= 0 ? settingMin : (float) (Math.ceil(SMALLEST_SET / gui * 20.0 - 1e-6) / 20.0);
        return Math.max(settingMin, floor);
    }

    public static float crisp(float scale) {
        Minecraft mc = Minecraft.getInstance();
        double gui = mc == null || mc.getWindow() == null ? 1.0 : mc.getWindow().getGuiScale();
        return crisp(scale, gui);
    }

    /// Package-private in spirit, public for tests: the same, for a given GUI scale.
    public static float crisp(float scale, double guiScale) {
        if (guiScale <= 0) return scale;
        float min = (float) (SMALLEST_SCREEN_PIXELS / guiScale);
        return Math.max(scale, min);
    }
}
