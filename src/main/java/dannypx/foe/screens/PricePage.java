package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.store.BaitPriceOverrides;
import dannypx.foe.helper.FishRarity;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.helper.WikiBaits;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import dannypx.foe.compat.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's Bait & Item Prices page (O → Money → Bait & Item Prices, or its key): what a bait or item is worth to
 * you. Each rarity has a price (250 / 500 / 1,000 / 5,000 / 10,000 to start with), and any single bait can have its own
 * (an event making one bait dearer at one place): type it on its card, or leave it empty and it goes by its rarity again.
 * Bait packs, chummers, shards, amulets and cryptid items have no set price: yours to fill in. The groups are down the
 * left (on a page of their own in a narrow window).
 */
public final class PricePage implements MenuPage {
    private static final int SEC = 0xFFF5B82E, SEC_DARK = 0xFF5C3F0C, PANEL = 0xFF101F32, CARD = 0xFF14283F, CARD_EDGE = 0xFF23425F, WELL = 0xFF0A1624,
            SAY = 0xFF8EA6BD, AMBER = 0xFFFFC857, FIELD = 16, WIDE = 480, LIST_W = 142, POOL = 120;

    private final HudInk ink = new HudInk();
    private Font font;
    private int x, y, w, h, footY, footW;
    private EditBox find;
    private final List<EditBox> rarityBoxes = new ArrayList<>(), priceBoxes = new ArrayList<>();
    /// The bait each price box is for now (null: not used). A box only writes for the one it's showing.
    private final String[] boxFor = new String[POOL];
    private boolean filling = false;
    /// The price box that had the cursor last frame: a new one has all it holds picked, ready to be typed over.
    private EditBox was;

    private static Group group = Group.ALL;
    private boolean groupsOpen = false;
    private int scroll = 0, most = 0, groupScroll = 0, groupMost = 0;
    /// Every bait, the ones shown, and how many in each group: worked out when something changed.
    private List<WikiBaits.Bait> all = List.of(), shown = List.of();
    private final Map<Group, Integer> counts = new EnumMap<>(Group.class);
    private final Map<Group, ItemStack> icons = new EnumMap<>(Group.class);
    private boolean stale = true;
    /// How wide the price boxes are now (the longest price shown fits whole), and each row of cards' height at that.
    private int priceW = 64, tallFor = -1;
    private int[] tall = {};

    @Override public String title() { return "Bait & Item Prices"; }

    @Override public String blurb() { return "What your baits and items are worth, each."; }

    @Override
    public void opened() {
        groupsOpen = false;
        scroll = groupScroll = 0;
        if (find != null) find.setValue("");
        all = everything();
        stale = true;
        icons.clear();
        for (Group g : Group.values()) if (g != Group.MINE && !rarityGroup(g))
            for (WikiBaits.Bait b : filter(all, g, "", n -> false)) {
                ItemStack st = stackFor(b);
                if (!st.isEmpty()) { icons.put(g, st); break; }
            }
    }

    private static boolean rarityGroup(Group g) { return g.ordinal() >= Group.COMMON.ordinal() && g.ordinal() <= Group.MYTHICAL.ordinal(); }

    /// The groups whose baits go by their rarity's price.
    private static boolean byRarity(Group g) { return g.ordinal() <= Group.LURES.ordinal(); }

    private boolean wide() { return w >= WIDE; }
    private int rx() { return wide() ? x + LIST_W + PAD : x; }
    private int rw() { return wide() ? w - LIST_W - PAD : w; }
    private boolean searching() { return !find.getValue().isBlank(); }

    private void work() {
        if (!stale) return;
        // (a price emptied while you retype it in Your prices keeps its card till you're done)
        if (group == Group.MINE && !searching()) for (EditBox b : priceBoxes) if (b.isFocused()) return;
        stale = false;
        tallFor = -1;
        java.util.function.Predicate<String> yours = n -> BaitPriceOverrides.get(n) != null;
        counts.clear();
        for (Group g : Group.values()) counts.put(g, filter(all, g, "", yours).size());
        if (!searching()) { shown = filter(all, group, "", yours); return; }
        List<WikiBaits.Bait> out = new ArrayList<>();
        for (Group g : new Group[]{Group.ALL, Group.PACKS, Group.CHUMMERS, Group.SHARDS, Group.VARIANT, Group.AMULETS, Group.CRYPTID}) out.addAll(filter(all, g, find.getValue(), yours));
        shown = out;
    }

