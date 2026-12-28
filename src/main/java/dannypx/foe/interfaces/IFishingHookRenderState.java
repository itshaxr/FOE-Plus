package dannypx.foe.interfaces;

import net.minecraft.world.item.ItemStack;

public interface IFishingHookRenderState {
    ItemStack foer$getBaitStack();
    boolean foer$isDisabledBait();

    void foer$setBaitStack(ItemStack stack);
    void foer$setDisabledBait(boolean disabledBait);

    /// True when this is your own bobber.
    boolean foe$isOwn();
    void foe$setOwn(boolean own);

    /// Which way a bobber with a front looks: how far round it's turned, in radians.
    float foe$turn();
    void foe$setTurn(float turn);

    /// The player who cast this bobber, or null.
    java.util.UUID foe$getOwner();
    void foe$setOwner(java.util.UUID owner);
}
