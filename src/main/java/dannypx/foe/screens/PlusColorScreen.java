package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.TextDisplayHandler;
import dannypx.foe.helper.NameTagMarker;
import dannypx.foe.nearby_dispatcher.types.ModUserType;
import dannypx.foe.screens.element.hud.GameXpBar;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * O → My look → + Colour: you on a dock at dusk with your name and its + over your head, as everyone with FOE+ sees it;
 * beside it the ready colours, and a picker for any other. What you pick shows straight away, and goes out to the
 * others when you close it. The developer also gets Rainbow and beta testers Green; those only exist for their UUIDs.
 */
public class PlusColorScreen extends StudioScreen {
    /// "Your own": any colour, from the picker.
    private static final int CUSTOM = -2;
    private static final int[] READY = {0xFF5C5C, 0xFF7A3C, 0xFFB52E, 0xFFE14D, 0xA8E05F, 0x4FD06A, 0x35D6B0, 0x36C5F0, 0x4E8BFF, 0x7C6BFF, 0xB06BFF, 0xF07AD0, 0xFFB3C8, 0xFFFFFF, 0xA9BDD2, 0x6B7488};

    private ColourField field;
    private boolean changed;
    private int tileY, tileW, tileH, cols, pickY, pickH, stageH;
    private boolean bare;

    /// A ready colour: its number in the list (or SPECIAL), and name.
    private record Tile(int value, String name) {}

    private final List<Tile> tiles = new ArrayList<>();

    public PlusColorScreen(Screen parent) {
        super(parent, "+ Color");
    }

    private UUID me() {
        return minecraft != null && minecraft.player != null ? minecraft.player.getUUID() : null;
    }

    private boolean isDev() {
        return TextDisplayHandler.rainbow(me());   // the developer, or a player given the rainbow +
    }

    private boolean isBeta() {
        UUID me = me();
        return me != null && TextDisplayHandler.BETA_TESTERS.contains(me);
    }

    /// Your own colour, or -1.
    private static int custom() {
        return GameXpBar.parse(Configs.rendererConfig.foePlusCustomColor.get());
    }

    /// What's on now (nothing picked yet = your special + if you have one, else gold).
    private int selected() {
        if (custom() >= 0) return CUSTOM;
        int value = Configs.rendererConfig.foePlusColor.get();
        if (NameTagMarker.isListColor(value)) return value;
        return isDev() || isBeta() ? NameTagMarker.SPECIAL : 0;
    }

    private int rgbOf(int value, long now) {
        if (value == NameTagMarker.SPECIAL) return isDev() ? Mth.hsvToRgb((now % 3000L) / 3000f, 0.75f, 1f) & 0xFFFFFF : 0x55FF55;
        return value == CUSTOM ? Math.max(0, custom()) : NameTagMarker.plusColor(value).rgb();
    }

    private String nameOf(int value) {
        if (value == CUSTOM) return "Your own";
        return value == NameTagMarker.SPECIAL ? isDev() ? TextDisplayHandler.specialName(me()) : "Green" : NameTagMarker.plusColor(value).name();
    }

    @Override
    protected void init() {
        super.init();
        tiles.clear();
        if (isDev() || isBeta()) tiles.add(new Tile(NameTagMarker.SPECIAL, nameOf(NameTagMarker.SPECIAL)));
        for (int c = 0; c < NameTagMarker.PLUS_COLORS.size(); c++) tiles.add(new Tile(c, NameTagMarker.PLUS_COLORS.get(c).name()));
        int bottom = wy + wh - PAD;
        stageH = wh - 2 * PAD - 58;
        // a very low window: only the +'s, their names on hover
        bare = wh < 250;
        cols = bare ? 9 : Math.max(4, Math.min(6, rw / 74));
        tileW = (rw - (cols - 1) * 5) / cols;
        int rows = (tiles.size() + cols - 1) / cols;
        tileY = wy + PAD + 34;
        // the tiles take what the picker leaves them
        int room = bottom - 26 - tileY - 18, least = 78;
        tileH = Math.max(15, Math.min(38, (room - least) / rows - 5));
        pickY = tileY + rows * (tileH + 5) + 16;
        pickH = bottom - 28 - pickY;
        if (field == null) field = new ColourField(custom() >= 0 ? custom() : rgbOf(selected(), 0L), READY, c -> c, this::own);
        addRenderableWidget(field.place(font, rx, pickY, rw, pickH));
        add(new Btn("Done", wx + ww - PAD - 64, bottom - 20, 64, 20, false, true, true, null, this::onClose));
    }

