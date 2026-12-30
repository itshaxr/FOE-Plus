package dannypx.foe.screens;

import dannypx.foe.FishOnMCExtras;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * A window to make something yours in (your bobber, your +), in the O menu's window and look: on the left a little lake at
 * dusk with the thing in it, as big and alive as it gets; on the right everything to pick from.
 */
abstract class StudioScreen extends Screen implements MenuScale.Fits {
    static final int ACCENT = FoeSettingsScreen.ACCENT, TITLE = FoeSettingsScreen.TITLE, TEXT = FoeSettingsScreen.TEXT, DIM = FoeSettingsScreen.DIM,
            SOFT = FoeSettingsScreen.SOFT, PANEL = FoeSettingsScreen.PANEL, EDGE = FoeSettingsScreen.EDGE, WELL = FoeSettingsScreen.WELL, GREEN = 0xFF7BEA94;
    static final int PAD = 8;

    /// The two backdrops, side by side (300 by 330 each, their waterline at 132): the lake, and the lake from a dock.
    private static final Identifier STAGES = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/stages.png");
    static final int STAGE_W = 300, STAGE_H = 330, HORIZON = 132, DOCK_TOP = 264;

    final Screen parent;
    /// The window, the left side (its x and width), the right side (its x and width).
    int wx, wy, ww, wh, lx, lw, rx, rw;

    /// A button as drawn: `on` for the one chosen of several, `main` for the one that finishes.
    record Btn(String text, int x, int y, int w, int h, boolean on, boolean main, boolean active, String tip, Runnable run) {}

    final List<Btn> buttons = new ArrayList<>();
    private String tip;
    private int tipX, tipY;
    private long tipFrom;

    StudioScreen(Screen parent, String title) {
        super(Component.literal(title));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int[] win = FoeMainScreen.windowAt(width, height);
        wx = win[0]; wy = win[1]; ww = win[2]; wh = win[3];
        lx = wx + PAD;
        lw = Math.min(208, Math.max(132, ww * 34 / 100));
        rx = lx + lw + PAD;
        rw = wx + ww - PAD - rx;
        buttons.clear();
    }

    Btn button(String text, int x, int y, int w, int h, Runnable run) {
        return add(new Btn(text, x, y, w, h, false, false, true, null, run));
    }

    Btn add(Btn b) {
        buttons.add(b);
        return b;
    }

    static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static Component bold(String s) {
        return Component.literal(s).withStyle(ChatFormatting.BOLD);
    }

    String fit(String s, int room) {
        return font.width(s) <= room ? s : font.plainSubstrByWidth(s, Math.max(0, room - font.width("…"))).stripTrailing() + "…";
    }

    void click() {
        net.minecraft.client.gui.components.AbstractWidget.playButtonClickSound(minecraft.getSoundManager());
    }

