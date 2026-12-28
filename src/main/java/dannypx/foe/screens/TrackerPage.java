package dannypx.foe.screens;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.logic.CompSyncHandler;
import dannypx.foe.handler.store.VariantTracker;
import dannypx.foe.handler.store.VariantTracker.Species;
import dannypx.foe.helper.BaitTargets;
import dannypx.foe.helper.FishRarity;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.screens.VariantBook.Place;
import dannypx.foe.screens.VariantBook.Variant;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's Variant Tracker page (O → Fishing → Variant Tracker): the variants along the top (the server's own badges, how
 * many you have and a bar of how far that is), the locations down the left, and on the right that location's species, the
 * missing ones first, with the one you point at (or clicked) under them: its picture, whether you have it, where else it
 * lives and its best baits there. The menu opens wider for it, so every species has its name; where there's no room for
 * the names they're pictures. A narrow window shows the locations or the species, with a button to switch.
 */
final class TrackerPage implements MenuPage {
    private static final int SEC = 0xFF35C9B4, SEC_DARK = 0xFF124A48, PANEL = 0xFF101F32, LINE = 0xFF1D3650, CARD = 0xFF14283F, CARD_EDGE = 0xFF23425F, WELL = 0xFF0A1624, SAY = 0xFF8EA6BD, LIT = 0xFF1E4468;
    private static final int GREEN = 0xFF6BE37A, GREEN_EDGE = 0xFF2F8A4A, GREEN_FILL = 0xFF153A2C, RED = 0xFFFF8F8F, PICKED = 0xFFFEFEFE;
    /// The least a card with a name can be, and a tile with only a picture; and the most either grows to.
    private static final int CARD_W = 126, CARD_H = 18, TILE = 22, MOST_H = 40;
    /// The panel under the species: its whole height, and as one row where there's little room.
    private static final int DETAILS = 66, ROW = 32;

    //region Where you are
    private static int variantAt = 1;
    private static String placeAt = "kenai";
    private static boolean viewLoaded = false;
    /// Which species show: all, the missing ones or the caught ones.
    private static int filter = 0;

