package dannypx.foe.helper;

import dannypx.foe.FishOnMCExtras;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * FOE's "clean" tags: redraws the server's rank and rarity tag glyphs as compact coloured squares
 * with a letter, using this mod's own {@code fishonmcextras:tags} font. The server resource pack
 * overrides the default font, but it can't override a font only this mod defines, so the glyph
 * stays the same and only the font drawing it changes. Ported from FOECollab's SimpleTagFont (AGPL-3.0).
 */
public final class SimpleTagFont {
    private SimpleTagFont() {}

    private static final FontDescription FONT = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "tags"));

    /// Player ranks (staff and the angler → admiral progression).
    private static final Set<Integer> RANK_CHARS = Set.of(
            0xF021, 0xF022, 0xF023, 0xF024, 0xF026, 0xF027, // owner, admin, manager, staff, designer, builder
            0xF028, 0xF029, 0xF030, 0xF031, 0xF032,         // admiral, captain, mariner, sailor, angler
            0xF066, 0xF088, 0xF218);                        // media, community manager, social media

    /// Item rarity and event-variant tags.
    private static final Set<Integer> RARITY_CHARS = Set.of(
            0xF033, 0xF034, 0xF035, 0xF036, 0xF037,         // common … mythical
            0xF092, 0xF098, 0xF102, 0xF179);                // special, alternate, spooky, frozen

    /// An Admiral who picked their own colour: the server draws their tag as a row of 1-pixel strips in that colour
    /// (U+F210, each followed by a step back) and the word on top (U+F209).
    private static final char STRIP = '\uF210', ADMIRAL_WORD = '\uF209';
    /// FOE+'s clean square for it: the box in their colour, a step back, and the white "A" over it.
    private static final char TINT_BOX = '\uE930', BACK = '\uE932', ADMIRAL_A = '\uE931';

    private static boolean isStep(char c) {
        return c >= '\uEEE0' && c <= '\uEEEF';
    }

    /// Returns {@code text} with the chosen tag glyphs drawn in the clean font (unchanged if none).
    public static Component apply(Component text, boolean ranks, boolean rarities) {
        if (text == null || (!ranks && !rarities)) return text;

        // every character with its style
        StringBuilder chars = new StringBuilder();
        List<Style> charStyles = new ArrayList<>();
        text.visit((style, content) -> {
            for (int i = 0; i < content.length(); i++) { chars.append(content.charAt(i)); charStyles.add(style); }
            return Optional.empty();
        }, Style.EMPTY);

        List<String> pieces = new ArrayList<>();
        List<Style> styles = new ArrayList<>();
        boolean changed = false;
        StringBuilder run = new StringBuilder();
        Style runStyle = null;
        for (int i = 0; i < chars.length(); i++) {
            char c = chars.charAt(i);
            Style style = charStyles.get(i);
            if (ranks && c == STRIP) {
                // the coloured Admiral tag: strips and steps back, then the word
                int j = i;
                while (j < chars.length() && (chars.charAt(j) == STRIP || isStep(chars.charAt(j)))) j++;
                if (j < chars.length() && chars.charAt(j) == ADMIRAL_WORD) {
                    if (!run.isEmpty()) { pieces.add(run.toString()); styles.add(runStyle); run.setLength(0); }
                    Style tag = Style.EMPTY.withFont(FONT);
                    pieces.add(String.valueOf(TINT_BOX));
                    styles.add(style.getColor() != null ? tag.withColor(style.getColor()) : tag.withColor(0xAD5AF6));
                    pieces.add(String.valueOf(BACK));
                    styles.add(tag);
                    pieces.add(String.valueOf(ADMIRAL_A));
                    styles.add(tag.withColor(0xFFFFFF));
                    changed = true;
                    i = j;
                    continue;
                }
            }
            boolean target = (ranks && RANK_CHARS.contains((int) c)) || (rarities && RARITY_CHARS.contains((int) c));
            if (target) {
                if (!run.isEmpty()) { pieces.add(run.toString()); styles.add(runStyle); run.setLength(0); }
                pieces.add(String.valueOf(c));
                styles.add(style.withFont(FONT));
                changed = true;
            } else {
                if (!run.isEmpty() && !style.equals(runStyle)) { pieces.add(run.toString()); styles.add(runStyle); run.setLength(0); }
                runStyle = style;
                run.append(c);
            }
        }
        if (!run.isEmpty()) { pieces.add(run.toString()); styles.add(runStyle); }

        if (!changed) return text;
        MutableComponent out = Component.empty();
        for (int i = 0; i < pieces.size(); i++) out.append(Component.literal(pieces.get(i)).setStyle(styles.get(i)));
        return out;
    }
}
