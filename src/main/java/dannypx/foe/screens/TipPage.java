package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.AutotipHandler;
import dannypx.foe.helper.FishRarity;
import dannypx.foe.helper.FoeLocations;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import dannypx.foe.compat.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's Auto Tip page (O → Money → Auto Tip, or its key): what you've tipped this session and in all, your
 * session limit, a card for each kind of tip (a reaction win, a chummer of each rarity) with its switch and how much, and
 * who's never tipped, all of it changed right there. Beside them the switch for all of it, and your last tips. A small
 * window has them one under the other, to scroll through. Changes save straight away.
 */
final class TipPage implements MenuPage {
    private static final int SEC = 0xFFF5B82E, PANEL = 0xFF101F32, LINE = 0xFF1D3650, CARD = 0xFF14283F, CARD_EDGE = 0xFF23425F, WELL = 0xFF0A1624,
            GREEN = 0xFF6BE37A, SAY = 0xFF8EA6BD, FIELD = 16, TILE_H = 48, CARD_H = 62;

    private final HudInk ink = new HudInk();
    private Font font;
    private int x, y, w, h;
    private EditBox limit, name;
    private final List<EditBox> amounts = new ArrayList<>();
    /// How far the page is scrolled (a small window), and the lists on it.
    private int scroll = 0, most = 0, tipScroll = 0, tipMost = 0, namesScroll = 0, namesMost = 0;
    /// Where the lists are, for the wheel ({x, y, w, h}).
    private int[] tipsAt = {0, 0, 0, 0}, namesAt = {0, 0, 0, 0};
    private boolean resetAsked = false;
    private long resetAt = 0L;
    /// The name just taken off, and where it was: Undo puts it back.
    private String undoName = null;
    private int undoAt = 0;
    private String said = "";
    private int saidColour;
    private long saidAt = 0L;

    /// One kind of tip: its name, the chummer's rarity (null for a reaction), switch and amount.
    private record Kind(String name, String rarity, ValidatedBoolean on, ValidatedInt amount) {}

    private static List<Kind> kinds() {
        var c = Configs.autotipConfig;
        return List.of(new Kind("Reaction win", null, c.tipReactions, c.reactionAmount),
                new Kind("Common chummer", "common", c.tipCommonChummer, c.commonChummerAmount),
                new Kind("Rare chummer", "rare", c.tipRareChummer, c.rareChummerAmount),
                new Kind("Epic chummer", "epic", c.tipEpicChummer, c.epicChummerAmount),
                new Kind("Legendary chummer", "legendary", c.tipLegendaryChummer, c.legendaryChummerAmount),
                new Kind("Mythical chummer", "mythical", c.tipMythicalChummer, c.mythicalChummerAmount));
    }

    private static void save() {
        Configs.autotipConfig.save();
    }

    private static void flip(ValidatedBoolean v) {
        v.accept(!v.get());
        save();
    }

    @Override public String title() { return "Auto Tip"; }

    @Override public String blurb() { return "Tips reaction winners and chummers for you."; }

    @Override
    public void opened() {
        scroll = tipScroll = namesScroll = 0;
        undoName = null;
        said = "";
        resetAsked = false;
    }

