package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.logic.LoggerHandler;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * How each of FOE+'s own HUD panels looks, as set in the HUD Editor: line spacing, padding, the box's colour and
 * see-through-ness, the border's and title's colours, the text alignment, a picture by the title, and the lines
 * you've hidden. Kept per panel in config/fishonmcextras/hud_looks.json. A panel nobody has edited looks as it
 * always did.
 */
public final class HudLooks {
    private HudLooks() {}

    /// One panel's look. The defaults are the panels' own look.
    public static final class Look {
        /// Extra pixels between lines (the panels' own is 2).
        public int lineSpacing = 2;
        /// Extra room inside the box, all round.
        public int padding = 0;
        /// The box colour (RGB) and how solid it is (0-100; -1: the panel's own setting).
        public int boxColor = 0x000000;
        public int opacity = -1;
        /// The border tint (white: the border's own colours) and the title's colour (-1: its own).
        public int borderColor = 0xFFFFFF;
        public int titleColor = -1;
        /// AUTO, LEFT, CENTER or RIGHT.
        public String align = "AUTO";
        /// An item shown by the title ("minecraft:cod"), or "" for none.
        public String picture = "";
        /// The title in your own words ("" for the panel's own), and the lines laid out in columns (names on the
        /// left, numbers lined up on the right) instead of as sentences.
        public String title = "";
        /// No title at all: no name on its border (nor as its first line).
        public boolean noTitle = false;
        public boolean columns = false;
        /// Its lines split into two columns side by side (half on the left, the rest on the right), for HUDs of many
        /// short lines (the quests).
        public boolean twoColumns = false;
        /// With HUDs inside it: its pictures (the pet and its item) beside its text, as when it's on its own, instead
        /// of in a row under its title.
        public boolean iconsBeside = false;
        /// On its own: its pictures in a row under its title, the narrow way, instead of beside its text.
        public boolean iconsAbove = false;
        /// Your own picture in the box (a file in config/fishonmcextras/hud_images, "" for none): its size (percent of
        /// the box's width), where it sits (percent across and down the room left), how solid it is, whether it goes
        /// over the text or behind it, and whether it fills the whole box (a background).
        public String image = "";
        public int imageSize = 30;
        public int imageX = 100;
        public int imageY = 0;
        public int imageOpacity = 100;
        public boolean imageInFront = false;
        public boolean imageFill = false;
        /// Which way it widens for a longer line: "AUTO" (by the side of the screen it's dropped on), or as picked in
        /// Move HUDs: "RIGHT", "BOTH" or "LEFT".
        public String widens = "AUTO";
        /// The side its lines and pictures are on ("LEFT" or "RIGHT") when that isn't the side it's held by, or "".
        public String side = "";
        /// The lines you've hidden, by their label (see {@link #key}).
        public List<String> hidden = new ArrayList<>();
        /// This HUD's own style ("DEFAULT": the one picked for every HUD in Customize, "FOE_PLUS" or "FOE_R"), and
        /// whether it has its border (off: just the box, its title as the first line).
        public String style = "DEFAULT";
        public boolean border = true;
        /// The border: "DEFAULT" (as Info panel border style says for every HUD: none when that's Off), "ON" (always,
        /// in that style, or Clean rounded when it's Off) or "OFF". Null in older saves: from {@link #border}.
        public String frame = null;
        /// Its rarity badges: "DEFAULT" (as Short rarity badges says for every HUD), "SHORT" or "FULL".
        public String badges = "DEFAULT";
        /// Decorations on its corners (FOECollab's flair): a picture's name for each, "" for none.
        public String flairTopLeft = "", flairTopRight = "", flairBottomLeft = "", flairBottomRight = "";

        public boolean hasFlair() {
            return !(flairTopLeft == null || flairTopLeft.isEmpty()) || !(flairTopRight == null || flairTopRight.isEmpty())
                    || !(flairBottomLeft == null || flairBottomLeft.isEmpty()) || !(flairBottomRight == null || flairBottomRight.isEmpty());
        }

        public String frameMode() {
            if (frame != null) return frame;
            return border ? "DEFAULT" : "OFF";
        }

        public boolean isDefault() {
            return lineSpacing == 2 && padding == 0 && boxColor == 0 && opacity == -1 && borderColor == 0xFFFFFF
                    && titleColor == -1 && "AUTO".equals(align) && picture.isEmpty() && hidden.isEmpty()
                    && (title == null || title.isEmpty()) && !noTitle && !columns && !twoColumns && !iconsBeside && !iconsAbove && (image == null || image.isEmpty())
                && (style == null || "DEFAULT".equals(style)) && "DEFAULT".equals(frameMode()) && !hasFlair()
                && (badges == null || "DEFAULT".equals(badges)) && (widens == null || "AUTO".equals(widens)) && (side == null || side.isEmpty());
        }