    //region Its text boxes
    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x; this.y = y; this.w = w; this.h = h; this.footY = footY;
        List<EditBox> out = new ArrayList<>();
        find = field("Search", find, 40, false, t -> { scroll = 0; stale = true; });
        out.add(find);
        rarityBoxes.clear();
        for (Rarity r : rarities()) {
            EditBox b = field(r.name(), null, 9, true, t -> {
                if (filling || t.isEmpty()) return;
                try {
                    int v = Integer.parseInt(t);
                    if (v == r.price().get()) return;
                    r.price().accept(v);
                    Configs.mainConfig.save();
                } catch (NumberFormatException ignored) {
                    // (too long a number: as it was)
                }
            });
            rarityBoxes.add(b);
            out.add(b);
        }
        priceBoxes.clear();
        for (int i = 0; i < POOL; i++) {
            int n = i;
            boxFor[i] = null;
            EditBox b = field("Price", null, 9, true, t -> {
                if (filling || boxFor[n] == null) return;
                try {
                    boolean had = BaitPriceOverrides.get(boxFor[n]) != null;
                    BaitPriceOverrides.set(boxFor[n], t.isEmpty() ? null : Long.parseLong(t));
                    if (had != (BaitPriceOverrides.get(boxFor[n]) != null)) stale = true;
                } catch (NumberFormatException ignored) {
                    // (too long a number: as it was)
                }
            });
            b.setTextColor(AMBER);
            priceBoxes.add(b);
            out.add(b);
        }
        for (EditBox b : out) b.visible = false;     // (until it's drawn where it goes)
        return out;
    }

    private EditBox field(String label, EditBox was, int longest, boolean digits, Consumer<String> typed) {
        EditBox b = new EditBox(font, 0, 0, 60, 10, Component.literal(label));
        b.setBordered(false);
        b.setMaxLength(longest);
        if (digits) dannypx.foe.compat.Edit.filter(b, t -> t.matches("\\d*"));
        b.setTextColor(TITLE);
        if (was != null) {
            b.setValue(was.getValue());
            b.setFocused(was.isFocused());
        }
        b.setResponder(typed);
        return b;
    }

    private void lay(EditBox b, int x, int y, int w, int before, int edge) {
        b.visible = true;
        b.setX(x + before);
        b.setY(y + 4);
        b.setWidth(w - before - 3);
        box(ink.g, x, y, w, FIELD, b.isFocused() ? SEC : edge, WELL);
    }

    private void fill(EditBox b, String value) {
        if (b.getValue().equals(value)) return;
        filling = true;
        b.setValue(value);
        b.moveCursorToStart(false);     // (a long one seen from its start)
        filling = false;
    }

    private void unfocus() {
        find.setFocused(false);
        for (EditBox b : rarityBoxes) b.setFocused(false);
        for (EditBox b : priceBoxes) b.setFocused(false);
    }
    //endregion

    //region Drawing
    @Override
    public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        work();
        find.visible = false;
        for (EditBox b : rarityBoxes) b.visible = false;
        for (EditBox b : priceBoxes) b.visible = false;
        if (wide()) {
            g.fill(x, y, x + LIST_W, y + h, PANEL);
            g.fill(x, y, x + LIST_W, y + 2, SEC);
            groups(x, y + 4, LIST_W, h - 6, 1);
        }
        int rx = rx(), rw = rw();
        g.fill(rx, y, rx + rw, y + h, PANEL);
        g.fill(rx, y, rx + rw, y + 2, SEC);
        if (groupsOpen && !wide()) {
            ink.g.text(font, StudioScreen.bold("Groups"), rx + 9, y + 11, TITLE, false);
            ink.btn(rx + rw - 9 - 42, y + 7, 42, FIELD, "Back", false, false, true, null, () -> groupsOpen = false);
            groups(rx + 5, y + 28, rw - 10, h - 32, Math.max(1, rw / 150));
        } else prices(rx + 9, rw - 18);
        for (EditBox b : priceBoxes) if (!b.visible) b.setFocused(false);
        for (EditBox b : rarityBoxes) if (!b.visible) b.setFocused(false);
        if (!find.visible) find.setFocused(false);
        EditBox now = null;
        for (EditBox b : rarityBoxes) if (b.isFocused()) now = b;
        for (EditBox b : priceBoxes) if (b.isFocused()) now = b;
        if (now != null && now != was) {
            now.moveCursorToEnd(false);
            now.setHighlightPos(0);
        }
        was = now;
        foot();
    }

    /// The groups, under their headings (BAITS, ITEMS, YOURS), over `cols` columns.
    private void groups(int x, int y, int w, int h, int cols) {
        GuiGraphicsExtractor g = ink.g;
        Group[] gs = Group.values();
        int heads = cols == 1 ? 3 : 0, row = Math.max(13, Math.min(15, (h - heads * 11) / gs.length)), rows = (gs.length + cols - 1) / cols;
        int need = rows * row + heads * 11, each = w / cols;
        groupMost = Math.max(0, (need - h + row - 1) / row);
        groupScroll = Math.max(0, Math.min(groupScroll, groupMost));
        int gy = y - groupScroll * row;
        for (int i = 0; i < gs.length; i++) {
            Group gr = gs[i];
            int gx = x;
            if (cols > 1) {
                gx = x + i / rows * each;
                gy = y + (i % rows - groupScroll) * row;
            } else if (gr.heading != null) {
                if (gy >= y && gy + 11 <= y + h) ink.text(capital(gr.heading), x + 7, gy + 3, SAY);
                gy += 11;
            }
            if (gy >= y && gy + row <= y + h) groupRow(gr, gx, gy, each, row);
            gy += row;
        }
        if (groupMost > 0) bar(x + w - 3, y, h, h, need, groupScroll, groupMost);
    }

    private void groupRow(Group gr, int x, int y, int w, int row) {
        GuiGraphicsExtractor g = ink.g;
        boolean on = gr == group && !searching() && !groupsOpen;
        boolean o = ink.hot(x, y, w, row, null, () -> {
            group = gr;
            groupsOpen = false;
            scroll = 0;
            find.setValue("");
            unfocus();
            stale = true;
        });
        if (on) {
            g.fill(x, y, x + w, y + row, SEC_DARK);
            g.fill(x, y, x + 2, y + row, SEC);
        } else if (o) g.fill(x, y, x + w, y + row, 0xFF152A42);
        int ty = y + (row - 8) / 2 + 1, tx = x + 26;
        String badge = rarityGroup(gr) ? FishRarity.badgeOf(gr.label) : null;
        ItemStack icon = icons.get(gr);
        if (icon != null) item(icon, x + 6, y + (row - 16) / 2, 16);
        if (gr == Group.MINE) g.text(font, StudioScreen.bold("$"), x + 11, ty, AMBER, false);
        if (badge != null) g.text(font, badge, tx, ty - 1, 0xFFFFFFFF, false);
        else ink.text(gr.label, tx, ty, on || o ? 0xFFFFFFFF : TEXT);
        ink.right(String.valueOf(counts.getOrDefault(gr, 0)), x + w - 7, ty, on ? SEC : DIM);
    }

    private static String capital(String s) {
        return s.isEmpty() ? "" : s.substring(0, 1) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    private void bar(int x, int top, int h, int see, int all, int at, int most) {
        int size = Math.max(12, h * see / Math.max(1, all));
        ink.g.fill(x, top, x + 3, top + h, 0xFF071220);
        ink.g.fill(x, top + (h - size) * at / Math.max(1, most), x + 3, top + (h - size) * at / Math.max(1, most) + size, 0xFF34506C);
    }

    private void prices(int x, int w) {
        GuiGraphicsExtractor g = ink.g;
        int hy = y + 8, top = y + 31, bottom = y + h - 7;
        // the heading, and the search over everything
        int tx = x;
        if (!wide()) {
            ink.btn(x, hy, 46, FIELD, "Groups", false, false, true, "Every kind of bait and item", () -> { groupsOpen = true; groupScroll = 0; unfocus(); });
            tx += 53;
        }
        String name = searching() ? "Results" : group == Group.ALL ? "All baits" : group.label;
        String badge = !searching() && rarityGroup(group) ? FishRarity.badgeOf(group.label) : null;
        int sw = Math.min(150, w / 2);
        if (badge != null) {
            g.text(font, badge, tx, hy + 3, 0xFFFFFFFF, false);
            tx += font.width(badge) + 5;
            g.text(font, StudioScreen.bold("baits"), tx, hy + 4, TITLE, false);
            tx += font.width(StudioScreen.bold("baits")) + 6;
        } else {
            Component t = StudioScreen.bold(name);
            if (tx + font.width(t) < x + w - sw - 8) g.text(font, t, tx, hy + 4, TITLE, false);
            else ink.text(ink.fit(name, x + w - sw - 8 - tx), tx, hy + 4, TITLE);
            tx += font.width(t) + 6;
        }
        String n = String.valueOf(shown.size());
        if (tx + font.width(n) < x + w - sw - 6) ink.text(n, tx, hy + 4, SAY);
        lay(find, x + w - sw, hy, sw, 17, 0xFF2D4C6A);
        int total = 0;
        for (Group gr : new Group[]{Group.ALL, Group.PACKS, Group.CHUMMERS, Group.SHARDS, Group.VARIANT, Group.AMULETS, Group.CRYPTID}) total += counts.getOrDefault(gr, 0);
        String hint = "Search " + total + " items";
        find.setHint(Component.literal(font.width(hint) <= sw - 22 ? hint : "Search").withColor(SAY));
        lens(g, x + w - sw + 6, hy + 4, DIM);

        // each rarity's price, for the baits without their own
        if (byRarity(group) && !searching()) top = defaults(x, top, w) + 6;

        // the baits
        if (shown.isEmpty()) {
            ink.centre(searching() ? "Nothing has that name" : group == Group.MINE ? "No prices of your own yet" : "Nothing here yet", x + w / 2, top + 20, TEXT);
            if (!searching() && group == Group.MINE) ink.centre("Type one on any bait or item", x + w / 2, top + 33, DIM);
            most = 0;
            return;
        }
        int cols = Math.max(1, (w + 1) / 180), rows = (shown.size() + cols - 1) / cols, gap = 3, room = bottom - top;
        int digits = 5;
        for (WikiBaits.Bait b : shown) {
            Long own = BaitPriceOverrides.get(b.name());
            Long start = own == null ? BaitPriceOverrides.start(b.name()) : null;
            if (own != null) digits = Math.max(digits, String.valueOf(own).length());
            // what it starts at is shown with its commas: "1,500,000"
            if (start != null) digits = Math.max(digits, String.format(Locale.ROOT, "%,d", start).length() - 1);
        }
        priceW = 14 + digits * 6 + 20;
        int with = (w - 7 - (cols - 1) * 5) / cols;
        if (tallFor != with * 1000 + priceW) {
            tallFor = with * 1000 + priceW;
            tall = new int[rows];
            for (int i = 0; i < shown.size(); i++) tall[i / cols] = Math.max(tall[i / cols], Math.max(24, tall(shown.get(i), with)));
        }
        // the last place to scroll to: from there on the rest fits
        most = rows;
        for (int left = room + gap; most > 0 && left >= tall[most - 1] + gap; most--) left -= tall[most - 1] + gap;
        most = Math.min(most, rows - 1);
        scroll = Math.max(0, Math.min(scroll, most));
        int see = 0, used = 0;
        while (scroll + see < rows && (see == 0 || used + tall[scroll + see] <= room)) used += tall[scroll + see++] + gap;
        int each = (w - (most > 0 ? 7 : 0) - (cols - 1) * 5) / cols;
        int first = scroll * cols;
        // the boxes follow their baits: one being typed in stays with its own
        for (int k = 0, cy = top; k < see * cols && k < POOL; k++) {
            int i = first + k;
            String is = i < shown.size() ? shown.get(i).name() : null;
            EditBox b = priceBoxes.get(k);
            if (!java.util.Objects.equals(boxFor[k], is)) {
                b.setFocused(false);
                boxFor[k] = is;
                fill(b, "");
            }
            if (is != null) card(shown.get(i), b, x + k % cols * (each + 5), cy, each, tall[scroll + k / cols]);
            if (k % cols == cols - 1) cy += tall[scroll + k / cols] + gap;
        }
        if (most > 0) bar(x + w - 3, top, room, see, rows, scroll, most);
    }

    /// The five rarities' prices side by side (over two rows where that's too narrow); returns where they end.
    private int defaults(int x, int y, int w) {
        List<Rarity> rs = rarities();
        boolean words = w >= 380;
        int from = words ? 58 : 0, per = w - from >= 5 * 60 ? 5 : 3, each = (w - from - (per - 1) * 5) / per;
        if (words) {
            ink.text("Price by", x, y + 5, TEXT);
            ink.text("rarity", x, y + 16, TEXT);
        }
        if (per < 5) {
            // (a small window: one row, each with its rarity's colour beside it)
            each = (w - 4 * 4) / 5;
            for (int i = 0; i < rs.size(); i++) {
                Rarity r = rs.get(i);
                int cx = x + i * (each + 4);
                EditBox b = rarityBoxes.get(i);
                lay(b, cx, y, each, 14, 0xFF2D4C6A);
                ink.g.fill(cx, y, cx + 3, y + FIELD, 0xFF000000 | (r.name().equals("Common") ? 0xE8EEF5 : r.color()));
                ink.text("$", cx + 7, y + 4, SAY);
                if (!b.isFocused()) fill(b, String.valueOf(r.price().get()));
                if (ink.over(cx, y, each, FIELD)) ink.hint = r.name() + " baits without their own";
            }
            return y + FIELD;
        }
        for (int i = 0; i < rs.size(); i++) {
            Rarity r = rs.get(i);
            int cx = x + from + i % per * (each + 5), cy = y + i / per * 30;
            ink.g.text(font, FishRarity.badgeOf(r.name()), cx, cy, 0xFFFFFFFF, false);
            EditBox b = rarityBoxes.get(i);
            lay(b, cx, cy + 10, each, 14, 0xFF2D4C6A);
            ink.text("$", cx + 6, cy + 14, SAY);
            if (!b.isFocused()) fill(b, String.valueOf(r.price().get()));
            if (ink.over(cx, cy, each, 26)) ink.hint = "For " + r.name() + " baits without their own";
        }
        return y + (rs.size() + per - 1) / per * 30 - 4;
    }

    private static String cardName(WikiBaits.Bait b) {
        // (a pack's or chummer's rarity is its badge)
        if (packOf(b) == null && !isChummer(b)) return b.name();
        String n = b.name().replace(" " + b.rarity() + " ", " ");
        return n.startsWith(b.rarity() + " ") ? n.substring(b.rarity().length() + 1) : n;
    }

    private static boolean badged(WikiBaits.Bait b) { return (packOf(b) != null || isChummer(b)) && FishRarity.badgeOf(b.rarity()) != null; }

    private int tall(WikiBaits.Bait b, int each) {
        return font.split(Component.literal(cardName(b)), each - 27 - priceW - 9).size() * 10 + (badged(b) ? 10 : 0) + 4;
    }

    private void card(WikiBaits.Bait b, EditBox price, int x, int y, int w, int h) {
        GuiGraphicsExtractor g = ink.g;
        Long own = BaitPriceOverrides.get(b.name());
        Rarity r = rarityOf(b);
        boolean o = ink.over(x, y, w, h);
        box(g, x, y, w, h, o ? 0xFF3E6C94 : CARD_EDGE, o ? 0xFF1B3450 : CARD);
        picture(b, x + 5, y + (h - 16) / 2);
        List<FormattedCharSequence> lines = font.split(Component.literal(cardName(b)), w - 27 - priceW - 9);
        String badge = badged(b) ? FishRarity.badgeOf(b.rarity()) : null;
        int ty = y + (h - lines.size() * 10 - (badge != null ? 10 : 0)) / 2 + 1, colour = badge != null ? TITLE : 0xFF000000 | nameColor(b, r);
        for (FormattedCharSequence l : lines) { g.text(font, l, x + 27, ty, colour, false); ty += 10; }
        if (badge != null) g.text(font, badge, x + 27, ty, 0xFFFFFFFF, false);
        int px = x + w - priceW - 5, py = y + (h - FIELD) / 2, cross = own != null ? 13 : 0;
        lay(price, px, py, priceW, 14, own != null ? 0xFF8A6A22 : 0xFF2D4C6A);
        price.setWidth(priceW - 14 - 3 - cross);
        ink.text("$", px + 6, py + 4, own != null ? AMBER : SAY);
        price.setHint(Component.literal(hintFor(b, r)).withColor(0x6F8599));
        if (!price.isFocused()) fill(price, own == null ? "" : String.valueOf(own));
        boolean set = packOf(b) == null && !isChummer(b) && itemOf(b) == null && eventOf(b) == null;
        boolean begins = set && BaitPriceOverrides.start(b.name()) != null;
        if (own != null) {
            // back to what it was
            int cx = px + priceW - 13;
            boolean c = ink.hot(cx, py, 13, FIELD, begins ? "Back to its starting price" : set ? "Back to its rarity's price" : "Clear your price", () -> {
                BaitPriceOverrides.set(b.name(), null);
                fill(price, "");
                stale = true;
            });
            for (int d = 0; d < 5; d++) {
                int cc = c ? 0xFFFF9A9A : 0xFF9A7A4A;
                g.fill(cx + 3 + d, py + 6 + d, cx + 4 + d, py + 7 + d, cc);
                g.fill(cx + 7 - d, py + 6 + d, cx + 8 - d, py + 7 + d, cc);
            }
        }
        if (o && ink.hint == null) ink.hint = own != null ? "Your own price" : begins ? "Its starting price: type yours to change it" : set ? "Empty: its rarity's price" : "No set price: type yours";
    }

    private void picture(WikiBaits.Bait b, int x, int y) {
        ItemStack s = stackFor(b);
        if (!s.isEmpty()) item(s, x, y, 16);
        else if (isChummer(b)) ink.g.blit(RenderPipelines.GUI_TEXTURED, dannypx.foe.screens.element.hud.ChummerPanelElement.BUCKET, x, y, 0f, 0f, 16, 16, 16, 16);
        else if (itemOf(b) != null) ink.centre("?", x + 8, y + 4, DIM);
    }

    private void item(ItemStack s, int x, int y, int room) {
        try {
            ink.g.item(s, x, y);
        } catch (RuntimeException ignored) {
            // (a picture the pack hasn't)
        }
    }

    /// Along the menu's foot: the two switches and the reset, left of Done, where they fit.
    private void foot() {
        int r = x + w - 64 - 6, left = x;
        // (a small window has the switches with the groups, in place of the reset)
        boolean small = !wide(), switches = !small || groupsOpen;
        String reset = "Reset all";
        int bw = font.width(reset) + 16, bx = r - bw;
        if (!small || !groupsOpen) {
            boolean o = ink.hot(bx, footY, bw, FOOT, "Every price back to how FOE+ starts", () -> ConfirmReset.restore(Minecraft.getInstance().gui.screen(),
                    "every price here (the rarities, each bait, and your bait pack, chummer, shard, amulet and cryptid item prices)", () -> {
                        for (Rarity rr : rarities()) rr.price().accept(rr.start());
                        Configs.mainConfig.save();
                        BaitPriceOverrides.clear();
                        unfocus();
                        stale = true;
                    }));
            box(ink.g, bx, footY, bw, FOOT, o ? 0xFFC9555F : 0xFF8E3A42, o ? 0xFF6B2A34 : 0xFF51212A);
            ink.g.centeredText(font, reset, bx + bw / 2, footY + 7, 0xFFFFD6D6);
            r = bx - 12;
        }
        Object[][] all = {{"Value in tooltips", Configs.mainConfig.baitTooltipValue, "Hover a bait or item to see its worth"}, {"Total in chat", Configs.mainConfig.baitboxValueChat, "Adds up each bait pack you open"}};
        for (Object[] a : all) {
            ValidatedBoolean v = (ValidatedBoolean) a[1];
            int tw = font.width((String) a[0]), sx = r - 24 - 6 - tw;
            if (!switches || sx < left + (small ? 0 : 90)) break;
            boolean hot = ink.hot(sx - 3, footY, tw + 36, FOOT, (String) a[2], () -> { v.accept(!v.get()); Configs.mainConfig.save(); });
            ink.text((String) a[0], sx, footY + 6, hot ? 0xFFFFFFFF : TEXT);
            ToggleSwitch.draw(ink.g, r - 24, footY + 4, 24, 12, v.get(), "prices:" + a[0]);
            r = sx - 14;
        }
        footW = r - left;
    }

    @Override
    public Component hint() {
        String s = ink.hint != null ? ink.hint : "Type a price on any card";
        return Component.literal(footW < 60 ? "" : ink.fit(s, footW)).withColor(DIM);
    }

    @Override public int footRoom() { return footW; }
    //endregion

    //region The mouse and the keys
    @Override
    public boolean click(double x, double y) {
        if (find.visible && find.isMouseOver(x, y)) return false;
        for (EditBox b : rarityBoxes) if (b.visible && b.isMouseOver(x, y)) return false;
        for (EditBox b : priceBoxes) if (b.visible && b.isMouseOver(x, y)) return false;
        // (an empty spot too: done typing)
        unfocus();
        return ink.click(x, y) || x >= this.x && x < this.x + w && y >= this.y && y < this.y + h;
    }

    @Override
    public boolean scrolled(double mx, double my, double dy) {
        int by = -(int) Math.signum(dy);
        if (my < y || my >= y + h || mx < x || mx >= x + w) return false;
        if (wide() && mx < x + LIST_W || groupsOpen && !wide()) groupScroll += by;
        else scroll += by;       // (kept within them as they're drawn)
        return true;
    }

    @Override
    public boolean key(KeyEvent e) {
        int key = e.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (searching()) { find.setValue(""); find.setFocused(false); return true; }
            if (groupsOpen) { groupsOpen = false; return true; }
            return false;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            unfocus();
            return true;
        }
        return false;
    }
    //endregion

    //region What there is a price for
    record Rarity(String name, String letter, int color, ValidatedInt price, int start) {}

    private static List<Rarity> rarities() {
        var c = Configs.mainConfig;
        return List.of(new Rarity("Common", "C", dannypx.foe.helper.FoeLocations.rarityColor("common"), c.baitPriceCommon, 250), new Rarity("Rare", "R", dannypx.foe.helper.FoeLocations.rarityColor("rare"), c.baitPriceRare, 500),
                new Rarity("Epic", "E", dannypx.foe.helper.FoeLocations.rarityColor("epic"), c.baitPriceEpic, 1000), new Rarity("Legendary", "L", dannypx.foe.helper.FoeLocations.rarityColor("legendary"), c.baitPriceLegendary, 5000),
                new Rarity("Mythical", "M", dannypx.foe.helper.FoeLocations.rarityColor("mythical"), c.baitPriceMythical, 10000));
    }

    /// The groups down the left, under their headings (BAITS, ITEMS, YOURS).
    enum Group {
        ALL("All baits", "BAITS"), COMMON("Common", null), RARE("Rare", null), EPIC("Epic", null), LEGENDARY("Legendary", null),
        MYTHICAL("Mythical", null), LURES("Lures", null), EVENT("Event", null), PACKS("Bait packs", null), CHUMMERS("Chummers", null),
        SHARDS("Shards", "ITEMS"), VARIANT("Variant shards", null), AMULETS("Amulets", null), CRYPTID("Cryptid items", null),
        MINE("Your prices", "YOURS");
        final String label;
        /// The heading above it, or null.
        final String heading;
        Group(String label, String heading) { this.label = label; this.heading = heading; }
    }

    /// A bait pack: its name, its rarity, and its picture (the server's own: a baked potato with this model number).
    record Pack(String name, String rarity, int model) {}

    /// Standard packs come Common to Epic; Advanced and the location packs Common to Mythical.
    static final List<Pack> PACKS = packs();

    private static List<Pack> packs() {
        List<Pack> out = new ArrayList<>();
        String[] all = {"Common", "Rare", "Epic", "Legendary", "Mythical"};
        for (int i = 0; i < 3; i++) out.add(new Pack("Standard " + all[i] + " Pack", all[i], 1));
        for (String r : all) out.add(new Pack("Advanced " + r + " Pack", r, 2));
        String[] places = {"Cypress Lake", "Kenai River", "Lake Biwa", "Murray River", "Everglades", "Key West", "Toledo Bend",
                "Great Lakes", "Danube River", "Amazon River", "Mediterranean Sea", "Cape Cod", "Hawaii", "Cairns", "Oil Rig",
                "Lofoten Islands", "Nile River"};
        for (int p = 0; p < places.length; p++)
            for (String r : all) out.add(new Pack(places[p] + " " + r + " Pack", r, 3 + p));
        return List.copyOf(out);
    }

    /// The chummers, one per rarity: like packs, no set price, yours to fill in (shown when you hover a chummer).
    static final List<String> CHUMMER_RARITIES = List.of("Common", "Rare", "Epic", "Legendary", "Mythical");

    /// Event baits: the server's own lures for an event (its picture: cooked cod with this model number). No set price:
    /// yours to fill in, like packs.
    record EventBait(String name, int model) {}
    static final List<EventBait> EVENT_BAITS = List.of(new EventBait("Peppermint Roostertail", 125));

    static EventBait eventOf(WikiBaits.Bait b) {
        if (!b.texture().equals("event")) return null;
        for (EventBait e : EVENT_BAITS) if (e.name().equals(b.name())) return e;
        return null;
    }

    private static ItemStack eventPicture(EventBait e) {
        ItemStack s = new ItemStack(net.minecraft.world.item.Items.COOKED_COD);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                new net.minecraft.world.item.component.CustomModelData(List.of((float) e.model()), List.of(), List.of(), List.of()));
        return s;
    }

    static boolean isChummer(WikiBaits.Bait b) {
        return b.texture().equals("chummer");
    }

    static Pack packOf(WikiBaits.Bait b) {
        if (!b.texture().equals("pack")) return null;
        for (Pack p : PACKS) if (p.name().equals(b.name())) return p;
        return null;
    }

    /// A bait package's picture by the name it's given under ("Standard Bait Package", "Advanced Bait Package",
    /// "Kenai River Bait Package"), or null when it isn't one.
    public static ItemStack packageNamed(String name) {
        if (name == null) return null;
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (!n.contains("package") && !n.endsWith(" pack")) return null;
        for (Pack p : PACKS) {
            if (p.model() < 3) continue;
            String place = p.name().substring(0, p.name().length() - p.rarity().length() - " Pack".length() - 1).toLowerCase(java.util.Locale.ROOT);
            if (n.contains(place)) return packPicture(p);
        }
        if (n.contains("advanced")) return packPicture(new Pack("", "", 2));
        if (n.contains("standard") || n.contains("bait")) return packPicture(new Pack("", "", 1));
        return null;
    }

    /// A pack's picture: the server pack draws it from the model number (a plain baked potato without the pack).
    private static ItemStack packPicture(Pack p) {
        ItemStack s = new ItemStack(net.minecraft.world.item.Items.BAKED_POTATO);
        s.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                new net.minecraft.world.item.component.CustomModelData(List.of((float) p.model()), List.of(), List.of(), List.of()));
        return s;
    }

    /// A shard, an amulet or a cryptid item (no set price, like packs: yours to fill in).
    static dannypx.foe.handler.store.ItemPrices.Item itemOf(WikiBaits.Bait b) {
        return b.texture().equals("item") ? dannypx.foe.handler.store.ItemPrices.of(b.name()) : null;
    }

    private static List<WikiBaits.Bait> items(dannypx.foe.handler.store.ItemPrices.Kind kind) {
        List<WikiBaits.Bait> out = new ArrayList<>();
        for (var i : dannypx.foe.handler.store.ItemPrices.ALL) if (kind == null || i.kind() == kind) out.add(new WikiBaits.Bait(i.name(), "", "item"));
        return out;
    }

    static boolean isLure(WikiBaits.Bait b) {
        return b.texture().startsWith("lure_");
    }

    /// Package-private for tests: the baits in a group whose name has every word of the search in it.
    static List<WikiBaits.Bait> filter(List<WikiBaits.Bait> all, Group group, String search, java.util.function.Predicate<String> yours) {
        String[] words = search == null ? new String[0] : search.toLowerCase(Locale.ROOT).trim().split("\\s+");
        List<WikiBaits.Bait> out = new ArrayList<>();
        if (group == Group.PACKS) {
            all = new ArrayList<>();
            for (Pack p : PACKS) all.add(new WikiBaits.Bait(p.name(), p.rarity(), "pack"));
        } else if (group == Group.CHUMMERS) {
            all = new ArrayList<>();
            for (String r : CHUMMER_RARITIES) all.add(new WikiBaits.Bait(r + " Chummer", r, "chummer"));
        } else if (group == Group.EVENT) {
            all = new ArrayList<>();
            for (EventBait e : EVENT_BAITS) all.add(new WikiBaits.Bait(e.name(), "", "event"));
        } else if (group == Group.SHARDS) all = items(dannypx.foe.handler.store.ItemPrices.Kind.SHARD);
        else if (group == Group.VARIANT) all = items(dannypx.foe.handler.store.ItemPrices.Kind.VARIANT_SHARD);
        else if (group == Group.AMULETS) all = items(dannypx.foe.handler.store.ItemPrices.Kind.AMULET);
        else if (group == Group.CRYPTID) all = items(dannypx.foe.handler.store.ItemPrices.Kind.CRYPTID);
        else if (group == Group.MINE) {
            // yours: every bait, pack, chummer and item you've priced
            all = new ArrayList<>(all);
            for (Pack p : PACKS) all.add(new WikiBaits.Bait(p.name(), p.rarity(), "pack"));
            for (String r : CHUMMER_RARITIES) all.add(new WikiBaits.Bait(r + " Chummer", r, "chummer"));
            for (EventBait e : EVENT_BAITS) all.add(new WikiBaits.Bait(e.name(), "", "event"));
            all.addAll(items(null));
        } else if (group == Group.ALL || group == Group.LURES) {
            all = new ArrayList<>(all);
            for (EventBait e : EVENT_BAITS) all.add(new WikiBaits.Bait(e.name(), "", "event"));
        }
        for (WikiBaits.Bait b : all) {
            boolean in = switch (group) {
                case ALL, PACKS, CHUMMERS, EVENT, SHARDS, VARIANT, AMULETS, CRYPTID -> true;
                case LURES -> isLure(b) || b.texture().equals("event");
                case MINE -> yours.test(b.name());
                // lures too: a mythical lure is listed under Mythical (and under Lures)
                default -> !b.rarity().isEmpty() && b.rarity().toLowerCase(Locale.ROOT).startsWith(group.label.toLowerCase(Locale.ROOT));
            };
            if (!in) continue;
            String name = b.name().toLowerCase(Locale.ROOT);
            boolean match = true;
            for (String w : words) if (!w.isEmpty() && !name.contains(w)) { match = false; break; }
            if (match) out.add(b);
        }
        return out;
    }

    private static Rarity rarityOf(WikiBaits.Bait b) {
        for (Rarity r : rarities()) if (r.name().equalsIgnoreCase(b.rarity())) return r;
        return null;
    }

    /// Every bait and lure for the list: the wiki's, with the rarity FOE+ has seen on yours where the
    /// wiki has none (most lures), and the ones you've had that the wiki doesn't list (mythical baits).
    static List<WikiBaits.Bait> everything() {
        List<WikiBaits.Bait> out = new ArrayList<>();
        java.util.Set<String> known = new java.util.HashSet<>();
        for (WikiBaits.Bait b : WikiBaits.all()) {
            String rarity = b.rarity();
            String seen = dannypx.foe.handler.store.BaitPictures.rarityFor(b.name());
            if (seen != null && !seen.isEmpty()) rarity = seen;
            out.add(new WikiBaits.Bait(b.name(), rarity, b.texture()));
            known.add(b.name().toLowerCase(Locale.ROOT));
        }
        for (String[] s : dannypx.foe.handler.store.BaitPictures.seen()) {
            if (known.contains(s[0].toLowerCase(Locale.ROOT)) || BaitPriceOverrides.isEvent(s[0]) || WikiBaits.find(s[0]) != null) continue;
            out.add(new WikiBaits.Bait(s[0], s[1], (s[2].equals("lure") ? "lure_" : "bait_") + "seen"));
            known.add(s[0].toLowerCase(Locale.ROOT));
        }
        return out;
    }

    /// The grey hint in an empty price box: a bait's rarity price, or "price?" for a pack (no price until you set one).
    private static String hintFor(WikiBaits.Bait bait, Rarity r) {
        if (itemOf(bait) != null) {
            Long start = dannypx.foe.handler.store.ItemPrices.startPrice(itemOf(bait));
            return start == null ? "price?" : String.format(Locale.ROOT, "%,d", start);
        }
        if (packOf(bait) != null || isChummer(bait) || eventOf(bait) != null) return "price?";
        if (BaitPriceOverrides.start(bait.name()) != null) return String.format(Locale.ROOT, "%,d", BaitPriceOverrides.start(bait.name()));
        return r == null ? "by rarity" : String.format(Locale.ROOT, "%,d", r.price().get());
    }

    private static int nameColor(WikiBaits.Bait bait, Rarity r) {
        var it = itemOf(bait);
        return it != null ? it.color() : r == null ? 0xBBBBBB : r.color();
    }

    /// A bait's or item's picture as an item (empty when FOE+ has none for it yet).
    private static ItemStack stackFor(WikiBaits.Bait bait) {
        try {
            Pack pack = packOf(bait);
            var item = itemOf(bait);
            if (item != null) return dannypx.foe.handler.store.ItemPrices.picture(item);
            if (isChummer(bait)) {
                ItemStack c = dannypx.foe.handler.store.ItemPrices.chummerPicture();
                if (!c.isEmpty()) return c;
                return dannypx.foe.handler.fetch.ChummerHandler.instance().seenModel() ? dannypx.foe.handler.fetch.ChummerHandler.instance().lastIcon() : ItemStack.EMPTY;
            }
            if (eventOf(bait) != null) return eventPicture(eventOf(bait));
            ItemStack pic = pack != null ? packPicture(pack) : dannypx.foe.handler.store.BaitPictures.pictureFor(bait.name());
            return pic == null ? ItemStack.EMPTY : pic;
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }
    //endregion
}
