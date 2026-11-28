package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.fetch.GenericContainerScreenHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Right-click an empty quest slot in the server's quest menu and FOE+ starts a quest of the same kind as your last one
 * ("Hard", "Epic"): it clicks the slot, then the difficulty, then the kind in the server's two menus that follow, so it
 * takes one click instead of three. The kind is the one you last started (by hand or this way); before you've started
 * one, the kind most of your current quests are.
 */
public final class QuestQuickStart {
    private QuestQuickStart() {}

    static final List<String> DIFFICULTIES = List.of("EASY", "MEDIUM", "HARD");
    static final List<String> KINDS = List.of("Adult", "Large", "Rare", "Epic", "Legendary");
    private static final Pattern CATCH = Pattern.compile("Catch\\s+\\d+x\\s+(\\w+)");

    /// The quest last started: {difficulty, kind}, or nulls.
    private static String lastDifficulty, lastKind;

    /// Where a quick start is: picking the difficulty, then the kind; and what it's after.
    private enum Step { NONE, DIFFICULTY, KIND }
    private static Step step = Step.NONE;
    private static String wantDifficulty, wantKind;
    private static long stepSince, contentSince;
    private static int lastContent;

    static boolean on() {
        return Configs.mainConfig.enableMod.get() && Configs.inventoryScreenConfig.questRightClickStart.get();
    }

    static boolean questMenu(Screen s) {
        return s instanceof ContainerScreen c && GenericContainerScreenHandler.QUEST_SCREEN_CONTAINER.equals(c.getTitle().getString());
    }

    //region Reading the menu
    private static String lore(ItemStack st) {
        var l = st.get(DataComponents.LORE);
        if (l == null) return "";
        StringBuilder b = new StringBuilder();
        l.lines().forEach(c -> b.append(c.getString()).append('\n'));
        return b.toString();
    }

    /// Package-private for tests: an empty quest slot ("Click to start a quest").
    static boolean emptyQuest(String name, String lore) {
        return name.startsWith("Fishing Quest") && (lore.contains("ᴛᴏ sᴛᴀʀᴛ") || lore.contains("ᴛᴏ ꜱᴛᴀʀᴛ"));
    }

    /// Package-private for tests: a quest's difficulty from its lore ("ʜᴀʀᴅ ꞯᴜᴇsᴛ" → HARD), or null.
    static String difficultyOf(String lore) {
        if (lore.contains("ʜᴀʀᴅ")) return "HARD";
        if (lore.contains("ᴍᴇᴅɪᴜᴍ")) return "MEDIUM";
        if (lore.contains("ᴇᴀsʏ") || lore.contains("ᴇᴀꜱʏ")) return "EASY";
        return null;
    }

    /// Package-private for tests: a quest's kind from its lore ("Catch 26x Epic fish" → Epic), or null.
    static String kindOf(String lore) {
        Matcher m = CATCH.matcher(lore);
        if (!m.find()) return null;
        for (String k : KINDS) if (k.equalsIgnoreCase(m.group(1))) return k;
        return null;
    }

    /// The kind of quest to start: the last one started, else what most of the quests in this menu are.
    static String[] choice(ChestMenu menu) {
        if (lastDifficulty != null && lastKind != null) return new String[]{lastDifficulty, lastKind};
        Map<String, Integer> count = new HashMap<>();
        String best = null;
        int bestN = 0;
        for (int i = 0; i < menu.getContainer().getContainerSize(); i++) {
            ItemStack st = menu.getSlot(i).getItem();
            if (st.isEmpty() || !st.getHoverName().getString().startsWith("Fishing Quest")) continue;
            String l = lore(st), d = difficultyOf(l), k = kindOf(l);
            if (d == null || k == null) continue;
            String key = d + "|" + k;
            int n = count.merge(key, 1, Integer::sum);
            if (n > bestN) { bestN = n; best = key; }
        }
        return best == null ? null : best.split("\\|");
    }

