package dannypx.foe.mixin.accessor;

import net.minecraft.client.Minecraft;
import net.minecraft.server.Services;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Accessor
    Services getServices();

    /// The game's own right click (YourClicks makes one that had to wait a moment).
    @Invoker("startUseItem")
    void foe$startUseItem();
}
