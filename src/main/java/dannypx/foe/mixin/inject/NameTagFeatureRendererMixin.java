package dannypx.foe.mixin.inject;

import dannypx.foe.config.Configs;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/// The bobber timer over your bobber is drawn as a name tag, whose see-through box some shader packs (Photon) draw as
/// a solid black box. Its box follows the floating text background setting (AUTO: none with a shader pack on); every
/// other name tag is left alone.
@Mixin(NameTagFeatureRenderer.class)
public abstract class NameTagFeatureRendererMixin {
    // (a wrap, not a redirect: another mod changing the same name tags still can, alongside this)
    @WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SubmitNodeStorage$NameTagSubmit;backgroundColor()I"))
    private int foe$timerBackground(SubmitNodeStorage.NameTagSubmit submit, Operation<Integer> original) {
        int bg = original.call(submit);
        try {
            if (!Configs.mainConfig.enableMod.get() || !dannypx.foe.handler.logic.BobberTimerHandler.isTimer(submit.text())) return bg;
            dannypx.foe.type.TextBackgroundMode mode = Configs.rendererConfig.textDisplayBackground.get();
            boolean hide = mode == dannypx.foe.type.TextBackgroundMode.HIDE
                    || (mode == dannypx.foe.type.TextBackgroundMode.AUTO && dannypx.foe.helper.ShaderHelper.isShaderPackInUse());
            return hide ? 0 : bg;
        } catch (Throwable t) {
            if (t instanceof VirtualMachineError e) throw e;
            dannypx.foe.helper.Safe.report("NameTagFeatureRendererMixin.timerBackground", t);
            return bg;
        }
    }
}
