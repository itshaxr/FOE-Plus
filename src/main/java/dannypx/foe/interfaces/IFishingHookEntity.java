package dannypx.foe.interfaces;

import net.minecraft.world.item.ItemStack;

public interface IFishingHookEntity {
    ItemStack foer$getBaitStack();
    boolean foer$isDisabledBait();

    /// Which way this bobber looks when it keeps still: towards whoever cast it, square with the blocks (in radians).
    /// Settled the first time it's asked, so it never turns after.
    float foe$rest(float casterYaw);
}
