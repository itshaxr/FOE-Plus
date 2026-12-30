package dannypx.foe.mixin.inject;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.logic.LoadingHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    public <E extends Entity> void injectShouldRender(E entity, Frustum frustum, double d, double e, double f, float partialTicks, CallbackInfoReturnable<Boolean> cir) {
        if(ConnectionHandler.instance().isOnServer()
                && LoadingHandler.instance().isLoadingDone()
                && Configs.mixinConfig.entityRenderDispatcherMixinShouldRender.get()
        ) {
            if(Minecraft.getInstance().gui.hud.isHidden()
                    && entity instanceof Display.TextDisplay textDisplay
                    && textDisplay.getBillboardConstraints() != Display.BillboardConstraints.FIXED
            ) {
                cir.setReturnValue(false);
            } else if (!Configs.rendererConfig.showPlayerNamePlate.get()
                    && entity instanceof Display.TextDisplay textDisplay
                    && textDisplay.getText().getString().contains("\uF064")
            ) {
                cir.setReturnValue(false);
            } else if (Configs.rendererConfig.hideOwnNamePlate.get()
                    && entity instanceof Display.TextDisplay textDisplay
                    && foe$isOwnNamePlate(textDisplay)
            ) {
                cir.setReturnValue(false);
            }
        }
    }

    /// Text over your own head: anything riding you, or your name tag (the server's nameplate mark and your name).
    private static boolean foe$isOwnNamePlate(Display.TextDisplay display) {
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        if (display.getRootVehicle() == player) return true;
        // the lines that follow you around (moved along with you rather than riding you): just over your head
        if (display.getBillboardConstraints() != Display.BillboardConstraints.FIXED) {
            double dx = display.getX() - player.getX(), dz = display.getZ() - player.getZ(), dy = display.getY() - player.getY();
            if (dx * dx + dz * dz < 1.0 && dy > 1.2 && dy < 3.5) return true;
        }
        String text = display.getText().getString();
        if (!text.contains(dannypx.foe.handler.logic.TextDisplayHandler.MARKER)) return false;
        String name = player.getGameProfile().name();
        int i = text.indexOf(name);
        while (i >= 0) {
            int end = i + name.length();
            boolean startOk = i == 0 || !foe$nameChar(text.charAt(i - 1));
            boolean endOk = end >= text.length() || !foe$nameChar(text.charAt(end));
            if (startOk && endOk) return true;
            i = text.indexOf(name, i + 1);
        }
        return false;
    }

    private static boolean foe$nameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }
}
