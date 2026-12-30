package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The game's own hotbar in the foe+ HUD Style, wherever you've dragged it and at the size you picked (the FOE-R style
 * has its own bottom bar for that). Until it's moved or sized it's exactly where and how the game draws it.
 */
public final class GameHotbar {
    private GameHotbar() {}

    public static final int W = 182, H = 22;

    public static float scale() {
        return Math.max(0.5f, Math.min(2.0f, Configs.hudConfig.gameHotbarScale.get()));
    }

    /// {x, y} of its top-left in GUI units.
    public static float[] place(int guiW, int guiH) {
        float s = scale();
        float px = Configs.hudConfig.gameHotbarX.get(), py = Configs.hudConfig.gameHotbarY.get();
        if (px < 0 || py < 0) return new float[]{guiW / 2f - W * s / 2f, guiH - H * s};
        return new float[]{px / 100f * guiW, py / 100f * guiH};
    }

    /// Moved or sized: then the game's hotbar is drawn through {@link #around}.
    public static boolean changed() {
        var c = Configs.hudConfig;
        return Math.abs(scale() - 1f) > 0.001f || (c.gameHotbarX.get() >= 0 && c.gameHotbarY.get() >= 0);
    }

    /// Draws `vanilla` (the game's hotbar, at its own place) moved and sized to yours.
    public static void around(GuiGraphicsExtractor g, Runnable vanilla) {
        Minecraft mc = Minecraft.getInstance();
        int gw = mc.getWindow().getGuiScaledWidth(), gh = mc.getWindow().getGuiScaledHeight();
        float s = scale();
        float[] at = place(gw, gh);
        // the game's hotbar's own top-left
        float ox = gw / 2f - W / 2f, oy = gh - H;
        g.pose().pushMatrix();
        g.pose().translate(at[0] - ox * s, at[1] - oy * s);
        g.pose().scale(s, s);
        try {
            vanilla.run();
        } finally {
            g.pose().popMatrix();
        }
    }
}
