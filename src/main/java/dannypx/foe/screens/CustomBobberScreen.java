package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.type.BobberShape;
import dannypx.foe.type.BobberStyle;
import dannypx.foe.type.CustomBobber;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * O → Bobber → Custom: your bobber in 3D (turning by itself, drag to spin it), the part you're colouring
 * (Body or Stripe) flashing on it, and one colour picker right beside it: a shade square, a hue bar, quick colours
 * and a hex box. The square shows colours as they'll really look: neon ones are toned down for everyone.
 */
public class CustomBobberScreen extends Screen {
    private final Screen parent;
    /// The bobber being coloured: Custom, or a preset being recoloured.
    private final BobberStyle style;
    /// 0: body (a preset's main colour), 1: stripe (its second).
    private int part = 0;
    private final int[] colour;
    /// The picker's hue, saturation and brightness for the part being edited (kept so a grey keeps its hue).
    private float hue, sat, val;
    private EditBox hex;
    private boolean settingHex;
    /// Turning: the angle, and whether you're dragging it (it waits a moment after you let go before turning again).
    private float yaw = (float) Math.PI + 0.6f, pitch = 0.42f;
    private boolean spinning, pickingSquare, pickingHue;
    private long lastDragAt;
    private double lastMx, lastMy;
    private long lastFrame = 0L;
    private int px, py;
    static final int PW = 330, PH = 214;
    // layout (inside the panel)
    static final int VIEW_X = 10, VIEW_Y = 24, VIEW = 124;
    static final int SQ_X = 150, SQ_Y = 58, SQ_W = 120, SQ_H = 78, HUE_X = SQ_X + SQ_W + 6, HUE_W = 10;
    static final int[] QUICK = {0xFFFFFF, 0x1E1E22, 0xD8232A, 0xF28C1E, 0xF2C230, 0x3FAA3A, 0x36B5C8, 0x2F6FE0,
            0x7A3CD0, 0xE85FA8, 0x8A5A2C, 0x8A8F99};

    public CustomBobberScreen(Screen parent, BobberStyle style) {
        super(Component.literal("Custom bobber"));
        this.parent = parent;
        this.style = style;
        int[] own = CustomBobber.own(style);
        int[] start = own != null ? own : CustomBobber.originals(style);
        colour = new int[CustomBobber.partCount(style)];
        for (int k = 0; k < colour.length; k++) colour[k] = CustomBobber.tame(k < start.length ? start[k] : 0xFFFFFF);
        loadHsb();
    }

    private boolean custom() {
        return style == BobberStyle.CUSTOM;
    }

    private String partName(int p) {
        if (custom()) return p == 0 ? "Body" : "Stripe";
        if (colour.length <= 2) return p == 0 ? "Main" : "Second";
        return p == 0 ? "Main" : "Part " + (p + 1);
    }

    private void loadHsb() {
        int c = colour[part];
        float[] hsb = java.awt.Color.RGBtoHSB(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, null);
        if (hsb[1] > 0.01f && hsb[2] > 0.01f) hue = hsb[0];
        sat = hsb[1];
        val = hsb[2];
    }

    private void setFromHsb() {
        colour[part] = CustomBobber.tame(java.awt.Color.HSBtoRGB(hue, sat, val) & 0xFFFFFF);
        syncHex();
    }

    private void syncHex() {
        if (hex == null) return;
        settingHex = true;
        hex.setValue(String.format(Locale.ROOT, "#%06X", colour[part]));
        settingHex = false;
    }

