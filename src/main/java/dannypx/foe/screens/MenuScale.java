package dannypx.foe.screens;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * The scale FOE+'s menus are drawn at: the game's GUI scale, or the biggest whole one below it that leaves them the room
 * they were made for (in quarters on a window too small for 2). So a page looks the same whatever your GUI scale is,
 * instead of shrinking to its small-window layout; everything else (your HUDs, the server's menus) keeps the scale you
 * chose. ScreenMixin draws them at it, and MouseHandlerMixin has the mouse agree.
 */
public final class MenuScale {
    private MenuScale() {}

    /// A menu drawn at this scale.
    public interface Fits {
        default boolean fits() {
            return true;
        }
    }

    /// The least room with every page in full (the Session Summary's six panels, a name and badge on each of the 42 fish at
    /// Cairns).
    static final int NEED_W = 912, NEED_H = 478;

    /// Package-private for tests: the scale for a window this many pixels big, at GUI scale `gui`.
    static double scale(int pixelsW, int pixelsH, int gui) {
        int s = Math.max(1, gui);
        while (s > 1 && (pixelsW / s < NEED_W || pixelsH / s < NEED_H)) s--;
        if (s > 1 || gui <= 1) return s;
        // a small window: at 1 its letters would be tiny, so it's the biggest quarter that fits
        double most = Math.min(pixelsW / (double) NEED_W, pixelsH / (double) NEED_H);
        return Math.max(1, Math.min(gui, Math.floor(most * 4) / 4));
    }

    public static boolean of(Screen screen) {
        return screen instanceof Fits f && f.fits();
    }

    private static double scale(Window w) {
        return scale(w.getWidth(), w.getHeight(), (int) w.getGuiScale());
    }

    /// How much smaller than the game's own scale the menus are (1: the same).
    public static float factor() {
        Window w = Minecraft.getInstance().getWindow();
        return (float) (scale(w) / Math.max(1, (int) w.getGuiScale()));
    }

    /// The room a menu has, in its own pixels.
    public static int width() {
        Window w = Minecraft.getInstance().getWindow();
        return (int) Math.ceil(w.getWidth() / scale(w));
    }

    public static int height() {
        Window w = Minecraft.getInstance().getWindow();
        return (int) Math.ceil(w.getHeight() / scale(w));
    }

    /// Screen pixels per menu pixel, for what's lined up with the screen's own: the menus' scale while one's open.
    static double gui() {
        Minecraft mc = Minecraft.getInstance();
        return of(mc.gui.screen()) ? scale(mc.getWindow()) : mc.getWindow().getGuiScale();
    }

    /// How many menus are being drawn (one can draw the one behind it).
    private static int drawing = 0;

    public static void begin() {
        drawing++;
    }

    public static void end() {
        drawing = Math.max(0, drawing - 1);
    }

    /// Whether what's being drawn is a menu at its own scale (tooltips ask how much room there is).
    public static boolean drawing() {
        return drawing > 0;
    }
}