    //region Its text boxes
    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x; this.y = y; this.w = w; this.h = h;
        List<EditBox> out = new ArrayList<>(), had = new ArrayList<>(amounts);
        amounts.clear();
        List<Kind> ks = kinds();
        for (int i = 0; i < ks.size(); i++) {
            Kind k = ks.get(i);
            EditBox b = money(k.name(), i < had.size() ? had.get(i) : null, String.valueOf(k.amount().get()), "100", v -> {
                Integer n = number(v);
                if (n == null || n < 100 || n.equals(k.amount().get())) return;
                k.amount().accept(n);
                save();
            });
            amounts.add(b);
            out.add(b);
        }
        int now = Configs.autotipConfig.sessionLimit.get();
        limit = money("Session limit", limit, now == 0 ? "" : String.valueOf(now), "No limit", v -> {
            Integer n = v.isEmpty() ? Integer.valueOf(0) : number(v);
            if (n == null || n.equals(Configs.autotipConfig.sessionLimit.get())) return;
            Configs.autotipConfig.sessionLimit.accept(n);
            save();
        });
        out.add(limit);
        String typed = name == null ? "" : name.getValue();
        boolean typing = name != null && name.isFocused();
        name = new EditBox(font, 0, 0, 100, 10, Component.literal("Name"));
        name.setBordered(false);
        name.setMaxLength(200);
        name.setHint(Component.literal("Add a player by name").withColor(SAY));
        name.setTextColor(TITLE);
        name.setValue(typed);
        name.setFocused(typing);
        out.add(name);
        for (EditBox b : out) b.visible = false;     // (until it's drawn where it goes)
        return out;
    }

    private EditBox money(String label, EditBox was, String value, String hint, Consumer<String> changed) {
        EditBox b = new EditBox(font, 0, 0, 60, 10, Component.literal(label));
        b.setBordered(false);
        b.setMaxLength(9);
        dannypx.foe.compat.Edit.filter(b, t -> t.matches("\\d*"));
        b.setValue(was != null && was.isFocused() ? was.getValue() : value);
        b.setFocused(was != null && was.isFocused());
        b.setHint(Component.literal(hint).withColor(SAY));
        b.setTextColor(TITLE);
        b.setResponder(changed);
        return b;
    }

    private static Integer number(String s) {
        try {
            return Integer.valueOf(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /// A box where it's drawn now (hidden when it's scrolled out of sight), a "$" before its number and `after` behind it.
    private void field(EditBox b, int x, int y, int w, boolean dollar, String after) {
        boolean seen = y >= viewTop && y + FIELD <= viewBottom;
        b.visible = seen;
        if (!seen) b.setFocused(false);
        int in = dollar ? 14 : 6, end = after == null ? 4 : font.width(after) + 8;
        b.setX(x + in);
        b.setY(y + 4);
        b.setWidth(w - in - end);
        box(ink.g, x, y, w, FIELD, b.isFocused() ? SEC : 0xFF2D4C6A, WELL);
        if (dollar) ink.text("$", x + 6, y + 4, SAY);
        if (after != null) ink.right(after, x + w - 5, y + 4, DIM);
    }

    private void unfocus() {
        for (EditBox b : amounts) b.setFocused(false);
        if (limit != null) limit.setFocused(false);
        if (name != null) name.setFocused(false);
    }

    /// A box you left with nothing (or too little) in it says what's really set again.
    private void settle() {
        List<Kind> ks = kinds();
        for (int i = 0; i < amounts.size(); i++) if (!amounts.get(i).isFocused()) {
            String is = String.valueOf(ks.get(i).amount().get());
            if (!amounts.get(i).getValue().equals(is)) amounts.get(i).setValue(is);
        }
        if (!limit.isFocused()) {
            int n = Configs.autotipConfig.sessionLimit.get();
            String is = n == 0 ? "" : String.valueOf(n);
            if (!limit.getValue().equals(is)) limit.setValue(is);
        }
    }
    //endregion

    //region Never tip
    /// The names, split as Auto Tip reads them (commas or spaces), each once.
    static List<String> names() {
        List<String> out = new ArrayList<>();
        for (String n : Configs.autotipConfig.ignoredPlayers.get().split("[,\\s]+"))
            if (!n.isBlank() && indexOf(out, n) < 0) out.add(n);
        return out;
    }

    private static int indexOf(List<String> names, String name) {
        for (int i = 0; i < names.size(); i++) if (names.get(i).equalsIgnoreCase(name)) return i;
        return -1;
    }

    private static void store(List<String> names) {
        Configs.autotipConfig.ignoredPlayers.accept(String.join(", ", names));
        save();
    }

    /// Adds what's typed: a name, or several with commas or spaces between.
    private void add(String typed) {
        List<String> names = names(), added = new ArrayList<>();
        Map<String, PlayerInfo> online = online();
        String had = null;
        for (String n : typed.split("[,\\s]+")) {
            if (n.isBlank()) continue;
            // as they spell it themselves, when they're on
            PlayerInfo on = online.get(n.toLowerCase(Locale.ROOT));
            String as = on == null ? n : on.getProfile().name();
            if (indexOf(names, as) >= 0) { had = as; continue; }
            names.add(as);
            added.add(as);
        }
        if (added.isEmpty()) {
            if (had != null) say(had + " is on the list already", 0xFFFFC857);
            return;
        }
        store(names);
        undoName = null;
        name.setValue("");
        namesScroll = Integer.MAX_VALUE;        // to the new one, at the end
        say(added.size() == 1 ? "Won't tip " + added.getFirst() : "Added " + added.size() + " players", GREEN);
    }

    private void remove(String who) {
        List<String> names = names();
        int i = indexOf(names, who);
        if (i < 0) return;
        names.remove(i);
        store(names);
        say("Took " + who + " off", TEXT);
        undoName = who;
        undoAt = i;
    }

    private void undo() {
        if (undoName == null) return;
        List<String> names = names();
        if (indexOf(names, undoName) < 0) {
            names.add(Math.min(undoAt, names.size()), undoName);
            store(names);
        }
        say(undoName + " is back on the list", GREEN);
        undoName = null;
    }

    private void say(String s, int colour) {
        said = s;
        saidColour = colour;
        saidAt = System.currentTimeMillis();
    }

    private boolean saying() { return !said.isEmpty() && System.currentTimeMillis() - saidAt < 5_000L; }

    private static Map<String, PlayerInfo> online() {
        Map<String, PlayerInfo> out = new HashMap<>();
        var con = Minecraft.getInstance().getConnection();
        if (con != null) for (PlayerInfo p : con.getOnlinePlayers()) out.put(p.getProfile().name().toLowerCase(Locale.ROOT), p);
        return out;
    }

    private static PlayerSkin skin(String name, PlayerInfo on) {
        return on != null ? on.getSkin() : DefaultPlayerSkin.get(UUID.nameUUIDFromBytes(name.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)));
    }

    /// Who you might mean by what's typed, or (with nothing typed) the players you tipped last.
    private List<String> suggested(List<String> names, Map<String, PlayerInfo> online) {
        List<String> out = new ArrayList<>();
        String typed = name.getValue().trim();
        if (typed.isEmpty()) {
            for (AutotipHandler.Tip t : AutotipHandler.instance().getLog())
                if (out.size() < 6 && indexOf(out, t.player()) < 0 && indexOf(names, t.player()) < 0) out.add(t.player());
            return out;
        }
        var me = Minecraft.getInstance().player;
        for (PlayerInfo p : online.values()) if (me == null || !p.getProfile().name().equals(me.getGameProfile().name())) out.add(p.getProfile().name());
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return FriendsPage.suggest(typed, out, names, 6);
    }
    //endregion

    //region Drawing
    /// Between which it can be seen (a small window scrolls).
    private int viewTop, viewBottom;

    @Override
    public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        settle();
        if (resetAsked && System.currentTimeMillis() - resetAt > 4_000L) resetAsked = false;
        if (w >= 480 && h >= 236) {
            viewTop = -10000;
            viewBottom = 10000;
            most = 0;
            int side = SIDE_W, lw = w - side - PAD;
            int top = tiles(x, y, lw);
            top = cards(x, top, lw, Math.min(CARD_H, (y + h - 78 - 6 - top) / 2 - 6));
            never(x, top, lw, y + h - top);
            g.fill(x + w - side, y, x + w, y + h, PANEL);
            g.fill(x + w - side, y, x + w, y + 2, SEC);
            int ty = switches(x + w - side + 9, y + 6, side - 18, 33);
            tips(x + w - side + 9, ty, side - 18, y + h - 6 - ty);
            return;
        }
        // one under the other
        viewTop = y;
        viewBottom = y + h;
        int in = w - 7;
        g.enableScissor(x, y, x + w, y + h);
        ink.clip(y, y + h);
        scroll = Math.max(0, Math.min(scroll, most));
        int at = y - scroll, from = at;
        g.fill(x, at, x + in, at + 2 * 26 + 4, PANEL);
        g.fill(x, at, x + in, at + 2, SEC);
        at = switches(x + 9, at + 2, in - 18, 26) + 8;
        at = tiles(x, at, in);
        at = cards(x, at, in, CARD_H);
        never(x, at, in, 96);
        at += 96 + 6;
        g.fill(x, at, x + in, at + 140, PANEL);
        tips(x + 9, at + 2, in - 18, 134);
        at += 140;
        ink.clip(-10000, 10000);
        g.disableScissor();
        most = Math.max(0, at - from - h);
        if (most > 0) bar(x + w - 3, y, h, h, at - from, scroll, most);
    }

    private void bar(int x, int top, int h, int see, int all, int at, int most) {
        int size = Math.max(12, h * see / Math.max(1, all));
        ink.g.fill(x, top, x + 3, top + h, 0xFF071220);
        ink.g.fill(x, top + (h - size) * at / Math.max(1, most), x + 3, top + (h - size) * at / Math.max(1, most) + size, 0xFF34506C);
    }

    /// Auto Tip itself, and its line in chat; returns where they end.
    private int switches(int x, int y, int w, int rowH) {
        var c = Configs.autotipConfig;
        Object[][] all = {{"Auto Tip", "All of it, on or off", c.enabled, "tip"}, {"Tell me in chat", "A line for each tip", c.announceTips, "tellchat"}};
        for (int i = 0; i < 2; i++) {
            ValidatedBoolean v = (ValidatedBoolean) all[i][2];
            int ry = y + i * rowH;
            boolean o = ink.hot(x, ry, w, rowH - 1, null, () -> flip(v));
            if (o) ink.g.fill(x - 4, ry + 1, x + w + 4, ry + rowH, 0xFF152A42);
            boolean two = rowH >= 30;
            ink.text((String) all[i][0], x, two ? ry + 7 : ry + 9, TITLE);
            if (two) ink.text(ink.fit((String) all[i][1], w - 34), x, ry + 18, DIM);
            ToggleSwitch.draw(ink.g, x + w - 28, ry + (rowH - 14) / 2 + 1, 28, 14, v.get(), "tips:" + all[i][3]);
            ink.g.fill(x, ry + rowH, x + w, ry + rowH + 1, LINE);
        }
        return y + 2 * rowH + 1;
    }

    /// This session, all of it, and the session's limit; returns where the next thing goes.
    private int tiles(int x, int y, int w) {
        var a = AutotipHandler.instance();
        int cols = Math.max(1, Math.min(3, (w + 6) / 118)), each = (w - (cols - 1) * 6) / cols;
        for (int i = 0; i < 3; i++) {
            int tx = x + i % cols * (each + 6), ty = y + i / cols * (TILE_H + 6);
            // (an odd one out has the row to itself)
            int tw = cols == 2 && i == 2 ? w : each;
            box(ink.g, tx, ty, tw, TILE_H, CARD_EDGE, CARD);
            switch (i) {
                case 0 -> tile(tx, ty, "This session", a.getSessionTotal(), a.getSessionCount(), GREEN);
                case 1 -> {
                    tile(tx, ty, "Lifetime", a.getLifetimeTotal(), a.getLifetimeCount(), 0xFFFFD23F);
                    String s = resetAsked ? "Sure?" : "Reset";
                    int bw = 38, bx = tx + tw - bw - 5;
                    boolean o = ink.hot(bx, ty + 4, bw, 14, resetAsked ? "Click again: the lifetime count starts over from $0" : "Start the lifetime count over", () -> {
                        if (resetAsked) a.resetLifetime();
                        resetAsked = !resetAsked;
                        resetAt = System.currentTimeMillis();
                    });
                    box(ink.g, bx, ty + 4, bw, 14, o || resetAsked ? 0xFFC9555F : 0xFF6B2E36, resetAsked ? 0xFF8E2A32 : o ? 0xFF6B2A34 : 0xFF3A1A22);
                    ink.g.centeredText(font, s, bx + bw / 2, ty + 7, 0xFFFFD6D6);
                }
                default -> {
                    int max = Configs.autotipConfig.sessionLimit.get();
                    boolean full = max > 0 && a.getSessionTotal() >= max;
                    ink.text(full ? "Limit reached" : "Session limit", tx + 8, ty + 7, full ? 0xFFFF8080 : SAY);
                    field(limit, tx + 7, ty + 18, tw - 14, true, null);
                    int bx = tx + 8, bw = tw - 16, by = ty + TILE_H - 9;
                    ink.g.fill(bx, by, bx + bw, by + 4, 0xFF071220);
                    if (max > 0 && a.getSessionTotal() > 0) ink.g.fill(bx, by, bx + Math.max(2, (int) Math.min(bw, bw * a.getSessionTotal() / max)), by + 4, full ? 0xFFE06464 : GREEN);
                    if (ink.over(tx, ty, tw, TILE_H)) ink.hint = max > 0 ? money(a.getSessionTotal()) + " of " + money(max) + " tipped this session" : "The most it tips in one session. Empty: no limit";
                }
            }
        }
        return y + (3 + cols - 1) / cols * (TILE_H + 6);
    }

    private void tile(int x, int y, String label, long total, int count, int colour) {
        ink.text(label, x + 8, y + 7, SAY);
        ink.g.text(font, StudioScreen.bold(money(total)), x + 8, y + 20, colour, false);
        ink.text(String.format(Locale.ROOT, "%,d", count) + (count == 1 ? " tip" : " tips"), x + 8, y + 33, DIM);
    }

    /// A card for each kind of tip; returns where the next thing goes.
    private int cards(int x, int y, int w, int high) {
        List<Kind> ks = kinds();
        boolean on = Configs.autotipConfig.enabled.get();
        int cols = Math.max(1, Math.min(3, (w + 6) / 118)), each = (w - (cols - 1) * 6) / cols;
        for (int i = 0; i < ks.size(); i++) {
            Kind k = ks.get(i);
            int cx = x + i % cols * (each + 6), cy = y + i / cols * (high + 6), head = high - FIELD - 7;
            boolean lit = k.on().get() && on;
            // (a click on the card flips it; one in its box doesn't)
            boolean o = ink.hot(cx, cy, each, head, k.on().get() ? "Stop tipping for a " + lower(k.name()) : "Tip for a " + lower(k.name()), () -> flip(k.on()));
            int edge = k.rarity() == null ? SEC : 0xFF000000 | FoeLocations.rarityColor(k.rarity());
            box(ink.g, cx, cy, each, high, o ? edge : CARD_EDGE, o ? 0xFF1B3450 : CARD);
            ink.g.fill(cx + 1, cy, cx + each - 1, cy + 2, lit ? edge : 0xFF34506C);
            int ps = 24, py = cy + 2 + (head - ps) / 2 + 1;
            if (k.rarity() == null) FoeMainScreen.picture(ink.g, "winners", cx + 6, py, ps);
            else chummer(cx + 6, py, ps);
            int tx = cx + 6 + ps + 6, ty = cy + 2 + (head - 18) / 2 + 1;
            String badge = FishRarity.badgeOf(k.rarity());
            if (badge != null) {
                ink.g.text(font, badge, tx, ty, lit ? 0xFFFFFFFF : 0xFF8A8A8A, false);
                ink.text("chummer", tx, ty + 11, lit ? TEXT : DIM);
            } else {
                ink.text("Reaction", tx, ty, lit ? TITLE : DIM);
                ink.text("win", tx, ty + 11, lit ? TEXT : DIM);
            }
            ToggleSwitch.draw(ink.g, cx + each - 31, cy + 2 + (head - 12) / 2 + (badge != null ? 6 : 1), 24, 12, k.on().get(), "tips:" + k.name());
            field(amounts.get(i), cx + 6, cy + high - FIELD - 6, each - 12, true, "each");
            amounts.get(i).setTextColor(lit ? TITLE : DIM);
            if (ink.over(cx + 6, cy + high - FIELD - 6, each - 12, FIELD)) ink.hint = "How much for each. The server's least is $100";
        }
        return y + (ks.size() + cols - 1) / cols * (high + 6);
    }

    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }

    /// The chummer's picture (the server's own once you've had one).
    private void chummer(int x, int y, int room) {
        double gui = MenuScale.gui();
        float k = (float) (Math.max(1, Math.floor(room * gui / 16 + 0.001)) / gui), off = (room - 16 * k) / 2;
        GuiGraphicsExtractor g = ink.g;
        g.pose().pushMatrix();
        g.pose().translate(x + off, y + off);
        g.pose().scale(k, k);
        try {
            net.minecraft.world.item.ItemStack pic = dannypx.foe.handler.store.ItemPrices.chummerPicture();
            var seen = dannypx.foe.handler.fetch.ChummerHandler.instance();
            if (!pic.isEmpty()) g.item(pic, 0, 0);
            else if (seen.seenModel()) g.item(seen.lastIcon(), 0, 0);
            else g.blit(RenderPipelines.GUI_TEXTURED, dannypx.foe.screens.element.hud.ChummerPanelElement.BUCKET, 0, 0, 0f, 0f, 16, 16, 16, 16);
        } catch (RuntimeException ignored) {
            // (no picture then)
        }
        g.pose().popMatrix();
    }

    /// Who's never tipped: a name box, who to add, and each one with a cross to take them off.
    private void never(int x, int y, int w, int h) {
        GuiGraphicsExtractor g = ink.g;
        List<String> names = names();
        Map<String, PlayerInfo> online = online();
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w, y + 2, 0xFF34506C);
        int left = x + 9, right = x + w - 9, fw = Math.min(150, (right - left) / 2);
        Component title = StudioScreen.bold("Never tip");
        g.text(font, title, left, y + 11, TITLE, false);
        String count = names.isEmpty() ? "" : String.valueOf(names.size());
        ink.text(count, left + font.width(title) + 7, y + 11, SAY);
        ink.btn(right - 42, y + 7, 42, FIELD, "+ Add", false, !name.getValue().isBlank(), !name.getValue().isBlank(), "They needn't be online", () -> add(name.getValue()));
        field(name, right - 42 - 4 - fw, y + 7, fw, false, null);

        // who you might mean, what just happened, or the players you tipped last
        int line = y + 27, from = left;
        List<String> who = suggested(names, online);
        boolean typed = !name.getValue().isBlank();
        if (!typed && saying()) {
            String s = ink.fit(said, right - left - 46);
            ink.text(s, left, line + 3, saidColour);
            if (undoName != null) chip(left + font.width(s) + 7, line, "Undo", null, "Put them back", this::undo, null);
        } else if (who.isEmpty()) {
            if (typed) ink.text(ink.fit("Not online: + Add still adds them", right - left), left, line + 3, DIM);
            else if (!names.isEmpty()) ink.text(ink.fit("Online players come up as you type", right - left), left, line + 3, DIM);
        } else {
            if (!typed) {
                ink.text("Tipped", left, line + 3, DIM);
                from += font.width("Tipped") + 6;
            }
            for (String n : who) {
                int cw = font.width("+ " + n) + 10;
                if (from + cw > right) break;
                chip(from, line, "+ " + n, null, "Never tip " + n, () -> add(n), null);
                from += cw + 4;
            }
        }

        // the list
        int top = y + 45, room = y + h - 5 - top, rows = Math.max(1, room / 17);
        namesAt = new int[]{x, y, w, h};
        if (names.isEmpty()) {
            ink.text(ink.fit("Nobody: Auto Tip tips everyone", right - left), left, top + 4, DIM);
            namesMost = 0;
            return;
        }
        // (each as wide as its name, on as many lines as it takes)
        List<int[]> at = new ArrayList<>();
        int cx = 0, row = 0;
        for (String n : names) {
            int cw = Math.min(right - left - 6, 14 + 5 + font.width(n) + 17);
            if (cx > 0 && cx + cw > right - left - 6) { cx = 0; row++; }
            at.add(new int[]{cx, row, cw});
            cx += cw + 4;
        }
        namesMost = Math.max(0, row + 1 - rows);
        namesScroll = Math.max(0, Math.min(namesScroll, namesMost));
        for (int i = 0; i < names.size(); i++) {
            int[] p = at.get(i);
            int r = p[1] - namesScroll;
            if (r < 0 || r >= rows) continue;
            String n = names.get(i);
            chip(left + p[0], top + r * 17, n, n, "Take " + n + " off the list", () -> remove(n), online.get(n.toLowerCase(Locale.ROOT)));
        }
        if (namesMost > 0) bar(right - 3, top, rows * 17 - 2, rows, row + 1, namesScroll, namesMost);
    }

    /// A few words to click; `face`: a player's, with a cross at its end.
    private void chip(int x, int y, String s, String face, String tip, Runnable run, PlayerInfo on) {
        int w = face == null ? font.width(s) + 10 : Math.min(14 + 5 + font.width(s) + 17, w() - 24);
        boolean o = ink.hot(x, y, w, 15, tip, run);
        box(ink.g, x, y, w, 15, o ? face == null ? SEC : 0xFFC9555F : CARD_EDGE, o ? 0xFF1B3450 : CARD);
        if (face == null) {
            ink.text(s, x + 5, y + 4, o ? 0xFFFFFFFF : TEXT);
            return;
        }
        PlayerFaceExtractor.extractRenderState(ink.g, skin(face, on), x + 3, y + 2, 11, on != null ? 0xFFFFFFFF : 0xFF7A7A7A);
        ink.text(ink.fit(s, w - 36), x + 19, y + 4, on != null ? TITLE : TEXT);
        for (int d = 0; d < 5; d++) {
            int c = o ? 0xFFFF9A9A : 0xFF9A5560;
            ink.g.fill(x + w - 11 + d, y + 5 + d, x + w - 10 + d, y + 6 + d, c);
            ink.g.fill(x + w - 7 - d, y + 5 + d, x + w - 6 - d, y + 6 + d, c);
        }
    }

    private int w() { return w >= 480 && h >= 236 ? w - SIDE_W - PAD : w - 7; }

    /// Your last tips: who, what for, how much and when.
    private void tips(int x, int y, int w, int h) {
        GuiGraphicsExtractor g = ink.g;
        g.text(font, StudioScreen.bold("Recent tips"), x, y + 8, TITLE, false);
        List<AutotipHandler.Tip> log = AutotipHandler.instance().getLog();
        tipsAt = new int[]{x - 9, y, w + 18, h};
        int top = y + 22, high = 25, see = Math.max(1, (h - 22) / high);
        if (log.isEmpty()) {
            boolean on = Configs.autotipConfig.enabled.get();
            ink.centre(on ? "None yet this session" : "Auto Tip is off", x + w / 2, top + Math.max(4, (h - 40) / 2 - 12), DIM);
            tipMost = 0;
            return;
        }
        tipMost = Math.max(0, log.size() - see);
        tipScroll = Math.max(0, Math.min(tipScroll, tipMost));
        int right = x + w - (tipMost > 0 ? 6 : 0);
        Map<String, PlayerInfo> online = online();
        for (int i = 0; i < see && i + tipScroll < log.size(); i++) {
            AutotipHandler.Tip t = log.get(i + tipScroll);
            int ry = top + i * high;
            g.fill(x, ry, right, ry + 1, LINE);
            PlayerInfo on = online.get(t.player().toLowerCase(Locale.ROOT));
            PlayerFaceExtractor.extractRenderState(g, skin(t.player(), on), x, ry + 5, 16, on != null ? 0xFFFFFFFF : 0xFF8A8A8A);
            String much = money(t.amount()), when = ago(t.time());
            ink.right(much, right, ry + 5, GREEN);
            ink.right(when, right, ry + 15, DIM);
            ink.text(ink.fit(t.player(), right - font.width(much) - 5 - (x + 21)), x + 21, ry + 5, TITLE);
            String rarity = rarityOf(t.reason()), badge = FishRarity.badgeOf(rarity);
            if (badge != null) g.text(font, badge, x + 21, ry + 14, 0xFFFFFFFF, false);
            else ink.text(capital(t.reason()), x + 21, ry + 15, SEC);
        }
        if (tipMost > 0) bar(x + w - 3, top, see * high - 2, see, log.size(), tipScroll, tipMost);
    }

    private static String rarityOf(String reason) {
        String r = lower(reason);
        for (String k : new String[]{"common", "rare", "epic", "legendary", "mythical"}) if (r.startsWith(k)) return k;
        return null;
    }

    private static String capital(String s) {
        return s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String money(long v) {
        return String.format(Locale.ROOT, "$%,d", v);
    }

    private static String ago(long at) {
        long s = Math.max(0, (System.currentTimeMillis() - at) / 1000);
        return s < 60 ? s + "s ago" : s < 3600 ? s / 60 + "m ago" : s / 3600 + "h ago";
    }
    //endregion

    //region The mouse and the keys
    @Override
    public Component hint() {
        String s = ink.hint != null ? ink.hint : Configs.autotipConfig.enabled.get() ? "It's saved as you go" : "Auto Tip is off: nothing is tipped";
        return Component.literal(s).withColor(DIM);
    }

    @Override public int footRoom() { return w - 72; }

    @Override
    public boolean click(double x, double y) {
        boolean asked = resetAsked, hit = ink.click(x, y);
        // anything else clicked: no longer asking
        if (asked && resetAsked) resetAsked = false;
        if (hit) unfocus();
        return hit;
    }

    private static boolean in(int[] r, double x, double y) {
        return x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    @Override
    public boolean scrolled(double mx, double my, double dy) {
        int by = -(int) Math.signum(dy);
        // (a list that scrolls takes the wheel until its end, then the page)
        if (in(namesAt, mx, my) && namesMost > 0 && namesScroll + by >= 0 && namesScroll + by <= namesMost) { namesScroll += by; return true; }
        if (in(tipsAt, mx, my) && tipMost > 0 && tipScroll + by >= 0 && tipScroll + by <= tipMost) { tipScroll += by; return true; }
        if (most <= 0) return false;
        scroll = Math.max(0, Math.min(most, scroll + by * 24));
        return true;
    }

    @Override
    public boolean key(KeyEvent e) {
        int key = e.key();
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            // (just what's typed: they needn't be on)
            if (name.isFocused()) add(name.getValue());
            else unfocus();
            return true;
        }
        if (name.isFocused() && key == GLFW.GLFW_KEY_TAB && !name.getValue().isBlank()) {
            List<String> who = suggested(names(), online());
            if (!who.isEmpty()) name.setValue(who.getFirst());
            return true;
        }
        if (name.isFocused() && key == GLFW.GLFW_KEY_ESCAPE && !name.getValue().isEmpty()) {
            name.setValue("");
            return true;
        }
        return false;
    }
    //endregion
}