    private static Slot slotAt(ContainerScreen s, double mx, double my) {
        var pos = (dannypx.foe.mixin.accessor.ContainerScreenPosAccessor) s;
        int left = pos.foe$leftPos(), top = pos.foe$topPos();
        for (Slot slot : s.getMenu().slots) {
            if (mx >= left + slot.x - 1 && mx < left + slot.x + 17 && my >= top + slot.y - 1 && my < top + slot.y + 17) return slot;
        }
        return null;
    }
    //endregion

    //region Clicks
    /// A click in the quest menu: a right-click on an empty quest starts the same kind (false: the click is FOE+'s);
    /// a click on a difficulty or kind is remembered as the last one started.
    public static boolean allowClick(Screen s, MouseButtonEvent event) {
        if (!on() || !questMenu(s)) return true;
        ContainerScreen c = (ContainerScreen) s;
        Slot slot = slotAt(c, event.x(), event.y());
        if (slot == null || slot.container != c.getMenu().getContainer()) return true;
        ItemStack st = slot.getItem();
        String name = st.getHoverName().getString().trim();
        if (event.button() == 0) {
            if (DIFFICULTIES.contains(name)) lastDifficulty = name;
            if (KINDS.contains(name)) lastKind = name;
            return true;
        }
        if (event.button() != 1 || !emptyQuest(name, lore(st))) return true;
        String[] want = choice(c.getMenu());
        if (want == null) {
            message(Component.literal("Start one quest by hand first: then right-click starts another of the same kind.").withStyle(ChatFormatting.GRAY));
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode == null || mc.player == null) return true;
        mc.gameMode.handleInventoryMouseClick(c.getMenu().containerId, slot.index, 0, ClickType.PICKUP, mc.player);
        wantDifficulty = want[0];
        wantKind = want[1];
        step = Step.DIFFICULTY;
        stepSince = System.currentTimeMillis();
        return false;
    }

    /// Every tick: the next click of a quick start, once the server's next menu is up and has stopped changing.
    public static void tick() {
        if (step == Step.NONE) return;
        long now = System.currentTimeMillis();
        if (now - stepSince > 5000L) { step = Step.NONE; return; }      // the server never showed it: give up
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof ContainerScreen c) || !questMenu(c) || mc.gameMode == null || mc.player == null) return;
        ChestMenu menu = c.getMenu();
        int h = 1;
        for (int i = 0; i < menu.getContainer().getContainerSize(); i++) h = h * 31 + ItemStack.hashItemAndComponents(menu.getSlot(i).getItem());
        h = h * 31 + menu.containerId;
        if (h != lastContent) { lastContent = h; contentSince = now; return; }
        if (now - contentSince < 120L) return;
        String want = step == Step.DIFFICULTY ? wantDifficulty : wantKind;
        for (int i = 0; i < menu.getContainer().getContainerSize(); i++) {
            ItemStack st = menu.getSlot(i).getItem();
            if (st.isEmpty() || !st.getHoverName().getString().trim().equals(want)) continue;
            mc.gameMode.handleInventoryMouseClick(menu.containerId, i, 0, ClickType.PICKUP, mc.player);
            if (step == Step.DIFFICULTY) {
                step = Step.KIND;
                stepSince = now;
            } else {
                lastDifficulty = wantDifficulty;
                lastKind = wantKind;
                step = Step.NONE;
            }
            lastContent = 0;
            return;
        }
    }
    //endregion

    /// The empty quest slot's tooltip says what a right-click starts.
    public static void tooltip(ItemStack stack, List<Component> lines) {
        if (!on()) return;
        Minecraft mc = Minecraft.getInstance();
        if (!questMenu(mc.screen) || !emptyQuest(stack.getHoverName().getString().trim(), lore(stack))) return;
        String[] want = choice(((ContainerScreen) mc.screen).getMenu());
        if (want == null) return;
        String what = want[0].charAt(0) + want[0].substring(1).toLowerCase(Locale.ROOT) + " " + want[1];
        lines.add(Component.literal("Right-click: start a " + what + " quest").withStyle(ChatFormatting.AQUA));
    }

    private static void message(Component text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("[FOE+] ").withStyle(ChatFormatting.AQUA).append(text), false);
    }
}
