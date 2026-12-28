package dannypx.foe.mixin.inject;

import com.mojang.blaze3d.vertex.PoseStack;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.renderer.PlayerHatRenderHandler;
import dannypx.foe.interfaces.IHatSettingsHolder;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CustomHeadLayer.class)
public abstract class CustomHeadLayerMixin<S extends LivingEntityRenderState, M extends EntityModel<S> & HeadedModel> {
    @Unique
    private static final float HAT_PIVOT_Y = 0.25f;

    /// A pet worn on an armor stand's head, should the server show one so: it can be drawn in 3D too.
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;FF)V", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/blockentity/SkullBlockRenderer;submitSkull(Lnet/minecraft/core/Direction;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/model/object/skull/SkullModelBase;Lnet/minecraft/client/renderer/rendertype/RenderType;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V"))
    private void foe$pet(net.minecraft.core.Direction side, float turn, float anim, PoseStack pose, SubmitNodeCollector collector, int light,
                         net.minecraft.client.model.object.skull.SkullModelBase model, net.minecraft.client.renderer.rendertype.RenderType type, int outline,
                         net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay cracks,
                         com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) S state) {
        if (state instanceof net.minecraft.client.renderer.entity.state.ArmorStandRenderState && state.wornHeadProfile != null
                && dannypx.foe.handler.renderer.Pet3D.worn(state, pose, collector, light)) return;
        original.call(side, turn, anim, pose, collector, light, model, type, outline, cracks);
    }

    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;FF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HeadedModel;translateToHead(Lcom/mojang/blaze3d/vertex/PoseStack;)V", shift = At.Shift.AFTER))
    private void injectSubmit(PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int i, S livingEntityRenderState, float f, float g, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.rendererConfig.showHatPositions.get()
                    && Configs.mixinConfig.customHeadLayerMixinSubmit.get()
            ) {
                IHatSettingsHolder holder = (IHatSettingsHolder) livingEntityRenderState;
                float height = holder.foer$getHatHeight();
                float scale = holder.foer$getHatScale();
                if(height == PlayerHatRenderHandler.DEFAULT_HEIGHT && scale == PlayerHatRenderHandler.DEFAULT_SCALE) return;

                poseStack.translate(0.0f, -(height - 1.0f) * 0.5f, 0.0f);

                if(scale != PlayerHatRenderHandler.DEFAULT_SCALE) {
                    poseStack.translate(0.0f, -HAT_PIVOT_Y, 0.0f);
                    poseStack.scale(scale, scale, scale);
                    poseStack.translate(0.0f, HAT_PIVOT_Y, 0.0f);
                }
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("CustomHeadLayerMixin.injectSubmit", foe$t);
        }
    }
}
