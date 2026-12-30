package dannypx.foe.screens;

import dannypx.foe.helper.Swatch;
import com.mojang.blaze3d.platform.NativeImage;
import dannypx.foe.FishOnMCExtras;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * The on/off switch every FOE+ menu uses: a round-ended track, dark when it's off and lit green when it's on, with
 * a round knob that slides over when it's flipped. Any size (its height sets how round it is).
 */
public final class ToggleSwitch {
    private ToggleSwitch() {}

    private static final int EDGE_OFF = 0xFF0A1420, EDGE_ON = 0xFF0B3A24;
    private static final int TRACK_OFF = 0xFF2A3A4B, TRACK_ON = 0xFF2FB268;
    /// Under the track's top edge (it's set into the menu), and the light along its bottom.
    private static final int DEEP_OFF = 0xFF1D2A38, DEEP_ON = 0xFF1F8A4E, LIP_OFF = 0xFF3A4D61, LIP_ON = 0xFF52D68A;
    private static final int KNOB_OFF = 0xFFA9B8C6, KNOB_ON = 0xFFF3F8FC;
    private static final int SHADE_OFF = 0xFF8292A2, SHADE_ON = 0xFFC3D2DD, SHINE_OFF = 0xFFC2CED9, SHINE_ON = 0xFFFEFEFE;

    /// Each switch's knob, 0 (off) to 1 (on), and when it was last drawn.
    private record Knob(float at, long drawn) {}

    private static final Map<Object, Knob> KNOBS = new HashMap<>();

    /// Where a switch's knob is now, sliding to where it should be. `key`: what it's the switch of.
    private static float slide(Object key, boolean on) {
        long now = System.nanoTime();
        float to = on ? 1f : 0f, at = to;
        Knob k = KNOBS.get(key);
        // (not drawn just now, so the menu was away: straight to where it should be)
        if (k != null && now - k.drawn < 250_000_000L) {
            at = k.at + (to - k.at) * Math.min(1f, (now - k.drawn) / 1_000_000_000f * 18f);
            if (Math.abs(to - at) < 0.01f) at = to;
        }
        if (KNOBS.size() > 512) KNOBS.clear();
        KNOBS.put(key, new Knob(at, now));
        return at;
    }

    public static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean on, Object key) {
        float t = slide(key, on);
        if ((t == 0f || t == 1f) && still(g, x, y, w, h, t == 1f)) return;
        pieces(g, x, y, w, h, t);
    }

    private static void pieces(GuiGraphicsExtractor g, int x, int y, int w, int h, float t) {
        round(g, x, y, w, h, SoundsScreen.mix(EDGE_OFF, EDGE_ON, t));
        round(g, x + 1, y + 1, w - 2, h - 2, SoundsScreen.mix(DEEP_OFF, DEEP_ON, t));
        round(g, x + 1, y + 2, w - 2, h - 3, SoundsScreen.mix(LIP_OFF, LIP_ON, t));
        round(g, x + 1, y + 2, w - 2, h - 4, SoundsScreen.mix(TRACK_OFF, TRACK_ON, t));
        int kx = x + Math.round(t * (w - h));
        round(g, kx, y, h, h, SoundsScreen.mix(EDGE_OFF, EDGE_ON, t));
        round(g, kx + 1, y + 1, h - 2, h - 2, SoundsScreen.mix(SHADE_OFF, SHADE_ON, t));
        round(g, kx + 1, y + 1, h - 2, h - 3, SoundsScreen.mix(SHINE_OFF, SHINE_ON, t));
        round(g, kx + 1, y + 2, h - 2, h - 4, SoundsScreen.mix(KNOB_OFF, KNOB_ON, t));
    }

    /// The pictures of switches that aren't moving, by size and which way they are. One is over forty little pieces
    /// otherwise, and the game checks each piece against all the others: with a menu full of them that was a third of
    /// the menu's time.
    private static final Map<Integer, Identifier> STILL = new HashMap<>();

    private static boolean still(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean on) {
        if (w < 4 || h < 4 || w > 200 || h > 100) return false;
        int key = w * 1000 + h * 2 + (on ? 1 : 0);
        Identifier id = STILL.get(key);
        if (id == null) {
            if (STILL.size() >= 64) return false;
            NativeImage to = new NativeImage(w, h, true);
            drawing = to;
            try {
                pieces(null, 0, 0, w, h, on ? 1f : 0f);
            } finally {
                drawing = null;
            }
            id = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "toggle_switch/" + key);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "FOE+ switch", to));
            STILL.put(key, id);
        }
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, w, h, w, h);
        return true;
    }

    /// The picture being made, else null: pieces go straight to the screen.
    private static NativeImage drawing = null;

    private static void piece(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int c) {
        if (drawing == null) {
            g.fill(x0, y0, x1, y1, c);
            return;
        }
        for (int y = Math.max(0, y0); y < Math.min(drawing.getHeight(), y1); y++)
            for (int x = Math.max(0, x0); x < Math.min(drawing.getWidth(), x1); x++) drawing.setPixel(x, y, c);
    }

    /// A shape with round ends (a circle when it's as wide as it's high).
    private static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int colour) {
        int c = Swatch.solid(colour);
        double r = h / 2.0;
        int from = 0, last = inset(0, r);
        // rows of the same length go in one piece
        for (int i = 1; i <= h; i++) {
            int in = i == h ? -1 : inset(i, r);
            if (in == last) continue;
            piece(g, x + last, y + from, x + w - last, y + i, c);
            from = i;
            last = in;
        }
    }

    private static int inset(int row, double r) {
        double d = r - row - 0.5;
        return (int) Math.round(r - Math.sqrt(Math.max(0, r * r - d * d)));
    }
}
