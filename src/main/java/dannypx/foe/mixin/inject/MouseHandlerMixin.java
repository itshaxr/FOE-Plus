package dannypx.foe.mixin.inject;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dannypx.foe.screens.MenuScale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/// Where the mouse is on a menu of FOE+'s drawn at its own scale (MenuScale): every click, drag, scroll and hover asks here.
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @ModifyReturnValue(method = "getScaledXPos(Lcom/mojang/blaze3d/platform/Window;D)D", at = @At("RETURN"))
    private static double foe$menuX(double x) {
        return MenuScale.of(Minecraft.getInstance().gui.screen()) ? x / MenuScale.factor() : x;
    }

    @ModifyReturnValue(method = "getScaledYPos(Lcom/mojang/blaze3d/platform/Window;D)D", at = @At("RETURN"))
    private static double foe$menuY(double y) {
        return MenuScale.of(Minecraft.getInstance().gui.screen()) ? y / MenuScale.factor() : y;
    }
}
