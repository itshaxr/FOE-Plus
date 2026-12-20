package dannypx.foe.screens;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.store.VariantTracker;
import dannypx.foe.handler.store.VariantTracker.Species;
import dannypx.foe.handler.logic.CompSyncHandler;
import dannypx.foe.helper.FoeLocations;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The variant tracker: a tab for each variant (with the server's own badge for it), the locations down the left (named
 * in their colours, with their icon and how many species you've caught there), and that location's species on the
 * right, each grey until you've caught one of this variant, then green with how many.
 */
public class VariantTrackerScreen extends Screen {
    private final Screen parent;
    private int wx, wy, ww, wh;

    /// One variant's tab: its key (on the fish and its textures' folder), name, colour, and badge (a glyph of the
    /// server's font, or FOE+'s own picture until the server has one).
    record Variant(String key, String name, int colour, String glyph, Identifier picture) {}

    /// (Frozen and Spooky are left out for now; their catches are still counted.)
    static final List<Variant> VARIANTS = List.of(
            new Variant("albino", "Albino", 0xFFE8E8D2, "\uF041", null),
            new Variant("melanistic", "Melanistic", 0xFFAA78E6, "\uF042", null),
            new Variant("trophy", "Trophy", 0xFFFFCD46, "\uF043", null),
            new Variant("fabled", "Fabled", 0xFFFC3E35, "\uF044", null),
            // the server's Candy Cane badge is glyph F225 (its picture comes with a pack update); until then, ours
            new Variant("candycane", "Candy Cane", 0xFFFF505A, "\uF225",
                    Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/candycane_badge.png")));

    /// The locations in the list: id (as on a catch), the name shown, the key of its icon's picture.
    record Place(String id, String name, String icon) {}

    static final List<Place> PLACES = List.of(
            new Place("spawn", "Cypress Lake", "spawn"), new Place("kenai", "Kenai River", "kenai"),
            new Place("biwa", "Lake Biwa", "biwa"), new Place("everglades", "Everglades", "everglades"),
            new Place("keywest", "Key West", "keywest"), new Place("toledobend", "Toledo Bend", "toledobend"),
            new Place("greatlakes", "Great Lakes", "greatlakes"), new Place("danube", "Danube River", "danube"),
            new Place("amazon", "Amazon River", "amazon"), new Place("mediterranean", "Mediterranean", "mediterranean"),
            new Place("capecod", "Cape Cod", "capecod"), new Place("hawaii", "Hawaii", "hawaii"),
            new Place("cairns", "Cairns", "cairns"), new Place("murray", "Murray River", "murray"),
            new Place("oilrig", "Oil Rig", "oilrig"), new Place("lofotenislands", "Lofoten Islands", "lofoten"),
            new Place("nile", "Nile River", "nile"));

    private static int variantAt = 0;
    private static String placeAt = "kenai";
    private static boolean viewLoaded = false;

    /// Where you were (the variant tab and location), kept in config/fishonmcextras/variant_tracker_view.txt so the
    /// tracker opens back up there, even after a restart.
    private static java.nio.file.Path viewFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("variant_tracker_view.txt");
    }

    private static void loadView() {
        if (viewLoaded) return;
        viewLoaded = true;
        try {
            String[] parts = java.nio.file.Files.readString(viewFile()).trim().split("\\|");
            for (int i = 0; i < VARIANTS.size(); i++) if (VARIANTS.get(i).key().equals(parts[0])) variantAt = i;
            if (parts.length > 1) for (Place p : PLACES) if (p.id().equals(parts[1])) placeAt = p.id();
        } catch (Exception ignored) {
        }
    }

    private static void saveView() {
        try {
            java.nio.file.Files.createDirectories(viewFile().getParent());
            java.nio.file.Files.writeString(viewFile(), VARIANTS.get(variantAt).key() + "|" + placeAt);
        } catch (Exception ignored) {
        }
    }
    private static double scroll = 0;   // kept, so it opens back up at the same spot

    static final int HEAD = 38, FOOT = 28, P = 12, TAB_H = 28, LIST_W = 138, CARD_H = 30, CARD_GAP = 4, COLS = 3;
    static final int GREEN = 0xFF6BE37A, GREEN_EDGE = 0xFF2F8A4A, GREEN_FILL = 0xFF173D25, WELL = 0xFF08121C;

    public VariantTrackerScreen(Screen parent) {
        super(Component.literal("Variant Tracker"));
        this.parent = parent;
    }

    /// Package-private for tests: the window {x, y, w, h}, centred, as big as fits up to 560 by 368 (every location at full height).
    static int[] windowAt(int screenW, int screenH) {
        int w = Math.min(560, screenW - 8), h = Math.min(368, screenH - 8);
        return new int[]{(screenW - w) / 2, (screenH - h) / 2, w, h};
    }

    /// The location list's width: wide enough for the longest name with its % and count when % is on.
    private int listW() {
        if (!dannypx.foe.config.Configs.hudConfig.variantTrackerPercent.get() || font == null) return LIST_W;
        int w = LIST_W;
        for (Place p : PLACES)
            w = Math.max(w, 20 + font.width(FoeLocations.styledName(p.name())) + 3 + font.width("100%") + 4 + font.width("99/99") + 5);
        return w;
    }

    @Override
    protected void init() {
        loadView();
        int[] win = windowAt(width, height);
        wx = win[0]; wy = win[1]; ww = win[2]; wh = win[3];
        exists.clear();
        addRenderableWidget(new Flat(wx + ww - P - 64, wy + wh - FOOT + 5, 64, 18, Component.literal("Done"), b -> onClose()));
        editButton = addRenderableWidget(new Flat(wx + ww - P - 64 - 6 - 74 - 6 - 74, wy + wh - FOOT + 5, 74, 18,
                Component.literal(editing ? "Stop editing" : "Edit"), b -> {
                    editing = !editing;
                    b.setMessage(Component.literal(editing ? "Stop editing" : "Edit"));
                }));
        addRenderableWidget(new Flat(wx + ww - P - 64 - 6 - 74 - 6 - 74 - 6 - 24, wy + wh - FOOT + 5, 24, 18, Component.literal("%"), b -> {
            dannypx.foe.config.Configs.hudConfig.variantTrackerPercent.validateAndSet(!dannypx.foe.config.Configs.hudConfig.variantTrackerPercent.get());
            dannypx.foe.config.Configs.hudConfig.save();
        }));
        addRenderableWidget(new Flat(wx + ww - P - 64 - 6 - 74, wy + wh - FOOT + 5, 74, 18, Component.literal("Rescan /comp"),
                b -> CompSyncHandler.instance().requestNow()));
    }

    //region What's there
    /// Which pictures exist in the server's resource pack (the species a variant comes in), looked up once a screen.
    private final Map<Identifier, Boolean> exists = new HashMap<>();

    private boolean has(Identifier id) {
        return exists.computeIfAbsent(id, k -> Minecraft.getInstance().getResourceManager().getResource(k).isPresent());
    }

    /// The folder the server keeps a variant's fish pictures in: its key, or for one that's new, the likely names.
    private String folder(Variant v) {
        if (!v.key().equals("candycane")) return v.key();
        for (String f : new String[]{"candycane", "candy_cane", "candy"})
            if (has(fishPicture(f, "atlanticcod")) || has(fishPicture(f, "bluegill")) || has(fishPicture(f, "commoncarp"))) return f;
        return null;
    }

    static Identifier fishPicture(String folder, String id) {
        return Identifier.withDefaultNamespace("textures/item/fish/" + folder + "/" + id + ".png");
    }

    /// The species at `place` that come in this variant: /comp's list for Albino, Melanistic and Trophy once read
    /// (every species there comes in those), else the species the server has a picture of in this variant.
    private List<Species> speciesAt(Variant v, Place place) {
        if (VariantTracker.instance().fromComp(v.key(), place.id())) return VariantTracker.instance().speciesAt(place.id());
        // every species comes in Candy Cane (the server's pack has all of them): the whole list, as for the others
        if (v.key().equals("candycane")) return VariantTracker.instance().speciesAt(place.id());
        String f = folder(v);
        List<Species> out = new ArrayList<>();
        if (f == null) return out;
        for (Species s : VariantTracker.instance().speciesAt(place.id()))
            if (has(fishPicture(f, s.id())) || has(fishPicture(f, VariantTracker.pictureAlias(s.id())))) out.add(s);
        return out;
    }

    /// {caught, there are} Candy Cane species, counted by name (a fish at two places once), as the tracker's tab and
    /// the Event panel show them.
    /// A location's name as the tracker lists it ("kenai" → "Kenai River"), or null.
    public static String placeName(String id) {
        for (Place p : PLACES) if (p.id().equals(id)) return p.name();
        return null;
    }

    public static int[] uniqueCandyCanes() {
        // the Event panel asks every frame: worked out at most once a second
        long now = System.currentTimeMillis();
        if (uniqueCache != null && now - uniqueAt < 1000) return uniqueCache;
        uniqueCache = countUniqueCandyCanes();
        uniqueAt = now;
        return uniqueCache;
    }

    private static int[] uniqueCache = null;
    private static long uniqueAt = 0L;

    /// The same, counted now (not the once-a-second copy).
    public static int[] uniqueCandyCanesNow() {
        uniqueCache = countUniqueCandyCanes();
        uniqueAt = System.currentTimeMillis();
        return uniqueCache;
    }

    private static int[] countUniqueCandyCanes() {
        java.util.Set<String> ids = new java.util.HashSet<>(), got = new java.util.HashSet<>();
        for (Place p : PLACES) for (Species sp : VariantTracker.instance().speciesAt(p.id())) {
            ids.add(sp.name());
            if (VariantTracker.instance().caught("candycane", p.id(), sp.id())) got.add(sp.name());
        }
        return new int[]{got.size(), ids.size()};
    }

    private int caughtAt(Variant v, Place place, List<Species> list) {
        int n = 0;
        for (Species s : list) if (VariantTracker.instance().caught(v.key(), place.id(), s.id())) n++;
        return n;
    }

    /// The fish's picture in this variant, else its normal one (under its own id, else the one the pack uses for
    /// it); null when the pack has none.
    private Identifier pictureOf(String folder, String id) {
        String alias = VariantTracker.pictureAlias(id);
        for (String f : new String[]{folder, "normal"}) {
            if (f == null) continue;
            if (has(fishPicture(f, id))) return fishPicture(f, id);
            if (has(fishPicture(f, alias))) return fishPicture(f, alias);
        }
        return null;
    }

    /// {caught, there are} for a variant: every location's numbers added up, as /comp shows them (a species living at
    /// two locations counts at each, so this adds up to the locations' own numbers).
    private int[] totals(Variant v) {
        if (folder(v) == null && !VariantTracker.FROM_COMP.contains(v.key())) return new int[]{0, -1};
        int caught = 0, all = 0;
        for (Place p : PLACES) {
            List<Species> list = speciesAt(v, p);
            all += list.size();
            caught += caughtAt(v, p, list);
        }
        return new int[]{caught, all};
    }
    //endregion

    //region Drawing
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        Variant v = VARIANTS.get(variantAt);

        // the window, as the FOE+ menu draws it
        g.fill(0, 0, width, height, 0x50000000);
        for (int i = 1; i <= 6; i++) box(g, wx - 2 - i, wy - i, ww + 4 + 2 * i, wh + 4 + 2 * i, ((int) (0x30 * (1 - i / 7f))) << 24, 0);
        box(g, wx - 2, wy - 2, ww + 4, wh + 4, EDGE, RIM);
        box(g, wx - 1, wy - 1, ww + 2, wh + 2, RIM, 0xFF0D1A28);
        g.fill(wx, wy, wx + ww, wy + 1, RIM_LIGHT);

        // heading
        int hx = wx + P, hr = wx + ww - P;
        g.renderItem(new ItemStack(Items.TROPICAL_FISH), hx, wy + 11);
        g.drawString(font, Component.literal("Variant Tracker").withStyle(ChatFormatting.BOLD), hx + 22, wy + 11, TITLE, true);
        g.drawString(font, "Each variant you've caught, species by species, at every location", hx + 22, wy + 22, DIM, false);
        g.fill(hx, wy + HEAD - 2, hr, wy + HEAD - 1, RULE);
        g.fill(hx, wy + HEAD - 2, hx + 32, wy + HEAD - 1, ACCENT);

        // the variants' tabs (how many different species you have in each, out of every species there is)
        tabTip = null;
        int ty = wy + HEAD + 4, tw = (ww - 2 * P - (VARIANTS.size() - 1) * 3) / VARIANTS.size();
        for (int i = 0; i < VARIANTS.size(); i++) {
            Variant t = VARIANTS.get(i);
            int tx = hx + i * (tw + 3);
            boolean on = i == variantAt, hot = !on && in(mouseX, mouseY, tx, ty, tw, TAB_H);
            box(g, tx, ty, tw, TAB_H, on ? ACCENT : hot ? 0xFF34506C : TILE_EDGE, on ? 0xFF1B3450 : hot ? TILE_HOT : TILE);
            if (on) g.fill(tx + 1, ty + TAB_H - 3, tx + tw - 1, ty + TAB_H - 1, t.colour());
            badge(g, t, tx + tw / 2, ty + 5, on ? 0xFFFFFFFF : 0xFFB0B0B0);
            int[] tot = totals(t);
            String prog = tot[0] + "/" + (tot[1] < 0 ? "?" : tot[1]);
            g.drawString(font, prog, tx + tw / 2 - font.width(prog) / 2, ty + 16, on ? TITLE : DIM, on);
            if (in(mouseX, mouseY, tx, ty, tw, TAB_H) && tot[1] >= 0) tabTip = tabTip(t, tot);
        }

        // the locations down the left
        int by = ty + TAB_H + 6, bottom = wy + wh - FOOT;
        int lx = hx, rows = PLACES.size();
        int rowH = Math.max(9, Math.min(15, (bottom - by - 2) / rows));
        box(g, lx, by, listW(), rows * rowH + 2, TILE_EDGE, 0xC00B1724);
        Place place = null;
        for (int i = 0; i < rows; i++) {
            Place p = PLACES.get(i);
            int ry = by + 1 + i * rowH;
            boolean on = p.id().equals(placeAt), hot = !on && in(mouseX, mouseY, lx + 1, ry, listW() - 2, rowH);
            if (on) { place = p; g.fill(lx + 1, ry, lx + listW() - 1, ry + rowH, 0xFF1B3450); g.fill(lx + 1, ry, lx + 3, ry + rowH, ACCENT); }
            else if (hot) g.fill(lx + 1, ry, lx + listW() - 1, ry + rowH, TILE_HOT);
            int is = Math.min(12, rowH - 1);
            if (v.key().equals("candycane")) {
                // the plain card with our own candy cane border on it (the server has no Candy Cane cards)
                g.blit(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/item/customitems/locations/" + p.icon() + ".png"), lx + 5, ry + (rowH - is) / 2, 0f, 0f, is, is, is, is);
                g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/candycane_border/" + p.icon() + ".png"), lx + 5, ry + (rowH - is) / 2, 0f, 0f, is, is, is, is);
            } else g.blit(RenderPipelines.GUI_TEXTURED, locationIcon(v, p), lx + 5, ry + (rowH - is) / 2, 0f, 0f, is, is, is, is);
            List<Species> list = speciesAt(v, p);
            int got = caughtAt(v, p, list);
            int ny = ry + (rowH - 8) / 2 + 1;
            Component name = FoeLocations.styledName(p.name());
            g.drawString(font, name, lx + 20, ny, 0xFFFFFFFF, true);
            String prog = got + "/" + list.size();
            g.drawString(font, prog, lx + listW() - 5 - font.width(prog), ny, got > 0 ? GREEN : OFF, false);
            if (dannypx.foe.config.Configs.hudConfig.variantTrackerPercent.get() && !list.isEmpty()) {
                // how much of the place is done (100% only when every species is in)
                int pct = (int) Math.floor(got * 100.0 / list.size());
                String ps = pct + "%";
                int px = lx + listW() - 5 - font.width(prog) - 4 - font.width(ps);
                // a long name keeps its room: the % goes only where it fits
                if (px > lx + 20 + font.width(name) + 3) g.drawString(font, ps, px, ny, pct >= 100 ? GREEN : DIM, false);
            }
        }
        if (place == null) { place = PLACES.get(1); placeAt = place.id(); }

        // the location's species on the right
        int gx = lx + listW() + 8, gw = hr - gx;
        List<Species> list = speciesAt(v, place);
        boolean comp = VariantTracker.instance().fromComp(v.key(), place.id());
        int got = caughtAt(v, place, list), here = 0;
        for (Species s : list) here += VariantTracker.instance().count(v.key(), place.id(), s.id());
        Component name = FoeLocations.styledName(place.name());
        g.drawString(font, name, gx, by + 1, 0xFFFFFFFF, true);
        badge(g, v, gx + font.width(name) + 6 + badgeWidth(v) / 2, by + 1, 0xFFFFFFFF);
        String sum = list.isEmpty() ? "" : comp ? got + " of " + list.size() + " species" : got + " of " + list.size() + " species   " + here + " caught here";
        g.drawString(font, sum, hr - font.width(sum), by + 1, DIM, false);
        box(g, gx, by + 12, gw, 6, TILE_EDGE, WELL);
        if (!list.isEmpty()) g.fill(gx + 1, by + 13, gx + 1 + Math.round((gw - 2) * got / (float) list.size()), by + 17, GREEN);

        int top = by + 24, cw = (gw - (COLS - 1) * 5) / COLS;
        if (list.isEmpty()) {
            String why = folder(v) == null ? v.name() + " isn't out yet: its fish show here once the server adds them"
                    : "No " + v.name() + " fish live here";
            g.drawString(font, why, gx + gw / 2 - font.width(why) / 2, top + 20, DIM, false);
            return;
        }
        int rowsAll = (list.size() + COLS - 1) / COLS, view = bottom - 4 - top;
        int maxScroll = Math.max(0, rowsAll * (CARD_H + CARD_GAP) - CARD_GAP - view);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        g.enableScissor(gx, top, hr + 1, bottom - 4);
        String f = folder(v);
        Component tip = null;
        editHits.clear();
        for (int k = 0; k < list.size(); k++) {
            Species s = list.get(k);
            int cx = gx + (k % COLS) * (cw + 5), cy = top + (k / COLS) * (CARD_H + CARD_GAP) - (int) scroll;
            if (cy + CARD_H < top || cy > bottom) continue;
            int n = VariantTracker.instance().shown(v.key(), place.id(), s.id());
            boolean caught = VariantTracker.instance().caught(v.key(), place.id(), s.id());
            box(g, cx, cy, cw, CARD_H, caught ? GREEN_EDGE : TILE_EDGE, caught ? GREEN_FILL : TILE);
            if (caught) g.fill(cx + 1, cy, cx + cw - 1, cy + 1, GREEN);
            Identifier pic = pictureOf(f, s.id());
            if (pic != null) g.blit(RenderPipelines.GUI_TEXTURED, pic, cx + 5, cy + 7, 0f, 0f, 16, 16, 16, 16,
                    caught ? 0xFFFFFFFF : 0xFF4A4A4A);
            else g.renderItem(new ItemStack(Items.COD), cx + 5, cy + 7);
            String nm = s.name();
            int room = cw - 30 - (editing ? 30 : 0);
            if (editing) {
                // − and + to correct this one's count
                int bx = cx + cw - 30, byy = cy + 8;
                boolean visible = byy >= top && byy + 14 <= bottom - 4;
                for (int d = 0; d < 2; d++) {
                    int x0 = bx + d * 14;
                    boolean hot = in(mouseX, mouseY, x0, byy, 12, 14);
                    box(g, x0, byy, 12, 14, hot ? 0xFF5AAAFF : TILE_EDGE, hot ? 0xFF1E3A56 : WELL);
                    g.drawCenteredString(font, d == 0 ? "-" : "+", x0 + 6, byy + 3, TITLE);
                    if (visible) editHits.add(new EditHit(x0, byy, 12, 14, s.id(), d == 0 ? -1 : 1));
                }
            }
            if (font.width(nm) > room) {
                if (in(mouseX, mouseY, cx, cy, cw, CARD_H)) tip = Component.literal(nm);
                nm = font.plainSubstrByWidth(nm, room - font.width("…")) + "…";
            }
            g.drawString(font, nm, cx + 25, cy + 6, caught ? TITLE : OFF, caught);
            String line = comp ? (caught ? "x" + n + " total" : n > 0 ? "x" + n + " elsewhere" : "not caught")
                    : caught ? "x" + n : "not caught";
            g.drawString(font, line, cx + 25, cy + 17, caught ? GREEN : 0xFF475868, false);
            if (comp && n > 0 && in(mouseX, mouseY, cx, cy, cw, CARD_H) && tip == null)
                tip = Component.literal(s.name() + ": " + n + " " + v.name() + " caught over every location (from /comp)");
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int th = Math.max(12, view * view / (view + maxScroll));
            int sy = top + (int) ((view - th) * scroll / maxScroll);
            g.fill(hr + 2, top, hr + 4, bottom - 4, WELL);
            g.fill(hr + 2, sy, hr + 4, sy + th, 0xFF34506C);
        }
        if (tip != null) g.setTooltipForNextFrame(font, tip, mouseX, mouseY);
        String foot = CompSyncHandler.instance().status();
        if (editing) foot = "Editing: - and + fix a fish's count";
        else if (foot.isEmpty()) foot = comp ? "From /comp, kept up to date by your catches" : "Counted from your catches";
        int footRoom = (editButton == null ? wx + ww - P : editButton.getX() - 30) - 8 - hx;   // (the % button sits left of Edit)
        if (font.width(foot) > footRoom) foot = font.plainSubstrByWidth(foot, footRoom - font.width("…")) + "…";
        g.drawString(font, foot, hx, wy + wh - FOOT + 10, editing ? 0xFFFFD866 : OFF, false);
        if (tabTip != null) g.setTooltipForNextFrame(font, tabTip, mouseX, mouseY);
    }

    private java.util.List<net.minecraft.util.FormattedCharSequence> tabTip = null;

    /// What a tab's numbers mean: different species, not fish (your all-time stats count fish).
    private java.util.List<net.minecraft.util.FormattedCharSequence> tabTip(Variant v, int[] tot) {
        java.util.List<net.minecraft.util.FormattedCharSequence> out = new java.util.ArrayList<>();
        out.add(Component.literal(v.name()).withStyle(ChatFormatting.BOLD).getVisualOrderText());
        out.add(Component.literal(tot[0] + " of " + tot[1] + " caught as " + v.name() + ", every location added up").getVisualOrderText());
        int fish = fishCaught(v.key());
        if (fish >= 0) out.add(Component.literal(fish + " " + v.name() + " fish caught in all (your all-time stats)").withStyle(ChatFormatting.GRAY).getVisualOrderText());
        out.add(Component.literal("Counts species at each location, not fish: several of one species there count once").withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText());
        return out;
    }

    private static int fishCaught(String variant) {
        try {
            var m = dannypx.foe.handler.store.StatsDataHandler.instance().getStatsData().fishData.get(dannypx.foe.item.FishTagObject.VARIANT);
            if (m == null) return -1;
            var st = m.get(variant);
            return st == null ? 0 : st.amount();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /// A location's icon: the server's picture for this variant there, or the Albino one for variants without
    /// their own.
    private Identifier locationIcon(Variant v, Place p) {
        String set = switch (v.key()) {
            case "melanistic", "trophy", "fabled" -> v.key();
            default -> "albino";
        };
        return Identifier.withDefaultNamespace("textures/item/customitems/locations/" + set + "_" + p.icon() + ".png");
    }

    /// Whether the server's pack has a picture for this badge glyph (one it doesn't draws as a narrow box).
    private boolean hasGlyph(Variant v) {
        return v.glyph() != null && (v.picture() == null || font.width(v.glyph()) > 20);
    }

    private int badgeWidth(Variant v) {
        return hasGlyph(v) ? font.width(v.glyph()) : 60;
    }

    /// The variant's badge, centred on `cx`.
    private void badge(GuiGraphics g, Variant v, int cx, int y, int tint) {
        if (hasGlyph(v)) {
            int w = font.width(v.glyph());
            g.drawString(font, v.glyph(), cx - w / 2, y, tint, false);
        } else {
            g.blit(RenderPipelines.GUI_TEXTURED, v.picture(), cx - 30, y, 0f, 0f, 60, 7, 60, 7, tint);
        }
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    //endregion

    //region Editing (correcting a count by hand)
    private static boolean editing = false;
    private Button editButton;
    private record EditHit(int x, int y, int w, int h, String id, int delta) {}
    private final List<EditHit> editHits = new ArrayList<>();
    //endregion

    //region Clicks
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mx = event.x(), my = event.y();
        if (editing) {
            for (EditHit h : editHits) {
                if (!in(mx, my, h.x(), h.y(), h.w(), h.h())) continue;
                Variant v = VARIANTS.get(variantAt);
                VariantTracker.instance().adjust(v.key(), placeAt, h.id(), h.delta());
                click();
                return true;
            }
        }
        int hx = wx + P, ty = wy + HEAD + 4, tw = (ww - 2 * P - (VARIANTS.size() - 1) * 3) / VARIANTS.size();
        for (int i = 0; i < VARIANTS.size(); i++) {
            if (in(mx, my, hx + i * (tw + 3), ty, tw, TAB_H)) {
                if (variantAt != i) { variantAt = i; scroll = 0; click(); saveView(); }
                return true;
            }
        }
        int by = ty + TAB_H + 6, bottom = wy + wh - FOOT;
        int rowH = Math.max(9, Math.min(15, (bottom - by - 2) / PLACES.size()));
        for (int i = 0; i < PLACES.size(); i++) {
            if (in(mx, my, hx + 1, by + 1 + i * rowH, listW() - 2, rowH)) {
                String id = PLACES.get(i).id();
                if (!id.equals(placeAt)) { placeAt = id; scroll = 0; click(); saveView(); }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= scrollY * (CARD_H + CARD_GAP);
        return true;
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
                .forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }
    //endregion

    /// FOE+'s blue button.
    private static final class Flat extends Button {
        Flat(int x, int y, int w, int h, Component msg, OnPress press) {
            super(x, y, w, h, msg, press, DEFAULT_NARRATION);
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean hot = isHovered();
            box(g, getX(), getY(), width, height, hot ? 0xFF7CC8FF : ACCENT, hot ? 0xFF3A92D6 : 0xFF2A78B8);
            g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + 2, 0x40FFFFFF);
            g.drawCenteredString(Minecraft.getInstance().font, getMessage(), getX() + width / 2, getY() + (height - 8) / 2 + 1, 0xFFFFFFFF);
        }
    }
}
