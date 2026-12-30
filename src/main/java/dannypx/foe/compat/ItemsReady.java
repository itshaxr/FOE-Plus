package dannypx.foe.compat;

import dannypx.foe.handler.logic.LoggerHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.item.Items;

/// Since 26.1 an item has no name, picture or anything else until a world or server has sent them, and even making a stack of
/// one fails before that. FOE+'s menus draw items, so opening one from the title screen asks for the game's own first.
public final class ItemsReady {
    private ItemsReady() {}

    @SuppressWarnings("deprecation")
    public static boolean now() {
        return Items.STONE.builtInRegistryHolder().areComponentsBound();
    }

    /// The game's own item data, when nothing has been joined yet (joining puts the server's in its place).
    public static void ensure() {
        if (now()) return;
        try {
            BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup()).forEach(p -> p.apply());
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }
}
