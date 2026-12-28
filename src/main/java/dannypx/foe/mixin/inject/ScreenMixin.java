package dannypx.foe.mixin.inject;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dannypx.foe.screens.MenuScale;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/// A trip FOE+ started (an event's [Teleport] button): the /travel menus it goes through aren't drawn at all, so
/// nothing flashes up before the teleport (FOE+ still works them, after the screen would have been drawn).
@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Inject(method = "renderWithTooltipAndSubtitles", at = @At("HEAD"), cancellable = true)
    private void foe$hideTripMenus(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        try {
            if (dannypx.foe.handler.renderer.TravelMapHandler.instance().silent((Screen) (Object) this)) ci.cancel();
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("ScreenMixin.renderWithTooltipAndSubtitles", foe$t);
        }
    }

    //region FOE+'s menus at their own scale (MenuScale)
    @Shadow public int width;
    @Shadow public int height;

    @Inject(method = "init(II)V", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/Screen;height:I", opcode = org.objectweb.asm.Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void foe$menuRoom(int w, int h, CallbackInfo ci) {
        foe$room();
    }

    @Inject(method = "resize", at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/screens/Screen;height:I", opcode = org.objectweb.asm.Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void foe$menuResized(int w, int h, CallbackInfo ci) {
        foe$room();
    }

    @Unique
    private void foe$room() {
        if (!MenuScale.of((Screen) (Object) this)) return;
        width = MenuScale.width();
        height = MenuScale.height();
    }

    /// The whole of it at its scale: what's behind it, the menu, and its tooltip.
    @WrapMethod(method = "renderWithTooltipAndSubtitles")
    private void foe$menuScale(GuiGraphics g, int mouseX, int mouseY, float delta, Operation<Void> draw) {
        if (!MenuScale.of((Screen) (Object) this)) {
            draw.call(g, mouseX, mouseY, delta);
            return;
        }
        float f = MenuScale.factor();
        g.pose().pushMatrix();
        g.pose().scale(f, f);
        MenuScale.begin();
        try {
            draw.call(g, mouseX, mouseY, delta);
        } finally {
            MenuScale.end();
            g.pose().popMatrix();
        }
    }
    //endregion
}
