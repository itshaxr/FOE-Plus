package dannypx.foe.mixin.inject;

import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.logic.SearchHandler;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import dannypx.foe.config.Configs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
    @org.spongepowered.asm.mixin.Shadow protected net.minecraft.world.inventory.Slot hoveredSlot;

    // FOE's gold ring behind the equipped pet (ported from FOECollab).
    @Inject(method = "renderSlot", at = @At("HEAD"))
    private void injectRenderSlotEquippedPet(net.minecraft.client.gui.GuiGraphics guiGraphics, net.minecraft.world.inventory.Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer() && Configs.mainConfig.enableMod.get()) {
                // rarity circles (from tacklebox): not the first and last hotbar slot or the helmet, always the server's
                int i = slot.getContainerSlot();
                if (!(slot.container instanceof net.minecraft.world.entity.player.Inventory && (i == 0 || i == 8 || i == 39)))
                    dannypx.foe.handler.renderer.ItemRendererHandler.instance().drawRarityCircle(guiGraphics, slot.getItem(), slot.x, slot.y);
                dannypx.foe.handler.renderer.ItemRendererHandler.instance().drawEquippedPetHighlight(guiGraphics, slot.getItem(), slot.x, slot.y);
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.injectRenderSlotEquippedPet", foe$t);
        }
    }

    /// The lock on a locked slot, over its item.
    @Inject(method = "renderSlot", at = @At("TAIL"))
    private void foe$drawLock(net.minecraft.client.gui.GuiGraphics guiGraphics, net.minecraft.world.inventory.Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        try {
            dannypx.foe.handler.logic.SlotLocks.draw(guiGraphics, slot);
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.drawLock", foe$t);
        }
    }

    @Inject(method = "getTooltipFromContainerItem", at = @At("RETURN"), cancellable = true)
    private void foe$lockedTooltip(net.minecraft.world.item.ItemStack stack, CallbackInfoReturnable<java.util.List<net.minecraft.network.chat.Component>> cir) {
        try {
            if (dannypx.foe.handler.logic.SlotLocks.locked(hoveredSlot))
                cir.setReturnValue(dannypx.foe.handler.logic.SlotLocks.tooltip(hoveredSlot, cir.getReturnValue()));
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.lockedTooltip", foe$t);
        }
    }

    /// Dragging a stack over slots to share it out: a locked one isn't among them.
    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void foe$dragOverLocked(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (dannypx.foe.handler.logic.SlotLocks.dragsOver(getHoveredSlot(event.x(), event.y()),
                    ((AbstractContainerScreen<?>) (Object) this).getMenu().getCarried())) cir.setReturnValue(true);
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.dragOverLocked", foe$t);
        }
    }

    @org.spongepowered.asm.mixin.Shadow private net.minecraft.world.inventory.Slot getHoveredSlot(double x, double y) { throw new AssertionError(); }

    /// FOE+'s travel map covers the Locations menu: the hidden items under it show no tooltip.
    @Inject(method = "renderTooltip", at = @At("HEAD"), cancellable = true)
    private void injectRenderTooltipUnderTravelMap(net.minecraft.client.gui.GuiGraphics guiGraphics, int mouseX, int mouseY, CallbackInfo ci) {
        try {
            dannypx.foe.handler.renderer.SkinTooltip.hover(hoveredSlot == null ? null : hoveredSlot.getItem());
            if (dannypx.foe.handler.renderer.TravelMapHandler.instance().covers((net.minecraft.client.gui.screens.Screen) (Object) this)) {
                ci.cancel();
                return;
            }
            // FOE+'s value boxes beside the menu, drawn here (just before the tooltip) so a tooltip goes over them.
            if (ConnectionHandler.instance().isOnServer())
                dannypx.foe.handler.renderer.ContainerBoxes.draw((AbstractContainerScreen<?>) (Object) this, guiGraphics);
            // the trade's Look button (the server's look), here so a tooltip goes over it
            if (ConnectionHandler.instance().isOnServer())
                dannypx.foe.handler.renderer.TradeScreen.instance().drawLookUnderTooltip((net.minecraft.client.gui.screens.Screen) (Object) this, guiGraphics, mouseX, mouseY);
            // the Restart panel beside the quest menu, here too so a tooltip goes over it; none from under it
            if (ConnectionHandler.instance().isOnServer()) {
                dannypx.foe.handler.renderer.QuestRestartPanel.draw((net.minecraft.client.gui.screens.Screen) (Object) this, guiGraphics, mouseX, mouseY);
                if (dannypx.foe.handler.renderer.QuestRestartPanel.covers((net.minecraft.client.gui.screens.Screen) (Object) this, mouseX, mouseY)) ci.cancel();
            }
            // The presets panel hides the tooltips under it too, where the mouse is on it.
            if (dannypx.foe.handler.renderer.PresetsPanelHandler.instance().covers((net.minecraft.client.gui.screens.Screen) (Object) this, mouseX, mouseY)) ci.cancel();
            // FOE+'s trade screen and money box show their own tooltips; nothing under them shows one.
            if (dannypx.foe.handler.renderer.TradeScreen.instance().covers((net.minecraft.client.gui.screens.Screen) (Object) this, mouseX, mouseY)) ci.cancel();
            if (dannypx.foe.handler.renderer.MoneyOfferScreen.instance().covers((net.minecraft.client.gui.screens.Screen) (Object) this)) ci.cancel();
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.injectRenderTooltipUnderTravelMap", foe$t);
        }
    }

    /// Between two presets pages the server can open another of its screens for a frame or two (its rod screen, when a
    /// rod preset is worn): the presets screen goes on being drawn in its place, so nothing flashes up.
    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void injectPresetsBridgeBackground(net.minecraft.client.gui.GuiGraphics guiGraphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        try {
            var presets = dannypx.foe.handler.renderer.PresetsPanelHandler.instance().bridge((net.minecraft.client.gui.screens.Screen) (Object) this);
            if (presets == null) return;
            presets.renderBackground(guiGraphics, mouseX, mouseY, delta);
            ci.cancel();
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.injectPresetsBridgeBackground", foe$t);
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void injectPresetsBridge(net.minecraft.client.gui.GuiGraphics guiGraphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        try {
            var handler = dannypx.foe.handler.renderer.PresetsPanelHandler.instance();
            var presets = handler.bridge((net.minecraft.client.gui.screens.Screen) (Object) this);
            if (presets == null) return;
            presets.render(guiGraphics, mouseX, mouseY, delta);
            handler.render(presets, guiGraphics, mouseX, mouseY, delta);
            ci.cancel();
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.injectPresetsBridge", foe$t);
        }
    }

    /// The wood trade screen's frame and slots, over the menu's own picture and under its items.
    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void injectTradeBackground(net.minecraft.client.gui.GuiGraphics guiGraphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        try {
            dannypx.foe.handler.renderer.TradeValueBox.drawBackground(guiGraphics, (AbstractContainerScreen<?>) (Object) this);
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.injectTradeBackground", foe$t);
        }
    }

    /// Under FOE+'s wood trade screen, the server's menu picture (drawn as the menu's title) and the labels are left out.
    @Inject(method = "renderLabels", at = @At("HEAD"), cancellable = true)
    private void injectRenderLabelsUnderQuests(net.minecraft.client.gui.GuiGraphics guiGraphics, int mouseX, int mouseY, CallbackInfo ci) {
        try {
            // the wood trade screen writes its own heading
            if (dannypx.foe.handler.renderer.TradeValueBox.wood((net.minecraft.client.gui.screens.Screen) (Object) this)) ci.cancel();
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.injectRenderLabelsUnderQuests", foe$t);
        }
    }

    /// While the search bar has focus, keys are for typing: the text box ignores letters and
    /// numbers (they arrive as characters), and without this Q would drop the hovered item and
    /// 1-9 would swap it with the hotbar. Escape still closes the screen.
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void injectKeyPressedWhileSearching(KeyEvent keyEvent, CallbackInfoReturnable<Boolean> cir) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.abstractContainerScreenMixinKeyPressed.get()
                    && SearchHandler.instance().isFocused()
                    && keyEvent.key() != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE
            ) {
                var focused = ((net.minecraft.client.gui.screens.Screen) (Object) this).getFocused();
                if (focused != null) focused.keyPressed(keyEvent);
                cir.setReturnValue(true);
            } else if (dannypx.foe.handler.logic.SlotLocks.keyPressed((AbstractContainerScreen<?>) (Object) this, hoveredSlot, keyEvent)) {
                cir.setReturnValue(true);
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.injectKeyPressedWhileSearching", foe$t);
        }
    }

    @Inject(method = "keyPressed", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;onClose()V"), cancellable = true)
    private void injectKeyPressed(KeyEvent keyEvent, CallbackInfoReturnable<Boolean> cir) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.abstractContainerScreenMixinKeyPressed.get()
                    && SearchHandler.instance().isFocused()
            ) {
                cir.setReturnValue(true);
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.injectKeyPressed", foe$t);
        }
    }

    /// Closing a chest while it's being sorted waits until what's out of it is back in (a second at most).
    @Inject(method = "onClose", at = @At("HEAD"), cancellable = true)
    private void foe$closeAfterSort(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        try {
            AbstractContainerScreen<?> me = (AbstractContainerScreen<?>) (Object) this;
            if (dannypx.foe.handler.logic.BaitSorterHandler.instance().waits(me.getMenu().containerId, true, me::onClose)) ci.cancel();
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("AbstractContainerScreenMixin.closeAfterSort", foe$t);
        }
    }
}
