package dannypx.foe.mixin.inject;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/// Clicks in a menu, noted so a menu one of its buttons opens is never taken for a hidden one of FOE+'s (YourClicks).
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "handleInventoryMouseClick", at = @At("HEAD"), cancellable = true)
    private void foe$clickInMenu(int menuId, int slot, int button, ClickType type, Player player, CallbackInfo ci) {
        try {
            if (player.containerMenu.containerId == menuId
                    && dannypx.foe.handler.logic.SlotLocks.blocks(player.containerMenu, slot, button, type, player.getInventory())) {
                ci.cancel();
                return;
            }
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("MultiPlayerGameModeMixin.lockedSlot", foe$t);
        }
        // (a sort is going on in there: see BaitSorterHandler.waits)
        try {
            if (player.containerMenu.containerId == menuId && dannypx.foe.handler.logic.BaitSorterHandler.instance().waits(menuId,
                    dannypx.foe.handler.logic.BaitSorterHandler.button(player.containerMenu, slot),
                    () -> ((MultiPlayerGameMode) (Object) this).handleInventoryMouseClick(menuId, slot, button, type, player))) {
                ci.cancel();
                return;
            }
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("MultiPlayerGameModeMixin.clickInMenu", foe$t);
        }
        dannypx.foe.handler.logic.YourClicks.inMenu();
    }

    /// Right-clicking armor on: not from or to a locked slot.
    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void foe$wearLocked(Player player, net.minecraft.world.InteractionHand hand,
                                org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        try {
            if (!dannypx.foe.handler.logic.SlotLocks.blocksWearing(player.getItemInHand(hand), hand == net.minecraft.world.InteractionHand.OFF_HAND)) return;
            dannypx.foe.handler.logic.SlotLocks.say();
            cir.setReturnValue(net.minecraft.world.InteractionResult.FAIL);
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("MultiPlayerGameModeMixin.wearLocked", foe$t);
        }
    }
}
