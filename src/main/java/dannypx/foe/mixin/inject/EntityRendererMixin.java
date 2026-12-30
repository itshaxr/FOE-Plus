package dannypx.foe.mixin.inject;

import dannypx.foe.interfaces.IEntityIdHolder;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity, S extends EntityRenderState> {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("HEAD"), require = 0)
    private void foe$whichEntity(T entity, S state, float partial, CallbackInfo ci) {
        ((IEntityIdHolder) state).foe$setEntityId(entity.getId());
    }

    /// The bobber timer over your bobber. Since 26 the game draws a name's see-through copy over its bright one, which dims
    /// it: this puts the bright one on top, as it always was.
    @org.spongepowered.asm.mixin.injection.Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V",
            at = @org.spongepowered.asm.mixin.injection.At("HEAD"), cancellable = true)
    private void foe$timer(net.minecraft.client.renderer.entity.state.EntityRenderState state, com.mojang.blaze3d.vertex.PoseStack pose,
                           net.minecraft.client.renderer.SubmitNodeCollector collector, net.minecraft.client.renderer.state.level.CameraRenderState camera, int offset,
                           org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!(state instanceof net.minecraft.client.renderer.entity.state.FishingHookRenderState) || state.nameTag == null || state.nameTagAttachment == null) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        var text = state.nameTag.getVisualOrderText();
        float x = -mc.font.width(text) / 2f;
        int back = (int) (mc.options.getBackgroundOpacity(0.25f) * 255f) << 24;
        pose.pushPose();
        pose.translate(state.nameTagAttachment.x, state.nameTagAttachment.y + 0.5, state.nameTagAttachment.z);
        pose.rotate(camera.orientation);
        pose.scale(0.025f, -0.025f, 0.025f);
        int bright = net.minecraft.util.LightCoordsUtil.lightCoordsWithEmission(state.lightCoords, 2);
        var through = net.minecraft.client.gui.Font.DisplayMode.SEE_THROUGH;
        var normal = net.minecraft.client.gui.Font.DisplayMode.NORMAL;
        if (collector instanceof net.minecraft.client.renderer.SubmitNodeStorage all) {
            // both among what's drawn last, where things as far away stay in the order they're given
            var at = new org.joml.Matrix4f(pose.last().pose());
            all.seeThrough().submit(new net.minecraft.client.renderer.feature.TextFeatureRenderer.Submit(at, through, state.lightCoords,
                    new net.minecraft.client.renderer.feature.TextFeatureRenderer.Content.Text(x, offset, text, false, 0x80FFFFFF, back, 0)));
            all.seeThrough().submit(new net.minecraft.client.renderer.feature.TextFeatureRenderer.Submit(at, normal, bright,
                    new net.minecraft.client.renderer.feature.TextFeatureRenderer.Content.Text(x, offset, text, false, -1, 0, 0)));
        } else {
            collector.submitText(pose, x, offset, text, false, normal, bright, -1, 0, 0);
            collector.submitText(pose, x, offset, text, false, through, state.lightCoords, 0x80FFFFFF, back, 0);
        }
        pose.popPose();
        ci.cancel();
    }
}
