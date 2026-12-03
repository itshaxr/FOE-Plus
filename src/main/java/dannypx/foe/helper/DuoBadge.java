package dannypx.foe.helper;

import dannypx.foe.FishOnMCExtras;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Players with their own look for their rank badge, wherever it's in front of their name (chat, the tab list, the tag
 * above their head): a staff member who is a designer too gets the STAFF badge (or the clean "S") half Designer pink,
 * half Staff blue; a builder gets the BUILDER badge (or the clean "B") in yellow.
 */
public final class DuoBadge {
    private DuoBadge() {}

    /// One player's own badge: the server's badge it takes the place of, and FOE+'s clean square and full badge for it.
    record Custom(UUID who, char badge, char clean, char full) {}

    static final List<Custom> CUSTOM = List.of(
            // Builder: BUILDER in yellow
            new Custom(UUID.fromString("352c2cb9-4644-4d31-b548-a1c59922cb68"), '', '', ''));

    private static final FontDescription FONT = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "tags"));

    /// A badge drawn column by column (FOE+'s tags font): each column of its background in its own colour, then the
    /// white letters over them. Full is the server's wide badge, clean the 9-pixel lettered square; `fullBack` steps
    /// back over the full badge's columns to draw its letters.
    record Pieces(int fullCols, char fullCol, char fullLetters, char fullBack, int cleanCols, char cleanCol, char cleanLetters) {}

    /// The Manager badge (44 pixels) and the STAFF badge (32 pixels).
    static final Pieces MANAGER = new Pieces(44, '\uE940', '\uE980', '\uE991', 9, '\uE970', '\uE981');
    static final Pieces STAFF = new Pieces(32, '\uEA00', '\uEA40', '\uEA50', 9, '\uEA30', '\uEA41');
    static final Pieces ADMIN = new Pieces(33, '\uEA60', '\uEAA0', '\uEAB0', 9, '\uEA90', '\uEAA1');

    /// A player whose badge moves between two colours: the server's badge it takes the place of, {from, to}, and the
    /// badge's pieces.
    record Moving(UUID who, char badge, int[] colours, Pieces pieces) {}

    static final List<Moving> MOVING = List.of(
            // Manager: Manager red to Admiral purple and back (the server's own badge colours), sliding across it
            new Moving(UUID.fromString("b1232dd4-845e-45d0-bb86-b3bfdca0c543"), '\uF023', new int[]{0xE54B5D, 0xAD3BE2}, MANAGER),
            // Staff and Designer: STAFF in Staff blue with Designer pink sliding across it, the same way
            new Moving(UUID.fromString("c118efff-de7d-42ac-bc8b-4012f8871770"), '\uF024', new int[]{0x3D7CE0, 0xF15BB5}, STAFF),
            // Admin, Lead Designer and Designer: ADMIN through Admin red, Lead Designer magenta and Designer pink
            new Moving(UUID.fromString("f0ad633e-c54c-4af6-8ade-bd49286116b1"), '\uF022', new int[]{0xD04D44, 0xBB3999, 0xFF5BE9}, ADMIN));

    private static final char STEP_BACK = '\uE990', FULL_PAD = '\uE992', CLEAN_BACK = '\uE993', CLEAN_PAD = '\uE994';

    /// The moving badge as it is now: a gradient from one colour to the other across it, sliding along (a full turn
    /// every 3 seconds). Takes as much room as the server's badge.
    public static Component movingBadge(boolean clean, int from, int to, long nowMs) {
        return movingBadge(MANAGER, clean, new int[]{from, to}, nowMs);
    }

    public static Component movingBadge(Pieces p, boolean clean, int[] colours, long nowMs) {
        int n = clean ? p.cleanCols() : p.fullCols();
        char col = clean ? p.cleanCol() : p.fullCol();
        MutableComponent out = Component.empty();
        Style base = Style.EMPTY.withFont(FONT).withShadowColor(0).withBold(false).withItalic(false);
        for (int i = 0; i < n; i++) {
            double t = 0.5 - 0.5 * Math.cos(2 * Math.PI * ((nowMs % 3000L) / 3000.0 - i / (2.0 * n)));
            out.append(Component.literal(String.valueOf((char) (col + i))).setStyle(base.withColor(NameTagMarker.colourAt(colours, t))));
            out.append(Component.literal(String.valueOf(STEP_BACK)).setStyle(base));
        }
        out.append(Component.literal(String.valueOf(clean ? CLEAN_BACK : p.fullBack())).setStyle(base));
        out.append(Component.literal(String.valueOf(clean ? p.cleanLetters() : p.fullLetters())).setStyle(base.withColor(0xFFFFFF)));
        out.append(Component.literal(String.valueOf(clean ? CLEAN_PAD : FULL_PAD)).setStyle(base));
        return out;
    }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    /// A player's name now, from the player list (or yours, if it's you), or null when they aren't online.
    static String nameOf(UUID who) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return null;
        if (mc.player != null && who.equals(mc.player.getUUID())) return mc.player.getGameProfile().name();
        if (mc.getConnection() == null) return null;
        var info = mc.getConnection().getPlayerInfo(who);
        return info == null ? null : info.getProfile().name();
    }

    /// The names of these players who are online (the name tags are built again when this changes).
    public static String name() {
        StringBuilder out = new StringBuilder();
        for (Custom c : CUSTOM) out.append(nameOf(c.who())).append('|');
        for (Moving m : MOVING) out.append(nameOf(m.who())).append('|');
        return out.toString();
    }

    /// The text with each such player's badge in front of their name in their own look (`clean`: the lettered square).
    public static Component apply(Component text, boolean clean) {
        if (text == null) return null;
        Component out = text;
        for (Custom c : CUSTOM) {
            String name = nameOf(c.who());
            if (name != null) out = apply(out, c, name, clean);
        }
        long now = System.currentTimeMillis();
        for (Moving m : MOVING) {
            String name = nameOf(m.who());
            if (name == null) continue;
            java.util.Set<Integer> at = badgeBefore(visible(out), m.badge(), name);
            if (!at.isEmpty()) out = swap(out, at, () -> movingBadge(m.pieces(), clean, m.colours(), now));
        }
        return out;
    }

    /// The tag above a head: one player's tag, so its badge is theirs even on the line over their name (with their
    /// level between).
    public static Component applyTag(Component text) {
        if (text == null) return null;
        Component out = text;
        long now = System.currentTimeMillis();
        for (Moving m : MOVING) {
            String name = nameOf(m.who());
            if (name == null) continue;
            String all = visible(out);
            if (all.indexOf(m.badge()) < 0 || !named(all, name).find()) continue;
            java.util.Set<Integer> at = new java.util.HashSet<>();
            for (int i = 0; i < all.length(); i++) if (all.charAt(i) == m.badge()) at.add(i);
            out = swap(out, at, () -> movingBadge(m.pieces(), false, m.colours(), now));
        }
        for (Custom c : CUSTOM) {
            String name = nameOf(c.who());
            if (name == null) continue;
            String all = visible(out);
            if (all.indexOf(c.badge()) < 0 || !named(all, name).find()) continue;
            java.util.Set<Integer> at = new java.util.HashSet<>();
            for (int i = 0; i < all.length(); i++) if (all.charAt(i) == c.badge()) at.add(i);
            out = swap(out, at, c.full());
        }
        return out;
    }

    private static Matcher named(String all, String name) {
        return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])").matcher(all);
    }

    /// Package-private for tests: the same, for one player with a known name.
    static Component apply(Component text, Custom c, String name, boolean clean) {
        java.util.Set<Integer> at = badgeBefore(visible(text), c.badge(), name);
        if (at.isEmpty()) return text;
        return swap(text, at, clean ? c.clean() : c.full());
    }

    /// Where this badge sits just before the player's name (only spaces and other badges between them).
    private static java.util.Set<Integer> badgeBefore(String all, char badge, String name) {
        java.util.Set<Integer> at = new java.util.HashSet<>();
        if (all.indexOf(badge) < 0) return at;
        Matcher m = named(all, name);
        while (m.find()) {
            int k = m.start() - 1;
            while (k >= 0 && all.charAt(k) != badge && (Character.isWhitespace(all.charAt(k)) || isGlyph(all.charAt(k)))) k--;
            if (k >= 0 && all.charAt(k) == badge) at.add(k);
        }
        return at;
    }

    /// The text as {@link #swap} walks it, piece by piece. Places are counted in this, never in getString(): a
    /// player head or other picture in the line counts in getString() but isn't a piece here, so places found in
    /// getString() landed a few letters late, on the message ("good" became "g[S]od").
    static String visible(Component text) {
        StringBuilder all = new StringBuilder();
        text.visit((style, content) -> {
            all.append(content);
            return Optional.empty();
        }, Style.EMPTY);
        return all.toString();
    }

    /// The text with the characters at these places made this badge.
    private static Component swap(Component text, java.util.Set<Integer> at, char badge) {
        return swap(text, at, () -> Component.literal(String.valueOf(badge)).setStyle(Style.EMPTY.withFont(FONT).withColor(ChatFormatting.WHITE)));
    }

    /// The text with the characters at these places made into what `badge` gives (keeping the rest's own styles).
    private static Component swap(Component text, java.util.Set<Integer> at, java.util.function.Supplier<Component> badge) {
        MutableComponent out = Component.empty();
        int[] pos = {0};
        text.visit((style, content) -> {
            StringBuilder run = new StringBuilder();
            for (int i = 0; i < content.length(); i++, pos[0]++) {
                if (at.contains(pos[0])) {
                    if (!run.isEmpty()) { out.append(Component.literal(run.toString()).setStyle(style)); run.setLength(0); }
                    out.append(badge.get());
                } else run.append(content.charAt(i));
            }
            if (!run.isEmpty()) out.append(Component.literal(run.toString()).setStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    private static boolean isGlyph(char c) {
        return c >= 0xE000 && c <= 0xF8FF;
    }
}
