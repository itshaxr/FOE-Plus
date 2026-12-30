package dannypx.foe.screens;

import dannypx.foe.handler.io.OldProfile;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Over the title screen, once, in a profile that got everything from an older one ({@link OldProfile}): which one it was,
 * what came along, and the ways out: another profile, or starting fresh. It's all in place already, so Esc means yes.
 */
public class WelcomeBackScreen extends Screen implements MenuScale.Fits {
    private static final int WIDE = 440;
    private static final int SCENE = 58;
    private static final int FOOT = 34;
    private static final int TALL = 222;
    private static final int GREEN = 0xFF6BE37A;
    private static final int CARD = 0xFF14283F;
    private static final int CARD_EDGE = 0xFF23425F;
    private static final int SAY = 0xFF8EA6BD;
    private static final int LINE = 0xFF35C9B4;
    private static final String[] CAME = new String[]{"Stats", "HUDs and layout", "Colors", "Sounds", "Settings", "Keybinds", "Prices", "Friends"};
    private final Screen parent;
    private final OldProfile.Profile from;
    private final HudInk ink = new HudInk();
    private final ProfilePage others = new ProfilePage();
    private boolean picking = false;
    private int wx;
    private int wy;
    private int ww;
    private int wh;

    public WelcomeBackScreen(Screen parent, OldProfile.Profile from) {
        super(Component.literal("Welcome back"));
        this.parent = parent;
        this.from = from;
    }

    /// Every tick: opens it over the title screen when there's something to tell.
    public static void tick(Minecraft mc) {
        if (mc.level != null || mc.gui.overlay() != null || !(mc.gui.screen() instanceof FoeTitleScreen || mc.gui.screen() instanceof TitleScreen)) return;
        OldProfile.Profile p = OldProfile.news();
        if (p != null) mc.gui.setScreen(new WelcomeBackScreen(mc.gui.screen(), p));
    }

    @Override
    protected void init() {
        ww = Math.min(WIDE, width - 12);
        wh = Math.min(picking ? 330 : TALL, height - 12);
        wx = (width - ww) / 2;
        wy = (height - wh) / 2;
        Minecraft mc = Minecraft.getInstance();
        if (parent.width != mc.getWindow().getGuiScaledWidth() || parent.height != mc.getWindow().getGuiScaledHeight()) {
            parent.resize(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        }

        others.place(font, wx + 10, wy + SCENE + 8, ww - 20, wh - SCENE - 8 - FOOT, 0);
    }

    /// The title screen itself, at its own scale, dimmed.
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        float f = 1.0F / MenuScale.factor();
        g.pose().pushMatrix();
        g.pose().scale(f, f);
        parent.extractBackground(g, -1, -1, delta);
        parent.extractRenderState(g, -1, -1, delta);
        g.pose().popMatrix();
        g.nextStratum();
        g.fill(0, 0, width, height, 0x90000000);
    }

