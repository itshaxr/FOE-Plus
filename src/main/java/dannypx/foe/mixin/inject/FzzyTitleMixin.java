package dannypx.foe.mixin.inject;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/// The heading of the classic settings screen: Fzzy Config takes it from the mod with the settings' name, and FOE+'s own ID
/// isn't that anymore.
@Pseudo
@Mixin(targets = "me.fzzyhmstrs.fzzy_config.util.platform.impl.PlatformUtils", remap = false)
public abstract class FzzyTitleMixin {
    @Inject(method = "configName", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void foe$name(String scope, String fallback, CallbackInfoReturnable<String> cir) {
        if (dannypx.foe.FishOnMCExtras.MOD_ID.equals(scope)) cir.setReturnValue("FOE+");
    }
}
