package dannypx.foe.handler.logic;

import dannypx.foe.item.PetTagObject;
import net.minecraft.world.item.ItemStack;

/**
 * Pets from contests and events, found by the check after a catch: told once each, never counted in your stats.
 * (A pet turning up in your inventory any other way, such as one you unequip or move, is never told.)
 */
final class RewardPets {
    private RewardPets() {}

    private static ItemStack last = ItemStack.EMPTY;
    private static long lastAt = 0L;

    static void notify(ItemStack stack, PetTagObject pet, PetSourceHandler.Source source) {
        if (source == PetSourceHandler.Source.FISHED || source == PetSourceHandler.Source.UNKNOWN) return;
        if (dannypx.foe.handler.store.PetNameColours.isSkin(pet)) return;      // a skin put on a pet: not a new pet
        long now = System.currentTimeMillis();
        if (now - lastAt < 15_000L && ItemStack.isSameItemSameComponents(last, stack)) return;
        last = stack.copy();
        lastAt = now;
        dannypx.foe.helper.Safe.run("reward pet count", () -> dannypx.foe.handler.store.StatsDataHandler.instance().addRewardPet(pet));
        NotifierHandler.instance().notifyRewardPet(pet, source);
        // kept in the all-time history with how you got it
        dannypx.foe.helper.Safe.run("history reward pet", () -> {
            String rarity = dannypx.foe.screens.element.hud.PetPanelElement.rarityOf(pet);
            String how = switch (source) {
                case CONTEST -> "Contest";
                case EVENT -> "Event";
                case QUEST -> "Quest";
                case DAILY -> "Daily";
                default -> "Reward";
            };
            SessionStatsHandler.PetPull pull = SessionStatsHandler.pullOf(pet, rarity, how);
            dannypx.foe.handler.store.History.addPet(pull);
            SessionStatsHandler.instance().addRewardPull(pull);
        });
    }
}