        /// Whether its lines and pictures are on the right, for a HUD held by its right side (`held`) or not.
        public boolean onRight(boolean held) {
            return side == null || side.isEmpty() ? held : "RIGHT".equals(side);
        }

        public dannypx.foe.type.TextAlign textAlign() {
            try {
                return dannypx.foe.type.TextAlign.valueOf(align);
            } catch (IllegalArgumentException e) {
                return dannypx.foe.type.TextAlign.AUTO;
            }
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Map<String, Look> looks = null;
    private static final Look DEFAULT = new Look();

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("hud_looks.json");
    }

    private static Map<String, Look> all() {
        if (looks != null) return looks;
        looks = new HashMap<>();
        try {
            Path f = file();
            if (Files.exists(f)) {
                Map<String, Look> read = GSON.fromJson(Files.readString(f), new TypeToken<Map<String, Look>>() {}.getType());
                if (read != null) looks.putAll(read);
                // All-Time Stats' lines lost their "Total" (1.1.4): lines hidden by the old label stay hidden
                Look stats = looks.get("StatsPanelElement");
                if (stats != null && stats.hidden != null)
                    stats.hidden.replaceAll(k -> k != null && k.startsWith("total ") ? k.substring(6) : k);
            }
        } catch (IOException | RuntimeException e) {
            LoggerHandler.error(e);
        }
        return looks;
    }

    /// The look for a panel (by its id), never null; the panels' own look when unedited.
    public static Look get(String panel) {
        Look l = all().get(panel);
        return l == null ? DEFAULT : l;
    }

    /// Whether which way it widens is left to FOE+ (not picked in Move HUDs).
    public static boolean auto(String panel) {
        String w = get(panel).widens;
        return w == null || w.equals("AUTO");
    }

    /// Whether a HUD with pictures has them in a row under its title (narrow) rather than beside its text (wide):
    /// `joined`, with HUDs inside it, and on its own each have their own say.
    public static boolean narrow(String panel, boolean joined) {
        return joined ? !get(panel).iconsBeside : get(panel).iconsAbove;
    }

    /// The look to edit for a panel: made (and remembered) when needed.
    public static Look edit(String panel) {
        return all().computeIfAbsent(panel, p -> new Look());
    }

    public static void setNarrow(String panel, boolean joined, boolean narrow) {
        Look l = edit(panel);
        if (joined) l.iconsBeside = !narrow;
        else l.iconsAbove = narrow;
        // (its few lines in two columns made it very long)
        l.twoColumns = false;
        save();
    }

    public static void reset(String panel) {
        Look l = all().get(panel);
        if (l != null) {
            // the same object, so the editor keeps editing what's shown (which way it widens is Move HUDs' to say)
            String widens = l.widens;
            copyInto(new Look(), l);
            l.widens = widens;
        }
        save();
    }

    private static void copyInto(Look from, Look to) {
        to.lineSpacing = from.lineSpacing; to.padding = from.padding; to.boxColor = from.boxColor; to.opacity = from.opacity;
        to.borderColor = from.borderColor; to.titleColor = from.titleColor; to.align = from.align; to.picture = from.picture;
        to.title = from.title; to.noTitle = from.noTitle; to.columns = from.columns; to.twoColumns = from.twoColumns; to.iconsBeside = from.iconsBeside; to.iconsAbove = from.iconsAbove; to.hidden = new ArrayList<>(from.hidden);
        to.image = from.image; to.imageSize = from.imageSize; to.imageX = from.imageX; to.imageY = from.imageY;
        to.imageOpacity = from.imageOpacity; to.imageInFront = from.imageInFront; to.imageFill = from.imageFill;
        to.style = from.style; to.border = from.border; to.frame = from.frame; to.badges = from.badges; to.widens = from.widens; to.side = from.side;
        to.flairTopLeft = from.flairTopLeft; to.flairTopRight = from.flairTopRight;
        to.flairBottomLeft = from.flairBottomLeft; to.flairBottomRight = from.flairBottomRight;
    }

    //region Share codes
    /// The edited looks, for a share code. `full`: as they are (a backup); else without your own pictures (a picture
    /// is a file on your computer, so the person you share with wouldn't have it).
    public static com.google.gson.JsonObject shareExport(boolean full) {
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        com.google.gson.JsonObject start = GSON.toJsonTree(new Look()).getAsJsonObject();
        java.util.Set<String> pictures = java.util.Set.of("image", "imageSize", "imageX", "imageY", "imageOpacity", "imageInFront", "imageFill");
        all().forEach((k, v) -> {
            if (v.isDefault()) return;
            com.google.gson.JsonObject j = GSON.toJsonTree(v).getAsJsonObject();
            if (!full) {
                // only what differs from a panel's own look (shorter codes), and never your own pictures
                for (String f : new java.util.ArrayList<>(j.keySet()))
                    if (pictures.contains(f) || java.util.Objects.equals(j.get(f), start.get(f))) j.remove(f);
                if (j.isEmpty()) return;
            }
            out.add(k, j);
        });
        return out;
    }

