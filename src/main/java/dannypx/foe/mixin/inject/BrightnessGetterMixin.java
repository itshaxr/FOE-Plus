package dannypx.foe.mixin.inject;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.logic.LightHandler;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndLightGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/// The game's light at a block, for blocks and entities alike: your bobber's glow is added to it.
@Mixin(LightCoordsUtil.BrightnessGetter.class)
public interface BrightnessGetterMixin {
    @Inject(method = "lambda$static$0", at = @At("TAIL"), cancellable = true)
    private static void injectGetBrightness(BlockAndLightGetter level, BlockPos blockPos, CallbackInfoReturnable<Integer> cir) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.levelRendererBrightnessGetterMixinMethod_68890.get()
                    && !level.getBlockState(blockPos).isSolidRender()
            ) {
                cir.setReturnValue(LightHandler.instance().calculateFishingHookLight(blockPos, cir.getReturnValue()));
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("BrightnessGetterMixin.injectGetBrightness", foe$t);
        }
    }
}
