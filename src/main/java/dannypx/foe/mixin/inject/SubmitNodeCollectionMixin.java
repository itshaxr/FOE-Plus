package dannypx.foe.mixin.inject;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dannypx.foe.config.Configs;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/// The bobber timer over your bobber is drawn as a name tag, whose see-through box some shader packs (Photon) draw as
/// a solid black box. Its box follows the floating text background setting (AUTO: none with a shader pack on); every
/// other name tag is left alone.
@Mixin(SubmitNodeCollection.class)
public abstract class SubmitNodeCollectionMixin {
    // (the first color worked out in there is the box's; another mod changing the same name tags still can, alongside this)
    @ModifyExpressionValue(method = "submitNameTag", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;color(FI)I", ordinal = 0))
    private int foe$timerBackground(int bg, @Local(argsOnly = true) Component text) {
        try {
            if (!Configs.mainConfig.enableMod.get() || !dannypx.foe.handler.logic.BobberTimerHandler.isTimer(text)) return bg;
            dannypx.foe.type.TextBackgroundMode mode = Configs.rendererConfig.textDisplayBackground.get();
            boolean hide = mode == dannypx.foe.type.TextBackgroundMode.HIDE
                    || (mode == dannypx.foe.type.TextBackgroundMode.AUTO && dannypx.foe.helper.ShaderHelper.isShaderPackInUse());
            return hide ? 0 : bg;
        } catch (Throwable t) {
            if (t instanceof VirtualMachineError e) throw e;
            dannypx.foe.helper.Safe.report("SubmitNodeCollectionMixin.timerBackground", t);
            return bg;
        }
    }
}