    /// Any colour, from the picker (FOE+ versions without it show the nearest one of the list).
    private void own(int rgb) {
        Configs.rendererConfig.foePlusCustomColor.accept(String.format(Locale.ROOT, "#%06X", rgb));
        Configs.rendererConfig.foePlusColor.accept(NameTagMarker.nearestListColor(rgb));
        TextDisplayHandler.instance().onOwnColorChanged();
        changed = true;
    }

    private void pick(int value) {
        Configs.rendererConfig.foePlusCustomColor.accept("");
        Configs.rendererConfig.foePlusColor.accept(value);
        TextDisplayHandler.instance().onOwnColorChanged();
        if (value != NameTagMarker.SPECIAL) field.set(rgbOf(value, 0L));
        changed = true;
    }

    /// The + after your name, as it is now.
    private Component sign(long now) {
        int on = selected();
        if (on == CUSTOM) return NameTagMarker.rgbMarker(custom());
        if (on == NameTagMarker.SPECIAL) return isDev() ? TextDisplayHandler.specialMarker(me(), now) : NameTagMarker.BETA_MARKER;
        return NameTagMarker.colorMarker(on);
    }

    private Component you(long now) {
        String name = minecraft.player != null ? minecraft.player.getName().getString() : minecraft.getUser().getName();
        return Component.empty().append(Component.literal(name).withStyle(ChatFormatting.WHITE)).append(NameTagMarker.GAP).append(sign(now));
    }

    //region Drawing
    @Override
    void draw(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = System.currentTimeMillis();
        int on = selected(), y = wy + PAD;
        scene(g, mouseX, mouseY, now);

        // the head: what it is, and the one you have on
        g.pose().pushMatrix();
        g.pose().translate(rx, y + 1);
        g.pose().scale(2f, 2f);
        g.drawString(font, bold("Your +"), 0, 0, 0xFFFFFFFF, true);
        g.pose().popMatrix();
        g.drawString(font, fit("It comes after your name, for everyone with FOE+", rw), rx, y + 21, DIM, false);
        int rgb = rgbOf(on, now), nw = font.width(bold(nameOf(on)));
        if (rw > 260) {
            box(g, rx + rw - nw - 32, y, nw + 32, 20, dannypx.foe.helper.Swatch.solid(rgb), WELL);
            plus(g, rx + rw - nw - 25, y + 5, 10, rgb);
            g.drawString(font, bold(nameOf(on)), rx + rw - nw - 8, y + 6, 0xFFFFFFFF, false);
        }

        for (int i = 0; i < tiles.size(); i++) {
            Tile t = tiles.get(i);
            int x = tileX(i), ty = tileTop(i), c = rgbOf(t.value(), now);
            boolean hot = over(mouseX, mouseY, x, ty, tileW, tileH), sel = t.value() == on;
            int edge = sel ? 0xFFFEFEFE : hot ? 0xFF000000 | mix(c, 0xFFFFFF, 0.3f) : 0xFF23425F;
            if (sel || hot) box(g, x - 1, ty - 1, tileW + 2, tileH + 2, 0x60000000 | c, 0);
            box(g, x, ty, tileW, tileH, edge, 0xFF101F32);
            // its colour, glowing up from the bottom
            g.fillGradient(x + 1, ty + 1, x + tileW - 1, ty + tileH - 1, mix(0x101F32, c, hot ? 0.30f : 0.12f), mix(0x101F32, c, sel ? 0.55f : hot ? 0.5f : 0.34f));
            if (bare) {
                plus(g, x + (tileW - 10) / 2, ty + (tileH - 10) / 2, 10, c);
                if (hot) tip(t.name());
            } else if (tileH >= 30) {
                plus(g, x + tileW / 2 - 6, ty + 5 - (hot ? 1 : 0), 13, c);
                g.drawCenteredString(font, fit(t.name(), tileW - 4), x + tileW / 2, ty + tileH - 12, sel || hot ? 0xFFFFFFFF : TEXT);
            } else {
                plus(g, x + 4, ty + tileH / 2 - 5, 10, c);
                String name = font.width(t.name()) <= tileW - 20 ? t.name() : t.name().replace("Dark ", "Dk ").replace("Light ", "Lt ");
                g.drawString(font, fit(name, tileW - 20), x + 18, ty + (tileH - 8) / 2 + 1, sel || hot ? 0xFFFFFFFF : TEXT, false);
            }
        }
        g.drawString(font, bold("Or any color"), rx, pickY - 13, on == CUSTOM ? 0xFFFFFFFF : SOFT, false);
        if (on == CUSTOM) {
            int w = font.width(bold("Or any color")) + 8;
            g.fill(rx + w, pickY - 11, rx + w + 4, pickY - 7, 0xFF4FD06A);
            g.drawString(font, "On now", rx + w + 8, pickY - 13, GREEN, false);
        }
        field.draw(g, font, mouseX, mouseY);
    }

