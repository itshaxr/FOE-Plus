package dannypx.foe.mixin.accessor;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/// The anvil's name box, for FOE+'s money box over the trade's "Your offer:" anvil.
@Mixin(AnvilScreen.class)
public interface AnvilScreenAccessor {
    @Accessor("name")
    EditBox foe$name();
}
