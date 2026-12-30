package dannypx.foe.screens;

import dannypx.foe.handler.io.OldProfile;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * The FOE+ menu's Other Profiles page (O → Settings → Other Profiles): every other Minecraft profile with FOE+ in it, to
 * use the setup and stats of here from the next start, or "Start fresh". WelcomeBackScreen shows the same list.
 */
final class ProfilePage implements MenuPage {
    private static final int SEC = 0xFF7CA6C8;
    private static final int PANEL = 0xFF101F32;
    private static final int CARD = 0xFF14283F;
    private static final int CARD_EDGE = 0xFF23425F;
    private static final int SAY = 0xFF8EA6BD;
    private static final int GREEN = 0xFF6BE37A;
    private static final int ROW = 32;
    private static final int UNDER = 50;
    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);
    private final HudInk ink = new HudInk();
    private Font font;
    private int x;
    private int y;
    private int w;
    private int h;
    private int scroll = 0;
    private int most = 0;
    /// Null while it's still looking.
    private volatile List<OldProfile.Profile> found;
    private Path picked;
    private boolean fresh = false;

    @Override
    public String title() {
        return "Other Profiles";
    }

    @Override
    public String blurb() {
        return "Use the setup and stats you have in another one.";
    }

    @Override
    public void opened() {
        found = null;
        picked = null;
        fresh = OldProfile.isNext(null);
        scroll = 0;
        Thread t = new Thread(() -> {
            List<OldProfile.Profile> all;
            try {
                all = OldProfile.find();
            } catch (RuntimeException e) {
                all = List.of();
            }

            for (OldProfile.Profile p : all) {
                if (OldProfile.isNext(p.game())) {
                    picked = p.game();
                }
            }

            found = all;
        }, "FOE+ profiles");
        t.setDaemon(true);
        t.start();
    }

    /// Opened by "Start fresh": already picked, at the end of the list.
    void pickFresh() {
        fresh = true;
        picked = null;
        scroll = Integer.MAX_VALUE / 2;
    }

    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        return List.of();
    }

    @Override
    public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        List<OldProfile.Profile> all = found;
        int listH = h - UNDER - 8;
        g.fill(x, y, x + w, y + listH, PANEL);
        g.fill(x, y, x + w, y + 2, SEC);
        int top = y + 7;
        int bottom = y + listH - 5;
        if (all == null) {
            ink.centre("Looking through your launchers...", x + w / 2, y + listH / 2 - 4, SAY);
        } else {
            int say = all.isEmpty() ? 16 : 0;
            most = Math.max(0, say + (all.size() + 1) * (ROW + 4) - 4 - (bottom - top));
            scroll = Math.max(0, Math.min(scroll, most));
            g.enableScissor(x, top, x + w, bottom);
            ink.clip(top, bottom);
            int ry = top - scroll;
            int rw = w - 14 - (most > 0 ? 6 : 0);
            if (say > 0) {
                ink.text("No other profile with FOE+ in it.", x + 9, ry + 3, SAY);
            }

            ry += say;

            for (OldProfile.Profile p : all) {
                String about = (p.minecraft() == null ? "" : "Minecraft " + p.minecraft() + "  ") + (p.played() > 0L ? "Last played " + day(p.played()) : "");
                row(
                    ry,
                    rw,
                    p.name(),
                    about,
                    p.fish() < 0 ? "No stats of yours" : String.format(Locale.ROOT, "%,d fish", p.fish()),
                    p.fish() < 0 ? null : String.format(Locale.ROOT, p.pets() == 1 ? "%,d pet" : "%,d pets", p.pets()),
                    !fresh && p.game().equals(picked),
                    OldProfile.isNext(p.game()),
                    () -> {
                        picked = p.game();
                        fresh = false;
                    }
                );
                ry += ROW + 4;
            }

            row(ry, rw, "Start fresh", "FOE+ as if you'd never played with it", null, null, fresh, OldProfile.isNext(null), () -> {
                fresh = true;
                picked = null;
            });
            ink.clip(-10000, 10000);
            g.disableScissor();
            if (most > 0) {
                int sx = x + w - 8;
                int view = bottom - top;
                int th = Math.max(14, view * view / (view + most));
                g.fill(sx, top, sx + 3, bottom, 0xFF0A1624);
                g.fill(sx, top + (view - th) * scroll / most, sx + 3, top + (view - th) * scroll / most + th, 0xFF34506C);
            }
        }

        under(y + h - UNDER);
    }

    private void row(int ry, int rw, String name, String about, String right, String right2, boolean on, boolean next, Runnable pick) {
        GuiGraphicsExtractor g = ink.g;
        int rx = x + 7;
        boolean o = ink.hot(rx, ry, rw, ROW, null, pick);
        FoeMainScreen.box(g, rx, ry, rw, ROW, on ? 0xFF3FA9F5 : (o ? 0xFF7CC8FF : CARD_EDGE), on ? 0xFF17405F : (o ? 0xFF1B3856 : CARD));
        int side = Math.max(right == null ? 0 : font.width(right), right2 == null ? 0 : font.width(right2));
        if (next) {
            side = Math.max(side, font.width("After a restart"));
        }

        g.text(font, StudioScreen.bold(ink.fit(name, rw - side - 40)), rx + 8, ry + 7, HudInk.TITLE, false);
        ink.text(ink.fit(about, rw - side - 28), rx + 8, ry + 18, on ? HudInk.TEXT : SAY);
        if (next) {
            ink.right("After a restart", rx + rw - 8, ry + 12, GREEN);
        } else {
            if (right != null) {
                ink.right(right, rx + rw - 8, right2 == null ? ry + 12 : ry + 7, right2 == null ? SAY : HudInk.TITLE);
            }

            if (right2 != null) {
                ink.right(right2, rx + rw - 8, ry + 18, on ? HudInk.TEXT : SAY);
            }
        }
    }

    /// What picking it does, and the button for it.
    private void under(int top) {
        GuiGraphicsExtractor g = ink.g;
        g.fill(x, top, x + w, top + UNDER, PANEL);
        g.fill(x, top, x + w, top + 2, SEC);
        boolean any = fresh || picked != null;
        boolean next = any && OldProfile.isNext(fresh ? null : picked);
        int bw = next ? 176 : 96;
        int room = w - 18 - bw - 10;
        String a;
        String b;
        if (!any) {
            a = "Pick one to use everything from it here:";
            b = "stats, HUDs, layout, sounds, settings.";
        } else if (next) {
            a = "Ready. Close Minecraft and open it again.";
            b = "What you have now is kept.";
        } else {
            a = fresh ? "Nothing old comes with you: all of it" : "Replaces the FOE+ setup and stats here";
            b = fresh ? "starts from nothing after a restart." : "after a restart. That one stays as it is.";
        }

        ink.text(ink.fit(a, room), x + 9, top + 14, HudInk.TEXT);
        ink.text(ink.fit(b, room), x + 9, top + 27, SAY);
        int by = top + 16;
        int bx = x + w - 9 - bw;
        if (next) {
            ink.btn(bx, by, 84, 20, "Not after all", false, false, true, "Keep what you have", OldProfile::cancelNext);
            ink.btn(bx + 88, by, 88, 20, "Close Minecraft", false, true, true, "Closes the game now", () -> Minecraft.getInstance().stop());
        } else {
            ink.btn(bx, by, bw, 20, fresh ? "Start fresh" : "Use this one", false, any, any, null, () -> OldProfile.next(fresh ? null : picked));
        }
    }

    static String day(long at) {
        return Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DAY);
    }

    @Override
    public Component hint() {
        return Component.literal(ink.hint != null ? ink.hint : "Profiles are only ever read, never changed");
    }

    @Override
    public int footRoom() {
        return w - 72;
    }

    @Override
    public boolean click(double mx, double my) {
        return ink.click(mx, my);
    }

    @Override
    public boolean scrolled(double mx, double my, double dy) {
        scroll = Math.max(0, Math.min(most, scroll - (int)Math.round(dy * 18.0)));
        return true;
    }

    @Override
    public boolean key(KeyEvent e) {
        return false;
    }
}