    @Override
    protected void init() {
        px = (width - PW) / 2;
        py = Math.max(10, (height - PH) / 2);
        // the two parts
        int parts = colour.length, bw = partW();
        for (int i = 0; i < parts; i++) {
            final int which = i;
            String label = "   " + partName(i);
            boolean fits = font.width(label) + 6 <= bw;
            addRenderableWidget(Button.builder(Component.literal(fits ? label : ""), b -> select(which)).bounds(px + SQ_X + i * (bw + 4), py + 24, bw, 20)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(partName(i)))).build());
        }
        hex = new EditBox(font, px + SQ_X + 66, py + SQ_Y + SQ_H + 22, 60, 14, Component.literal("Hex"));
        hex.setMaxLength(7);
        hex.setResponder(v -> {
            if (settingHex) return;
            int c = dannypx.foe.screens.element.hud.GameXpBar.parse(v);
            if (c < 0) return;
            colour[part] = CustomBobber.tame(c);
            loadHsb();
        });
        addRenderableWidget(hex);
        syncHex();
        int by = py + PH - 26;
        var shape = Configs.rendererConfig.bobberShape;
        addRenderableWidget(Button.builder(Component.literal("Shape: ").append(Component.literal(shape.get().displayName()).withStyle(ChatFormatting.AQUA)), b -> {
            shape.accept(shape.get().next());
            Configs.rendererConfig.save();
            rebuildWidgets();
        }).bounds(px + 10, by, 124, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
            int[] o = CustomBobber.originals(style);
            for (int k = 0; k < colour.length; k++) colour[k] = CustomBobber.tame(k < o.length ? o[k] : 0xFFFFFF);
            loadHsb();
            syncHex();
        }).bounds(px + SQ_X, by, 54, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> back()).bounds(px + SQ_X + 58, by, 54, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done").withStyle(ChatFormatting.GREEN), b -> save()).bounds(px + PW - 64, by, 54, 20).build());
    }

    /// The part buttons' width: three fit where two did.
    private int partW() {
        int n = colour.length;
        return n <= 2 ? 66 : (170 - 4 * (n - 1)) / n;
    }

    private void select(int p) {
        part = p;
        loadHsb();
        syncHex();
    }

    private void save() {
        var cfg = Configs.rendererConfig;
        CustomBobber.setOwn(style, colour.clone());
        cfg.bobberStyle.accept(style);
        if (!cfg.showNewFishingHook.get()) cfg.showNewFishingHook.accept(true);
        cfg.save();
        dannypx.foe.nearby_dispatcher.types.ModUserType.announceBobber();
        back();
    }

    private void back() {
        minecraft.setScreen(parent);
    }

    @Override
    public void onClose() {
        back();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    //region Drawing
    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0L ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (!spinning && now - lastDragAt > 1500L) yaw += dt * 0.7f;

        g.fill(px, py, px + PW, py + PH, 0xE0101418);
        g.renderOutline(px, py, PW, PH, 0xFF3A4450);
        Component title = custom() ? Component.literal("ᴄᴜsᴛᴏᴍ ʙᴏʙʙᴇʀ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                : Component.literal("ʀᴇᴄᴏʟᴏᴜʀ ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD).append(Component.literal(style.displayName()).withStyle(ChatFormatting.WHITE));
        g.drawString(font, title, px + 10, py + 8, 0xFFFFFFFF, true);
        g.drawString(font, Component.literal("Pick a part, then its colour").withStyle(ChatFormatting.GRAY), px + SQ_X, py + 8, 0xFFFFFFFF, false);

        // the 3D view
        g.fill(px + VIEW_X, py + VIEW_Y, px + VIEW_X + VIEW, py + VIEW_Y + VIEW, 0xFF1A2028);
        g.renderOutline(px + VIEW_X, py + VIEW_Y, VIEW, VIEW, 0xFF2C3440);
        // (the bobber with its nub and hook is a little taller below its middle than above: raised to sit centred)
        drawBobber(g, px + VIEW_X + VIEW / 2, py + VIEW_Y + VIEW / 2 - 6, now);
        g.drawCenteredString(font, Component.literal("drag to spin").withStyle(ChatFormatting.DARK_GRAY), px + VIEW_X + VIEW / 2, py + VIEW_Y + VIEW - 11, 0xFFFFFFFF);

        super.render(g, mx, my, delta);

        // the part buttons' swatches, and the one you're editing
        int bw = partW();
        for (int i = 0; i < colour.length; i++) {
            int bx = px + SQ_X + i * (bw + 4), by = py + 24;
            boolean named = font.width("   " + partName(i)) + 6 <= bw;
            if (!named) {       // just its colour, in the middle
                int mx0 = bx + bw / 2 - 5;
                g.fill(mx0 - 1, by + 4, mx0 + 11, by + 16, 0xFF000000);
                g.fill(mx0, by + 5, mx0 + 10, by + 15, dannypx.foe.helper.Swatch.solid(colour[i]));
                if (i == part) g.renderOutline(bx - 1, by - 1, bw + 2, 22, 0xFFFFFFFF);
                continue;
            }
            g.fill(bx + 5, by + 5, bx + 15, by + 15, 0xFF000000);
            g.fill(bx + 6, by + 6, bx + 14, by + 14, dannypx.foe.helper.Swatch.solid(colour[i]));
            if (i == part) g.renderOutline(bx - 1, by - 1, bw + 2, 22, 0xFFFFFFFF);
        }
        g.drawString(font, Component.literal(partName(part) + " colour").withStyle(ChatFormatting.WHITE), px + SQ_X, py + SQ_Y - 10, 0xFFFFFFFF, false);

        // the shade square (as the colours will really look), and the hue bar
        int sx = px + SQ_X, sy = py + SQ_Y + 3;
        for (int x = 0; x < SQ_W; x += 2) {
            for (int y = 0; y < SQ_H; y += 2) {
                float s = x / (float) (SQ_W - 1), v = 1f - y / (float) (SQ_H - 1);
                int c = CustomBobber.tame(java.awt.Color.HSBtoRGB(hue, s, v) & 0xFFFFFF);
                g.fill(sx + x, sy + y, sx + x + 2, sy + y + 2, dannypx.foe.helper.Swatch.solid(c));
            }
        }
        g.renderOutline(sx - 1, sy - 1, SQ_W + 2, SQ_H + 2, 0xFF000000);
        int kx = sx + Math.round(sat * (SQ_W - 1)), ky = sy + Math.round((1f - val) * (SQ_H - 1));
        g.renderOutline(kx - 2, ky - 2, 5, 5, val > 0.6f ? 0xFF000000 : 0xFFFFFFFF);
        int hx = px + HUE_X;
        for (int y = 0; y < SQ_H; y++) g.fill(hx, sy + y, hx + HUE_W, sy + y + 1, 0xFF000000 | (java.awt.Color.HSBtoRGB(y / (float) SQ_H, 1f, 1f) & 0xFFFFFF));
        g.renderOutline(hx - 1, sy - 1, HUE_W + 2, SQ_H + 2, 0xFF000000);
        int hy = sy + Math.round(hue * SQ_H);
        g.fill(hx - 2, hy - 1, hx + HUE_W + 2, hy + 1, 0xFFFFFFFF);

        // quick colours
        int qy = sy + SQ_H + 5;
        for (int i = 0; i < QUICK.length; i++) {
            int qx = sx + i * 11;
            int c = CustomBobber.tame(QUICK[i]);
            g.fill(qx, qy, qx + 9, qy + 9, 0xFF000000);
            g.fill(qx + 1, qy + 1, qx + 8, qy + 8, 0xFF000000 | c);
            if (c == colour[part]) g.renderOutline(qx - 1, qy - 1, 11, 11, 0xFFFFFFFF);
        }
        g.drawString(font, Component.literal("Hex").withStyle(ChatFormatting.GRAY), sx + 44, qy + 17 + 3, 0xFFFFFFFF, false);
        g.drawString(font, Component.literal("Neon colours are softened").withStyle(ChatFormatting.DARK_GRAY), sx, qy + 32 - 1 + 0, 0xFFFFFFFF, false);
    }

    /// The bobber, drawn ray by ray (2 by 2 pixels): the block or the ball, the nub on top and the hook below, lit
    /// from the top left, the part you're editing flashing.
    private void drawBobber(GuiGraphics g, int cx, int cy, long now) {
        boolean round = Configs.rendererConfig.bobberShape.get() == BobberShape.ROUND;
        float scale = 17f;                       // screen pixels per model unit (the body is 3 units)
        float flash = 0f;
        float cyaw = (float) Math.cos(yaw), syaw = (float) Math.sin(yaw), cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        int half = 56, n = half;          // cells of 2 by 2 pixels
        int[] colours = new int[n * n];
        boolean[] mine = new boolean[n * n];
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int ox = -half + i * 2, oy = -half + j * 2;
                // view-space ray: from the front, straight in
                float vx = (ox + 1) / scale, vy = -(oy + 1) / scale;
                // into model space: undo pitch (about x), then yaw (about y)
                float[] o = toModel(vx, vy, -10f, cyaw, syaw, cp, sp);
                float[] d = toModel(0f, 0f, 1f, cyaw, syaw, cp, sp);
                texelPart = -1;
                lastHitTexel = false;
                int c = trace(o, d, round, flash);
                colours[j * n + i] = c;
                mine[j * n + i] = c != 0 && lastHitTexel && texelPart == part + 1;
                if (c != 0) g.fill(cx + ox, cy + oy, cx + ox + 2, cy + oy + 2, c);
            }
        }
    }

    /// Whether the last ray's nearest hit was the bobber's body (not the hook or nub).
    private boolean lastHitTexel;

    private static float[] toModel(float x, float y, float z, float cyaw, float syaw, float cp, float sp) {
        // undo pitch
        // (positive pitch: looking down on it from above, so its top shows, not its underside)
        float y1 = y * cp - z * sp, z1 = y * sp + z * cp;
        // undo yaw
        float x2 = x * cyaw + z1 * syaw, z2 = -x * syaw + z1 * cyaw;
        return new float[]{x2, y1, z2};
    }

    /// The colour where the ray meets the bobber (0: nothing).
    private int trace(float[] o, float[] d, boolean round, float flash) {
        float best = Float.MAX_VALUE;
        int hit = 0;
        // the nub and the hook (dark), as small boxes
        float[][] dark = {{-0.3f, 1.5f, -0.3f, 0.3f, 2.3f, 0.3f}, {-0.3f, -2.6f, -0.3f, 0.3f, -1.5f, 0.3f},
                {-1.2f, -3.1f, -0.3f, 0.3f, -2.5f, 0.3f}, {-1.4f, -2.8f, -0.3f, -0.8f, -2.2f, 0.3f}};
        for (float[] b : dark) {
            float[] r = box(o, d, b);
            if (r != null && r[0] < best) { best = r[0]; hit = shade(0xFF2C2D35, (int) r[1]); }
        }
        if (round) {
            float rad = 1.6f;
            float bq = o[0] * d[0] + o[1] * d[1] + o[2] * d[2];
            float cq = o[0] * o[0] + o[1] * o[1] + o[2] * o[2] - rad * rad;
            float disc = bq * bq - cq;
            if (disc >= 0) {
                float t = -bq - (float) Math.sqrt(disc);
                if (t < best) {
                    float x = (o[0] + d[0] * t) / rad, y = (o[1] + d[1] * t) / rad, z = (o[2] + d[2] * t) / rad;
                    // its row from the side faces by height, round and round by angle
                    float v = (float) (Math.acos(Math.max(-1f, Math.min(1f, y))) / Math.PI);
                    // round and round in the texture's order (its four sides: -x, +z, +x, -z, each one's right edge
                    // meeting the next one's left), as on the block
                    float u = (float) ((((1.25 * Math.PI - Math.atan2(z, x)) / (2 * Math.PI)) % 1.0 + 1.0) % 1.0);
                    int tx = Math.min(47, (int) (u * 48)), ty = 12 + Math.min(11, (int) (v * 12));
                    int c = texel(tx, ty, flash);
                    if (c != 0) {
                        float light = 0.55f + 0.45f * Math.max(0f, -0.45f * x + 0.75f * y - 0.5f * z);
                        best = t;
                        hit = mul(c, light);
                        lastHitTexel = true;
                    }
                }
            }
        } else {
            float[] r = box(o, d, new float[]{-1.5f, -1.5f, -1.5f, 1.5f, 1.5f, 1.5f});
            if (r != null && r[0] < best) {
                float t = r[0];
                int face = (int) r[1];
                float x = o[0] + d[0] * t, y = o[1] + d[1] * t, z = o[2] + d[2] * t;
                int tx, ty;
                float rowV = Math.min(0.999f, Math.max(0f, (1.5f - y) / 3f));
                switch (face) {
                    case 2 -> { tx = 12 + (int) (Math.min(0.999f, (x + 1.5f) / 3f) * 12); ty = (int) (Math.min(0.999f, (z + 1.5f) / 3f) * 12); }   // top
                    case 3 -> { tx = 24 + (int) (Math.min(0.999f, (x + 1.5f) / 3f) * 12); ty = (int) (Math.min(0.999f, (z + 1.5f) / 3f) * 12); }   // bottom
                    // the sides as the game draws them (its model is turned upside down, so the texture's front is
                    // +z): each face's left to right as you look at it, its top row at the top
                    case 5 -> { tx = 12 + (int) (Math.min(0.999f, (x + 1.5f) / 3f) * 12); ty = 12 + (int) (rowV * 12); }                           // +z (front)
                    case 1 -> { tx = 24 + (int) (Math.min(0.999f, (1.5f - z) / 3f) * 12); ty = 12 + (int) (rowV * 12); }                           // +x
                    case 4 -> { tx = 36 + (int) (Math.min(0.999f, (1.5f - x) / 3f) * 12); ty = 12 + (int) (rowV * 12); }                           // -z
                    default -> { tx = (int) (Math.min(0.999f, (z + 1.5f) / 3f) * 12); ty = 12 + (int) (rowV * 12); }                               // -x
                }
                int c = texel(tx, ty, flash);
                if (c != 0) { best = t; hit = shade(c, face); lastHitTexel = true; }
            }
        }
        return hit;
    }

    /// The part of the texture pixel last returned by texel (for the outline round the part you're editing).
    private int texelPart;

    /// A texture pixel in your colours, exactly as they'll look (the part you're editing is outlined, not tinted).
    private int texel(int tx, int ty, float flash) {
        int c = CustomBobber.colourAt(style, tx, ty, colour);
        if (c == 0) return 0;
        texelPart = CustomBobber.partAt(style, tx, ty);
        return c;
    }

    /// The ray against a box {minX, minY, minZ, maxX, maxY, maxZ}: {t, face} (face 0/1 x-/x+, 2/3 y+/y-, 4/5 z-/z+), or null.
    private static float[] box(float[] o, float[] d, float[] b) {
        float tmin = -Float.MAX_VALUE, tmax = Float.MAX_VALUE;
        int face = -1;
        for (int a = 0; a < 3; a++) {
            float lo = b[a], hi = b[a + 3];
            if (Math.abs(d[a]) < 1e-6f) {
                if (o[a] < lo || o[a] > hi) return null;
                continue;
            }
            float t1 = (lo - o[a]) / d[a], t2 = (hi - o[a]) / d[a];
            boolean enterLow = t1 < t2;
            float near = Math.min(t1, t2), far = Math.max(t1, t2);
            if (near > tmin) {
                tmin = near;
                face = switch (a) {
                    case 0 -> enterLow ? 0 : 1;
                    case 1 -> enterLow ? 3 : 2;
                    default -> enterLow ? 4 : 5;
                };
            }
            tmax = Math.min(tmax, far);
            if (tmin > tmax) return null;
        }
        return tmin < 0 ? null : new float[]{tmin, face};
    }

    private static int shade(int c, int face) {
        float light = switch (face) {
            case 2 -> 1.0f;
            case 3 -> 0.5f;
            case 0, 1 -> 0.8f;
            default -> 0.65f;
        };
        return mul(c, light);
    }

    private static int mul(int c, float k) {
        int r = Math.min(255, Math.round((c >> 16 & 0xFF) * k)), g = Math.min(255, Math.round((c >> 8 & 0xFF) * k)), b = Math.min(255, Math.round((c & 0xFF) * k));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int blend(int a, int b, float t) {
        int r = Math.round((a >> 16 & 0xFF) * (1 - t) + (b >> 16 & 0xFF) * t);
        int g = Math.round((a >> 8 & 0xFF) * (1 - t) + (b >> 8 & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }
    //endregion

    //region Mouse
    private boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        double mx = e.x(), my = e.y();
        int sx = px + SQ_X, sy = py + SQ_Y + 3;
        if (e.button() == 0) {
            if (in(mx, my, px + VIEW_X, py + VIEW_Y, VIEW, VIEW)) {
                spinning = true; lastMx = mx; lastMy = my;
                return true;
            }
            if (in(mx, my, sx - 2, sy - 2, SQ_W + 4, SQ_H + 4)) {
                pickingSquare = true; pickSquare(mx, my);
                return true;
            }
            if (in(mx, my, px + HUE_X - 3, sy - 2, HUE_W + 6, SQ_H + 4)) {
                pickingHue = true; pickHue(my);
                return true;
            }
            int qy = sy + SQ_H + 5;
            for (int i = 0; i < QUICK.length; i++) {
                if (in(mx, my, sx + i * 11, qy, 9, 9)) {
                    colour[part] = CustomBobber.tame(QUICK[i]);
                    loadHsb();
                    syncHex();
                    return true;
                }
            }
        }
        return super.mouseClicked(e, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        double mx = e.x(), my = e.y();
        if (spinning) {
            yaw += (float) (mx - lastMx) * 0.03f;
            pitch = Math.max(-1.2f, Math.min(1.2f, pitch + (float) (my - lastMy) * 0.02f));
            lastMx = mx; lastMy = my;
            lastDragAt = System.currentTimeMillis();
            return true;
        }
        if (pickingSquare) { pickSquare(mx, my); return true; }
        if (pickingHue) { pickHue(my); return true; }
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        if (spinning) lastDragAt = System.currentTimeMillis();
        spinning = pickingSquare = pickingHue = false;
        return super.mouseReleased(e);
    }

    private void pickSquare(double mx, double my) {
        int sx = px + SQ_X, sy = py + SQ_Y + 3;
        sat = (float) Math.max(0, Math.min(1, (mx - sx) / (SQ_W - 1)));
        val = (float) Math.max(0, Math.min(1, 1 - (my - sy) / (SQ_H - 1)));
        setFromHsb();
    }

    private void pickHue(double my) {
        int sy = py + SQ_Y + 3;
        hue = (float) Math.max(0, Math.min(0.999, (my - sy) / SQ_H));
        setFromHsb();
    }
    //endregion
}
