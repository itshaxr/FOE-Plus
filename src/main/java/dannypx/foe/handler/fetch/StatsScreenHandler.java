package dannypx.foe.handler.fetch;

import dannypx.foe.handler.Handler;
import dannypx.foe.handler.logic.CodeExecuterHandler;
import dannypx.foe.handler.logic.NotifierHandler;
import dannypx.foe.handler.store.ConstantDataHandler;
import dannypx.foe.handler.store.ProfileDataHandler;
import dannypx.foe.handler.store.StatsDataHandler;
import dannypx.foe.helper.TextHelper;
import dannypx.foe.item.FishTagObject;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.type.tuple.Triplet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class StatsScreenHandler extends Handler {
    private static StatsScreenHandler INSTANCE = new StatsScreenHandler();

    public static StatsScreenHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new StatsScreenHandler();
        }
        return INSTANCE;
    }

    //region Fields
    private boolean importStats = false;
    private boolean isScanned = false;
    private List<Component> statsLore = new ArrayList<>();

    public void setImportStats(boolean importStats) {
        this.importStats = importStats;
    }

    public List<Component> getStatsLore() {
        return statsLore;
    }
    //endregion

    //region Methods
    public void init(ContainerScreen screen) {
        isScanned = false;

        ScreenEvents.afterTick(screen).register(dannypx.foe.helper.SafeScreen.tick("StatsScreenHandler:57", screen1 -> {
            this.tick(screen);
        }));
    }

    public void tick(ContainerScreen screen) {
        if(!isScanned
                && screen.getMenu().slots.get(23).getItem().getItem() == Items.KNOWLEDGE_BOOK
        ) {
            isScanned = true;
            this.checkStats(screen.getMenu());
        }
    }

    public void checkStats(ChestMenu chestMenu) {
        if(this.importStats) {
            CodeExecuterHandler.runLater(2, () -> {
                Slot statSlot = chestMenu.getSlot(23);
                Pair<Boolean, Map<String, Map<String, StatsDataHandler.Stat<Integer, Integer>>>> completed = this.extractData(statSlot.getItem());

                if(completed.value1()) {
                    ProfileDataHandler.instance().updateImportStats(true);
                    StatsDataHandler.instance().updateImportStats(true, completed.value2());
                    NotifierHandler.instance().notifyImportStatsCompleted();
                }
            });

            this.importStats = false;
        }
    }

    private Pair<Boolean, Map<String, Map<String, StatsDataHandler.Stat<Integer, Integer>>>> extractData(ItemStack stack) {
        if(stack.get(DataComponents.LORE) != null) {
            List<Component> loreLines = stack.get(DataComponents.LORE).lines();
            this.statsLore = loreLines;
            if(loreLines.size() > 7) {
                int totalFish = this.extractTotal(loreLines.get(6));
                // The server only knows counts, not dry streaks: every streak you had is kept (StatsOverride), and a
                // number you typed in yourself is asked about rather than replaced.
                Map<String, Map<String, Integer>> found = new HashMap<>();

                // Each line is read by its name (Common, Large, Albino …), not by where it sits: the server's list
                // isn't always the same length (a new variant, a line it adds), and reading by position put counts
                // under the wrong rarity or variant, or missed them.
                AtomicInteger normalCount = new AtomicInteger(totalFish);
                String[] categories = {FishTagObject.RARITY, FishTagObject.FISH_SIZE, FishTagObject.VARIANT};
                for (int i = 7; i < loreLines.size(); i++) {
                    Component line = loreLines.get(i);
                    for (String category : categories) {
                        Triplet<Boolean, String, Integer> data =
                                this.extractStat(ConstantDataHandler.instance().getConstantData().fishData.getOrDefault(category, new HashMap<>()), line);
                        if (!data.value1()) continue;
                        if (category.equals(FishTagObject.VARIANT) && data.value2().equals("normal")) break;
                        if (category.equals(FishTagObject.VARIANT)) normalCount.set(normalCount.get() - data.value3());
                        found.computeIfAbsent(category, k -> new HashMap<>()).put(data.value2(), data.value3());
                        break;
                    }
                }

                found.computeIfAbsent(FishTagObject.VARIANT, k -> new HashMap<>()).put("normal", Math.max(0, normalCount.get()));
                dannypx.foe.handler.store.StatsOverride.offer("/stats", totalFish, found);

                return Pair.ofTrue(StatsDataHandler.instance().getStatsData().fishData);
            }
        }
        return Pair.ofFalse(new HashMap<>());
    }

    /// The "caught on" value that keeps an existing dry streak with the new fish total; a field
    /// you had no record of starts at 0 like before.
    public static int keepStreak(StatsDataHandler.Stat<Integer, Integer> old, int oldTotal, int newTotal) {
        if (old == null || old.caughtOn() == null) return newTotal;
        int streak = Math.max(0, oldTotal - old.caughtOn());
        return newTotal - streak;
    }

    private Triplet<Boolean, String, Integer> extractStat(Map<String, Component> constants, Component line) {
        if(line.getSiblings().size() > 2) {
            String field = line.getSiblings().get(1).getString().trim();
            String key = ConstantDataHandler.keysFromField(constants, field).findFirst().orElse(null);
            if(key != null) {
                int amount = TextHelper.toIntFromString(line.getSiblings().get(2).getString());

                return Triplet.ofTrue(key, amount);
            }
        }
        // the line split up another way (the frame as the line, the text nested in it): its text
        // without the frame is the field, then the amount
        var runs = dannypx.foe.item.LoreReader.content(line);
        if (runs.size() >= 2) {
            String field = runs.get(0).text().trim();
            String key = ConstantDataHandler.keysFromField(constants, field).findFirst().orElse(null);
            if (key != null) return Triplet.ofTrue(key, TextHelper.toIntFromString(runs.get(1).text()));
        }
        return Triplet.ofFalse("", 0);
    }

    private int extractTotal(Component component) {
        if(component.getSiblings().size() > 2) {
            return TextHelper.toIntFromString(component.getSiblings().get(2).getString());
        }
        var runs = dannypx.foe.item.LoreReader.content(component);
        if (runs.size() >= 2) return TextHelper.toIntFromString(runs.get(1).text());
        return 1;
    }
    //endregion

    //region Dev
    /// Field, Pair<Value, Tooltip>
    protected Map<String, Pair<MutableComponent, MutableComponent>> _getFields() {
        return Map.of(
                "statsLore", Pair.of(Component.literal("[statsLore]"), TextHelper.literal(getStatsLore()))
        );
    }
    //endregion
}
