package dannypx.foe.mixin.inject;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/// The last guard for the server's bubble: every sound the game starts (straight away, a moment late, or a ticking
/// one) comes through here, so the server's bubble can't get round the stop in SoundManagerMixin. FOE+'s own copy
/// (fishonmcextras:bubble_pop) has another name, so it's never stopped here.
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void foe$play(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (sound == null) return;
        var id = sound.getIdentifier();
        if (id == null || !"minecraft".equals(id.getNamespace()) || !"block.bubble_column.bubble_pop".equals(id.getPath())) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || !mc.isLocalServer()) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
    }
}
