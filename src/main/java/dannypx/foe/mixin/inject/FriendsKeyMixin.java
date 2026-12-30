package dannypx.foe.mixin.inject;

import com.mojang.blaze3d.platform.InputConstants;
import dannypx.foe.helper.KeyBindHelper;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/// The game has its own Friends screen since 26, on O: the key FOE+'s menu has always been on. In a world, a key that opens
/// something of FOE+'s is FOE+'s; the title and pause screens still open Friends with it, and so does any other key it's put on.
@Mixin(Minecraft.class)
public abstract class FriendsKeyMixin {
    @Inject(method = "handleGlobalKeyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;toggleFriendsScreen()Z"), cancellable = true)
    private void foe$ours(InputConstants.Key key, boolean controlDown, CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.level != null && mc.gui.screen() == null && KeyBindHelper.isOurs(key.getValue())) cir.setReturnValue(false);
    }
}
