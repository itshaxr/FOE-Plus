package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.item.FishTagObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A variant of a fish you didn't have at that location yet (from the Variant Tracker), in chat:
 * "[FOE+] New CANDYCANE! [fish] Ruddy Bowfin 1/15 Everglades!", the location in its own colours, or for Albino,
 * Melanistic, Trophy and Fabled "[FOE+] New [ALBINO] [fish] Largemouth Bass 4/15 Everglades!".
 * Duplicates say nothing. When that was the location's last fish: "[FOE+] All [badge] at Everglades caught!".
 * The same for gigantics ("New [GIGANTIC] [fish] Blue Marlin 16/27 Hawaii!"), and a fish of yours that beats your best: "[FOE+] PB! [fish] King Mackerel 88.08lb (+3.11lb)
 * 71.04in (+0.39in)", as the server's WR line.
 * Settings: Chat → Your catches.
 */
public final class NewVariantMessage {
    private NewVariantMessage() {}

    /// `fish` is new in `variant` at `location` (the tracker's id), where you now have `have` of `of`.
    public static void onNew(String variant, FishTagObject fish, String location, int have, int of) {
        var c = Configs.hudConfig;
        Component badge = badge(variant);
        Component name = fish.getName() == null ? Component.literal("?") : fish.getName().copy();
        Component place = placeName(location);
        net.minecraft.world.item.ItemStack icon = fish.getItemStack();
        Minecraft.getInstance().execute(() -> {
            var chat = Minecraft.getInstance().gui.hud.getChat();
            boolean gigantic = variant.equals(dannypx.foe.handler.store.VariantTracker.GIGANTIC);
            boolean candy = variant.equals("candycane");
            Component then = gigantic ? FoeChat.GIGANTIC_THEN : candy ? candyCane() : FoeChat.variantThen(variant);
            boolean on = gigantic ? c.newGiganticMessage.get() : candy ? c.newVariantMessage.get() : c.newOtherVariantMessage.get();
            if (on && then != null) {
                MutableComponent line = FoeChat.prefix()
                        .append(Component.literal("New ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                        .append(then)
                        .append(Component.literal(candy ? "! " : "").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
                        .append(FoeChat.itemIcon(icon))
                        .append(name).append(Component.literal(" "))
                        .append(Component.literal(have + "/" + of).withStyle(have >= of ? ChatFormatting.GREEN : ChatFormatting.GRAY))
                        .append(Component.literal(" ")).append(place.copy())
                        .append(Component.literal("!").withStyle(ChatFormatting.GRAY));
                chat.addClientSystemMessage(line);
            }
            if (of > 0 && have >= of && c.newVariantLocationDone.get()) {
                chat.addClientSystemMessage(FoeChat.prefix().append(Component.literal("All ").withStyle(ChatFormatting.GREEN))
                        .append(badge.copy())
                        .append(Component.literal(" at ").withStyle(ChatFormatting.GREEN))
                        .append(place.copy())
                        .append(Component.literal(" caught!").withStyle(ChatFormatting.GREEN)));
            }
        });
    }

    /// A catch that beats your best of its species (`lbWas`, `inWas`): what it is now, and by how much.
    public static void onBest(FishTagObject fish, float lbWas, float inWas, float lb, float in) {
        if (!Configs.hudConfig.personalBestMessage.get()) return;
        Component name = fish.getName() == null ? Component.literal("?") : fish.getName().copy();
        net.minecraft.world.item.ItemStack icon = fish.getItemStack();
        Component line = bestLine(FoeChat.itemIcon(icon), name, lbWas, inWas, lb, in, Configs.hudConfig.catchPopupUnits.get() == dannypx.foe.type.PopupUnits.METRIC);
        if (line != null) Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(line));
    }

    /// The purple of the server's own "PB! You just caught a ..." line.
    private static final int PB = 0xC006F9;

    /// The line, or null when neither is better. Like the server's WR line: only what got better is on it.
    static Component bestLine(Component icon, Component name, float lbWas, float inWas, float lb, float in, boolean metric) {
        boolean heavier = lb - lbWas > 0.004f, longer = in - inWas > 0.004f;
        if (!heavier && !longer) return null;
        MutableComponent line = FoeChat.line("PB!", PB).append(icon).append(name);
        if (heavier) line.append(better(lb, lbWas, metric ? 0.45359237f : 1f, metric ? "kg" : "lb"));
        if (longer) line.append(better(in, inWas, metric ? 2.54f : 1f, metric ? "cm" : "in"));
        return line;
    }

    /// " 88.08lb (+3.11lb)"
    private static Component better(float now, float was, float times, String unit) {
        return Component.literal(" " + size(now * times) + unit).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(" (+" + size((now - was) * times) + unit + ")").withStyle(ChatFormatting.GREEN));
    }

    /// "88.08", "4.5", "100"
    private static String size(float v) {
        return new java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    /// "CANDYCANE", bold, its letters light red and white in turn.
    static MutableComponent candyCane() {
        MutableComponent out = Component.empty();
        String word = "CANDYCANE";
        for (int i = 0; i < word.length(); i++)
            out.append(Component.literal(String.valueOf(word.charAt(i))).withStyle(ChatFormatting.BOLD).withColor(i % 2 == 0 ? 0xFF6E6E : 0xFFFFFF));
        return out;
    }

    /// The location's name in its own colours, as /tt shows it.
    static Component placeName(String id) {
        FoeLocations.Location l = FoeLocations.fromId(id);
        String name = l == null ? null : FoeLocations.displayName(l);
        if (name == null) name = dannypx.foe.screens.VariantBook.placeName(id);
        if (name == null) name = id;
        return FoeLocations.styledName(name);
    }

    /// A variant's badge as the server shows it (Candy Cane: its glyph, which FOE+ never learns from a catch).
    static Component badge(String variant) {
        if (variant.equals(dannypx.foe.handler.store.VariantTracker.GIGANTIC)) return FoeChat.GIGANTIC_WORD;
        // as its word in FOE+'s badge font: a copied line reads "CANDY CANE", never "?"
        Component word = FoeChat.variantWord(variant);
        if (word != null) return word;
        Component b = dannypx.foe.handler.store.ConstantDataHandler.instance().getConstantFishComponent(variant);
        if (b != null && !b.getString().isEmpty()) return b.copy();
        return Component.literal(variant.toUpperCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.BOLD);
    }
}