    private String on() {
        return from.minecraft() == null ? "in another profile" : "on Minecraft " + from.minecraft();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.fill(wx, wy, wx + ww, wy + wh, 0xFF0B1725);
        HudInk.window(g, wx, wy, ww, wh);
        ink.begin(g, mouseX, mouseY);
        FoeMainScreen.scenery(g, 0, wx + 1, wy + 1, ww - 2, SCENE);

        for (int i = 0; i < 280; i += 4) {
            g.fill(wx + 1 + i, wy + 1, wx + 1 + Math.min(280, i + 4), wy + 1 + SCENE, (int)(160.0F * (1.0F - i / 280.0F)) << 24);
        }

        g.fill(wx + 1, wy + SCENE - 1, wx + ww - 1, wy + SCENE + 1, LINE);
        g.pose().pushMatrix();
        g.pose().translate(wx + 14, wy + 14);
        g.pose().scale(2.0F, 2.0F);
        g.text(font, Component.literal(picking ? "Other profiles" : "Welcome back!").withStyle(ChatFormatting.BOLD), 0, 0, -1, true);
        g.pose().popMatrix();
        if (picking) {
            others.draw(g, mouseX, mouseY);
            boolean set = OldProfile.waiting();
            ink.btn(wx + ww - 10 - 80, wy + wh - 27, 80, 20, set ? "Later" : "Back", false, false, true, set ? "Changes over the next time you start Minecraft" : null, () -> {
                if (set) done();
                else show(false);
            });
            ink.text(ink.fit(others.hint().getString(), ww - 120), wx + 12, wy + wh - 21, SAY);
            return;
        }

        int x = wx + 14;
        int w = ww - 28;
        int y = wy + SCENE + 13;
        g.text(font, StudioScreen.bold(ink.fit("Looks like you played " + on() + ".", w - 40)), x, y, HudInk.TITLE, false);
        ink.text(ink.fit("Use the same stats and setup here? The old profile stays as it was.", w), x, y + 13, SAY);
        int cy = y + 30;
        int right = x + w - 12;
        FoeMainScreen.box(g, x, cy, w, 36, CARD_EDGE, CARD);
        if (from.fish() >= 0) {
            right = number(right, cy, from.gigantic(), "gigantic");
            right = number(right, cy, from.pets(), from.pets() == 1 ? "pet" : "pets");
            right = number(right, cy, from.fish(), "fish");
        }

        g.text(font, StudioScreen.bold(ink.fit(from.name(), right - x - 24)), x + 10, cy + 9, HudInk.TITLE, false);
        if (from.played() > 0L) {
            ink.text(ink.fit("Last played " + ProfilePage.day(from.played()), right - x - 14), x + 10, cy + 20, SAY);
        }

        int ty = cy + 47;
        int col = w / 4;

        for (int i = 0; i < CAME.length; i++) {
            int tx = x + i % 4 * col;
            int ry = ty + i / 4 * 15;
            tick(g, tx, ry + 1);
            ink.text(CAME[i], tx + 12, ry, HudInk.TEXT);
        }

        int by = wy + wh - 29;
        ink.btn(wx + ww - 14 - 110, by, 110, 20, "Yes, use it", false, true, true, null, this::onClose);
        ink.btn(wx + ww - 14 - 110 - 6 - 84, by, 84, 20, "Start fresh", false, false, true, null, () -> {
            show(true);
            others.pickFresh();
        });
        ink.btn(x, by, 104, 20, "Another profile", false, false, true, null, () -> show(true));
    }

    /// A number over its word, ending at `right`. Gives where the next one ends.
    private int number(int right, int cy, int n, String what) {
        Component c = StudioScreen.bold(String.format(Locale.ROOT, "%,d", n));
        int w = Math.max(font.width(c), font.width(what));
        ink.g.text(font, c, right - font.width(c), cy + 9, HudInk.TITLE, false);
        ink.right(what, right, cy + 20, SAY);
        return right - w - 16;
    }

    /// A little green tick.
    private static void tick(GuiGraphicsExtractor g, int x, int y) {
        int[][] dots = new int[][]{{0, 3}, {1, 4}, {2, 5}, {3, 4}, {4, 3}, {5, 2}, {6, 1}};

        for (int[] d : dots) {
            g.fill(x + d[0], y + d[1], x + d[0] + 1, y + d[1] + 2, GREEN);
        }
    }

    /// The list of profiles, or back to the news.
    private void show(boolean list) {
        picking = list;
        if (list) {
            others.opened();
        }

        init();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 1 && (picking && others.click(event.x(), event.y()) || ink.click(event.x(), event.y()))) return true;
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        return picking && others.scrolled(mx, my, sy);
    }

    @Override
    public void onClose() {
        if (picking && !OldProfile.waiting()) {
            show(false);
            return;
        }
        done();
    }

    private void done() {
        OldProfile.seen();
        minecraft.gui.setScreen(parent);
    }
}
