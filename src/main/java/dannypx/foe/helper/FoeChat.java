package dannypx.foe.helper;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * One look for every chat line FOE+ sends:
 * <pre>[FOE+] TAG  subject · detail · Dry streak 1,234</pre>
 * The prefix is aqua, the tag bold in the event's colour, details gray, numbers yellow, and
 * parts are split by a dark gray "·". Build a line with {@link #line(String, int)} and the
 * helpers, then {@link #send(Component)} it.
 */
public final class FoeChat {
    private FoeChat() {}

    public static final int GREEN = 0x55FF55;
    public static final int RED = 0xFF5555;
    public static final int YELLOW = 0xFFFF55;
    public static final int GOLD = 0xFFAA00;
    public static final int AQUA = 0x55FFFF;
    public static final int PURPLE = 0xFF55FF;

    /// "[FOE+] " in dark gray brackets.
    public static MutableComponent prefix() {
        return Component.empty()
                .append(Component.literal("[").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal("FOE+").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
                .append(Component.literal("] ").withStyle(ChatFormatting.DARK_GRAY));
    }

    /// Starts a line: prefix plus a bold tag ("PET PULLED!", "WRONG PET"); no tag when null.
    public static MutableComponent line(String tag, int color) {
        MutableComponent out = prefix();
        if (tag != null && !tag.isEmpty()) out.append(Component.literal(tag + " ").withColor(color).withStyle(ChatFormatting.BOLD));
        return out;
    }

    /// A line whose tag sits beside a badge ("EVENT PET!" before the EPIC box): the tag in small caps, so it is
    /// no taller than the badge.
    public static MutableComponent badgeLine(String tag, int color) {
        MutableComponent out = prefix();
        if (tag != null && !tag.isEmpty())
            out.append(smallCapsWord(tag.toUpperCase(java.util.Locale.ROOT) + " ").withColor(color).withStyle(ChatFormatting.BOLD));
        return out;
    }

    /// FOE+'s small capitals font: plain capitals (A-Z) drawn as the game's small capitals, everything else as normal.
    public static final net.minecraft.network.chat.FontDescription SMALL_CAPS = new net.minecraft.network.chat.FontDescription.Resource(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "small_caps"));

    /// Text in small capitals that copies as plain letters ("QUEST PET!"): the server's chat drops the small
    /// capital characters ("ǫᴜᴇѕᴛ"), so a copied line pasted into chat would lose them.
    public static MutableComponent smallCapsWord(String text) {
        return Component.literal(text).withStyle(st -> st.withFont(SMALL_CAPS));
    }

    /// A pet's rating letter ("ʙ" from "ʙᴀᴅ", in its colour) as a plain capital in the small capitals font, so it
    /// looks the same and copies as "B".
    public static Component ratingLetter(Component rating) {
        String text = rating.getString();
        if (text.isEmpty()) return Component.empty();
        char c = Character.toUpperCase(TextHelper.normalLetter(text.charAt(0)));
        Component first = TextHelper.substring(rating, 0, 1);
        if (c < 'A' || c > 'Z') return first;
        net.minecraft.network.chat.Style style = first.getStyle();
        Component[] styled = {null};
        first.visit((st, t) -> { if (!t.isEmpty() && styled[0] == null) styled[0] = Component.literal(String.valueOf(c)).setStyle(st.withFont(SMALL_CAPS)); return java.util.Optional.empty(); }, style);
        return styled[0] != null ? styled[0] : Component.literal(String.valueOf(c)).setStyle(style.withFont(SMALL_CAPS));
    }

    /// " · " between parts of a line: drawn as the dot, but written " - ", so a copied line never turns it into "?".
    public static Component sep() {
        return Component.literal(" - ").withStyle(style -> style.withColor(ChatFormatting.DARK_GRAY)
                .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "dot"))));
    }

    /// A variant's badge for chat lines, written as its word ("ALBINO", "CANDY CANE") in FOE+'s own font: it draws
    /// as the server's badge, but a copied line reads the word (never "?"). Null for a variant without one.
    public static Component variantWord(String variant) {
        String word = switch (variant) {
            case "albino" -> "ALBINO";
            case "melanistic" -> "MELANISTIC";
            case "trophy" -> "TROPHY";
            case "fabled" -> "FABLED";
            case "candycane" -> "CANDY CANE";
            default -> null;
        };
        if (word == null) return null;
        return Component.literal(word).withStyle(style -> style.withColor(ChatFormatting.WHITE)
                .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, variant + "_word"))));
    }

    /// A rarity's badge the same way ("mythical": drawn as its badge, copied as "Mythical"). Null when it isn't one.
    public static Component rarityWord(String rarity) {
        if (rarity == null || !java.util.Set.of("common", "rare", "epic", "legendary", "mythical").contains(rarity)) return null;
        return Component.literal(Character.toUpperCase(rarity.charAt(0)) + rarity.substring(1)).withStyle(style -> style.withColor(ChatFormatting.WHITE)
                .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, rarity + "_word"))));
    }

    public static Component text(String text) {
        return Component.literal(text).withStyle(ChatFormatting.GRAY);
    }

    public static Component white(String text) {
        return Component.literal(text).withStyle(ChatFormatting.WHITE);
    }

    public static Component number(long value) {
        return Component.literal(String.format(java.util.Locale.ROOT, "%,d", value)).withStyle(ChatFormatting.YELLOW);
    }

    public static Component highlight(String text) {
        return Component.literal(text).withStyle(ChatFormatting.YELLOW);
    }

    /// A location name in the server's colours for it (as in /tt).
    public static Component place(String text) {
        return FoeLocations.styledName(text);
    }

    /// " · Dry streak 1,234"
    /// " | 5 quests" / " | 3 contests": how many since the last pet of its kind.
    /// A pet's name without the word "Pet" at its end ("Marsh Rabbit Pet" → "Marsh Rabbit"), its colours kept: the
    /// line's badge already says it's a pet.
    public static Component petName(Component name) {
        java.util.List<java.util.Map.Entry<net.minecraft.network.chat.Style, String>> parts = new java.util.ArrayList<>();
        name.visit((style, text) -> {
            if (!text.isEmpty()) parts.add(java.util.Map.entry(style, text));
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        String whole = name.getString();
        if (!whole.matches("(?s).*\\s+[Pp]et\\s*$")) return name;
        int cut = whole.replaceAll("(?s)\\s+[Pp]et\\s*$", "").length();
        MutableComponent out = Component.empty();
        int at = 0;
        for (var p : parts) {
            String t = p.getValue();
            if (at >= cut) break;
            if (at + t.length() > cut) t = t.substring(0, cut - at);
            out.append(Component.literal(t).withStyle(p.getKey()));
            at += p.getValue().length();
        }
        return out;
    }

    public static Component countStreak(long value, String one, String many) {
        long n = Math.max(0, value);
        return Component.empty().append(sep()).append(number(n)).append(text(" " + (n == 1 ? one : many)));
    }

    public static Component dryStreak(long value) {
        return Component.empty().append(sep()).append(text("Dry streak ")).append(number(Math.max(0, value)));
    }

    /// A small picture of the item, drawn inside the chat line (from the item's own texture, so the
    /// server's resource pack fish show as they do in your inventory). Empty when there's no
    /// picture to show, e.g. before the item models are loaded.
    /// The GIGANTIC badge for chat lines, written as the word "GIGANTIC" in FOE+'s own font: it
    /// draws as the badge (the T is the badge, the C is a small gap after it, the other letters
    /// take no space), but a copied line reads "GIGANTIC".
    public static final Component GIGANTIC_WORD = Component.literal("GIGANTIC").withStyle(style -> style
            .withColor(ChatFormatting.WHITE)
            .withFont(new net.minecraft.network.chat.FontDescription.Resource(
                    net.minecraft.resources.Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "gigantic_word"))));

    /// The badge with a space after it that takes no room (the badge has its own gap), but is there in a copied line.
    public static final Component GIGANTIC_THEN = Component.empty().append(GIGANTIC_WORD)
            .append(Component.literal(" ").withStyle(GIGANTIC_WORD.getStyle()));

    /// The badge of Albino, Melanistic, Trophy or Fabled (null for any other) and a space.
    public static Component variantThen(String variant) {
        if (!java.util.List.of("albino", "melanistic", "trophy", "fabled").contains(variant)) return null;
        Component word = variantWord(variant);
        return word == null ? null : Component.empty().append(word).append(Component.literal(" "));
    }

    public static Component itemIcon(net.minecraft.world.item.ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || stack == null || stack.isEmpty()) return Component.empty();
        try {
            var state = new net.minecraft.client.renderer.item.ItemStackRenderState();
            mc.getItemModelResolver().updateForTopItem(state, stack, net.minecraft.world.item.ItemDisplayContext.GUI, mc.level, mc.player, 0);
            if (state.isEmpty()) return Component.empty();
            var material = state.pickParticleMaterial(net.minecraft.util.RandomSource.create(0L));
            if (material == null) return Component.empty();
            var sprite = material.sprite();
            net.minecraft.resources.Identifier name = sprite.contents().name();
            if (name.equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation())) return Component.empty();
            // Chat names atlases by id ("minecraft:items"); the sprite knows its texture location.
            net.minecraft.resources.Identifier[] atlasId = {null};
            mc.getAtlasManager().forEach((id, atlas) -> {
                if (atlasId[0] == null && atlas.location().equals(sprite.atlasLocation())) atlasId[0] = id;
            });
            if (atlasId[0] == null) return Component.empty();
            return Component.empty()
                    .append(Component.object(new net.minecraft.network.chat.contents.objects.AtlasSprite(atlasId[0], name)))
                    .append(Component.literal(" "));
        } catch (RuntimeException e) {
            return Component.empty();
        }
    }

    public static void send(Component line) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) mc.player.sendSystemMessage(line);
    }

    /// A plain status message: [FOE+] text (green for done, red for a problem, gray otherwise).
    public static void info(String text, int color) {
        send(prefix().append(Component.literal(text).withColor(color)));
    }
}
