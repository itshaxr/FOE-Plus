package dannypx.foe.screens;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.store.VariantTracker;
import dannypx.foe.handler.store.VariantTracker.Species;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What the Variant Tracker (TrackerPage), the O menu and the Christmas Event panel show: the variants with their badges, the locations, which
 * species come in a variant at each, their pictures, and how many you have.
 */
public final class VariantBook {
    VariantBook() {}

    /// One variant's tab: its key (on the fish and its textures' folder), name, colour, and badge (a glyph of the
    /// server's font, or FOE+'s own picture until the server has one).
    record Variant(String key, String name, int colour, String glyph, Identifier picture) {
        boolean gigantic() { return key.equals(VariantTracker.GIGANTIC); }
    }

    /// (Frozen and Spooky are left out for now; their catches are still counted.)
    static final List<Variant> VARIANTS = List.of(
            // (a size, not a variant, but /comp has it beside them; the badge is ours)
            new Variant(VariantTracker.GIGANTIC, "Gigantic", 0xFFCC4A4A, null,
                    Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/font/tag/gigantic_badge.png")),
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

    /// Which pictures exist in the server's resource pack (the species a variant comes in), looked up once a screen.
    private final Map<Identifier, Boolean> exists = new HashMap<>();

    private boolean has(Identifier id) {
        return exists.computeIfAbsent(id, k -> Minecraft.getInstance().getResourceManager().getResource(k).isPresent());
    }

    /// The folder the server keeps a variant's fish pictures in: its key, or for one that's new, the likely names.
    String folder(Variant v) {
        // (a gigantic looks like any other of its species)
        if (v.gigantic()) return "normal";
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
    List<Species> speciesAt(Variant v, Place place) {
        if (VariantTracker.instance().fromComp(v.key(), place.id())) return VariantTracker.instance().speciesAt(place.id());
        // every species comes in Candy Cane (the server's pack has all of them): the whole list, as for the others
        if (v.key().equals("candycane") || v.gigantic()) return VariantTracker.instance().speciesAt(place.id());
        String f = folder(v);
        List<Species> out = new ArrayList<>();
        if (f == null) return out;
        for (Species s : VariantTracker.instance().speciesAt(place.id()))
            if (has(fishPicture(f, s.id())) || has(fishPicture(f, VariantTracker.pictureAlias(s.id())))) out.add(s);
        return out;
    }

    /// A location's name as the tracker lists it ("kenai" → "Kenai River"), or null.
    public static String placeName(String id) {
        for (Place p : PLACES) if (p.id().equals(id)) return p.name();
        return null;
    }

    /// {caught, there are} Candy Cane species, counted by name (a fish at two places once), as the tracker's tab and
    /// the Event panel show them.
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

    int caughtAt(Variant v, Place place, List<Species> list) {
        int n = 0;
        for (Species s : list) if (VariantTracker.instance().caught(v.key(), place.id(), s.id())) n++;
        return n;
    }

    /// The fish's picture in this variant, else its normal one (under its own id, else the one the pack uses for
    /// it); null when the pack has none.
    Identifier pictureOf(String folder, String id) {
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
    int[] totals(Variant v) {
        if (folder(v) == null && !VariantTracker.FROM_COMP.contains(v.key())) return new int[]{0, -1};
        int caught = 0, all = 0;
        for (Place p : PLACES) {
            List<Species> list = speciesAt(v, p);
            all += list.size();
            caught += caughtAt(v, p, list);
        }
        return new int[]{caught, all};
    }
    /// A location's icon: the server's picture for this variant there, or the Albino one for variants without
    /// their own.
    Identifier locationIcon(Variant v, Place p) {
        String set = switch (v.key()) {
            case "melanistic", "trophy", "fabled", VariantTracker.GIGANTIC -> v.key();
            default -> "albino";
        };
        return Identifier.withDefaultNamespace("textures/item/customitems/locations/" + set + "_" + p.icon() + ".png");
    }

    /// Whether the server's pack has a picture for this badge glyph (one it doesn't draws as a narrow box).
    private static Font font() {
        return Minecraft.getInstance().font;
    }

    private boolean hasGlyph(Variant v) {
        return v.glyph() != null && (v.picture() == null || font().width(v.glyph()) > 20);
    }

    int badgeWidth(Variant v) {
        return hasGlyph(v) ? font().width(v.glyph()) : v.gigantic() ? 51 : 60;
    }

    /// The variant's badge, centred on `cx`.
    void badge(GuiGraphicsExtractor g, Variant v, int cx, int y, int tint) {
        if (hasGlyph(v)) {
            int w = font().width(v.glyph());
            g.text(font(), v.glyph(), cx - w / 2, y, tint, false);
        } else {
            int w = badgeWidth(v);
            g.blit(RenderPipelines.GUI_TEXTURED, v.picture(), cx - w / 2, y, 0f, 0f, w, 7, w, 7, tint);
        }
    }

    /// How many fish you've caught in a variant (or gigantic) in all, from your all-time stats; -1 when it isn't known.
    static int fishCaught(String variant) {
        try {
            var m = dannypx.foe.handler.store.StatsDataHandler.instance().getStatsData().fishData.get(variant.equals(VariantTracker.GIGANTIC) ? dannypx.foe.item.FishTagObject.FISH_SIZE : dannypx.foe.item.FishTagObject.VARIANT);
            if (m == null) return -1;
            var st = m.get(variant);
            return st == null ? 0 : st.amount();
        } catch (RuntimeException e) {
            return -1;
        }
    }
}