    private int tileX(int i) {
        return rx + i % cols * (tileW + 5);
    }

    private int tileTop(int i) {
        return tileY + i / cols * (tileH + 5);
    }

    /// A +, lit from the top left, with a dark edge.
    private static void plus(GuiGraphics g, int x, int y, int s, int rgb) {
        int t = Math.max(3, s / 3), a = (s - t) / 2, dark = 0xFF000000 | mix(rgb, 0x000000, 0.72f), low = mix(rgb, 0x000000, 0.25f), high = mix(rgb, 0xFFFFFF, 0.45f), c = dannypx.foe.helper.Swatch.solid(rgb);
        g.fill(x + a - 1, y - 1, x + a + t + 1, y + s + 1, dark);
        g.fill(x - 1, y + a - 1, x + s + 1, y + a + t + 1, dark);
        g.fill(x + a, y, x + a + t, y + s, c);
        g.fill(x, y + a, x + s, y + a + t, c);
        g.fill(x + a, y, x + a + t, y + 1, high);
        g.fill(x, y + a, x + a, y + a + 1, high);
        g.fill(x + a + t, y + a, x + s, y + a + 1, high);
        g.fill(x + a, y + s - 1, x + a + t, y + s, low);
        g.fill(x, y + a + t - 1, x + a, y + a + t, low);
        g.fill(x + a + t, y + a + t - 1, x + s, y + a + t, low);
    }

    /// You, standing still at (`cx`, `feet`): only your head follows the mouse.
    private void standing(GuiGraphics g, int cx, int feet, int tall, int mouseX, int mouseY) {
        var renderer = minecraft.getEntityRenderDispatcher().getRenderer(minecraft.player);
        var state = renderer.createRenderState(minecraft.player, 1f);
        state.lightCoords = 15728880;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        float dx = (float) Math.atan((cx - mouseX) / 60f), dy = (float) Math.atan((feet - tall * 0.88f - mouseY) / 60f);
        if (state instanceof net.minecraft.client.renderer.entity.state.LivingEntityRenderState l) {
            l.bodyRot = 180f;
            l.yRot = dx * 26f;
            l.xRot = -dy * 13f;
            l.pose = net.minecraft.world.entity.Pose.STANDING;
            l.walkAnimationSpeed = 0f;
            l.walkAnimationPos = 0f;
            l.isInWater = false;
            l.isAutoSpinAttack = false;
            l.bedOrientation = null;
            l.boundingBoxWidth /= l.scale;
            l.boundingBoxHeight /= l.scale;
            l.scale = 1f;
        }
        if (state instanceof net.minecraft.client.renderer.entity.state.HumanoidRenderState h) {
            h.isCrouching = false;
            h.isFallFlying = false;
            h.isVisuallySwimming = false;
            h.isPassenger = false;
            h.swimAmount = 0f;
        }
        state.isDiscrete = false;
        state.nameTag = null;
        // (it's drawn from the middle of its box: that far up from your feet)
        int top = feet - tall - tall / 4, bottom = feet + tall / 4;
        float scale = tall / 2f;
        // (the game places these on the screen itself, whatever scale the menu's drawn at)
        float f = MenuScale.factor();
        g.submitEntityRenderState(state, scale * f, new org.joml.Vector3f(0f, (feet - (top + bottom) / 2f) / scale, 0f),
                new org.joml.Quaternionf().rotateZ((float) Math.PI), null, Math.round(lx * f), Math.round(top * f), Math.round((lx + lw) * f), Math.round(bottom * f));
    }

