package dannypx.foe.mixin.inject;

import dannypx.foe.entity.FishingHookEntityModel;
import dannypx.foe.handler.logic.ConnectionHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.renderer.RodRendererHandler;
import dannypx.foe.interfaces.IFishingHookEntity;
import dannypx.foe.interfaces.IFishingHookRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.FishingHookRenderer;
import net.minecraft.client.renderer.entity.state.FishingHookRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FishingHookRenderer.class)
public abstract class FishingHookRendererMixin {
    @Unique
    private Model<FishingHookRenderState> fishingHookModel;
    /// The round bobber's nub and hook.
    @Unique
    private Model<FishingHookRenderState> foe$roundModel;

    @Unique
    private static final float TIP_OUTWARD = 0.0f;
    @Unique
    private static final float TIP_UP = 0.37f;
    @Unique
    private static final float TIP_FORWARD = 0.6f;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void injectInit(EntityRendererProvider.Context context, CallbackInfo ci) {
        try {
            this.fishingHookModel = new FishingHookEntityModel<>(context.bakeLayer(FishingHookEntityModel.MODEL_LAYER));
            this.foe$roundModel = new FishingHookEntityModel<>(context.bakeLayer(FishingHookEntityModel.ROUND_LAYER));
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("FishingHookRendererMixin.injectInit", foe$t);
        }
    }

    /// Whose bobber is being drawn (your line in your colour: LineColour).
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/FishingHookRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"))
    private void foe$lineOwner(FishingHookRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        try {
            dannypx.foe.helper.LineColour.drawingOwn = ConnectionHandler.instance().isOnServer() && ((IFishingHookRenderState) state).foe$isOwn();
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.LineColour.drawingOwn = false;
        }
    }

