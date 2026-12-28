package dannypx.foe.mixin.inject;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/// Clicks in a menu, noted so a menu one of its buttons opens is never taken for a hidden one of FOE+'s (YourClicks).
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "handleInventoryMouseClick", at = @At("HEAD"))
    private void foe$clickInMenu(CallbackInfo ci) {
        dannypx.foe.handler.logic.YourClicks.inMenu();
    }
}