    /// Puts in the looks from a share code: every panel's look becomes the code's (a panel it doesn't have, its own
    /// look). Your own pictures stay on your panels unless the code is a backup with its own (`full`).
    public static void shareImport(com.google.gson.JsonObject in, boolean full) {
        Map<String, Look> now = all();
        java.util.Set<String> keys = new java.util.HashSet<>(now.keySet());
        if (in != null) keys.addAll(in.keySet());
        for (String k : keys) {
            Look target = edit(k);
            Look keep = new Look();
            copyInto(target, keep);
            Look from = new Look();
            if (in != null && in.has(k)) {
                try {
                    Look read = GSON.fromJson(in.get(k), Look.class);
                    if (read != null) { copyInto(read, from); if (from.hidden == null) from.hidden = new ArrayList<>(); }
                } catch (RuntimeException ignored) {
                    // that panel keeps its own look
                }
            }
            if (!full) {
                from.image = keep.image; from.imageSize = keep.imageSize; from.imageX = keep.imageX; from.imageY = keep.imageY;
                from.imageOpacity = keep.imageOpacity; from.imageInFront = keep.imageInFront; from.imageFill = keep.imageFill;
            }
            copyInto(from, target);
            target.flairTopLeft = from.flairTopLeft; target.flairTopRight = from.flairTopRight;
            target.flairBottomLeft = from.flairBottomLeft; target.flairBottomRight = from.flairBottomRight;
        }
        save();
    }
    //endregion

    /// The looks as a code has them, to look at ({@link #swap}): your own pictures stay, as they would.
    public static Map<String, Look> viewOf(com.google.gson.JsonObject in) {
        Map<String, Look> out = new HashMap<>();
        java.util.Set<String> keys = new java.util.HashSet<>(all().keySet());
        if (in != null) keys.addAll(in.keySet());
        for (String k : keys) {
            Look l = new Look(), mine = all().get(k);
            try {
                Look read = in != null && in.has(k) ? GSON.fromJson(in.get(k), Look.class) : null;
                if (read != null) {
                    copyInto(read, l);
                    if (l.hidden == null) l.hidden = new ArrayList<>();
                }
            } catch (RuntimeException ignored) {
                // that one as it starts
                l = new Look();
            }
            Look from = mine != null ? mine : new Look();
            l.image = from.image; l.imageSize = from.imageSize; l.imageX = from.imageX; l.imageY = from.imageY;
            l.imageOpacity = from.imageOpacity; l.imageInFront = from.imageInFront; l.imageFill = from.imageFill;
            out.put(k, l);
        }
        return out;
    }

    /// Puts other looks in place (never saved) and returns the ones that were there, to put back.
    public static Map<String, Look> swap(Map<String, Look> to) {
        Map<String, Look> was = all();
        looks = to;
        return was;
    }

    /// Writes the edited looks. Unedited ones are left out of the file but kept in memory: the HUD Editor holds on
    /// to the look it's changing, and dropping it here would leave its next changes (the name you're typing) going
    /// nowhere.
    /// Goes up with every change you make to how a HUD looks or what's joined, so a box takes its new size at once.
    private static int changes = 0;

    public static int changes() {
        return changes;
    }

    public static void changed() {
        changes++;
    }

    public static void save() {
        changed();
        try {
            Map<String, Look> out = new java.util.TreeMap<>();
            all().forEach((k, v) -> { if (!v.isDefault()) out.put(k, v); });
            Path f = file();
            Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, GSON.toJson(out));
        } catch (IOException e) {
            LoggerHandler.error(e);
        }
    }

    /// A line's label, what hiding goes by: its words up to the first number or colon ("Total Pets",
    /// "Fish/Hour", "Location"), lower case. The same line keeps its label as its numbers change.
    public static String key(String text) {
        String t = text == null ? "" : text.strip();
        int cut = t.length();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isDigit(c) || c == ':') { cut = i; break; }
        }
        String k = t.substring(0, cut).strip();
        if (k.isEmpty()) k = t.length() > 16 ? t.substring(0, 16) : t;
        return k.toLowerCase(Locale.ROOT);
    }

    /// Each line's label, as {@link #key}, but where several lines share one (eight "Epic 3/30" quests) the second on
    /// are told apart by their place ("epic #2"), so each can be hidden on its own. Blank lines get null.
    public static List<String> keys(List<String> texts) {
        List<String> out = new ArrayList<>(texts.size());
        Map<String, Integer> seen = new java.util.HashMap<>();
        for (String t : texts) {
            if (t == null || t.isBlank()) { out.add(null); continue; }
            String k = key(t);
            int n = seen.merge(k, 1, Integer::sum);
            out.add(n == 1 ? k : k + " #" + n);
        }
        return out;
    }
}