    static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int edge, int fill) {
        FoeMainScreen.box(g, x, y, w, h, edge, fill);
    }

    static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 0xFF) * (1 - t) + (b >> 16 & 0xFF) * t), g = Math.round((a >> 8 & 0xFF) * (1 - t) + (b >> 8 & 0xFF) * t),
                l = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | r << 16 | g << 8 | l;
    }

    //region Drawing
    /// What goes in the window, under its buttons.
    abstract void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta);

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0x50000000);
        for (int i = 1; i <= 5; i++) box(g, wx - 2 - i, wy - i, ww + 4 + 2 * i, wh + 4 + 2 * i, ((int) (0x30 * (1 - i / 6f))) << 24, 0);
        box(g, wx - 2, wy - 2, ww + 4, wh + 4, FoeMainScreen.EDGE, FoeSettingsScreen.RIM);
        box(g, wx - 1, wy - 1, ww + 2, wh + 2, FoeSettingsScreen.RIM, 0xFF0B1828);
        tip = null;
        draw(g, mouseX, mouseY, delta);
        for (Btn b : buttons) drawButton(g, b, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, delta);
        long now = net.minecraft.util.Util.getMillis();
        if (Math.abs(mouseX - tipX) + Math.abs(mouseY - tipY) > 2) {
            tipX = mouseX;
            tipY = mouseY;
            tipFrom = now;
        }
        if (tip != null && now - tipFrom > 500) g.setTooltipForNextFrame(font, font.split(Component.literal(tip), 210), mouseX, mouseY);
    }

    void tip(String text) {
        tip = text;
    }

    private void drawButton(GuiGraphicsExtractor g, Btn b, int mouseX, int mouseY) {
        boolean hot = over(mouseX, mouseY, b.x(), b.y(), b.w(), b.h());
        if (hot && b.tip() != null) tip(b.tip());
        hot &= b.active();
        paint(g, font, b.x(), b.y(), b.w(), b.h(), b.text(), b.on(), b.main(), b.active(), hot);
    }

    /// A button as every studio screen draws it.
    static void paint(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, int w, int h, String text, boolean on, boolean main, boolean active, boolean hot) {
        if (main) {
            box(g, x, y, w, h, hot ? 0xFF7CC8FF : ACCENT, hot ? 0xFF3A92D6 : 0xFF2A78B8);
            g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x40FFFFFF);
        } else if (on) {
            box(g, x, y, w, h, ACCENT, 0xFF17486F);
            g.fill(x + 2, y + h - 3, x + w - 2, y + h - 1, ACCENT);
        } else box(g, x, y, w, h, hot ? 0xFF7CC8FF : active ? 0xFF2B4E6E : 0xFF1D3046, hot ? 0xFF24507A : active ? 0xFF162C44 : 0xFF0F1D2E);
        if (text.isEmpty()) return;
        String s = font.width(text) <= w - 6 ? text : font.plainSubstrByWidth(text, Math.max(0, w - 6 - font.width("…"))).stripTrailing() + "…";
        g.centeredText(font, s, x + w / 2, y + (h - 8) / 2 + (on && h < 20 ? 0 : 1), !active ? 0xFF55687B : on || main || hot ? 0xFFFFFFFF : TEXT);
    }

    /// The dock at dusk, `w` (300 at most) by `h`, with `planks` of it in front.
    static void dock(GuiGraphicsExtractor g, int x, int y, int w, int h, int planks) {
        int v = Math.max(0, Math.min(STAGE_H - h, DOCK_TOP - (h - planks)));
        g.blit(RenderPipelines.GUI_TEXTURED, STAGES, x, y, STAGE_W + (STAGE_W - w) / 2f, v, w, h, STAGE_W * 2, STAGE_H);
    }

    /// The backdrop: `h` high with the far shore `shore` of the way down (the dock: its near end at the bottom).
    void stage(GuiGraphicsExtractor g, boolean dock, int x, int y, int w, int h, float shore) {
        int v = Math.max(0, Math.min(STAGE_H - h, dock ? STAGE_H - h : Math.round(HORIZON - h * shore)));
        g.blit(RenderPipelines.GUI_TEXTURED, STAGES, x, y, (dock ? STAGE_W : 0) + (STAGE_W - w) / 2f, v, w, h, STAGE_W * 2, STAGE_H);
    }

    /// The frame round the backdrop, over what's in it, its corners cut like the window's.
    void frame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        for (int i = 0; i < 10; i++) {
            int a = (int) (0x50 * (1 - i / 10f)) << 24;
            g.fill(x + i, y, x + i + 1, y + h, a);
            g.fill(x + w - i - 1, y, x + w - i, y + h, a);
        }
        box(g, x, y, w, h, 0xFF4B2E6A, 0);
    }
    //endregion

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (super.mouseClicked(e, twice)) return true;
        if (getFocused() instanceof net.minecraft.client.gui.components.EditBox b) b.setFocused(false);
        setFocused(null);
        for (Btn b : List.copyOf(buttons)) if (b.active() && over(e.x(), e.y(), b.x(), b.y(), b.w(), b.h())) {
            click();
            b.run().run();
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