    /// You on the dock, your name over your head; and under it, your line in the tab list.
    private void scene(GuiGraphics g, int mouseX, int mouseY, long now) {
        int sy = wy + PAD, cx = lx + lw / 2;
        g.enableScissor(lx, sy, lx + lw, sy + stageH);
        stage(g, true, lx, sy, lw, stageH, 0f);
        int tall = Math.min(Math.round(stageH * 0.62f), Math.round(lw * 0.95f)), feet = sy + stageH - Math.round(Math.min(34, stageH * 0.14f)), top = feet - tall;
        // your shadow on the planks, under both feet
        for (int i = 0; i < 6; i++) {
            int half = Math.round(tall * (0.21f - i * 0.018f)), high = 6 - i;
            g.fill(cx - half, feet - high / 2 - 1, cx + half, feet + (high + 1) / 2, 0x1C000000);
        }
        if (minecraft.player != null) standing(g, cx, feet, tall, mouseX, mouseY);
        g.disableScissor();
        frame(g, lx, sy, lw, stageH);
        g.nextStratum();
        Component you = you(now);
        int w = font.width(you);
        boolean big = w * 2 + 16 <= lw;
        int k = big ? 2 : 1, ny = Math.max(sy + 8, top - 10 - 12 * k);
        g.fill(cx - w * k / 2 - 3 * k, ny - k, cx + (w * k + 1) / 2 + 3 * k, ny + 9 * k, 0x60000000);
        g.pose().pushMatrix();
        g.pose().translate(cx - w * k / 2f, ny + (big ? 1 : 0));
        g.pose().scale(k, k);
        g.drawString(font, you, 0, 0, 0xFFFFFFFF, false);
        g.pose().popMatrix();

        int by = sy + stageH + 8;
        g.drawString(font, "In the tab list", lx + 2, by, DIM, false);
        box(g, lx, by + 12, lw, 18, EDGE, 0xFF0D1A2A);
        g.fill(lx + 3, by + 15, lx + lw - 3, by + 27, 0x20FFFFFF);
        if (me() != null) PlayerFaceRenderer.draw(g, FriendsPage.skinOf(me()), lx + 5, by + 17, 8);
        g.drawString(font, you, lx + 17, by + 17, 0xFFFFFFFF, true);
        for (int i = 0; i < 5; i++) g.fill(lx + lw - 19 + i * 3, by + 25 - 2 - i * 2 + 1, lx + lw - 17 + i * 3, by + 26, 0xFF4FD06A);
        g.drawString(font, fit(changed ? "Others see it when you close this" : "Turn your head: move the mouse", lw - 4), lx + 2, by + 37, changed ? 0xFFFFD87A : DIM, false);
    }
    //endregion

    //region Input
    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (super.mouseClicked(e, twice)) return true;
        if (e.button() != 0) return false;
        for (int i = 0; i < tiles.size(); i++) if (over(e.x(), e.y(), tileX(i), tileTop(i), tileW, tileH)) {
            click();
            pick(tiles.get(i).value());
            return true;
        }
        return field.click(e.x(), e.y());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        return field.drag(e.x(), e.y()) || super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        field.release();
        return super.mouseReleased(e);
    }
    //endregion

    @Override
    public void removed() {
        if (changed) {
            changed = false;
            Configs.rendererConfig.save();
            ModUserType.announceColor();
        }
        field.close();
        super.removed();
    }
}
