package dannypx.foe.mixin.inject;

import dannypx.foe.handler.fetch.TitleHandler;
import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.logic.LoadingHandler;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import dannypx.foe.config.Configs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class GuiMixin {
    @Inject(method = "setTitle", at = @At("HEAD"))
    private void injectSetTitle(Component title, CallbackInfo ci) {
        try {
            if(LoadingHandler.instance().isLoadingDone()
                    && Configs.mixinConfig.guiMixinSetTitle.get()
            ) {
                TitleHandler.instance().setTitle(title);
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("GuiMixin.injectSetTitle", foe$t);
        }
    }

    @Inject(method = "setSubtitle", at = @At("HEAD"))
    private void injectSetSubtitle(Component subtitle, CallbackInfo ci) {
        try {
            if(LoadingHandler.instance().isLoadingDone()
                    && Configs.mixinConfig.guiMixinSetSubtitle.get()
            ) {
                TitleHandler.instance().setSubTitle(subtitle);
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("GuiMixin.injectSetSubtitle", foe$t);
        }
    }

    @Inject(method = "extractSelectedItemName", at = @At("HEAD"),  cancellable = true)
    private void injectRenderSelectedItemName(GuiGraphicsExtractor guiGraphics, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.guiMixinRenderSelectedItemName.get()
            ) {
                ci.cancel();
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("GuiMixin.injectRenderSelectedItemName", foe$t);
        }
    }

    @Inject(method = "extractScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V", at = @At("HEAD"), cancellable = true)
    private void injectRenderScoreboardSidebar(GuiGraphicsExtractor guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.guiMixinRenderScoreBoardSidebar.get()
            ) {
                ci.cancel();
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("GuiMixin.injectRenderScoreboardSidebar", foe$t);
        }
    }

    // FOE's gold ring behind the equipped pet in the hotbar (ported from FOECollab).
    // FOE-R's custom hotbar was removed in favour of FOE's HUD, so the vanilla hotbar is used again.
    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void injectRenderSlotEquippedPet(GuiGraphicsExtractor guiGraphics, int x, int y, DeltaTracker deltaTracker, net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack stack, int seed, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer() && Configs.mainConfig.enableMod.get()) {
                // rarity circles (from tacklebox): not the first and last hotbar slot, always the server's
                if (stack != player.getInventory().getItem(0) && stack != player.getInventory().getItem(8))
                    dannypx.foe.handler.renderer.ItemRendererHandler.instance().drawRarityCircle(guiGraphics, stack, x, y);
                dannypx.foe.handler.renderer.ItemRendererHandler.instance().drawEquippedPetHighlight(guiGraphics, stack, x, y);
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("GuiMixin.injectRenderSlotEquippedPet", foe$t);
        }
    }
}
