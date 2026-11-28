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
            // Staff and Designer: STAFF half pink, half blue
            new Custom(UUID.fromString("c118efff-de7d-42ac-bc8b-4012f8871770"), '', '', ''),
            // Builder: BUILDER in yellow
            new Custom(UUID.fromString("352c2cb9-4644-4d31-b548-a1c59922cb68"), '', '', ''));

    private static final FontDescription FONT = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "tags"));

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
        return out;
    }

    /// The tag above a head: one player's tag, so its badge is theirs even on the line over their name (with their
    /// level between).
    public static Component applyTag(Component text) {
        if (text == null) return null;
        Component out = text;
        for (Custom c : CUSTOM) {
            String name = nameOf(c.who());
            if (name == null) continue;
            String all = out.getString();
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
        String all = text.getString();
        if (all.indexOf(c.badge()) < 0) return text;
        Matcher m = named(all, name);
        java.util.Set<Integer> at = new java.util.HashSet<>();
        while (m.find()) {
            // the badge just before the name: only spaces and other badges between them
            int k = m.start() - 1;
            while (k >= 0 && all.charAt(k) != c.badge() && (Character.isWhitespace(all.charAt(k)) || isGlyph(all.charAt(k)))) k--;
            if (k >= 0 && all.charAt(k) == c.badge()) at.add(k);
        }
        if (at.isEmpty()) return text;
        return swap(text, at, clean ? c.clean() : c.full());
    }

    /// The text with the characters at these places made this badge.
    private static Component swap(Component text, java.util.Set<Integer> at, char badge) {
        List<String> pieces = new ArrayList<>();
        List<Style> styles = new ArrayList<>();
        int[] pos = {0};
        text.visit((style, content) -> {
            StringBuilder run = new StringBuilder();
            for (int i = 0; i < content.length(); i++, pos[0]++) {
                if (at.contains(pos[0])) {
                    if (!run.isEmpty()) { pieces.add(run.toString()); styles.add(style); run.setLength(0); }
                    pieces.add(String.valueOf(badge));
                    styles.add(style.withFont(FONT).withColor(ChatFormatting.WHITE));
                } else run.append(content.charAt(i));
            }
            if (!run.isEmpty()) { pieces.add(run.toString()); styles.add(style); }
            return Optional.empty();
        }, Style.EMPTY);
        MutableComponent out = Component.empty();
        for (int i = 0; i < pieces.size(); i++) out.append(Component.literal(pieces.get(i)).setStyle(styles.get(i)));
        return out;
    }

    private static boolean isGlyph(char c) {
        return c >= 0xE000 && c <= 0xF8FF;
    }
}
