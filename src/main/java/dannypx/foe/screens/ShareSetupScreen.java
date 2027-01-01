package dannypx.foe.screens;

import dannypx.foe.handler.store.HudLooks;
import dannypx.foe.handler.store.SetupShare;
import dannypx.foe.handler.store.SetupShare.Part;
import dannypx.foe.helper.FoeChat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Share Setup (O → Settings): your setup as a code to send anyone, or someone else's put in from theirs.
 *
 * <p>"Share mine": pick what to share (everything; your FOE+ HUDs; your FOE-R HUDs; your sounds), see what they'll
 * get, and copy its short code ("FOE+K7M4QX": FOE+'s service keeps the setup under it), or the whole setup as one long
 * code or a file, which need no service and work in older versions too. "Use a code": paste one (the
 * button, Ctrl+V, or drop its file on the window) and see it before anything changes: whose it is, their screen with
 * their HUDs where they sit in their colours (combined HUDs as the one box they make), and every setting it would
 * change, from what to what, with each part on or off. "Use this setup" keeps your own first, so Undo puts it back.
 */
public class ShareSetupScreen extends Screen implements MenuScale.Fits {
    private static final int RED = 0xFFE06464;

    private final Screen parent;
    private int px, py, pw, ph;
    /// 0 share mine, 1 use a code.
    private int tab = 0;

    // share mine
    private SetupShare.Pick pick = SetupShare.Pick.ALL;
    private String code = "";
    private int codeSettings = 0;
    /// The short codes made since the game started: the setup each is for, and its code.
    private static final java.util.Map<String, String> MADE = new java.util.HashMap<>();
    private String same = "";
    private boolean making = false;
    private SetupShare.Read mineRead = new SetupShare.Read(null, "");
    private List<SetupShare.Box> mineBoxes = List.of();

    // use a code
    private SetupShare.Read read = new SetupShare.Read(null, "");
    private final Set<Part> chosen = EnumSet.noneOf(Part.class);
    private List<SetupShare.Change> changes = List.of();
    private List<SetupShare.Box> boxes = List.of();
    /// The HUD Style their screen shows.
    private dannypx.foe.type.HudStyle previewStyle = dannypx.foe.type.HudStyle.FOE_PLUS;
    private int listScroll = 0;
    private String done = "";
    /// (`done` says what went wrong)
    private boolean failed = false;
    /// The short code being looked up (null: none).
    private String looking = null;
    private String first = null;

    public ShareSetupScreen(Screen parent) {
        super(Component.literal("Share Setup"));
        this.parent = parent;
    }

    /// Opened with someone's code (/foe setup CODE).
    public static ShareSetupScreen with(String code) {
        ShareSetupScreen s = new ShareSetupScreen(null);
        s.tab = 1;
        s.first = code;
        return s;
    }

    //region Layout
    private static final int TOP = 62, BOTTOM = 30;

    /// The left column on "Use a code": their screen, its style tabs and the parts.
    private int leftW() {
        return Math.max(220, Math.min(360, (pw - 30) * 58 / 100));
    }

    /// Your screen's shape (height over width).
    private float ratio() {
        return minecraft == null ? 9f / 16f : (float) minecraft.getWindow().getGuiScaledHeight() / Math.max(1, minecraft.getWindow().getGuiScaledWidth());
    }

    /// Their screen on "Use a code": as wide as the column, as tall as your screen's shape allows.
    private int[] usePreview() {
        int w = leftW();
        int room = ph - TOP - 26 - BOTTOM - 22 - 42;   // their name, the style tabs, the parts
        int h = Math.max(70, Math.min(room, Math.round(w * ratio())));
        if (Math.round(w * ratio()) > h) w = Math.max(160, Math.round(h / ratio()));
        return new int[]{px + 10, py + TOP + 26, w, h};
    }

    /// What they'll see on "Share mine", under your code.
    private int[] minePreview() {
        int x = px + 10 + 214, w = px + pw - 10 - x;
        int y = py + TOP + 92 + 14, room = py + ph - BOTTOM - 4 - y;
        int h = Math.max(50, Math.min(room, Math.round(w * ratio())));
        if (Math.round(w * ratio()) > h) w = Math.max(120, Math.round(h / ratio()));
        return new int[]{x, y, w, h};
    }
    //endregion

    @Override
    protected void init() {
        pw = Math.min(width - 16, 640);
        ph = Math.min(height - 16, 380);
        px = (width - pw) / 2;
        py = (height - ph) / 2;

        int doneW = SoundsScreen.fit("Done");
        addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - doneW, py + 10, doneW, 18, Component.literal("Done"), true, b -> onClose()));
        int t1 = SoundsScreen.fit("Share mine"), t2 = SoundsScreen.fit("Use a code");
        addRenderableWidget(new SoundsScreen.Flat(px + 10, py + 40, t1, 16, Component.literal("Share mine"),
                tab == 0 ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> { tab = 0; rebuildWidgets(); }));
        addRenderableWidget(new SoundsScreen.Flat(px + 14 + t1, py + 40, t2, 16, Component.literal("Use a code"),
                tab == 1 ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> { tab = 1; rebuildWidgets(); }));
        if (first != null) {
            String code = first;
            first = null;
            take(code);   // (which makes the buttons again)
            return;
        }
        if (tab == 0) initMine();
        else initUse();
    }

    //region Share mine
    private void initMine() {
        refreshCode();
        int x = px + 10, y = py + TOP + 14, w = 204;
        for (SetupShare.Pick p : SetupShare.Pick.values()) {
            addRenderableWidget(new SoundsScreen.SwitchRow(x, y, w, p.title, () -> pick == p, b -> {
                pick = p;
                rebuildWidgets();
            }).tipped(p.about));
            y += 21;
        }
        int rx = px + 10 + 214;
        int cw = SoundsScreen.fit("Copy code"), lw = SoundsScreen.fit("Copy long code"), sw = SoundsScreen.fit("Save as file");
        var copy = new SoundsScreen.Flat(rx + 8, py + TOP + 66, cw, 16, Component.literal("Copy code"), true, b -> copyShort());
        copy.active = !making;
        addRenderableWidget(copy);
        addRenderableWidget(new SoundsScreen.Flat(rx + 12 + cw, py + TOP + 66, lw, 16, Component.literal("Copy long code"), false, b -> copyLong(),
                "Your whole setup in the code itself (" + String.format(Locale.ROOT, "%,d", code.length()) + " characters). For someone on an older FOE+, or to keep somewhere of your own"));
        addRenderableWidget(new SoundsScreen.Flat(rx + 16 + cw + lw, py + TOP + 66, sw, 16, Component.literal("Save as file"), false, b -> saveFile(),
                "The long code as a file, as it can be too long for one Discord message"));
        undoButton();
    }

    private void copyLong() {
        minecraft.keyboardHandler.setClipboard(code);
        failed = false;
        done = "Long code copied (" + String.format(Locale.ROOT, "%,d", code.length()) + " characters)";
        FoeChat.info("Long setup code copied (" + String.format(Locale.ROOT, "%,d", code.length()) + " characters)", FoeChat.GREEN);
    }

    /// Your short code, made the first time it's asked for.
    private void copyShort() {
        String have = MADE.get(same);
        if (have != null) {
            copied(have);
            return;
        }
        making = true;
        failed = false;
        done = "";
        String what = same, setup = code;
        dannypx.foe.handler.io.SetupCodes.give(setup, (got, why) -> {
            making = false;
            if (got != null) MADE.put(what, got);
            // (closed since, or something else picked: nothing's put on your clipboard behind your back)
            if (minecraft.gui.screen() != this) return;
            if (what.equals(same)) {
                if (got != null) copied(got);
                else {
                    done = why;
                    failed = true;
                }
            }
            rebuildWidgets();
        });
        rebuildWidgets();
    }

    private void copied(String got) {
        String shown = dannypx.foe.handler.io.SetupCodes.shown(got);
        minecraft.keyboardHandler.setClipboard(shown);
        failed = false;
        done = "Copied";
        FoeChat.info("Setup code " + shown + " copied", FoeChat.GREEN);
    }

    private void refreshCode() {
        code = SetupShare.code(pick);
        same = SetupShare.sameness(pick);
        mineRead = SetupShare.decode(code);
        int n = 0;
        if (mineRead.ok()) {
            var cfg = mineRead.root().getAsJsonObject("cfg");
            n += cfg == null ? 0 : cfg.size();
            if (mineRead.root().has("sounds")) n += mineRead.root().getAsJsonObject("sounds").size();
            if (mineRead.root().has("looks")) n += mineRead.root().getAsJsonObject("looks").size();
        }
        codeSettings = n;
        mineBoxes = mineRead.ok() && pick != SetupShare.Pick.SOUNDS ? SetupShare.boxes(mineRead, SetupShare.styleOf(mineRead)) : List.of();
    }

    private void saveFile() {
        try {
            Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("export");
            Files.createDirectories(dir);
            String who = minecraft.player != null ? minecraft.player.getGameProfile().name() : minecraft.getUser().getName();
            Path f = dir.resolve("foe-setup-" + who + ".txt");
            Files.writeString(f, code + "\n");
            FoeChat.send(FoeChat.line("SHARE SETUP", FoeChat.AQUA).append(FoeChat.text("Saved as "))
                    .append(Component.literal(f.getFileName().toString()).withStyle(st -> st.withColor(ChatFormatting.WHITE).withUnderlined(true)
                            .withClickEvent(new net.minecraft.network.chat.ClickEvent.OpenFile(dir.toFile()))
                            .withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(Component.literal("Open its folder"))))));
        } catch (Exception e) {
            FoeChat.info("Couldn't save the file", FoeChat.RED);
        }
    }
    //endregion

    //region Use a code
    private void initUse() {
        int x = px + 10;
        int pw1 = SoundsScreen.fit("Paste code");
        addRenderableWidget(new SoundsScreen.Flat(x, py + TOP, pw1, 18, Component.literal("Paste code"), !read.ok(), b -> take(minecraft.keyboardHandler.getClipboard()),
                "Paste a code you've copied (or press Ctrl+V). You can also drop a code's .txt file on this window"));
        if (read.ok()) {
            int[] pv = usePreview();
            int ty = pv[1] + pv[3] + 4;
            if (read.only() == null) {
                // which HUD Style their screen shows: the one they use, or the other as they last had it
                int tx = pv[0];
                for (dannypx.foe.type.HudStyle st : dannypx.foe.type.HudStyle.values()) {
                    boolean theirs = st == SetupShare.styleOf(read);
                    String label = (st == dannypx.foe.type.HudStyle.FOE_PLUS ? "FOE+ style" : "FOE-R style") + (theirs ? "  (theirs)" : "");
                    int w = SoundsScreen.fit(label);
                    String tip = theirs ? "The HUD Style they use: their HUDs as they are now"
                            : SetupShare.hasStyle(read, st) ? "Their HUDs as they had them in this HUD Style (switch to it and they go here)"
                            : "They haven't set this HUD Style up: the same places as their other style";
                    addRenderableWidget(new SoundsScreen.Flat(tx, ty, w, 14, Component.literal(label),
                            previewStyle == st ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> {
                        previewStyle = st;
                        recount();
                        rebuildWidgets();
                    }).tip(tip));
                    tx += w + 4;
                }
            }
            // the parts, two to a row
            int cw = (leftW() - 4) / 2, i = 0, ry = ty + 18;
            for (Part p : Part.values()) {
                if (!read.parts().contains(p)) continue;
                int cx = px + 10 + (i % 2) * (cw + 4), cy = ry + (i / 2) * 20;
                addRenderableWidget(new SoundsScreen.SwitchRow(cx, cy, cw, p.title, () -> chosen.contains(p), b -> {
                    if (!chosen.remove(p)) chosen.add(p);
                    recount();
                    rebuildWidgets();
                }).tipped(p.about));
                i++;
            }
            int uw = SoundsScreen.fit("Use this setup");
            var use = new SoundsScreen.Flat(px + pw - 10 - uw, py + ph - 24, uw, 16, Component.literal("Use this setup"), true, b -> {
                int n = SetupShare.apply(read, chosen);
                done = n == 0 ? "Nothing to change: you already have this setup" : String.format(Locale.ROOT, "Done: %d change%s. Undo puts your own back", n, n == 1 ? "" : "s");
                FoeChat.info("Put in " + read.by() + "'s setup (" + n + " change" + (n == 1 ? "" : "s") + "). Undo is in O → Settings → Share Setup", FoeChat.GREEN);
                recount();
                rebuildWidgets();
            });
            use.active = !chosen.isEmpty() && !changes.isEmpty();
            addRenderableWidget(use);
        }
        undoButton();
    }

    private void undoButton() {
        if (!SetupShare.canUndo()) return;
        String label = "Undo last import";
        int w = SoundsScreen.fit(label);
        addRenderableWidget(new SoundsScreen.Flat(px + 10, py + ph - 24, w, 16, Component.literal(label), SoundsScreen.Look.DANGER, b ->
                minecraft.gui.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
                    if (yes && SetupShare.undo()) {
                        failed = false;
                        done = "Your setup is back as it was";
                        FoeChat.info("Your setup is back as it was before the code", FoeChat.GREEN);
                        recount();
                    }
                    minecraft.gui.setScreen(this);
                }, Component.literal("Put your setup back?"),
                        Component.literal("Everything goes back to how it was before you used the last code" + made() + "."),
                        Component.literal("Put it back"), Component.literal("Cancel"))))
                .tip("Puts your setup back to how it was before the last code you used"));
    }

    private static String made() {
        long at = SetupShare.backupMade();
        return at <= 0 ? "" : " (" + new java.text.SimpleDateFormat("MMM d, h:mm a", Locale.ENGLISH).format(new java.util.Date(at)) + ")";
    }

    /// A code from the clipboard, a dropped file or Ctrl+V.
    private void take(String text) {
        looking = null;
        failed = false;
        read = SetupShare.decode(text == null ? "" : text);
        String small = read.ok() || text == null || text.contains("FOE+2:") || text.contains("FOE+1:") ? null : dannypx.foe.handler.io.SetupCodes.find(text);
        if (small != null) {
            // a short one: its setup is fetched, then read just like a long one
            looking = small;
            read = new SetupShare.Read(null, "");
            dannypx.foe.handler.io.SetupCodes.get(small, (setup, why) -> {
                // (another one put in since, or closed)
                if (!small.equals(looking) || minecraft.gui.screen() != this) return;
                looking = null;
                if (setup != null) take(setup);
                else {
                    read = new SetupShare.Read(null, why);
                    rebuildWidgets();
                }
            });
        }
        done = "";
        chosen.clear();
        if (read.ok()) {
            chosen.addAll(read.parts());
            previewStyle = SetupShare.styleOf(read);
        }
        listScroll = 0;
        recount();
        rebuildWidgets();
    }

    private void recount() {
        if (!read.ok()) { changes = List.of(); boxes = List.of(); return; }
        changes = SetupShare.changes(read, chosen);
        boxes = SetupShare.boxes(read, previewStyle);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        for (Path f : files) {
            try {
                if (Files.size(f) > 2_000_000) continue;
                String text = Files.readString(f);
                if (text.contains(SetupShare.PREFIX)) {
                    tab = 1;
                    take(text);
                    return;
                }
            } catch (Exception ignored) {
                // not a text file
            }
        }
        tab = 1;
        read = new SetupShare.Read(null, "That file has no FOE+ setup code in it");
        rebuildWidgets();
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (event.isPaste()) {
            tab = 1;
            take(minecraft.keyboardHandler.getClipboard());
            return true;
        }
        return super.keyPressed(event);
    }
    //endregion

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractBackground(g, mouseX, mouseY, delta);
        g.fill(0, 0, width, height, 0x70000000);
        SoundsScreen.card(g, px, py, pw, ph, SoundsScreen.BG);
        SoundsScreen.outline(g, px, py, pw, ph, SoundsScreen.LINE);
        g.fill(px + 12, py + 10, px + 15, py + 26, SoundsScreen.ACC);
        g.text(font, Component.literal("Share Setup").withStyle(ChatFormatting.BOLD), px + 20, py + 10, SoundsScreen.TXT, false);
        g.text(font, "Send your HUDs, looks and sounds as one code, or put in someone else's", px + 20, py + 21, SoundsScreen.DIM, false);
        g.fill(px + 10, py + 34, px + pw - 10, py + 35, SoundsScreen.LINE);
        g.fill(px + 10, py + ph - BOTTOM, px + pw - 10, py + ph - BOTTOM + 1, SoundsScreen.LINE);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        List<Component> tip = null;
        if (tab == 0) tip = renderMine(g, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (tab == 1) tip = renderUse(g, mouseX, mouseY);
        if (!done.isEmpty())
            g.text(font, done, px + pw - 10 - font.width(done) - (tab == 1 && read.ok() ? SoundsScreen.fit("Use this setup") + 8 : 0), py + ph - 20, failed ? RED : SoundsScreen.GREEN, false);
        if (tip != null) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            for (Component c : tip) lines.add(c.getVisualOrderText());
            g.setTooltipForNextFrame(font, lines, mouseX, mouseY);
        }
    }

    private List<Component> renderMine(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(font, "WHAT TO SHARE", px + 10, py + TOP + 2, SoundsScreen.FAINT, false);
        int ny = py + TOP + 14 + 4 * 21 + 6;
        for (var line : font.split(Component.literal("Your code has only what you've changed. Never in a code: your stats, trades, friends, "
                + "crew, prices, keybinds, pictures on your HUDs or your own sound files."), 204)) {
            g.text(font, line, px + 10, ny, SoundsScreen.FAINT, false);
            ny += 10;
        }
        int x = px + 10 + 214, w = px + pw - 10 - x, y = py + TOP;
        SoundsScreen.card(g, x, y, w, 88, SoundsScreen.CARD);
        g.text(font, "YOUR CODE", x + 8, y + 6, SoundsScreen.FAINT, false);
        SoundsScreen.card(g, x + 8, y + 18, w - 16, 16, 0xFF0F151D);
        SoundsScreen.outline(g, x + 8, y + 18, w - 16, 16, SoundsScreen.LINE);
        String have = MADE.get(same);
        if (have != null) g.text(font, Component.literal(dannypx.foe.handler.io.SetupCodes.shown(have)).withStyle(ChatFormatting.BOLD), x + 13, y + 22, SoundsScreen.TXT, false);
        else g.text(font, making ? "Making your code..." : "Press Copy code to get a short one", x + 13, y + 22, SoundsScreen.DIM, false);
        g.text(font, codeSettings + " changed setting" + (codeSettings == 1 ? "" : "s"), x + 8, y + 40, SoundsScreen.DIM, false);
        g.text(font, "Anyone with the code can use it. FOE+ keeps it online, so it works later too.", x + 8, y + 51, SoundsScreen.DIM, false);

        int[] pv = minePreview();
        g.text(font, pick == SetupShare.Pick.SOUNDS ? "SOUNDS ONLY: NO HUDS IN THIS CODE" : "WHAT THEY'LL SEE", pv[0], pv[1] - 11, SoundsScreen.FAINT, false);
        return drawScreen(g, pv[0], pv[1], pv[2], pv[3], mineBoxes, mineRead, mouseX, mouseY);
    }

    private List<Component> renderUse(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = px + 10;
        if (!read.ok()) {
            String msg = looking != null ? "Getting " + dannypx.foe.handler.io.SetupCodes.shown(looking) + "..." : read.error() == null || read.error().isEmpty()
                    ? "Copy someone's code, then press Paste code (or Ctrl+V). A .txt file with a code can be dropped here too."
                    : read.error();
            int y = py + TOP + 30;
            for (var line : font.split(Component.literal(msg), pw - 20)) {
                g.text(font, line, x, y, read.error() != null && !read.error().isEmpty() ? RED : SoundsScreen.FAINT, false);
                y += 10;
            }
            return null;
        }
        // whose it is
        int hx = x + SoundsScreen.fit("Paste code") + 10;
        String when = read.made() > 0 ? new java.text.SimpleDateFormat("MMM d", Locale.ENGLISH).format(new java.util.Date(read.made())) : "";
        g.text(font, Component.literal(read.by() + "'s setup").withStyle(ChatFormatting.BOLD), hx, py + TOP, SoundsScreen.TXT, false);
        g.text(font, read.kind() + "  ·  FOE+ " + read.mod() + (when.isEmpty() ? "" : "  ·  " + when), hx, py + TOP + 10, SoundsScreen.DIM, false);

        int[] pv = usePreview();
        List<Component> tip = drawScreen(g, pv[0], pv[1], pv[2], pv[3], boxes, read, mouseX, mouseY);

        // what it would change, in groups
        List<String> kept = chosen.contains(Part.SOUNDS) ? SetupShare.keptSoundNames(read) : List.of();
        int lx = px + 10 + leftW() + 10, lw = px + pw - 10 - lx, ly = pv[1], lh = py + ph - BOTTOM - 6 - ly - (kept.isEmpty() ? 0 : 11);
        SoundsScreen.card(g, lx, ly, lw, lh, SoundsScreen.CARD);
        g.text(font, changes.isEmpty() ? "NOTHING WOULD CHANGE" : changes.size() + " CHANGE" + (changes.size() == 1 ? "" : "S"), lx + 8, ly + 6, SoundsScreen.FAINT, false);
        // rows: a heading where the group changes, then each change (its name, then from → to)
        List<Object> rows = new ArrayList<>();
        String group = null;
        for (SetupShare.Change c : changes) {
            if (!c.where().equals(group)) { group = c.where(); rows.add(group); }
            rows.add(c);
        }
        int avail = lh - 22, used = 0, shown = 0;
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, rows.size() - 1)));
        int y = ly + 19;
        for (int i = listScroll; i < rows.size(); i++) {
            Object row = rows.get(i);
            int rh = row instanceof String ? 13 : 21;
            if (used + rh > avail) break;
            if (row instanceof String head) {
                String h = head.isEmpty() ? "OTHER" : head.toUpperCase(Locale.ROOT);
                g.text(font, font.plainSubstrByWidth(h, lw - 20), lx + 8, y + 2, SoundsScreen.ACC, false);
                g.fill(lx + 8 + Math.min(lw - 20, font.width(h)) + 5, y + 6, lx + lw - 10, y + 7, SoundsScreen.LINE);
            } else if (row instanceof SetupShare.Change c) {
                g.text(font, font.plainSubstrByWidth(c.what(), lw - 22), lx + 10, y, SoundsScreen.TXT, false);
                String from = font.plainSubstrByWidth(c.from(), (lw - 44) / 2), to = font.plainSubstrByWidth(c.to(), (lw - 44) / 2);
                int fx = lx + 10;
                g.text(font, from, fx, y + 10, SoundsScreen.FAINT, false);
                fx += font.width(from);
                g.text(font, "  →  ", fx, y + 10, SoundsScreen.DIM, false);
                fx += font.width("  →  ");
                g.text(font, to, fx, y + 10, SoundsScreen.ACC, false);
            }
            y += rh;
            used += rh;
            shown++;
        }
        if (shown < rows.size()) {
            int h = lh - 24;
            g.fill(lx + lw - 5, ly + 19, lx + lw - 3, ly + 19 + h, 0xFF1A222D);
            int bar = Math.max(10, h * shown / rows.size());
            int top = ly + 19 + (h - bar) * listScroll / Math.max(1, rows.size() - shown);
            SoundsScreen.card(g, lx + lw - 5, top, 2, bar, 0xFF4A5868);
        }
        if (!kept.isEmpty())
            g.text(font, font.plainSubstrByWidth("Kept as yours (their own sound files): " + String.join(", ", kept), lw), lx, ly + lh + 3, SoundsScreen.FAINT, false);
        return tip;
    }

    //region Their screen
    /// A screen with the HUDs on it as they'd be: each in its own box colour, border and title, a HUD combined with
    /// others drawn as the one box they make (the ones inside it under it, the ones beside it in their own columns).
    /// Returns the tooltip for the HUD pointed at, or null.
    private List<Component> drawScreen(GuiGraphicsExtractor g, int sx, int sy, int sw, int sh, List<SetupShare.Box> list,
                                       SetupShare.Read r, int mouseX, int mouseY) {
        // the world behind: sky, then water
        int water = sy + sh * 58 / 100;
        for (int i = 0; i < 6; i++) {
            int y0 = sy + (water - sy) * i / 6, y1 = sy + (water - sy) * (i + 1) / 6;
            g.fill(sx, y0, sx + sw, y1, SoundsScreen.mix(0xFF26394D, 0xFF33506B, i / 5f));
        }
        g.fill(sx, water, sx + sw, sy + sh, 0xFF183247);
        for (int i = 0; i < 5; i++) {
            int wy = water + 3 + i * Math.max(3, (sy + sh - water) / 6);
            int wx = sx + 6 + (i * 37) % Math.max(1, sw / 3);
            if (wy < sy + sh - 1) g.fill(wx, wy, wx + sw / 4, wy + 1, 0x22FFFFFF);
        }
        g.fill(sx + sw / 2, sy + sh / 2 - 2, sx + sw / 2 + 1, sy + sh / 2 + 3, 0x88FFFFFF);
        g.fill(sx + sw / 2 - 2, sy + sh / 2, sx + sw / 2 + 3, sy + sh / 2 + 1, 0x88FFFFFF);

        g.enableScissor(sx, sy, sx + sw, sy + sh);
        SetupShare.Box hot = null;
        int[] hotRect = null;
        for (SetupShare.Box b : list) {
            int bx = sx + Math.round(b.x() * sw), by = sy + Math.round(b.y() * sh);
            int bw = Math.max(4, Math.round(b.w() * sw)), bh = Math.max(4, Math.round(b.h() * sh));
            bx = Math.min(bx, sx + sw - bw);
            by = Math.min(by, sy + sh - bh);
            boolean isHot = mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + bh;
            if (isHot) { hot = b; hotRect = new int[]{bx, by, bw, bh}; }
            if (b.bar()) drawBar(g, b, bx, by, bw, bh);
            else if (b.name().equals("Catch ring")) drawRing(g, bx, by, bw, bh);
            else drawHud(g, b, r, bx, by, bw, bh);
        }
        if (hotRect != null) SoundsScreen.outline(g, hotRect[0] - 1, hotRect[1] - 1, hotRect[2] + 2, hotRect[3] + 2, 0xFFFEFEFE);
        g.disableScissor();
        SoundsScreen.outline(g, sx - 1, sy - 1, sw + 2, sh + 2, SoundsScreen.LINE);
        if (list.isEmpty()) {
            String none = "No HUDs to show";
            g.text(font, none, sx + (sw - font.width(none)) / 2, sy + sh / 2 - 4, SoundsScreen.DIM, false);
        }
        if (hot == null) return null;
        List<Component> tip = new ArrayList<>();
        tip.add(Component.literal(hot.name()).withStyle(ChatFormatting.BOLD));
        List<String> parts = hot.partsTold();
        if (!parts.isEmpty()) {
            tip.add(Component.literal("Combined with:").withStyle(ChatFormatting.GRAY));
            for (String p : parts) tip.add(Component.literal("  • " + p).withStyle(ChatFormatting.WHITE));
        }
        if (hot.look() != null) {
            HudLooks.Look l = SetupShare.lookOf(r, hot.look());
            tip.add(Component.literal(String.format(Locale.ROOT, "Box #%06X · border #%06X%s", l.boxColor & 0xFFFFFF, l.borderColor & 0xFFFFFF,
                    l.opacity >= 0 ? " · " + l.opacity + "% opacity" : "")).withStyle(ChatFormatting.DARK_GRAY));
        }
        return tip;
    }

    private void drawBar(GuiGraphicsExtractor g, SetupShare.Box b, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xA0101820);
        SoundsScreen.outline(g, x, y, w, h, 0xFF4A5A6C);
        if (b.name().equals("Hotbar") || b.name().equals("Bottom bar")) {
            int slots = 9, sw = Math.max(2, (w - 2) / slots);
            for (int i = 1; i < slots; i++) g.fill(x + 1 + i * sw, y + 1, x + 2 + i * sw, y + h - 1, 0x60FFFFFF);
        }
    }

    private void drawRing(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        int cx = x + w / 2, cy = y + h / 2, rr = Math.max(2, Math.min(w, h) / 2);
        for (int a = 0; a < 48; a++) {
            double t = a * Math.PI * 2 / 48;
            int px1 = cx + (int) Math.round(Math.cos(t) * rr), py1 = cy + (int) Math.round(Math.sin(t) * rr);
            g.fill(px1, py1, px1 + 1, py1 + 1, 0xFF3DDC84);
        }
    }

    /// A HUD: its box colour, its border, its title on the border (theirs, else its name), lines of text as grey bars,
    /// and the HUDs combined with it in their places.
    private void drawHud(GuiGraphicsExtractor g, SetupShare.Box b, SetupShare.Read r, int x, int y, int w, int h) {
        HudLooks.Look l = SetupShare.lookOf(r, b.look());
        int op = l.opacity >= 0 ? l.opacity : 55;
        int bg = (Math.max(0, Math.min(255, Math.round(op / 100f * 255f))) << 24) | (l.boxColor & 0xFFFFFF);
        g.fill(x, y, x + w, y + h, bg);
        boolean framed = !"OFF".equals(l.frameMode());
        int border = 0xFF000000 | (l.borderColor & 0xFFFFFF);
        if (framed) SoundsScreen.outline(g, x, y, w, h, border);

        // columns: the HUDs on its left, it (with those inside it), the HUDs on its right
        List<String> cols = new ArrayList<>(b.left());
        cols.add(null);
        cols.addAll(b.right());
        int n = cols.size(), cw = w / n;
        for (int i = 0; i < n; i++) {
            int cx = x + i * cw, cwi = i == n - 1 ? x + w - cx : cw;
            if (i > 0) g.fill(cx, y + 3, cx + 1, y + h - 2, 0x40FFFFFF);
            String name = cols.get(i);
            if (name == null) {
                // it, then each HUD inside it under a line with its title
                int parts = 1 + b.stacked().size(), partH = (h - 3) / parts;
                for (int s = 0; s < parts; s++) {
                    int top = y + 2 + s * partH;
                    if (s > 0) {
                        g.fill(cx + 2, top, cx + cwi - 2, top + 1, 0x50FFFFFF);
                        smallTitle(g, b.stacked().get(s - 1), cx + cwi / 2, top, border, framed, l);
                    }
                    textBars(g, cx + 3, top + 4, cwi - 6, partH - 5, (b.name() + s).hashCode());
                }
                if (!l.noTitle) smallTitle(g, l.title != null && !l.title.isBlank() ? l.title : b.name(), cx + cwi / 2, y, border, framed, l);
            } else {
                // (with the ones stacked there, each under a line with its title)
                String[] names = name.split("\n");
                int partH = (h - 3) / names.length;
                for (int s = 0; s < names.length; s++) {
                    int top = y + 2 + s * partH;
                    if (s > 0) g.fill(cx + 2, top, cx + cwi - 2, top + 1, 0x50FFFFFF);
                    textBars(g, cx + 3, top + (s > 0 ? 4 : 2), cwi - 6, partH - (s > 0 ? 5 : 3), names[s].hashCode());
                    smallTitle(g, names[s], cx + cwi / 2, s > 0 ? top : y, border, framed, l);
                }
            }
        }
    }

    /// A title on a little plate, centred on `cx`, at half size.
    private void smallTitle(GuiGraphicsExtractor g, String title, int cx, int y, int border, boolean framed, HudLooks.Look l) {
        String t = title.toUpperCase(Locale.ROOT);
        int tw = (font.width(t) + 1) / 2;
        int colour = l.titleColor >= 0 ? 0xFF000000 | l.titleColor : 0xFFFFFFFF;
        g.fill(cx - tw / 2 - 2, y - 2, cx + tw / 2 + 3, y + 4, 0xFF0E141B);
        if (framed) SoundsScreen.outline(g, cx - tw / 2 - 2, y - 2, tw + 5, 6, border);
        g.pose().pushMatrix();
        g.pose().translate(cx - tw / 2f + 0.5f, y - 1f);
        g.pose().scale(0.5f, 0.5f);
        g.text(font, t, 0, 0, colour, false);
        g.pose().popMatrix();
    }

    /// Lines of text as thin bars of different lengths (the same each frame).
    private static void textBars(GuiGraphicsExtractor g, int x, int y, int w, int h, int seed) {
        if (w < 4 || h < 2) return;
        java.util.Random rnd = new java.util.Random(seed);
        for (int ly = y; ly + 1 < y + h; ly += 3) {
            int lw = Math.max(3, Math.round(w * (0.35f + rnd.nextFloat() * 0.6f)));
            g.fill(x, ly, x + Math.min(w, lw), ly + 1, 0x55E8EEF5);
        }
    }
    //endregion

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (tab == 1 && vertical != 0) {
            listScroll = Math.max(0, listScroll + (vertical > 0 ? -1 : 1));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
