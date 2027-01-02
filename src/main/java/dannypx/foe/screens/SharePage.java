package dannypx.foe.screens;

import com.google.gson.JsonObject;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.io.SetupCodes;
import dannypx.foe.handler.store.SetupShare;
import dannypx.foe.handler.store.SetupShare.Part;
import dannypx.foe.handler.store.SetupShare.Pick;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.type.HudStyle;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import dannypx.foe.compat.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's Share Setup page (O → Settings → Share Setup, or /foe setup): your setup as a short code ("FOE+K7M4QX":
 * FOE+'s service keeps the setup under it), or as one long code or a file, which need no service and work in older versions
 * too; or someone else's. Theirs is seen first, with their HUDs as they are on their screen and every setting it would
 * change, and each part of it can be left out. Yours is kept before theirs is put in, so Undo puts it back.
 */
final class SharePage implements MenuPage {
    private static final int SEC = 0xFFA9C2DA, PANEL = 0xFF101F32, CARD = 0xFF14283F, EDGE = 0xFF23425F, LINE = 0xFF1D3650, WELL = 0xFF0A1624,
            BLUE = 0xFF3FA9F5, GREEN = 0xFF6BE37A, RED = 0xFFFF8A8A, GONE = 0xFF7F93A8, SOFT = FoeSettingsScreen.SOFT, WHITE = 0xFFFEFEFE;
    private static final int TABS = 24, RIGHT = 226, GAP = 6;

    private final HudInk ink = new HudInk();
    private Font font;
    private int x, y, w, h;
    private boolean use = false;

    // yours
    private Pick pick = Pick.ALL;
    /// The long code, and how many settings are in it, for each choice; and what tells two setups apart.
    private final Map<Pick, String> codes = new HashMap<>(), sames = new HashMap<>();
    private final Map<Pick, Integer> counts = new HashMap<>();
    private final Map<Pick, HudPicture> mine = new HashMap<>();
    /// The short codes made since the game started: the setup each is for, and its code.
    private static final Map<String, String> MADE = new HashMap<>();
    private boolean making = false;

    // theirs
    private EditBox box;
    private String typed = "";
    private SetupShare.Read read = new SetupShare.Read(null, "");
    private final Set<Part> chosen = EnumSet.noneOf(Part.class);
    private List<SetupShare.Change> changes = List.of();
    private final Map<Part, Integer> each = new HashMap<>();
    private HudStyle style = HudStyle.FOE_PLUS;
    private HudPicture theirs = null;
    private boolean list = false;
    private int scroll = 0;
    /// The short code being looked up (null: none).
    private String looking = null;

    /// What just happened, along the foot for a while.
    private String said = "";
    private boolean failed = false;
    private long saidAt = 0L;

    @Override public String title() { return "Share Setup"; }

    @Override public String blurb() { return "Your HUDs, looks and sounds as one short code, or someone else's in place of yours."; }

    @Override public int[] most() { return new int[]{900, 474}; }

    @Override
    public void opened() {
        fresh();
        if (read.ok()) recount();
    }

