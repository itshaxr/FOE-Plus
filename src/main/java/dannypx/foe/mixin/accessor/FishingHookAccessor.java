package dannypx.foe.mixin.accessor;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/// The bobber's "biting" flag the server sends (vanilla sets it the moment a fish takes the bait), for the catch
/// ring's accuracy log.
@Mixin(FishingHook.class)
public interface FishingHookAccessor {
    @Accessor("DATA_BITING")
    static EntityDataAccessor<Boolean> foe$dataBiting() {
        throw new AssertionError();
    }
}