    /// The variant and location you were on, kept in config/fishonmcextras/variant_tracker_view.txt.
    private static Path viewFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("variant_tracker_view.txt");
    }

    private static void loadView() {
        if (viewLoaded) return;
        viewLoaded = true;
        try {
            if (!Files.exists(viewFile())) return;
            String[] parts = Files.readString(viewFile()).trim().split("\\|");
            for (int i = 0; i < VariantBook.VARIANTS.size(); i++) if (VariantBook.VARIANTS.get(i).key().equals(parts[0])) variantAt = i;
            if (parts.length > 1) for (Place p : VariantBook.PLACES) if (p.id().equals(parts[1])) placeAt = p.id();
        } catch (Exception ignored) {
        }
    }

    private static void saveView() {
        try {
            Files.createDirectories(viewFile().getParent());
            dannypx.foe.helper.WholeFile.write(viewFile(), VariantBook.VARIANTS.get(variantAt).key() + "|" + placeAt);
        } catch (Exception ignored) {
        }
    }

    private void go(int variant) {
        if (variantAt == variant) return;
        variantAt = variant;
        scroll = 0;
        saveView();
    }

    private void go(Place p) {
        placesOpen = false;
        if (p.id().equals(placeAt)) return;
        placeAt = p.id();
        scroll = 0;
        picked = null;
        saveView();
    }

    private static Place place() {
        for (Place p : VariantBook.PLACES) if (p.id().equals(placeAt)) return p;
        return VariantBook.PLACES.getFirst();
    }
    //endregion

    private final HudInk ink = new HudInk();
    private VariantBook book = new VariantBook();
    private Font font;
    private int x, y, w, h, footY, footW;
    /// The species clicked (its id), and the one under the mouse.
    private String picked = null;
    private Species pointed;
    private boolean editing = false;
    /// On a narrow window: the locations are showing, not the species.
    private boolean placesOpen = false;
    private int scroll = 0, maxScroll = 0;

    @Override public String title() { return "Variant Tracker"; }

    @Override public String blurb() { return "Every variant you've caught, and what's missing."; }

    /// Wider and taller than the rest of the menu: 17 locations, and up to 42 species at one.
    @Override public int[] most() { return new int[]{900, 490}; }

    /// On the location you're at; anywhere else (the hub, Crew Island) where you were last.
    @Override
    public void opened() {
        loadView();
        book = new VariantBook();
        picked = null;
        editing = placesOpen = false;
        scroll = 0;
        baitPics.clear();
        var here = dannypx.foe.handler.logic.PetLocationHandler.currentLocation();
        if (here != null) for (Place p : VariantBook.PLACES) if (p.id().equals(here.id)) placeAt = p.id();
    }

    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x; this.y = y; this.w = w; this.h = h; this.footY = footY;
        return List.of();
    }

    private boolean wide() { return w >= 480; }

    //region Drawing
    @Override
    public void draw(GuiGraphics g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        pointed = null;
        Variant v = VariantBook.VARIANTS.get(variantAt);
        int top = y + (wide() ? variants() : switcher(v));
        if (wide()) {
            int lw = listW();
            places(v, x, top, lw, y + h - top, 1);
            species(v, x + lw + PAD, top, w - lw - PAD, y + h - top);
        } else if (placesOpen) places(v, x, top, w, y + h - top, 2);
        else species(v, x, top, w, y + h - top);
        foot();
    }

    /// The variants side by side. Returns how much height they take, with the gap under them.
    private int variants() {
        List<Variant> all = VariantBook.VARIANTS;
        int n = all.size(), gap = 4, tw = (w - (n - 1) * gap) / n;
        boolean one = h >= 300;
        for (Variant t : all) one &= book.badgeWidth(t) + font.width("401/401") + 17 <= tw;
        int th = one ? 28 : 26;
        for (int i = 0; i < n; i++) {
            Variant t = all.get(i);
            int at = i, tx = x + i * (tw + gap), ww = i == n - 1 ? x + w - tx : tw;
            int[] tot = book.totals(t);
            boolean on = i == variantAt, o = ink.hot(tx, y, ww, th, says(t, tot), () -> go(at));
            box(ink.g, tx, y, ww, th, on ? SEC : o ? HudInk.LIGHT : CARD_EDGE, on ? SEC_DARK : o ? LIT : PANEL);
            String s = tot[0] + "/" + (tot[1] < 0 ? "?" : tot[1]);
            int bw = book.badgeWidth(t), tint = on || o ? 0xFFFFFFFF : 0xFFD0D0D0, c = on || o ? HudInk.WHITE : SAY;
            book.badge(ink.g, t, one ? tx + 7 + bw / 2 : tx + ww / 2, y + (one ? 8 : 4), tint);
            if (one) ink.right(s, tx + ww - 7, y + 8, c);
            else ink.centre(s, tx + ww / 2, y + 13, c);
            bar(tx + 1, y + th - 3, ww - 2, tot[0], tot[1], t.colour());
        }
        return th + (one ? 8 : 6);
    }

    /// What a variant's numbers mean: species, not fish (your all-time stats count fish).
    private static String says(Variant v, int[] tot) {
        if (tot[1] < 0) return v.name() + " isn't out yet";
        int fish = VariantBook.fishCaught(v.key());
        return v.name() + ": " + tot[0] + " of " + tot[1] + " species, every location added up" + (fish > 0 ? " (" + String.format(Locale.US, "%,d", fish) + " fish in all)" : "");
    }

    /// On a narrow window: the variant with an arrow each side, and the location as a button to all of them.
    private int switcher(Variant v) {
        int n = VariantBook.VARIANTS.size(), half = (w - 4) / 2, th = 20;
        box(ink.g, x, y, half, th, SEC, SEC_DARK);
        ink.arrow(x + 2, y + 2, 16, "before", false, true, "The variant before", () -> go((variantAt + n - 1) % n));
        ink.arrow(x + half - 18, y + 2, 16, "after", false, true, "The next variant", () -> go((variantAt + 1) % n));
        int[] tot = book.totals(v);
        String s = tot[0] + "/" + (tot[1] < 0 ? "?" : tot[1]);
        int bw = book.badgeWidth(v), room = half - 44, all = bw + 6 + font.width(s);
        if (all <= room) {
            int l = x + 22 + (room - all) / 2;
            book.badge(ink.g, v, l + bw / 2, y + 6, 0xFFFFFFFF);
            ink.text(s, l + bw + 6, y + 6, HudInk.WHITE);
        } else book.badge(ink.g, v, x + half / 2, y + 6, 0xFFFFFFFF);

        Place p = place();
        List<Species> list = book.speciesAt(v, p);
        int bx = x + half + 4, ww = w - half - 4;
        boolean o = ink.hot(bx, y, ww, th, placesOpen ? "Back to its fish" : "Pick another location", () -> placesOpen = !placesOpen);
        box(ink.g, bx, y, ww, th, placesOpen ? SEC : o ? HudInk.LIGHT : CARD_EDGE, placesOpen ? SEC_DARK : o ? LIT : PANEL);
        ink.g.drawString(font, FoeLocations.styledName(p.name()), bx + 7, y + 6, 0xFFFFFFFF, true);
        ink.icon(placesOpen ? "up" : "down", bx + ww - 14, y + 5, o || placesOpen ? 0xFFFEFEFE : SAY);
        String got = book.caughtAt(v, p, list) + "/" + list.size();
        if (font.width(FoeLocations.styledName(p.name())) + font.width(got) + 32 <= ww) ink.right(got, bx + ww - 18, y + 6, SAY);
        return th + 5;
    }

    /// How far, as a thin bar.
    private void bar(int bx, int by, int bw, int got, int of, int colour) {
        ink.g.fill(bx, by, bx + bw, by + 2, WELL);
        if (got > 0 && of > 0) ink.g.fill(bx, by, bx + Math.min(bw, Math.max(2, bw * got / of)), by + 2, colour);
    }

    /// The location list's width: the longest name with its count.
    private int listW() {
        int most = 0;
        for (Place p : VariantBook.PLACES) most = Math.max(most, font.width(FoeLocations.styledName(p.name())));
        return Math.max(w >= 700 ? 150 : 0, 6 + 16 + 6 + most + 8 + font.width("42/42") + 7);
    }

    private void places(Variant v, int lx, int top, int lw, int lh, int cols) {
        GuiGraphics g = ink.g;
        g.fill(lx, top, lx + lw, top + lh, PANEL);
        g.fill(lx, top, lx + lw, top + 2, SEC);
        List<Place> all = VariantBook.PLACES;
        int rows = (all.size() + cols - 1) / cols, room = lh - 6, rh = Math.min(20, room / rows), first = top + 4 + (room - rh * rows) / 2, cw = lw / cols;
        boolean bars = rh >= 18;
        for (int i = 0; i < all.size(); i++) {
            Place p = all.get(i);
            int cx = lx + i / rows * cw, ry = first + i % rows * rh;
            List<Species> list = book.speciesAt(v, p);
            int got = book.caughtAt(v, p, list);
            boolean on = p.id().equals(placeAt), done = !list.isEmpty() && got == list.size();
            boolean o = ink.hot(cx, ry, cw, rh, p.name() + ": " + (list.isEmpty() ? "no " + v.name() + " fish live here" : got + " of " + list.size() + " species (" + got * 100 / list.size() + "%)"), () -> go(p));
            if (on || o) g.fill(cx, ry, cx + cw, ry + rh, on ? SEC_DARK : 0xFF1A3552);
            if (on) g.fill(cx, ry, cx + 2, ry + rh, SEC);
            int is = bars ? 16 : Math.min(12, rh), iy = ry + (rh - is) / 2;
            if (v.key().equals("candycane")) {
                // the plain card with our own candy cane border on it (the server has no Candy Cane cards)
                picture(Identifier.withDefaultNamespace("textures/item/customitems/locations/" + p.icon() + ".png"), cx + 6, iy, is, -1);
                picture(Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/candycane_border/" + p.icon() + ".png"), cx + 6, iy, is, -1);
            } else picture(book.locationIcon(v, p), cx + 6, iy, is, -1);
            int tx = cx + 6 + is + 6, tr = cx + cw - 7, ty = bars ? ry + (rh - 13) / 2 : ry + (rh - 8) / 2 + (rh > 10 ? 1 : 0);
            g.drawString(font, FoeLocations.styledName(p.name()), tx, ty, 0xFFFFFFFF, true);
            ink.right(got + "/" + list.size(), tr, ty, done ? GREEN : on ? HudInk.WHITE : SAY);
            if (bars) bar(tx, ty + 11, tr - tx, got, list.size(), done ? GREEN : SEC);
        }
    }

    /// How the species are laid out: as cards with their names, or tiles with only their pictures. `seen`: the rows that
    /// fit (fewer than there are: they scroll).
    record Grid(boolean cards, int cols, int w, int h, int gap, int rows, int seen) {}

    /// Package-private for tests: the best way to show `n` species in `gw` by `gh` pixels.
    static Grid grid(int n, int gw, int gh) {
        n = Math.max(1, n);
        // cards: three across, or as many more as it takes for all of them to show
        for (int cols = Math.min(3, (gw + 3) / (CARD_W + 3)); cols >= 2 && cols <= 6; cols++) {
            int rows = (n + cols - 1) / cols;
            for (int gap = 3; gap >= 2; gap--) {
                int cw = (gw - (cols - 1) * gap) / cols, ch = Math.min(MOST_H, (gh + gap) / rows - gap);
                if (cw >= CARD_W && ch >= CARD_H) return new Grid(true, cols, cw, ch, gap, rows, rows);
            }
        }
        // tiles: the number across that makes them biggest
        Grid best = null;
        for (int cols = 3; cols <= 24; cols++) {
            int rows = (n + cols - 1) / cols, tw = (gw + 3) / cols - 3, th = Math.min(MOST_H, (gh + 3) / rows - 3);
            if (tw < TILE) break;
            if (th >= TILE && (best == null || Math.min(tw, th) > Math.min(best.w, best.h))) best = new Grid(false, cols, tw, th, 3, rows, rows);
        }
        if (best != null) return best;
        int cols = Math.max(1, (gw - 6 + 3) / (TILE + 3)), rows = (n + cols - 1) / cols;
        return new Grid(false, cols, (gw - 6 + 3) / cols - 3, TILE, 3, rows, Math.max(1, Math.min(rows, (gh + 3) / (TILE + 3))));
    }

    private void species(Variant v, int fx, int top, int fw, int fh) {
        GuiGraphics g = ink.g;
        int end = top + fh, l = fx + 7, r = fx + fw - 7, hy = top + 8, gw = fw - 14;
        g.fill(fx, top, fx + fw, end, PANEL);
        g.fill(fx, top, fx + fw, top + 2, SEC);
        Place place = place();
        List<Species> list = book.speciesAt(v, place), missing = new ArrayList<>(), caught = new ArrayList<>();
        for (Species s : list) (VariantTracker.instance().caught(v.key(), place.id(), s.id()) ? caught : missing).add(s);
        if (list.isEmpty()) {
            if (wide()) g.drawString(font, FoeLocations.styledName(place.name()), l, hy + 3, 0xFFFFFFFF, true);
            String why = book.folder(v) == null ? v.name() + " isn't out yet: its fish show here once the server adds them" : "No " + v.name() + " fish live here";
            int ty = top + fh / 2 - 8;
            for (FormattedCharSequence line : font.split(Component.literal(why), gw)) {
                g.drawString(font, line, fx + (fw - font.width(line)) / 2, ty, SAY, false);
                ty += 10;
            }
            return;
        }

        // where, and which of them show (all of them while editing, in one order: a fish stays put as its count changes)
        List<Species> shown = new ArrayList<>();
        String[] show = {"All " + list.size(), "Missing " + missing.size(), "Caught " + caught.size()}, tips = {"Every fish here, the missing ones first", "Only the ones you don't have here", "Only the ones you have here"};
        if (editing) {
            shown.addAll(list);
            ink.right("Fixing your " + v.name() + " counts", r, hy + 3, 0xFFFFD866);
        } else {
            if (filter != 2) shown.addAll(missing);
            if (filter != 1) shown.addAll(caught);
            int bx = r;
            for (int i = 2; i >= 0; i--) {
                int to = i, bw = font.width(show[i]) + 12;
                bx -= bw;
                boolean on = filter == i, o = ink.hot(bx, hy, bw, 14, tips[i], () -> { filter = to; scroll = 0; });
                box(g, bx, hy, bw, 14, on ? SEC : o ? HudInk.LIGHT : CARD_EDGE, on ? SEC_DARK : o ? LIT : CARD);
                ink.text(show[i], bx + 6, hy + 3, on || o ? HudInk.WHITE : SAY);
                bx -= 3;
            }
        }
        // (on a narrow window its button above says which)
        if (wide()) g.drawString(font, FoeLocations.styledName(place.name()), l, hy + 3, 0xFFFFFFFF, true);

        // the details in full where all the species still show, else in a row
        int gy = hy + 20, foot = DETAILS;
        Grid grid = grid(list.size(), gw, end - foot - gy - 4);
        if (grid.seen < grid.rows || end - foot - gy < 60) {
            foot = ROW;
            grid = grid(list.size(), gw, end - foot - gy - 4);
        }
        List<String> names = new ArrayList<>();
        for (Species s : list) names.add(s.name());
        Set<String> have = new HashSet<>();
        for (Species s : caught) have.add(s.id());
        String folder = book.folder(v);
        boolean comp = VariantTracker.instance().fromComp(v.key(), place.id());

        Species sel = null;
        for (Species s : shown) if (s.id().equals(picked)) sel = s;
        if (sel == null && !shown.isEmpty()) sel = shown.getFirst();
        int rows = (shown.size() + grid.cols - 1) / grid.cols;
        maxScroll = Math.max(0, rows - grid.seen);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        if (shown.isEmpty()) {
            String why = filter == 1 ? "Nothing missing here: you have them all" : "None caught here yet";
            ink.centre(why, fx + fw / 2, gy + 20, filter == 1 ? GREEN : SAY);
        }
        for (int i = scroll * grid.cols; i < shown.size() && i < (scroll + grid.seen) * grid.cols; i++) {
            Species s = shown.get(i);
            int cx = l + i % grid.cols * (grid.w + grid.gap), cy = gy + (i / grid.cols - scroll) * (grid.h + grid.gap);
            boolean got = have.contains(s.id()), on = s == sel;
            boolean o = ink.hot(cx, cy, grid.w, grid.h, s.name().trim() + (editing ? ": click it, then fix its count below" : ": click to keep it below"), () -> picked = s.id());
            // (while editing, only a click changes which one's below: the mouse has to get to its buttons)
            if (o && !editing) pointed = s;
            box(g, cx, cy, grid.w, grid.h, on ? PICKED : o ? HudInk.LIGHT : got ? GREEN_EDGE : CARD_EDGE, got ? o ? 0xFF1D4F3A : GREEN_FILL : o ? LIT : CARD);
            if (grid.cards) card(v, place, s, got, comp, folder, names, cx, cy, grid.w, grid.h);
            else tile(v, place, s, got, comp, folder, cx, cy, grid.w, grid.h);
        }
        if (maxScroll > 0) {
            int gh = grid.seen * (grid.h + grid.gap) - grid.gap, th = Math.max(12, gh * grid.seen / rows), sy = gy + (gh - th) * scroll / maxScroll;
            g.fill(r - 3, gy, r, gy + gh, WELL);
            g.fill(r - 3, sy, r, sy + th, 0xFF34506C);
        }
        if (pointed != null) sel = pointed;
        g.fill(l, end - foot, r, end - foot + 1, LINE);
        if (sel == null) return;
        if (foot == DETAILS) details(v, place, sel, have.contains(sel.id()), comp, folder, names, l, end - foot + 7, gw);
        else row(v, place, sel, have.contains(sel.id()), comp, folder, names, l, end - foot + 5, gw);
    }

    private void picture(Identifier id, int px, int py, int size, int tint) {
        ink.g.blit(RenderPipelines.GUI_TEXTURED, id, px, py, 0f, 0f, size, size, size, size, tint);
    }

    private void fish(String folder, Species s, int px, int py, int size, boolean bright) {
        Identifier p = book.pictureOf(folder, s.id());
        if (p != null) picture(p, px, py, size, bright ? 0xFFFFFFFF : 0xFF969696);
        else ink.g.renderItem(new ItemStack(Items.COD), px + (size - 16) / 2, py + (size - 16) / 2);
    }

    /// "x3", or null where there's nothing to say (/comp says which gigantics you have, not how many).
    private static String count(Variant v, Place place, Species s, boolean have, boolean comp) {
        return !have || v.gigantic() && comp ? null : "x" + VariantTracker.instance().shown(v.key(), place.id(), s.id());
    }

    /// The server's badge for its rarity here; null when it isn't known or the server's pack isn't on.
    private String badge(Place place, Species s) {
        String b = FishRarity.badge(place.id(), s.id());
        return b != null && font.width(b) >= 15 ? b : null;
    }

    /// A card's words where it's two lines high: its name, with the rarity badge after or under it (`full`: the whole badge,
    /// not its one letter), and which line its count goes on.
    record Words(String first, String second, boolean full, int countAt) {}

    /// Package-private for tests: how a name, its badge and its count (0 wide: none) go in two lines `room` wide, with the
    /// whole badge wherever any way of breaking the name leaves room for it. The count goes beside the badge where it can.
    static Words words(java.util.function.ToIntFunction<String> width, String name, int badge, int small, int count, int room) {
        int n = count > 0 ? count + 3 : 0, name1 = width.applyAsInt(name);
        if (name1 <= room && (badge + n <= room || name1 + n <= room)) return new Words(name, null, true, badge + n <= room ? 1 : 0);
        for (int b : new int[]{badge, small}) {
            Words over = null;
            // (the longest first line that works)
            for (int i = name.length() - 1; i > 0; i--) {
                boolean space = name.charAt(i) == ' ', dash = name.charAt(i - 1) == '-';
                if (!space && !dash) continue;
                String one = name.substring(0, i).stripTrailing(), two = name.substring(i).strip();
                int w1 = width.applyAsInt(one), w2 = width.applyAsInt(two) + (b > 0 ? b + 2 : 0);
                if (one.isEmpty() || two.isEmpty() || w1 > room || w2 > room + 1) continue;
                if (w2 + n <= room) return new Words(one, two, b == badge, 1);
                if (over == null && w1 + n <= room) over = new Words(one, two, b == badge, 0);
            }
            if (over != null) return over;
        }
        return null;
    }

    /// The baits' pictures, found once each time the page opens.
    private final java.util.Map<String, ItemStack> baitPics = new java.util.HashMap<>();

    private ItemStack baitPic(String name) {
        return baitPics.computeIfAbsent(name, k -> {
            try {
                ItemStack pic = dannypx.foe.handler.store.BaitPictures.pictureFor(k);
                return pic == null ? ItemStack.EMPTY : pic;
            } catch (RuntimeException e) {
                return ItemStack.EMPTY;
            }
        });
    }

    /// The least room for words that still leaves some for the bait's picture at the end.
    private static final int WORDS = 100;

    private void card(Variant v, Place place, Species s, boolean have, boolean comp, String folder, List<String> names, int cx, int cy, int cw, int ch) {
        GuiGraphics g = ink.g;
        int size = ch >= 36 ? 32 : 16, pad = size == 32 ? 4 : 2, tx = cx + pad + size + (size == 32 ? 5 : 2), edge = cx + cw - 4;
        fish(folder, s, cx + pad, cy + (ch - size) / 2, size, have);
        // the bait to use for it, at the end
        List<BaitTargets.Pick> picks = baits(place, s, names);
        if (!picks.isEmpty() && cx + cw - 18 - tx >= WORDS) {
            bait(picks.getFirst().bait(), cx + cw - 18, cy + (ch - 16) / 2);
            edge = cx + cw - 18;
        }
        String n = count(v, place, s, have, comp), badge = badge(place, s), name = s.name().trim();
        int nw = n == null ? 0 : font.width(n), left = edge - (n == null ? 0 : nw + 4) - 1;
        int step = ch < 22 ? 9 : 10;
        List<FormattedCharSequence> lines = ch >= 29 ? font.split(Component.literal(name), left - tx) : List.of();
        if (ch >= 29 && ch >= lines.size() * step + 9) {
            if (n != null) ink.right(n, edge - 2, cy + (ch - 8) / 2 + 1, GREEN);
            int ty = cy + (ch - lines.size() * step - (badge == null ? -2 : 7) + 1) / 2;
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, tx, ty, HudInk.WHITE, false);
                ty += step;
            }
            if (badge != null) g.drawString(font, badge, tx, ty - 1, 0xFFFFFFFF, false);
            return;
        }
        Component full = badge == null ? null : Component.literal(badge), small = badge == null ? null : dannypx.foe.screens.element.hud.PanelElement.shortBadges(full);
        Words at = words(font::width, name, full == null ? 0 : font.width(full), small == null ? 0 : font.width(small), nw, edge - tx);
        if (at == null) at = new Words(ink.fit(name, edge - tx), null, true, 1);
        int ty = cy + (ch - 16) / 2, by = ty + (at.second == null ? step - 1 : 9), bx = tx;
        g.drawString(font, at.first, tx, ty, HudInk.WHITE, false);
        if (at.second != null) {
            g.drawString(font, at.second, tx, by, HudInk.WHITE, false);
            bx += font.width(at.second) + 2;
        }
        if (full != null) g.drawString(font, at.full ? full : small, bx, by, 0xFFFFFFFF, false);
        if (n != null) ink.right(n, edge - 1, at.countAt == 0 ? ty : ty + 9, GREEN);
    }

    private void tile(Variant v, Place place, Species s, boolean have, boolean comp, String folder, int cx, int cy, int cw, int ch) {
        boolean tall = ch >= 28;
        fish(folder, s, cx + (cw - 16) / 2, cy + (tall ? 2 + (ch - 28) / 2 : 1), 16, have);
        String badge = badge(place, s);
        // its rarity as FOE+'s one-letter badge
        if (badge != null) ink.g.drawString(font, dannypx.foe.screens.element.hud.PanelElement.shortBadges(Component.literal(badge)), cx + 3, cy + ch - 10, 0xFFFFFFFF, false);
        String n = count(v, place, s, have, comp);
        if (n != null && font.width(n) + 12 <= cw) ink.right(n, cx + cw - 2, cy + ch - 9, GREEN);
    }

    private static List<BaitTargets.Pick> baits(Place place, Species s, List<String> names) {
        return BaitTargets.forFish(s.name(), place.id(), names);
    }

    private void bait(BaitTargets.Target b, int px, int py) {
        ItemStack pic = baitPic(b.name());
        if (!pic.isEmpty()) ink.g.renderItem(pic, px, py);
    }

    /// Whether you have it, in words.
    private static String state(Variant v, Place place, Species s, boolean have, boolean comp) {
        int n = VariantTracker.instance().shown(v.key(), place.id(), s.id());
        if (v.gigantic() && comp) return have ? "Caught here" : VariantTracker.instance().caughtAnywhere(v.key(), s.id()) ? "Not here, caught elsewhere" : "Not caught yet";
        return have ? "Caught x" + n + (comp ? " in all" : "") : comp && n > 0 ? "Not here, x" + n + " elsewhere" : "Not caught yet";
    }

    /// The species under the list: its picture, whether you have it and where else it lives, and its best three baits
    /// here. While editing, buttons to fix its count.
    private void details(Variant v, Place place, Species s, boolean have, boolean comp, String folder, List<String> names, int l, int dy, int dw) {
        GuiGraphics g = ink.g;
        box(g, l, dy + 2, 52, 52, have ? GREEN_EDGE : CARD_EDGE, WELL);
        fish(folder, s, l + 10, dy + 12, 32, true);
        // the baits as wide as they need, the rest for its name
        List<BaitTargets.Pick> picks = baits(place, s, names);
        int baitW = font.width(picks.isEmpty() ? "No bait targets it here" : "Best baits here");
        for (int i = 0; i < Math.min(3, picks.size()); i++) baitW = Math.max(baitW, 20 + font.width(picks.get(i).bait().name()) + 10 + font.width("100%"));
        baitW = Math.min(Math.max(baitW, Math.min(230, dw / 2 - 20)), dw - 61 - 21 - 100);
        int bx = l + dw - baitW, tx = l + 61, tw = bx - 17 - tx, ty = dy + 5;
        List<FormattedCharSequence> name = font.split(StudioScreen.bold(s.name().trim()), tw);
        if (name.size() > 2) name = name.subList(0, 2);
        if (name.size() > 1) ty -= 5;
        for (FormattedCharSequence line : name) {
            g.drawString(font, line, tx, ty, HudInk.WHITE, false);
            ty += 11;
        }
        String badge = badge(place, s);
        if (badge != null) {
            g.drawString(font, badge, tx, ty, 0xFFFFFFFF, false);
            ty += 12;
        }
        if (editing) {
            edit(v, place, s, have, comp, tx, ty);
        } else {
            ink.text(ink.fit(state(v, place, s, have, comp), tw), tx, ty, have ? GREEN : RED);
            ink.text(ink.fit(where(place, s, tw), tw), tx, ty + 12, SAY);
        }

        g.fill(bx - 9, dy, bx - 8, dy + 56, LINE);
        ink.text(picks.isEmpty() ? "No bait targets it here" : "Best baits here", bx, dy + (picks.isEmpty() ? 24 : 1), SAY);
        for (int i = 0; i < Math.min(3, picks.size()); i++) {
            BaitTargets.Target b = picks.get(i).bait();
            int by = dy + 10 + i * 16;
            bait(b, bx, by);
            String pct = b.likelihood() + "%";
            ink.text(ink.fit(b.name(), baitW - 26 - font.width(pct)), bx + 20, by + 4, colour(b.rarity()));
            ink.right(pct, l + dw, by + 4, GREEN);
        }
    }

    /// The same on one row, for a small window: its best baits as pictures.
    private void row(Variant v, Place place, Species s, boolean have, boolean comp, String folder, List<String> names, int l, int dy, int dw) {
        box(ink.g, l, dy, 22, 22, have ? GREEN_EDGE : CARD_EDGE, WELL);
        fish(folder, s, l + 3, dy + 3, 16, true);
        int tx = l + 28, bx = l + dw;
        if (editing) {
            bx -= 14 * 2 + 34;
            edit(v, place, s, have, comp, bx, dy + 4);
        } else {
            List<BaitTargets.Pick> picks = baits(place, s, names);
            for (int i = Math.min(3, picks.size()) - 1; i >= 0; i--) {
                BaitTargets.Target b = picks.get(i).bait();
                String pct = b.likelihood() + "%";
                int bw = 17 + font.width(pct);
                if (bx - bw - 6 - tx < Math.max(110, font.width(s.name().trim()))) continue;
                bx -= bw;
                bait(b, bx, dy + 3);
                ink.text(pct, bx + 17, dy + 7, GREEN);
                ink.hot(bx, dy, bw, 22, "Bait: " + b.name() + ", " + pct, () -> {});
                bx -= 6;
            }
        }
        int room = bx - 6 - tx;
        ink.text(ink.fit(s.name().trim(), room), tx, dy + 2, HudInk.WHITE);
        String badge = badge(place, s), says = state(v, place, s, have, comp);
        int sx = tx;
        if (badge != null) {
            ink.g.drawString(font, badge, tx, dy + 12, 0xFFFFFFFF, false);
            sx += font.width(badge) + 5;
        }
        if (font.width(says) <= bx - 6 - sx) ink.text(says, sx, dy + 13, have ? GREEN : RED);
    }

    /// Its count with a - and a + to fix it by hand (for a gigantic: have it, or not).
    private void edit(Variant v, Place place, Species s, boolean have, boolean comp, int ex, int ey) {
        boolean yes = v.gigantic() && comp;
        String n = yes ? have ? "Yes" : "No" : "x" + VariantTracker.instance().shown(v.key(), place.id(), s.id());
        String name = s.name().trim();
        ink.btn(ex, ey, 14, 14, "-", false, false, true, yes ? "You don't have " + name + " here" : "One fewer " + name, () -> fix(v, place, s, -1));
        ink.centre(n, ex + 31, ey + 3, have ? GREEN : SAY);
        ink.btn(ex + 48, ey, 14, 14, "+", false, false, true, yes ? "You have " + name + " here" : "One more " + name, () -> fix(v, place, s, 1));
    }

    private void fix(Variant v, Place place, Species s, int by) {
        picked = s.id();
        VariantTracker.instance().adjust(v.key(), place.id(), s.id(), by);
    }

    /// "Only lives here", "Also at Lake Biwa, Murray River", or how many more where they don't fit.
    private String where(Place place, Species s, int room) {
        List<String> at = new ArrayList<>();
        for (Place p : VariantBook.PLACES) if (!p.id().equals(place.id()))
            for (Species o : VariantTracker.instance().speciesAt(p.id())) if (o.id().equals(s.id())) {
                at.add(p.name());
                break;
            }
        if (at.isEmpty()) return "Only lives here";
        String all = "Also at " + String.join(", ", at);
        return font.width(all) <= room ? all : "Also at " + at.size() + " other location" + (at.size() == 1 ? "" : "s");
    }

    private static int colour(String rarity) {
        int c = rarity == null ? -1 : FoeLocations.rarityColor(rarity.toLowerCase(Locale.ROOT));
        return c >= 0 ? 0xFF000000 | c : 0xFFE0E0E0;
    }

    /// Beside Done: Edit, and reading /comp again.
    private void foot() {
        int r = x + w - 64 - 6;
        String scan = w >= 420 ? "Rescan /comp" : "Rescan";
        int bw = font.width(scan) + 16;
        ink.btn(r - bw, footY, bw, FOOT, scan, false, false, true, "Read your /comp again, every location", () -> CompSyncHandler.instance().requestNow());
        r -= bw + 6;
        String edit = !editing ? "Edit" : w >= 420 ? "Stop editing" : "Stop";
        bw = font.width(edit) + 16;
        ink.btn(r - bw, footY, bw, FOOT, edit, editing, false, true, editing ? "Back to looking" : "Fix a fish's count by hand", () -> {
            editing = !editing;
            scroll = 0;
        });
        footW = r - bw - 8 - x;
    }
    //endregion

    @Override
    public Component hint() {
        boolean comp = VariantTracker.instance().fromComp(VariantBook.VARIANTS.get(variantAt).key(), placeAt);
        String s = ink.hint != null ? ink.hint : CompSyncHandler.instance().status();
        if (s.isEmpty()) s = editing ? "Click a fish, then - or + below" : comp ? "From /comp, kept up to date by your catches" : "Counted from your catches";
        // (fewer words where there's little room: what it's about, without the rest)
        if (font.width(s) > footW) {
            int cut = s.indexOf(": ");
            if (ink.hint == null && !editing && CompSyncHandler.instance().status().isEmpty()) s = comp ? "From your /comp" : "From your catches";
            else if (s.startsWith("Reading /comp")) s = "Reading /comp...";
            else if (cut > 0) s = s.substring(0, cut);
        }
        if (footW < 40) s = "";
        return Component.literal(ink.fit(s, footW)).withColor(editing && ink.hint == null ? 0xFFFFD866 : DIM);
    }

    @Override public int footRoom() { return footW; }

    @Override public boolean click(double mx, double my) { return ink.click(mx, my); }

    @Override
    public boolean scrolled(double mx, double my, double dy) {
        if (maxScroll <= 0 || placesOpen && !wide()) return false;
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.signum(dy)));
        return true;
    }

    /// Esc: from the locations back to the fish, then from editing back to looking.
    @Override
    public boolean key(KeyEvent e) {
        if (e.key() != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) return false;
        if (placesOpen && !wide()) placesOpen = false;
        else if (editing) editing = false;
        else return false;
        return true;
    }
}
