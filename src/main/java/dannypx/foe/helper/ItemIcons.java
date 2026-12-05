package dannypx.foe.helper;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

/**
 * An item's picture kept in a file (Trade History, your last session's best catch): only what's needed to draw it
 * (the item, its model, a head's skin, its colour, its shine), not its name or text, so a saved one stays small.
 */
public final class ItemIcons {
    private ItemIcons() {}

    /// Just the picture of `stack`: one of it, with the parts that change how it's drawn.
    public static ItemStack pictureOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack out = new ItemStack(stack.getItem(), 1);
        keep(stack, out, DataComponents.ITEM_MODEL);
        keep(stack, out, DataComponents.CUSTOM_MODEL_DATA);
        keep(stack, out, DataComponents.PROFILE);
        keep(stack, out, DataComponents.DYED_COLOR);
        keep(stack, out, DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        return out;
    }

    private static <T> void keep(ItemStack from, ItemStack to, DataComponentType<T> type) {
        T value = from.get(type);
        if (value != null) to.set(type, value);
    }

    private static HolderLookup.Provider registries() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) return mc.level.registryAccess();
        if (mc.getConnection() != null) return mc.getConnection().registryAccess();
        return null;
    }

    /// The picture as JSON for a file, or null when it can't be written (no world yet, or an odd item).
    public static JsonElement encode(ItemStack stack) {
        try {
            HolderLookup.Provider reg = registries();
            ItemStack pic = pictureOf(stack);
            if (reg == null || pic.isEmpty()) return null;
            return ItemStack.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, reg), pic).result().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /// A picture read back from a file, or EMPTY (none saved, no world yet, or an item this game doesn't have).
    public static ItemStack decode(JsonElement json) {
        if (json == null || json.isJsonNull()) return ItemStack.EMPTY;
        try {
            HolderLookup.Provider reg = registries();
            if (reg == null) return ItemStack.EMPTY;
            return ItemStack.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, reg), json).result().orElse(ItemStack.EMPTY);
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }
}
