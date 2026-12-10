package dannypx.foe.mixin.inject;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/// Lets FOE+ hear which sounds play with your catches, and stop the server's catch sound when you turned it off.
@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {
    /// The server's bubble ("block.bubble_column.bubble_pop"): it went off for menu clicks and quest claims as well as
    /// catches, so on any server it never plays. FOE+ has its own copy of it (fishonmcextras:bubble_pop, another
    /// name for the same sound) that it plays wherever you picked the bubble, or for a catch on "Server's own", so
    /// stopping the server's can never stop yours. Checked first, before anything that could fail, and only a
    /// world of your own (single player) keeps the game's bubble.
    private static boolean foe$serverBubble(SoundInstance sound) {
        if (sound == null) return false;
        var id = sound.getIdentifier();
        if (id == null || !"minecraft".equals(id.getNamespace()) || !"block.bubble_column.bubble_pop".equals(id.getPath())) return false;
        var mc = net.minecraft.client.Minecraft.getInstance();
        return mc == null || !mc.isLocalServer();
    }

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void foe$play(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (foe$serverBubble(sound)) { cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED); return; }
        try {
            if (sound == null || !dannypx.foe.handler.logic.ConnectionHandler.instance().isOnServer()) return;
            if (dannypx.foe.handler.logic.CatchSound.onPlay(sound, sound.getIdentifier().toString())) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("SoundManagerMixin.play", foe$t);
        }
    }

    /// A sound played a moment late (one far away, as a bobber can be): heard and stopped the same way.
    @Inject(method = "playDelayed", at = @At("HEAD"), cancellable = true)
    private void foe$playDelayed(SoundInstance sound, int delay, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (foe$serverBubble(sound)) { ci.cancel(); return; }
        try {
            if (sound == null || !dannypx.foe.handler.logic.ConnectionHandler.instance().isOnServer()) return;
            if (dannypx.foe.handler.logic.CatchSound.onPlay(sound, sound.getIdentifier().toString())) ci.cancel();
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("SoundManagerMixin.playDelayed", foe$t);
        }
    }
}
