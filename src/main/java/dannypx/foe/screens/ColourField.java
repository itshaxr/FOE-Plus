package dannypx.foe.screens;

import com.mojang.blaze3d.platform.NativeImage;
import dannypx.foe.FishOnMCExtras;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;

/**
 * A colour picker built into a window: a big field of shades of one hue, the hues beside it, a row of ready colours, and
 * the colour as hex to type in. Tells `changed` as you go.
 */
final class ColourField {
    private static final int TW = 160, TH = 96;
    private static final Identifier TEX = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "colour_field");

    private final IntConsumer changed;
    /// What a colour really turns into (a bobber's neon colours come out softer).
    private final IntUnaryOperator real;
    private final int[] ready;
    private float h, s, v;
    private int x, y, w, fh;
    private EditBox hex;
    private boolean writing;
    private DynamicTexture picture;
    private float drawnHue = -1f;
    /// 1: dragging in the field, 2: on the hues.
    private int drag = 0;

    ColourField(int rgb, int[] ready, IntUnaryOperator real, IntConsumer changed) {
        this.ready = ready;
        this.real = real;
        this.changed = changed;
        set(rgb);
    }

    /// Shows this colour, without telling anyone.
    void set(int rgb) {
        float[] c = java.awt.Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
        // (a grey keeps the hue you were on)
        if (c[1] > 0.01f && c[2] > 0.01f) h = c[0];
        s = c[1];
        v = c[2];
        write();
    }

    int rgb() {
        return real.applyAsInt(java.awt.Color.HSBtoRGB(h, s, v) & 0xFFFFFF) & 0xFFFFFF;
    }

    private void write() {
        if (hex == null) return;
        writing = true;
        hex.setValue(String.format(Locale.ROOT, "%06X", rgb()));
        writing = false;
    }

    private void picked() {
        write();
        changed.accept(rgb());
    }

    /// Lays it out, `height` high in all; the box for its hex, for the screen to add.
    EditBox place(Font font, int x, int y, int w, int height) {
        this.x = x;
        this.y = y;
        this.w = w;
        fh = Math.max(24, height - 24);
        hex = new EditBox(font, x + w - 47, y + fh + 11, 44, 10, Component.literal("Hex"));
        hex.setBordered(false);
        hex.setMaxLength(7);
        hex.setTextColor(FoeSettingsScreen.TITLE);
        hex.setResponder(t -> {
            if (writing) return;
            String q = t.trim().startsWith("#") ? t.trim() : "#" + t.trim();
            int c = q.length() == 7 ? dannypx.foe.screens.element.hud.GameXpBar.parse(q) : -1;
            hex.setTextColor(c < 0 ? 0xFFFF7B7B : FoeSettingsScreen.TITLE);
            if (c < 0) return;
            set2(c);
            changed.accept(rgb());
        });
        write();
        return hex;
    }

    private void set2(int rgb) {
        EditBox keep = hex;
        hex = null;
        set(rgb);
        hex = keep;
    }

    private int fieldW() {
        return w - 20;
    }

    private void paint() {
        if (picture == null) {
            picture = new DynamicTexture(() -> "FOE+ color field", new NativeImage(TW, TH, true));
            Minecraft.getInstance().getTextureManager().register(TEX, picture);
            drawnHue = -1f;
        }
        if (drawnHue == h) return;
        drawnHue = h;
        NativeImage img = picture.getPixels();
        if (img == null) return;
        for (int j = 0; j < TH; j++) for (int i = 0; i < TW; i++)
            img.setPixel(i, j, 0xFF000000 | real.applyAsInt(java.awt.Color.HSBtoRGB(h, i / (TW - 1f), 1f - j / (TH - 1f)) & 0xFFFFFF));
        picture.upload();
    }

    void draw(GuiGraphicsExtractor g, Font font, int mouseX, int mouseY) {
        paint();
        int f = fieldW();
        FoeMainScreen.box(g, x - 1, y - 1, f + 2, fh + 2, FoeSettingsScreen.EDGE, 0xFF000000);
        g.blit(RenderPipelines.GUI_TEXTURED, TEX, x, y, 0f, 0f, f, fh, TW, TH, TW, TH);
        // the hues, down the side
        int hx = x + w - 13;
        FoeMainScreen.box(g, hx - 1, y - 1, 15, fh + 2, FoeSettingsScreen.EDGE, 0xFF000000);
        for (int j = 0; j < fh; j++) g.fill(hx, y + j, hx + 13, y + j + 1, 0xFF000000 | java.awt.Color.HSBtoRGB(j / (float) fh, 0.92f, 1f) & 0xFFFFFF);
        int hy = y + Math.round(h * (fh - 1));
        FoeMainScreen.box(g, hx - 3, hy - 3, 19, 7, 0xFFFEFEFE, 0xFF000000 | java.awt.Color.HSBtoRGB(h, 0.92f, 1f) & 0xFFFFFF);
        // where you are in the field: a ring with the colour in it
        int px = x + Math.round(s * (f - 1)), py = y + Math.round((1 - v) * (fh - 1));
        FoeMainScreen.box(g, px - 5, py - 5, 11, 11, 0xFF000000, 0xFFFEFEFE);
        g.fill(px - 3, py - 3, px + 4, py + 4, dannypx.foe.helper.Swatch.solid(rgb()));

        int by = y + fh + 7;
        for (int i = 0; i < shown(); i++) {
            int qx = x + i * 17;
            boolean hot = StudioScreen.over(mouseX, mouseY, qx, by, 15, 15), on = (real.applyAsInt(ready[i]) & 0xFFFFFF) == rgb();
            FoeMainScreen.box(g, qx, by, 15, 15, on ? 0xFFFEFEFE : hot ? 0xFF7CC8FF : FoeSettingsScreen.EDGE, dannypx.foe.helper.Swatch.solid(real.applyAsInt(ready[i])));
        }
        FoeMainScreen.box(g, x + w - 76, by, 76, 15, hex != null && hex.isFocused() ? FoeSettingsScreen.ACCENT : FoeSettingsScreen.EDGE, FoeSettingsScreen.WELL);
        g.fill(x + w - 74, by + 2, x + w - 60, by + 13, dannypx.foe.helper.Swatch.solid(rgb()));
        g.text(font, "#", x + w - 55, by + 4, FoeSettingsScreen.DIM, false);
    }

    private int shown() {
        return Math.max(0, Math.min(ready.length, (w - 82) / 17));
    }

    boolean click(double mx, double my) {
        if (StudioScreen.over(mx, my, x, y, fieldW(), fh)) drag = 1;
        else if (StudioScreen.over(mx, my, x + w - 17, y - 2, 20, fh + 4)) drag = 2;
        else {
            for (int i = 0; i < shown(); i++) if (StudioScreen.over(mx, my, x + i * 17, y + fh + 7, 16, 15)) {
                set(ready[i]);
                picked();
                return true;
            }
            return false;
        }
        return drag(mx, my);
    }

    boolean drag(double mx, double my) {
        if (drag == 0) return false;
        float dy = (float) Math.max(0, Math.min(1, (my - y) / (fh - 1)));
        if (drag == 1) {
            s = (float) Math.max(0, Math.min(1, (mx - x) / (fieldW() - 1)));
            v = 1 - dy;
        } else {
            h = Math.min(0.9999f, dy);
            // (white, grey or black has no hue to change: a colour comes with it)
            if (s < 0.05f) s = 0.8f;
            if (v < 0.05f) v = 0.9f;
        }
        picked();
        return true;
    }

    void release() {
        drag = 0;
    }

    void close() {
        if (picture != null) Minecraft.getInstance().getTextureManager().release(TEX);
        picture = null;
    }
}
