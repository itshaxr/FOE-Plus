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
 * "[FOE+] New CANDYCANE! [fish] Ruddy Bowfin 1/15 Everglades!" (Candy Cane only), the location in its own colours.
 * Duplicates say nothing. When that was the location's last fish: "[FOE+] All [badge] at Everglades caught!".
 * Settings: O → HUD → New variant message, Location complete message.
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
            var chat = Minecraft.getInstance().gui.getChat();
            // the new one in chat: Candy Cane only
            if (c.newVariantMessage.get() && variant.equals("candycane")) {
                MutableComponent line = FoeChat.prefix()
                        .append(Component.literal("New ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                        .append(candyCane())
                        .append(Component.literal("! ").withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD))
                        .append(FoeChat.itemIcon(icon))
                        .append(name).append(Component.literal(" "))
                        .append(Component.literal(have + "/" + of).withStyle(have >= of ? ChatFormatting.GREEN : ChatFormatting.GRAY))
                        .append(Component.literal(" ")).append(place.copy())
                        .append(Component.literal("!").withStyle(ChatFormatting.GRAY));
                chat.addMessage(line);
            }
            if (of > 0 && have >= of && c.newVariantLocationDone.get()) {
                chat.addMessage(FoeChat.prefix().append(Component.literal("All ").withStyle(ChatFormatting.GREEN))
                        .append(badge.copy())
                        .append(Component.literal(" at ").withStyle(ChatFormatting.GREEN))
                        .append(place.copy())
                        .append(Component.literal(" caught!").withStyle(ChatFormatting.GREEN)));
            }
        });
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
        if (name == null) name = dannypx.foe.screens.VariantTrackerScreen.placeName(id);
        if (name == null) name = id;
        return FoeLocations.styledName(name);
    }

    /// A variant's badge as the server shows it (Candy Cane: its glyph, which FOE+ never learns from a catch).
    static Component badge(String variant) {
        if (variant.equals("candycane")) return Component.literal("\uF225").withStyle(ChatFormatting.WHITE);
        Component b = dannypx.foe.handler.store.ConstantDataHandler.instance().getConstantFishComponent(variant);
        if (b != null && !b.getString().isEmpty()) return b.copy();
        return Component.literal(variant.toUpperCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.BOLD);
    }
}