    /// Your setup has changed (or the page was just opened): its codes and pictures are made again.
    private void fresh() {
        codes.clear();
        sames.clear();
        mine.clear();
        for (Pick p : Pick.values()) {
            codes.put(p, SetupShare.code(p));
            sames.put(p, SetupShare.sameness(p));
            var r = SetupShare.decode(codes.get(p));
            int n = 0;
            if (r.ok()) for (String k : new String[]{"cfg", "sounds", "looks"}) if (r.root().get(k) instanceof JsonObject o) n += o.size();
            counts.put(p, n);
        }
    }

    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x; this.y = y; this.w = w; this.h = h;
        boolean was = box != null && box.isFocused();
        box = new EditBox(font, 0, 0, 120, 10, Component.literal("Their code"));
        box.setBordered(false);
        box.setMaxLength(40);
        box.setTextColor(TITLE);
        box.setHint(Component.literal("FOE+K7M4QX").withColor(FoeSettingsScreen.DIM));
        box.setValue(typed);
        box.setFocused(was);
        box.setResponder(t -> {
            boolean other = !t.equals(typed);
            typed = t;
            // (as soon as it's whole)
            String small = SetupCodes.find(t);
            if (other && small != null && !small.equals(looking)) take(t);
        });
        box.visible = false;
        return List.of(box);
    }

    private void say(String what, boolean bad) {
        said = what;
        failed = bad;
        saidAt = System.currentTimeMillis();
    }

    //region Drawing
    @Override
    public void draw(GuiGraphicsExtractor g, int mx, int my) {
        ink.begin(g, mx, my);
        int lw = w - RIGHT - GAP, py = y + TABS, ph = h - TABS;
        ink.pick(x, y, 210, 18, new String[]{"Share mine", "Use a code"}, use ? 1 : 0, new String[]{"Your setup as a code to send anyone", "Put in a code someone sent you"}, i -> use = i == 1);
        if (SetupShare.canUndo())
            ink.btn(x + w - 104, y, 104, 18, "Undo last import", false, false, true, "Puts your setup back to how it was before the last code you used" + kept(), this::undo);

        int iw = lw - 16;
        var win = Minecraft.getInstance().getWindow();
        float ratio = (float) win.getHeight() / Math.max(1, win.getWidth());
        int ih = Math.max(40, Math.min(Math.round(iw * ratio), ph - 24 - 62));
        iw = Math.min(iw, Math.round(ih / ratio));
        int ix = x + (lw - iw) / 2, iy = py + 24;
        panel(g, x, py, lw, ph);
        head(use ? read.ok() ? by() + "'s screen" : "Their screen" : "What they'll see", x + 9, py + 9);

        HudPicture shown = use ? theirs() : mine();
        int fw = font.width("Full size") + 14;
        boolean can = shown != null && !shown.broken();
        ink.btn(x + lw - 8 - fw, py + 5, fw, 15, "Full size", false, false, can, can ? "See it over your game, as big as it will be" : null, () -> full(shown));
        if (use && read.ok())
            ink.pick(x + lw - 12 - fw - 190, py + 5, 190, 15, new String[]{"How it looks", changes.size() + (changes.size() == 1 ? " change" : " changes")}, list ? 1 : 0, null, i -> list = i == 1);
        if (use && read.ok() && list) changes(g, x + 8, iy, lw - 16, ih);
        else {
            box(g, ix - 1, iy - 1, iw + 2, ih + 2, 0xFF2D4C6A, WELL);
            HudPicture.lake(g, ix, iy, iw, ih, shown == null || shown.broken());
            if (can) {
                g.enableScissor(ix, iy, ix + iw, iy + ih);
                shown.draw(g, ix, iy, iw);
                g.disableScissor();
            } else {
                String why = !use ? "Only your sounds: no HUDs in this one" : looking != null ? "Getting " + SetupCodes.shown(looking) + "..." : read.ok() ? "These HUDs can't be shown here"
                        : read.error() == null || read.error().isEmpty() ? "Put in a code to see their screen here" : read.error();
                int ty = iy + ih / 2 - 4;
                for (var l : font.split(Component.literal(why), iw - 40)) {
                    g.centeredText(font, l, ix + iw / 2, ty, use && !read.ok() && looking == null && read.error() != null && !read.error().isEmpty() ? RED : TEXT);
                    ty += 11;
                }
            }
        }
        cards(g, x + 8, iy + ih + 8, lw - 16, py + ph - 8 - (iy + ih + 8));
        box.visible = use;
        if (use) theirCode(g, x + lw + GAP, py, RIGHT, ph);
        else myCode(g, x + lw + GAP, py, RIGHT, ph);
    }

    private void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        box(g, x, y, w, h, EDGE, PANEL);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, SEC);
    }

    private void head(String s, int hx, int hy) {
        ink.g.text(font, StudioScreen.bold(s), hx, hy, TITLE, false);
    }

    /// What to share, one of four; or the four parts of theirs, each on or off.
    private void cards(GuiGraphicsExtractor g, int cx, int cy, int cw, int ch) {
        String[] icons = use ? new String[]{"movehuds", "huds", "sounds", "settings"} : new String[]{"allsettings", "huds", "hudstyle", "sounds"}, parts = {"HUD places", "HUD looks", "Sounds", "The rest"};
        int one = (cw - 15) / 4;
        for (int i = 0; i < 4; i++) {
            int bx = cx + i * (one + 5), bw = i == 3 ? cx + cw - bx : one;
            Part part = Part.values()[i];
            Pick p = Pick.values()[i];
            boolean has = !use || read.ok() && read.parts().contains(part), on = use ? chosen.contains(part) : pick == p, lit = !use && on;
            boolean o = has ? ink.hot(bx, cy, bw, ch, use ? part.about : p.about, use ? () -> flip(part) : () -> pick = p) : false;
            box(g, bx, cy, bw, ch, lit ? BLUE : o ? 0xFF7CC8FF : EDGE, lit ? 0xFF17486F : has ? CARD : PANEL);
            MenuItems.draw(g, icons[i], bx + 7, cy + (ch - 24) / 2, 24);
            int n = use ? each.getOrDefault(part, 0) : counts.getOrDefault(p, 0);
            String under = !use ? n + (n == 1 ? " setting" : " settings") : !read.ok() ? "" : !has ? "Not in it" : n + (n == 1 ? " change" : " changes");
            ink.text(ink.fit(use ? parts[i] : p.title, bw - 36 - (use && has ? 32 : 0)), bx + 34, cy + ch / 2 - (under.isEmpty() ? 4 : 9), has ? WHITE : GONE);
            ink.text(under, bx + 34, cy + ch / 2 + 2, lit ? 0xFFBFDDF5 : has ? SOFT : GONE);
            if (use && has) ToggleSwitch.draw(g, bx + bw - 31, cy + ch / 2 - 6, 24, 12, on, "share:" + part);
        }
    }
    //endregion

    //region Yours
    private HudPicture mine() {
        if (pick == Pick.SOUNDS) return null;
        return mine.computeIfAbsent(pick, p -> {
            HudStyle now = Configs.hudConfig.hudStyle.get(), of = p == Pick.ALL ? now : p == Pick.FOE_R ? HudStyle.FOE_R : HudStyle.FOE_PLUS;
            // (the style you don't use now: as you last had it, as its code has it)
            return new HudPicture(of == now ? SetupShare.view() : SetupShare.view(SetupShare.decode(codes.get(p)), EnumSet.of(Part.LAYOUT, Part.HUDS), of));
        });
    }

    private void myCode(GuiGraphicsExtractor g, int rx, int ry, int rw, int rh) {
        panel(g, rx, ry, rw, 116);
        head("Your code", rx + 9, ry + 9);
        String have = MADE.get(sames.get(pick));
        box(g, rx + 8, ry + 23, rw - 16, 34, have != null ? BLUE : EDGE, WELL);
        if (have != null) {
            Component c = StudioScreen.bold(SetupCodes.shown(have));
            g.pose().pushMatrix();
            g.pose().translate(rx + rw / 2 - font.width(c), ry + 32);
            g.pose().scale(2f, 2f);
            g.text(font, c, 0, 0, WHITE, false);
            g.pose().popMatrix();
        } else ink.centre(making ? "Making your code..." : "Copy makes a short one", rx + rw / 2, ry + 36, SOFT);
        ink.btn(rx + 8, ry + 63, rw - 16, 22, "Copy code", false, true, !making, "Anyone who puts it in gets this setup. FOE+ keeps it online, so it works later too", this::copyShort);
        int hw = (rw - 20) / 2;
        String length = String.format(Locale.ROOT, "%,d", codes.get(pick).length());
        ink.btn(rx + 8, ry + 90, hw, 17, "Copy long code", false, false, true, "The whole setup in the code (" + length + " letters), for older versions of FOE+", this::copyLong);
        ink.btn(rx + 12 + hw, ry + 90, rw - 20 - hw, 17, "Save as file", false, false, true, "The long code as a file, to send or to keep", this::saveFile);

        int y2 = ry + 116 + GAP, h2 = rh - 116 - GAP;
        panel(g, rx, y2, rw, h2);
        List<String> in = switch (pick) {
            case ALL -> List.of("Where your HUDs are, in both styles", "Their colors, titles and lines", "Your sounds", "The rest of your settings");
            case FOE_PLUS -> List.of("Where your FOE+ HUDs are", "Their colors, titles and lines");
            case FOE_R -> List.of("Where your FOE-R HUDs are", "Their colors, titles and lines");
            case SOUNDS -> List.of("Your sounds");
        };
        List<String> out = new ArrayList<>();
        if (pick == Pick.SOUNDS) out.add("Your HUDs");
        else if (pick != Pick.ALL) out.add("Your sounds");
        if (pick != Pick.ALL) out.add("The rest of your settings");
        out.addAll(List.of("Your stats and trades", "Your friends and crew", "Your prices and keys", "Your own pictures and sounds"));
        int step = Math.max(10, Math.min(14, (h2 - 24 - 23 - 6) / (in.size() + out.size()))), ty = y2 + 24;
        head("In your code", rx + 9, y2 + 9);
        for (String s : in) {
            tick(g, rx + 10, ty);
            ink.text(ink.fit(s, rw - 34), rx + 25, ty, TEXT);
            ty += step;
        }
        g.fill(rx + 9, ty + 2, rx + rw - 9, ty + 3, LINE);
        head("Stays with you", rx + 9, ty + 9);
        ty += 23;
        for (String s : out) {
            g.fill(rx + 11, ty + 3, rx + 17, ty + 5, GONE);
            ink.text(ink.fit(s, rw - 34), rx + 25, ty, SOFT);
            ty += step;
        }
    }

    private static void tick(GuiGraphicsExtractor g, int x, int y) {
        for (int i = 0; i < 7; i++) g.fill(x + i, y + (i < 3 ? 3 + i : 7 - i), x + i + 1, y + (i < 3 ? 5 + i : 9 - i), GREEN);
    }

    private void copyLong() {
        String code = codes.get(pick);
        Minecraft.getInstance().keyboardHandler.setClipboard(code);
        say("Long code copied (" + String.format(Locale.ROOT, "%,d", code.length()) + " letters)", false);
    }

    /// Your short code, made the first time it's asked for.
    private void copyShort() {
        String what = sames.get(pick), have = MADE.get(what);
        if (have != null) {
            copied(have);
            return;
        }
        if (making) return;
        making = true;
        said = "";
        Screen on = Minecraft.getInstance().gui.screen();
        SetupCodes.give(codes.get(pick), (got, why) -> {
            making = false;
            if (got != null) MADE.put(what, got);
            // (closed since, or something else picked: nothing's put on your clipboard behind your back)
            if (Minecraft.getInstance().gui.screen() != on || use || !what.equals(sames.get(pick))) return;
            if (got != null) copied(got);
            else say(why, true);
        });
    }

    private void copied(String code) {
        Minecraft.getInstance().keyboardHandler.setClipboard(SetupCodes.shown(code));
        say(SetupCodes.shown(code) + " copied", false);
    }

    private void saveFile() {
        Minecraft mc = Minecraft.getInstance();
        try {
            Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("export");
            Files.createDirectories(dir);
            Path f = dir.resolve("foe-setup-" + (mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName()) + ".txt");
            Files.writeString(f, codes.get(pick) + "\n");
            say("Saved. Click its name in chat to open the folder", false);
            FoeChat.send(FoeChat.line("SHARE SETUP", FoeChat.AQUA).append(FoeChat.text("Saved as "))
                    .append(Component.literal(f.getFileName().toString()).withStyle(st -> st.withColor(ChatFormatting.WHITE).withUnderlined(true)
                            .withClickEvent(new net.minecraft.network.chat.ClickEvent.OpenFile(dir.toFile()))
                            .withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal("Open its folder"))))));
        } catch (java.io.IOException | RuntimeException e) {
            say("The file couldn't be saved", true);
        }
    }
    //endregion

    //region Theirs
    private String by() {
        String s = read.by().replaceAll("[^A-Za-z0-9_]", "");
        return s.isEmpty() ? "Someone" : s.substring(0, Math.min(16, s.length()));
    }

    private HudPicture theirs() {
        if (!read.ok() || !SetupShare.View.works()) return null;
        if (theirs == null) theirs = new HudPicture(SetupShare.view(read, chosen, style));
        return theirs;
    }

    private void theirCode(GuiGraphicsExtractor g, int rx, int ry, int rw, int rh) {
        panel(g, rx, ry, rw, 66);
        head("Their code", rx + 9, ry + 9);
        box(g, rx + 8, ry + 23, rw - 16 - 50, 17, box.isFocused() ? BLUE : EDGE, WELL);
        box.setX(rx + 14);
        box.setY(ry + 28);
        box.setWidth(rw - 16 - 50 - 10);
        ink.btn(rx + rw - 8 - 46, ry + 23, 46, 17, "Paste", false, !read.ok(), true, "Or press Ctrl+V anywhere on this page", this::paste);
        ink.text("Type it, paste it, or drop a code's file", rx + 9, ry + 48, SOFT);

        int y2 = ry + 66 + GAP, h2 = rh - 66 - GAP;
        panel(g, rx, y2, rw, h2);
        if (!read.ok()) {
            head("How it works", rx + 9, y2 + 9);
            int ty = y2 + 26;
            for (String s : new String[]{"You see their screen, and everything it would change, before anything does.", "Switch off the parts you don't want.", "Your own setup is saved first, so Undo puts it all back."}) {
                for (var l : font.split(Component.literal(s), rw - 20)) {
                    g.text(font, l, rx + 9, ty, TEXT, false);
                    ty += 11;
                }
                ty += 6;
            }
            return;
        }
        box(g, rx + 9, y2 + 11, 34, 34, 0xFF2D4C6A, 0xFF2D4C6A);
        PlayerFaceExtractor.extractRenderState(g, skin(), rx + 10, y2 + 12, 32);
        g.text(font, StudioScreen.bold(ink.fit(by() + "'s setup", rw - 70)), rx + 51, y2 + 13, WHITE, false);
        ink.text(read.kind(), rx + 51, y2 + 25, TEXT);
        if (read.made() > 0) ink.text("Made " + new SimpleDateFormat("MMMM d", Locale.ENGLISH).format(new Date(read.made())), rx + 51, y2 + 36, SOFT);
        int ty = y2 + 54;
        g.fill(rx + 9, ty - 3, rx + rw - 9, ty - 2, LINE);
        boolean huds = read.parts().contains(Part.LAYOUT) || read.parts().contains(Part.HUDS);
        if (huds) {
            ink.text("HUD Style", rx + 9, ty + 7, TITLE);
            HudStyle own = SetupShare.styleOf(read);
            if (read.only() != null) ink.right(read.only() == HudStyle.FOE_R ? "FOE-R" : "FOE+", rx + rw - 9, ty + 7, TEXT);
            else ink.pick(rx + rw - 9 - 130, ty + 2, 130, 17, new String[]{"FOE+", "FOE-R"}, style == HudStyle.FOE_R ? 1 : 0, new String[]{told(HudStyle.FOE_PLUS, own), told(HudStyle.FOE_R, own)}, i -> {
                style = i == 1 ? HudStyle.FOE_R : HudStyle.FOE_PLUS;
                theirs = null;
            });
            ty += 24;
            g.fill(rx + 9, ty, rx + rw - 9, ty + 1, LINE);
            ty += 8;
        }
        int by = y2 + h2 - 8 - 24;
        List<String> notes = new ArrayList<>(List.of("Switch off what you don't want under the picture."));
        List<String> own = chosen.contains(Part.SOUNDS) ? SetupShare.keptSoundNames(read) : List.of();
        if (!own.isEmpty()) notes.add("Yours stay for the ones with sound files of their own: " + String.join(", ", own) + ".");
        for (String s : notes) {
            for (var l : font.split(Component.literal(s), rw - 18)) {
                if (ty > by - 40) break;
                g.text(font, l, rx + 9, ty, TEXT, false);
                ty += 11;
            }
            ty += 5;
        }
        ink.text("Your setup is saved first,", rx + 9, by - 27, SOFT);
        ink.text("so Undo puts it all back.", rx + 9, by - 16, SOFT);
        boolean any = !chosen.isEmpty() && !changes.isEmpty();
        ink.btn(rx + 8, by, rw - 16, 24, any || chosen.isEmpty() ? "Use this setup" : "You already have this", false, any, any, any ? "Your own is saved first" : null, this::apply);
    }

    /// What a HUD Style's button says, for the one they use and the other.
    private String told(HudStyle s, HudStyle own) {
        return s == own ? "The one they use" : SetupShare.hasStyle(read, s) ? "How they last had it in this style" : "They haven't set this style up: the same places as their own";
    }

    /// Their face, when they're on (or it's you, or a friend), else anybody's.
    private PlayerSkin skin() {
        Minecraft mc = Minecraft.getInstance();
        String who = by();
        if (mc.getConnection() != null) {
            var on = mc.getConnection().getPlayerInfo(who);
            if (on != null) return on.getSkin();
        }
        for (var f : dannypx.foe.handler.logic.FriendsHandler.instance().all().entrySet()) if (who.equalsIgnoreCase(f.getValue())) return FriendsPage.skinOf(f.getKey());
        return net.minecraft.client.resources.DefaultPlayerSkin.getDefaultSkin();
    }

    private void paste() {
        String text = Minecraft.getInstance().keyboardHandler.getClipboard();
        String small = text.contains("FOE+2:") || text.contains("FOE+1:") ? null : SetupCodes.find(text);
        typed = small != null ? SetupCodes.shown(small) : text.contains("FOE+2:") || text.contains("FOE+1:") ? "Long code" : ink.fit(text.strip().replaceAll("\\s+", " "), 110);
        box.setValue(typed);
        take(text);
    }

    /// Somebody's code: pasted, typed, from a dropped file, or from /foe setup.
    void take(String text) {
        use = true;
        looking = null;
        said = "";
        boolean whole = text != null && (text.contains("FOE+2:") || text.contains("FOE+1:"));
        String small = whole ? null : SetupCodes.find(text);
        if (small == null) {
            read(SetupShare.decode(text == null ? "" : text));
            return;
        }
        if (typed.isEmpty()) typed = SetupCodes.shown(small);
        // a short one: its setup is fetched, then read just like a long one
        looking = small;
        read(new SetupShare.Read(null, ""));
        SetupCodes.get(small, (setup, why) -> {
            // (another one put in since)
            if (!small.equals(looking)) return;
            looking = null;
            read(setup != null ? SetupShare.decode(setup) : new SetupShare.Read(null, why));
        });
    }

    private void read(SetupShare.Read r) {
        read = r;
        chosen.clear();
        scroll = 0;
        list = false;
        if (r.ok()) {
            chosen.addAll(r.parts());
            style = SetupShare.styleOf(r);
        }
        recount();
    }

    private void recount() {
        theirs = null;
        each.clear();
        changes = List.of();
        if (!read.ok()) return;
        for (Part p : read.parts()) each.put(p, SetupShare.changes(read, EnumSet.of(p)).size());
        changes = chosen.isEmpty() ? List.of() : SetupShare.changes(read, chosen);
    }

    private void flip(Part p) {
        if (!chosen.remove(p)) chosen.add(p);
        scroll = 0;
        recount();
    }

    private void apply() {
        int n = SetupShare.apply(read, chosen);
        say(n == 0 ? "Nothing to change: you already have this setup" : n + (n == 1 ? " change" : " changes") + " made. Undo last import puts your own back", false);
        FoeChat.info("Put in " + by() + "'s setup (" + n + (n == 1 ? " change" : " changes") + "). Undo is in O → Settings → Share Setup", FoeChat.GREEN);
        fresh();
        recount();
    }

    private void undo() {
        ConfirmReset.ask(Minecraft.getInstance().gui.screen(), "Put your setup back?", "Everything goes back to how it was before you used the last code" + kept() + ".", "Put it back", () -> {
            boolean ok = SetupShare.undo();
            say(ok ? "Your setup is back as it was" : "It couldn't be put back", !ok);
            fresh();
            recount();
        });
    }

    private static String kept() {
        long at = SetupShare.backupMade();
        return at <= 0 ? "" : " (" + new SimpleDateFormat("MMM d, h:mm a", Locale.ENGLISH).format(new Date(at)) + ")";
    }

    private void full(HudPicture p) {
        Minecraft.getInstance().gui.setScreen(new SetupLookScreen(Minecraft.getInstance().gui.screen(), p, use ? by() + "'s setup" : "Your setup"));
    }

    /// A file with a code in it, dropped on the window.
    void add(List<Path> files) {
        for (Path f : files) try {
            if (Files.size(f) > 2_000_000) continue;
            String text = Files.readString(f);
            if (!text.contains(SetupShare.PREFIX)) continue;
            typed = text.contains("FOE+2:") || text.contains("FOE+1:") ? "Long code" : "";
            box.setValue(typed);
            take(text);
            return;
        } catch (java.io.IOException | RuntimeException notText) {
            // (the next one)
        }
        use = true;
        looking = null;
        read(new SetupShare.Read(null, "That file has no FOE+ setup code in it"));
    }
    //endregion

    //region What would change
    private static final Map<String, String> CALLED = Map.of("Pet Element", "FOE-R pet box", "Profile Element", "FOE-R profile", "Location Element", "FOE-R location", "Notifier Element", "Notifier", "HUD Editor", "Colors, titles and lines", "", "Chat and badges");

    /// A line for each HUD or part of the settings, in words; each setting of the one pointed at, from what to what.
    private void changes(GuiGraphicsExtractor g, int cx, int cy, int cw, int ch) {
        box(g, cx, cy, cw, ch, EDGE, WELL);
        Map<String, List<SetupShare.Change>> by = new LinkedHashMap<>();
        for (var c : changes) by.computeIfAbsent(c.where(), k -> new ArrayList<>()).add(c);
        if (by.isEmpty()) {
            ink.centre(chosen.isEmpty() ? "Everything's switched off" : "Nothing would change", cx + cw / 2, cy + ch / 2 - 4, TEXT);
            return;
        }
        int half = (cw - 30) / 2, all = (by.size() + 1) / 2, step = Math.max(10, Math.min(19, (ch - 14) / all)), fits = Math.max(1, (ch - 9 - 9) / step + 1), i = 0;
        scroll = Math.max(0, Math.min(scroll, all - fits));
        List<SetupShare.Change> tip = null;
        for (var e : by.entrySet()) {
            int row = i % all - scroll, tx = cx + 9 + i / all * (half + 12), ty = cy + 9 + row * step;
            i++;
            if (row < 0 || row >= fits) continue;
            int of = e.getValue().size();
            String words = e.getKey().equals("HUD Editor") ? of + (of == 1 ? " HUD" : " HUDs") : e.getKey().equals("Sounds") ? of + (of == 1 ? " sound" : " sounds") : words(e.getValue());
            boolean o = ink.over(tx - 4, ty - (step - 8) / 2, half + 8, step);
            if (row > 0) g.fill(tx, ty - (step - 8) / 2 - 1, tx + half, ty - (step - 8) / 2, 0xFF132640);
            if (o) {
                g.fill(tx - 4, ty - (step - 8) / 2, tx + half + 4, ty - (step - 8) / 2 + step - 1, 0xFF17304B);
                tip = e.getValue();
            }
            ink.text(ink.fit(CALLED.getOrDefault(e.getKey(), e.getKey().replaceAll(" (Panel|Element)$", "")), half - font.width(words) - 8), tx, ty, WHITE);
            ink.right(words, tx + half, ty, SOFT);
        }
        if (all > fits) {
            int track = ch - 12, bar = Math.max(12, track * fits / all), at = cy + 6 + (track - bar) * scroll / (all - fits);
            g.fill(cx + cw - 5, at, cx + cw - 3, at + bar, 0xFF46627E);
        }
        if (tip == null) return;
        List<net.minecraft.util.FormattedCharSequence> lines = new ArrayList<>();
        for (var c : tip.subList(0, Math.min(tip.size(), tip.size() > 14 ? 13 : 14)))
            lines.add(Component.literal(ink.fit(c.what(), 200)).withColor(TEXT & 0xFFFFFF).append(Component.literal("  " + ink.fit(c.from(), 90) + " to ").withColor(GONE & 0xFFFFFF))
                    .append(Component.literal(ink.fit(c.to(), 110)).withColor(0xFEFEFE)).getVisualOrderText());
        if (tip.size() > 14) lines.add(Component.literal("and " + (tip.size() - 13) + " more").withColor(GONE & 0xFFFFFF).getVisualOrderText());
        g.setTooltipForNextFrame(font, lines, ink.mx, ink.my);
    }

    /// "place, size, colors, 2 options".
    private static String words(List<SetupShare.Change> all) {
        boolean place = false, size = false, colors = false;
        int rest = 0;
        for (var c : all) {
            String n = c.what().toLowerCase(Locale.ROOT);
            if (n.contains("position") || n.contains("anchor")) place = true;
            else if (n.equals("scale")) size = true;
            else if (n.contains("color") || n.contains("opacity") || n.contains("border")) colors = true;
            else rest++;
        }
        List<String> say = new ArrayList<>();
        if (place) say.add("place");
        if (size) say.add("size");
        if (colors) say.add("colors");
        if (rest > 0) say.add(rest + (rest == 1 ? " option" : " options"));
        return String.join(", ", say);
    }
    //endregion

    @Override
    public Component hint() {
        if (ink.hint != null) return Component.literal(ink.hint);
        if (!said.isEmpty() && System.currentTimeMillis() - saidAt < 12_000L) return Component.literal(said).withColor((failed ? RED : GREEN) & 0xFFFFFF);
        return Component.literal(!use ? "The code is made when you press Copy, and keeps working" : !read.ok() ? "Ask someone for their code, or look for one in Discord"
                : list ? "Point at a line to see each change, from what to what" : "Nothing changes until you press Use this setup");
    }

    @Override public int footRoom() { return w - 72; }

    @Override
    public boolean click(double mx, double my) {
        if (use && mx >= box.getX() - 6 && mx < box.getX() + box.getWidth() + 4 && my >= box.getY() - 5 && my < box.getY() + 12) {
            box.setFocused(true);
            return true;
        }
        box.setFocused(false);
        return ink.click(mx, my);
    }

    @Override
    public boolean scrolled(double mx, double my, double dy) {
        if (!use || !list || dy == 0) return false;
        scroll -= dy > 0 ? 1 : -1;
        return true;
    }

    @Override
    public boolean key(KeyEvent e) {
        if (e.isPaste()) {
            use = true;
            paste();
            return true;
        }
        if (use && box.isFocused() && (e.key() == GLFW.GLFW_KEY_ENTER || e.key() == GLFW.GLFW_KEY_KP_ENTER)) {
            take(typed);
            return true;
        }
        return false;
    }
}
