package dannypx.foe.mixin.accessor;

import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/// Where particles the server sent are shown (a pet's trail goes with its 3D body).
@Mixin(ClientboundLevelParticlesPacket.class)
public interface LevelParticlesPacketAccessor {
    @Mutable
    @Accessor("x")
    void foeplus$setX(double x);

    @Mutable
    @Accessor("z")
    void foeplus$setZ(double z);

    @Mutable
    @Accessor("y")
    void foeplus$setY(double y);
}
