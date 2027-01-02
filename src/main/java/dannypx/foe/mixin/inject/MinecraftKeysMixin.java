package dannypx.foe.mixin.inject;

import dannypx.foe.handler.logic.SlotLocks;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/// Q and F with no menu open, on a locked slot (SlotLocks): their presses are used up just before the game looks at them,
/// after the number keys, so it's the slot you're really on.
@Mixin(Minecraft.class)
public abstract class MinecraftKeysMixin {
    @Shadow @Final public Options options;

    @Inject(method = "handleKeybinds", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Options;keySwapOffhand:Lnet/minecraft/client/KeyMapping;", ordinal = 0))
    private void foe$lockedSlots(CallbackInfo ci) {
        try {
            foe$use(options.keySwapOffhand, true);
            foe$use(options.keyDrop, false);
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("MinecraftKeysMixin.lockedSlots", foe$t);
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private static void foe$use(KeyMapping key, boolean offHand) {
        if (!SlotLocks.blocksKey(offHand)) return;
        boolean any = false;
        while (key.consumeClick()) any = true;
        if (any) SlotLocks.say();
    }
}
