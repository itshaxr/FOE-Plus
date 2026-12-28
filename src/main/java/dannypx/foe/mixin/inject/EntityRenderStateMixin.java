package dannypx.foe.mixin.inject;

import dannypx.foe.interfaces.IEntityIdHolder;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public abstract class EntityRenderStateMixin implements IEntityIdHolder {
    @Unique
    private int foe$entityId = -1;

    @Override
    public int foe$entityId() {
        return foe$entityId;
    }

    @Override
    public void foe$setEntityId(int id) {
        foe$entityId = id;
    }
}
