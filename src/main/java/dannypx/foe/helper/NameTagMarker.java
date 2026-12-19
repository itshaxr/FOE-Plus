package dannypx.foe.helper;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Optional;
import java.util.regex.Pattern;

/// The gold + shown after the names of players who use FOE+ (only on the name tag above them).
public final class NameTagMarker {
    private NameTagMarker() {}

    /// A 1-pixel space (the smallest there is) between a name and its +, so they never touch.
    /// It lives in FOE+'s own "gap" font and is never bold, which would make it wider.
    public static final Component GAP = Component.literal("\uE001").withStyle(style -> style
            .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "gap"))));

    /// FOE+'s own + : 6x6 pixels with both strokes 2 px thick. The font's bold + was uneven (bold
    /// doubles the glyph sideways, so the upright stroke came out twice as thick as the flat one).
    /// The glyph is white, so it takes whatever colour the style gives it.
    private static final net.minecraft.network.chat.FontDescription PLUS_FONT = new net.minecraft.network.chat.FontDescription.Resource(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "plus"));
    public static final String PLUS_GLYPH = "\uE002";

    /// The + in any colour (RGB): a colour picked on the colour wheel.
    public static Component rgbMarker(int rgb) {
        return plus(rgb & 0xFFFFFF);
    }

    /// The list colour nearest to `rgb` (for FOE+ versions that only know the list).
    public static int nearestListColor(int rgb) {
        int best = 0;
        long bestD = Long.MAX_VALUE;
        for (int i = 0; i < PLUS_COLORS.size(); i++) {
            int c = PLUS_COLORS.get(i).rgb();
            long dr = (c >> 16 & 255) - (rgb >> 16 & 255), dg = (c >> 8 & 255) - (rgb >> 8 & 255), db = (c & 255) - (rgb & 255);
            long d = dr * dr * 3 + dg * dg * 4 + db * db * 2;
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    private static Component plus(int rgb) {
        return plus(rgb, dark(rgb));
    }

    /// A + in this colour. A dark + has no shadow: its shadow is as dark as it is, so the two ran together
    /// into a blob. Whether it has one is decided for the whole +, never part of the way through a gradient
    /// (that looked like it was jumping in size).
    private static Component plus(int rgb, boolean noShadow) {
        int c = textSafe(rgb);
        return Component.literal(PLUS_GLYPH).withStyle(style -> {
            var st = style.withFont(PLUS_FONT).withColor(c);
            return noShadow ? st.withoutShadow() : st;
        });
    }

    /// Too dark for a shadow to show against it.
    static boolean dark(int rgb) {
        int c = rgb & 0xFFFFFF;
        return Math.max(c >> 16 & 255, Math.max(c >> 8 & 255, c & 255)) < 0x30;
    }

    /// Every one of these colours is dark (a gradient only loses its shadow if it's dark the whole way).
    static boolean allDark(int... stops) {
        for (int c : stops) if (!dark(c)) return false;
        return stops.length > 0;
    }

    /// A colour for text that the server's resource pack won't move: its text shader reads near-black colours
    /// (#000000, #000002...) as codes to place text elsewhere, so a black + or swatch came out lower than the name.
    /// Black (or within a hair of it) is drawn as #101010, which looks the same.
    public static int textSafe(int rgb) {
        int c = rgb & 0xFFFFFF;
        return Math.max(c >> 16 & 255, Math.max(c >> 8 & 255, c & 255)) < 0x10 ? 0x101010 : c;
    }

    private static final Component FOE_PLUS_MARKER = plus(0xFFAA00);

    /// The tab list's + : a size smaller (5x5) and two pixels from the name, to sit neatly in the list's small rows.
    private static final net.minecraft.network.chat.FontDescription PLUS_SMALL_FONT = new net.minecraft.network.chat.FontDescription.Resource(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "plus_small"));
    /// A one-pixel space, for lining things up to the pixel.
    public static final Component GAP_ONE = Component.literal("\uE001").withStyle(style -> style
            .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "gap_one"))));

    /// `icon` padded with one-pixel spaces to `width` pixels, so words after icons of different
    /// widths (♣ and ⚓) start at the same place. Unpadded when the font isn't there (tests).
    public static Component padIcon(Component icon, int width) {
        net.minecraft.network.chat.MutableComponent out = Component.empty().append(icon);
        try {
            int have = net.minecraft.client.Minecraft.getInstance().font.width(icon);
            for (int i = have; i < width; i++) out.append(GAP_ONE);
        } catch (Throwable ignored) {
            // no font yet
        }
        return out;
    }

    /// The game's own ♣ in one colour (5 by 6, the size {@link #anchor} is drawn to).
    public static Component club(int color) {
        return Component.literal("♣").withColor(color);
    }

    /// A ⚓ the same size and place as the game's ♣ (its own ⚓ is bigger), in one colour.
    public static Component anchor(int color) {
        return iconGlyph("\uE023", color);
    }

    private static Component iconGlyph(String glyph, int color) {
        return Component.literal(glyph).withStyle(style -> style.withColor(color)
                .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "clover"))));
    }

    /// The width of the widest of these, in pixels (0 without a font).
    public static int widest(String... texts) {
        try {
            int w = 0;
            for (String t : texts) w = Math.max(w, net.minecraft.client.Minecraft.getInstance().font.width(t));
            return w;
        } catch (Throwable e) {
            return 0;
        }
    }

    /// FOE+'s green four-leaf clover icon (font fishonmcextras:clover), drawn in its own colours.
    public static Component clover() {
        return Component.literal("\uE020").withStyle(style -> style.withColor(0xFFFFFF)
                .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "clover"))));
    }

    /// The same clover in one colour (the Luck colour, say).
    public static Component clover(int color) {
        return Component.literal("\uE021").withStyle(style -> style.withColor(color)
                .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "clover"))));
    }

    /// The width of the widest of these, in pixels (0 without a font).
    public static int widest(Component... texts) {
        try {
            int w = 0;
            for (Component t : texts) w = Math.max(w, net.minecraft.client.Minecraft.getInstance().font.width(t));
            return w;
        } catch (Throwable e) {
            return 0;
        }
    }

    public static final Component GAP_WIDE = Component.literal("\uE001").withStyle(style -> style
            .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "gap_wide"))));

    /// The same + in the tab list's smaller size.
    public static Component small(Component marker) {
        return marker.copy().withStyle(style -> style.withFont(PLUS_SMALL_FONT));
    }

    /// Puts a + right after the first FOE+ user's name in the name tag, keeping every other part
    /// (colours, fonts, the line below) exactly as the server sent it. 
    public static Component insertAfterName(Component original, Pattern names) {
        java.util.regex.Matcher m = names.matcher(DuoBadge.visible(original));
        if (!m.find()) return original;
        return insertAt(original, m.end(), FOE_PLUS_MARKER);
    }

    /// The developer's + : bold, cycling through the rainbow (one full turn every 3 seconds).
    public static Component devMarker(long nowMs) {
        float hue = (nowMs % 3000L) / 3000f;
        int rgb = net.minecraft.util.Mth.hsvToRgb(hue, 0.85f, 1f);
        return plus(rgb);
    }

    /// A + that moves between two colours and back (one full sweep every 3 seconds, easing at each end).
    /// The same through any number of colours (there and back, a full turn every 3 seconds).
    public static Component gradientMarker(int[] stops, long nowMs) {
        float t = (float) (0.5 - 0.5 * Math.cos((nowMs % 3000L) / 3000.0 * 2 * Math.PI));
        return plus(colourAt(stops, t), allDark(stops));
    }

    /// The colour a fraction `t` (0 to 1) along these colours, evenly spaced.
    public static int colourAt(int[] stops, double t) {
        if (stops.length == 1) return stops[0];
        double pos = Math.max(0, Math.min(1, t)) * (stops.length - 1);
        int i = Math.min(stops.length - 2, (int) Math.floor(pos));
        double f = pos - i;
        int a = stops[i], b = stops[i + 1];
        int r = (int) Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * f);
        int g = (int) Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * f);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * f);
        return r << 16 | g << 8 | bl;
    }

    public static Component gradientMarker(int from, int to, long nowMs) {
        float t = (float) (0.5 - 0.5 * Math.cos((nowMs % 3000L) / 3000.0 * 2 * Math.PI));
        int r = Math.round((from >> 16 & 255) + ((to >> 16 & 255) - (from >> 16 & 255)) * t);
        int g = Math.round((from >> 8 & 255) + ((to >> 8 & 255) - (from >> 8 & 255)) * t);
        int b = Math.round((from & 255) + ((to & 255) - (from & 255)) * t);
        return plus(r << 16 | g << 8 | b, allDark(from, to));
    }

    /// Puts the developer's rainbow + right after their name (a whole-word match), or returns the
    /// tag unchanged when their name isn't in it.
    public static Component insertDevMarker(Component original, String devName, long nowMs) {
        return insertAfter(original, devName, devMarker(nowMs));
    }

    /// Colours players can pick for their + (O menu). Green is the beta testers' and rainbow the
    /// developer's, so neither is in the list. Index 0 (gold) is the default.
    public record PlusColor(String name, int rgb) {}
    public static final java.util.List<PlusColor> PLUS_COLORS = java.util.List.of(
            new PlusColor("Gold", 0xFFAA00), new PlusColor("Yellow", 0xFFFF55), new PlusColor("Orange", 0xFF8A1F),
            new PlusColor("Red", 0xFF5555), new PlusColor("Dark Red", 0xAA0000), new PlusColor("Pink", 0xFF77CC),
            new PlusColor("Light Purple", 0xFF55FF), new PlusColor("Dark Purple", 0xAA00AA), new PlusColor("Blue", 0x5555FF),
            new PlusColor("Dark Blue", 0x0000AA), new PlusColor("Aqua", 0x55FFFF), new PlusColor("Dark Aqua", 0x00AAAA),
            new PlusColor("Dark Green", 0x00AA00), new PlusColor("White", 0xFFFFFF), new PlusColor("Gray", 0xAAAAAA),
            new PlusColor("Dark Gray", 0x555555));

    /// Colour value meaning "my special +" (rainbow for the developer, green for beta testers).
    /// -1 means nothing picked yet, which is the special + for them and gold for everyone else.
    public static final int SPECIAL = 16;

    public static boolean isListColor(int index) {
        return index >= 0 && index < PLUS_COLORS.size();
    }

    public static PlusColor plusColor(int index) {
        return PLUS_COLORS.get(index >= 0 && index < PLUS_COLORS.size() ? index : 0);
    }

    /// A FOE+ user's + in their chosen colour.
    public static Component colorMarker(int index) {
        int rgb = plusColor(index).rgb();
        return plus(rgb);
    }

    /// A beta tester's + : bold green.
    public static final Component BETA_MARKER = plus(0x55FF55);

    /// Puts {@code marker} right after {@code name} (a whole-word match), or returns the tag
    /// unchanged when the name isn't in it.
    public static Component insertAfter(Component original, String name, Component marker) {
        if (name == null || name.isEmpty()) return original;
        java.util.regex.Matcher m = wordPattern(name).matcher(DuoBadge.visible(original));
        if (!m.find()) return original;
        return insertAt(original, m.end(), marker);
    }

    /// The marker right after the name in a line (the tab list's "rank badge name"), or at its end when the name isn't
    /// found in it.
    public static Component afterName(Component original, String name, Component marker) {
        return afterName(original, name, marker, GAP);
    }

    /// The same with this space between the name and the marker.
    public static Component afterName(Component original, String name, Component marker, Component gap) {
        java.util.regex.Matcher m = name == null || name.isEmpty() ? null : wordPattern(name).matcher(DuoBadge.visible(original));
        if (m != null && m.find()) return insertAt(original, m.end(), marker, gap);
        return Component.empty().append(original).append(gap).append(marker);
    }

    /// A name as a whole word, made once per name (the tab list asks for every player, every frame).
    private static final java.util.Map<String, Pattern> WORDS = new java.util.concurrent.ConcurrentHashMap<>();

    static Pattern wordPattern(String name) {
        if (WORDS.size() > 512) WORDS.clear();
        return WORDS.computeIfAbsent(name, n -> Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(n) + "(?![A-Za-z0-9_])"));
    }

    private static Component insertAt(Component original, int end, Component marker) {
        return insertAt(original, end, marker, GAP);
    }

    private static Component insertAt(Component original, int end, Component marker, Component gap) {
        MutableComponent out = Component.empty();
        int[] offset = {0};
        boolean[] done = {false};
        original.visit((style, text) -> {
            int start = offset[0];
            int stop = start + text.length();
            if (!done[0] && end > start && end <= stop) {
                out.append(Component.literal(text.substring(0, end - start)).withStyle(style));
                out.append(gap);
                out.append(marker);
                if (end < stop) out.append(Component.literal(text.substring(end - start)).withStyle(style));
                done[0] = true;
            } else {
                out.append(Component.literal(text).withStyle(style));
            }
            offset[0] = stop;
            return Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

}