    /// The line (the second thing the bobber draws): in your colour, when it's yours.
    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "submit(Lnet/minecraft/client/renderer/entity/state/FishingHookRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/SubmitNodeCollector$CustomGeometryRenderer;)V", ordinal = 1),
            index = 2, require = 0)
    private SubmitNodeCollector.CustomGeometryRenderer foe$lineColour(SubmitNodeCollector.CustomGeometryRenderer line) {
        try {
            return dannypx.foe.helper.LineColour.wrap(line);
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            return line;
        }
    }

    @Inject(method = "vertex", at = @At("HEAD"), cancellable = true)
    private static void injectVertex(CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.rendererConfig.showNewFishingHook.get()
                    && !dannypx.foe.handler.logic.ServerLooks.bobbers()
                    && Configs.mixinConfig.fishingHookRendererMixinVertex.get()
            ) {
                ci.cancel();
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("FishingHookRendererMixin.injectVertex", foe$t);
        }
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/FishingHookRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("RETURN"))
    private void injectRender(FishingHookRenderState fishingHookRenderState, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState cameraRenderState, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.rendererConfig.showNewFishingHook.get()
                    && !dannypx.foe.handler.logic.ServerLooks.bobbers()
                    && Configs.mixinConfig.fishingHookRendererMixinSubmit.get()
            ) {
                // Your preset on your bobber, other FOE+ users' presets on theirs, Classic otherwise.
                IFishingHookRenderState hookState = (IFishingHookRenderState) fishingHookRenderState;
                dannypx.foe.type.BobberStyle style = dannypx.foe.type.BobberStyle.CLASSIC;
                if (hookState.foe$isOwn()) {
                    style = Configs.rendererConfig.bobberStyle.get();
                } else if (Configs.rendererConfig.showOtherBobberStyles.get()) {
                    dannypx.foe.type.BobberStyle theirs = dannypx.foe.nearby_dispatcher.types.ModUserType.bobberStyleOf(hookState.foe$getOwner());
                    if (theirs != null) style = theirs;
                }
                // your colours on yours (Custom, or a recoloured preset), theirs on theirs
                int[] foe$colours = hookState.foe$isOwn() ? dannypx.foe.type.CustomBobber.own(style)
                        : dannypx.foe.nearby_dispatcher.types.ModUserType.bobberColoursOf(hookState.foe$getOwner(), style);
                net.minecraft.client.renderer.rendertype.RenderType foe$rt = dannypx.foe.type.CustomBobber.renderType(style, foe$colours);
                poseStack.pushPose();
                poseStack.translate(0f, -0.0075f, 0f);
                // your own bobber at your size (only you see it)
                if (hookState.foe$isOwn()) {
                    float foe$size = Configs.rendererConfig.bobberScale.get();
                    if (foe$size > 0f && foe$size != 1f) poseStack.scale(foe$size, foe$size, foe$size);
                }
                // your shape on your own bobber (Round: a ball in the same colours), other FOE+ users' shapes on theirs
                dannypx.foe.type.BobberShape shape = dannypx.foe.type.BobberShape.CLASSIC;
                if (hookState.foe$isOwn()) shape = Configs.rendererConfig.bobberShape.get();
                else if (Configs.rendererConfig.showOtherBobberStyles.get()) {
                    dannypx.foe.type.BobberShape theirs = dannypx.foe.nearby_dispatcher.types.ModUserType.bobberShapeOf(hookState.foe$getOwner());
                    if (theirs != null) shape = theirs;
                }
                boolean round = this.foe$roundModel != null && shape == dannypx.foe.type.BobberShape.ROUND;
                // a figure in place of the bobber: yours on yours, other FOE+ users' on theirs
                dannypx.foe.type.BobberModel foe$model = hookState.foe$isOwn() ? Configs.rendererConfig.bobberModel.get()
                        : Configs.rendererConfig.showOtherBobberStyles.get() ? dannypx.foe.nearby_dispatcher.types.ModUserType.bobberModelOf(hookState.foe$getOwner())
                        : dannypx.foe.type.BobberModel.OFF;
                if (dannypx.foe.handler.renderer.BobberModels.submit(foe$model, poseStack, submitNodeCollector, fishingHookRenderState.lightCoords, hookState.foe$turn())) {
                    // drawn
                } else {
                dannypx.foe.helper.BobberParts.Look foe$look = dannypx.foe.helper.BobberParts.of(style);
                // one with a face looks at its caster
                if (foe$look != null && foe$look.front()) dannypx.foe.handler.renderer.BobberModels.turn(poseStack, hookState.foe$turn());
                if (round || (foe$look != null && foe$look.ball() && this.foe$roundModel != null)) {
                    submitNodeCollector.submitModel(this.foe$roundModel, fishingHookRenderState, poseStack, foe$rt, fishingHookRenderState.lightCoords, OverlayTexture.NO_OVERLAY, fishingHookRenderState.outlineColor);
                    dannypx.foe.handler.renderer.BobberModels.faces(poseStack, submitNodeCollector, foe$rt, fishingHookRenderState.lightCoords,
                            foe$look != null ? foe$look.onRound() : FishingHookEntityModel.ROUND_BODY);
                } else {
                    submitNodeCollector.submitModel(this.fishingHookModel, fishingHookRenderState, poseStack, foe$rt, fishingHookRenderState.lightCoords, OverlayTexture.NO_OVERLAY, fishingHookRenderState.outlineColor);
                    if (foe$look != null) dannypx.foe.handler.renderer.BobberModels.faces(poseStack, submitNodeCollector, foe$rt, fishingHookRenderState.lightCoords, foe$look.onBlock());
                }
                }
                poseStack.popPose();
            }

            ItemStack bait = ((IFishingHookRenderState) fishingHookRenderState).foer$getBaitStack();
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.rendererConfig.showBaitOnFishingHook.get()
                    && Configs.mixinConfig.fishingHookRendererMixinSubmit.get()
                    && bait != null
                    && !bait.isEmpty()
                    && !((IFishingHookRenderState) fishingHookRenderState).foer$isDisabledBait()
            ) {
                Minecraft minecraft = Minecraft.getInstance();
                if(minecraft.getEntityRenderDispatcher().camera != null) {
                    poseStack.pushPose();
                    poseStack.translate(0, -0.4, 0);

                    poseStack.rotate(Axis.YP.rotationDegrees(-minecraft.getEntityRenderDispatcher().camera.yRot()));

                    ItemModelResolver itemModelManager = minecraft.getItemModelResolver();
                    TrackingItemStackRenderState itemRenderState = new TrackingItemStackRenderState();

                    itemModelManager.updateForTopItem(itemRenderState, bait, ItemDisplayContext.GROUND, minecraft.level, null, 0);
                    itemRenderState.submit(poseStack, submitNodeCollector, fishingHookRenderState.lightCoords, OverlayTexture.NO_OVERLAY, 0);

                    poseStack.popPose();
                }
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("FishingHookRendererMixin.injectRender", foe$t);
        }
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/projectile/FishingHook;Lnet/minecraft/client/renderer/entity/state/FishingHookRenderState;F)V", at = @At("TAIL"))
    private void injectUpdateRenderState(FishingHook fishingHookEntity, FishingHookRenderState fishingHookEntityState, float f, CallbackInfo ci) {
        try {
            Player owner = fishingHookEntity.getPlayerOwner();
            ((IFishingHookRenderState) fishingHookEntityState).foe$setOwn(owner != null && owner == Minecraft.getInstance().player);
            ((IFishingHookRenderState) fishingHookEntityState).foe$setOwner(owner != null ? owner.getUUID() : null);
            // which way it looks: at its caster as they were when they cast it, or (if you like) turning to them as they move
            float foe$turn = 0f;
            if (owner != null) {
                foe$turn = ((IFishingHookEntity) fishingHookEntity).foe$rest(owner.getYRot());
                if (Configs.rendererConfig.bobberFacesYou.get()) {
                    Vec3 foe$them = owner.getPosition(f), foe$it = fishingHookEntity.getPosition(f);
                    foe$turn = dannypx.foe.handler.renderer.BobberModels.towards(foe$them.x - foe$it.x, foe$them.z - foe$it.z, foe$turn);
                }
            }
            ((IFishingHookRenderState) fishingHookEntityState).foe$setTurn(foe$turn);
            // Bobber timer: seconds since the cast, as a label over your own bobber.
            if(ConnectionHandler.instance().isOnServer() && Configs.mainConfig.enableMod.get()) {
                net.minecraft.network.chat.Component timer = dannypx.foe.handler.logic.BobberTimerHandler.instance().label(fishingHookEntity, f);
                if (timer != null) {
                    fishingHookEntityState.nameTag = timer;
                    fishingHookEntityState.nameTagAttachment = new Vec3(0, 0.6, 0);
                }
            }
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.rendererConfig.showFishingRodPositions.get()
                    && Configs.mixinConfig.fishingHookRendererMixinExtractRenderState.get()
            ) {
                ((IFishingHookRenderState) fishingHookEntityState).foer$setBaitStack(((IFishingHookEntity) fishingHookEntity).foer$getBaitStack());
                ((IFishingHookRenderState) fishingHookEntityState).foer$setDisabledBait(((IFishingHookEntity) fishingHookEntity).foer$isDisabledBait());
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("FishingHookRendererMixin.injectUpdateRenderState", foe$t);
        }
    }

    @Inject(method = "getPlayerHandPos", at = @At("RETURN"), cancellable = true)
    private void injectGetPlayerHandPos(Player player, float f, float g, CallbackInfoReturnable<Vec3> cir) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.rendererConfig.showFishingRodPositions.get()
                    && Configs.mixinConfig.fishingHookRendererMixinGetPlayerHandPos.get()
            ) {
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft.options.getCameraType().isFirstPerson() && player == minecraft.player) return;

                RodRendererHandler.RodSettings settings = RodRendererHandler.instance().get(player.getUUID());
                if (settings.isDefault()) return;

                HumanoidArm holdingArm = player.getMainHandItem().is(Items.FISHING_ROD)
                        ? player.getMainArm() : player.getMainArm().getOpposite();
                float side = holdingArm == HumanoidArm.RIGHT ? 1.0f : -1.0f;

                float scaleChange = settings.scale() - 1.0f;
                float outward = settings.offsetRight() + settings.lineOffsetRight() + TIP_OUTWARD * scaleChange;
                float up = settings.offsetUp() + settings.lineOffsetUp() + TIP_UP * scaleChange;
                float forward = settings.offsetForward() + settings.lineOffsetForward() + TIP_FORWARD * scaleChange;

                float bodyYawRadians = Mth.lerp(g, player.yBodyRotO, player.yBodyRot) * (float) (Math.PI / 180.0);
                double sine = Math.sin(bodyYawRadians);
                double cosine = Math.cos(bodyYawRadians);
                float playerScale = player.getScale();

                double worldX = (-cosine * side * outward - sine * forward) * playerScale;
                double worldY = up * playerScale;
                double worldZ = (-sine * side * outward + cosine * forward) * playerScale;

                cir.setReturnValue(cir.getReturnValue().add(worldX, worldY, worldZ));
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("FishingHookRendererMixin.injectGetPlayerHandPos", foe$t);
        }
    }
}
