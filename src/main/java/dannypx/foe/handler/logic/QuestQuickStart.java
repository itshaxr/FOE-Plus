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
import net.minecraft.world.inventory.ContainerInput;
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
 * takes one click instead of three. The kind is the one you last started in this location (by hand or this way), kept
 * on your computer, so Amazon can stay on Legendary while Cape Cod stays on Epic; with none started here yet, the kind
 * most of your quests here are; failing that, the last one started anywhere.
 */
public final class QuestQuickStart {
    private QuestQuickStart() {}

    static final List<String> DIFFICULTIES = List.of("EASY", "MEDIUM", "HARD");
    static final List<String> KINDS = List.of("Adult", "Large", "Rare", "Epic", "Legendary");
    private static final Pattern CATCH = Pattern.compile("Catch\\s+\\d+x\\s+(\\w+)");

    /// The quest last started anywhere: {difficulty, kind}, or nulls.
    private static String lastDifficulty, lastKind;
    /// The difficulty last clicked by hand (the kind click that follows completes the pair).
    private static String clickedDifficulty;

    /// The quest last started in each location ("AMAZON_RIVER" → "HARD|Legendary"), kept on your computer.
    static java.util.function.Supplier<java.nio.file.Path> FILE = () -> net.fabricmc.loader.api.FabricLoader.getInstance()
            .getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("quest_starts.json");
    private static Map<String, String> perPlace;

    /// Where a quick start is: picking the difficulty, then the kind; and what it's after.
    private enum Step { NONE, CLAIM, DIFFICULTY, KIND }
    /// The quest slot a claim was clicked on: once it's an empty quest again, it's clicked to start the next one.
    private static int claimSlot = -1;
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

    private static final Pattern PROGRESS = Pattern.compile("\\((\\d+)/(\\d+)\\)");

    /// Package-private for tests: a finished quest waiting to be claimed (its lore says to claim it, or its progress
    /// is full: "(26/26)").
    static boolean doneQuest(String name, String lore) {
        if (!name.startsWith("Fishing Quest") || emptyQuest(name, lore)) return false;
        String l = lore.toLowerCase(Locale.ROOT);
        if (lore.contains("ᴄʟᴀɪᴍ") || l.contains("claim")) return true;
        Matcher m = PROGRESS.matcher(lore);
        while (m.find()) {
            int have = Integer.parseInt(m.group(1)), need = Integer.parseInt(m.group(2));
            if (need > 0 && have >= need) return true;
        }
        return false;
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

    //region Per location
    /// The location the quest menu is for, as a key ("AMAZON_RIVER"), or null when unknown.
    static String place() {
        var l = PetLocationHandler.currentLocation();
        return l == null ? null : l.name();
    }

    private static Map<String, String> places() {
        if (perPlace == null) {
            perPlace = new HashMap<>();
            try {
                java.nio.file.Path f = FILE.get();
                if (java.nio.file.Files.exists(f)) {
                    Map<String, String> read = new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(f),
                            new com.google.gson.reflect.TypeToken<Map<String, String>>() {}.getType());
                    if (read != null) perPlace.putAll(read);
                }
            } catch (Exception e) {
                LoggerHandler.error(e);
            }
        }
        return perPlace;
    }

    /// Package-private for tests: the quest last started in this location, or null.
    static String[] lastAt(String place) {
        if (place == null) return null;
        String v = places().get(place);
        if (v == null) return null;
        String[] dk = v.split("\\|");
        return dk.length == 2 && DIFFICULTIES.contains(dk[0]) && KINDS.contains(dk[1]) ? dk : null;
    }

    /// Package-private for tests: remembers a quest started (in this location, and as the last one anywhere).
    static void started(String place, String difficulty, String kind) {
        if (difficulty == null || kind == null) return;
        lastDifficulty = difficulty;
        lastKind = kind;
        if (place == null || (difficulty + "|" + kind).equals(places().get(place))) return;
        places().put(place, difficulty + "|" + kind);
        try {
            java.nio.file.Path f = FILE.get();
            java.nio.file.Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, new com.google.gson.Gson().toJson(places()));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }
    //endregion

    //region Picked in the Restart panel
    public static final String DEFAULT = "DEFAULT";
    /// The panel's picks for each location (as {@link #place()}; "ANYWHERE" when it isn't known): "HARD|DEFAULT".
    static java.util.function.Supplier<java.nio.file.Path> PICKS_FILE = () -> net.fabricmc.loader.api.FabricLoader.getInstance()
            .getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("quest_picks.json");
    private static Map<String, String> picks;

    static String pickKey() {
        String p = place();
        return p == null ? "ANYWHERE" : p;
    }

    private static Map<String, String> picks() {
        if (picks == null) {
            picks = new HashMap<>();
            try {
                java.nio.file.Path f = PICKS_FILE.get();
                if (java.nio.file.Files.exists(f)) {
                    Map<String, String> read = new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(f),
                            new com.google.gson.reflect.TypeToken<Map<String, String>>() {}.getType());
                    if (read != null) picks.putAll(read);
                }
            } catch (Exception e) {
                LoggerHandler.error(e);
            }
        }
        return picks;
    }

    /// What the panel has picked here: {difficulty or DEFAULT, kind or DEFAULT}.
    public static String[] picked() {
        String v = picks().get(pickKey());
        String[] dk = v == null ? null : v.split("\\|");
        String d = dk != null && dk.length == 2 && DIFFICULTIES.contains(dk[0]) ? dk[0] : DEFAULT;
        String k = dk != null && dk.length == 2 && KINDS.contains(dk[1]) ? dk[1] : DEFAULT;
        return new String[]{d, k};
    }

    /// Picks a difficulty (`kind` false) or a kind here; DEFAULT goes back to the last one started.
    public static void pick(boolean kind, String value) {
        String[] now = picked();
        if (kind) now[1] = value; else now[0] = value;
        if (DEFAULT.equals(now[0]) && DEFAULT.equals(now[1])) picks().remove(pickKey());
        else picks().put(pickKey(), now[0] + "|" + now[1]);
        savePicks();
    }

    /// Whether the Restart panel is open (its box on the menu's edge opens and closes it; open to start with).
    public static boolean panelOpen() {
        return !"0".equals(picks().get("_open"));
    }

    public static void setPanelOpen(boolean open) {
        picks().put("_open", open ? "1" : "0");
        savePicks();
    }

    private static void savePicks() {
        try {
            java.nio.file.Path f = PICKS_FILE.get();
            java.nio.file.Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, new com.google.gson.Gson().toJson(picks()));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    //region The menus' own look for each difficulty and kind
    /// The colour and font the server gives each difficulty ("EASY", from its menu) and kind ("Epic", from its menu or
    /// a quest's "Catch 32x Epic fish"), learnt as the menus are seen and kept with the picks.
    public static net.minecraft.network.chat.Style styleOf(String name) {
        String v = picks().get("_style:" + name);
        if (v == null) return null;
        String[] p = v.split("\\|", -1);
        try {
            net.minecraft.network.chat.Style st = net.minecraft.network.chat.Style.EMPTY.withColor(Integer.parseInt(p[0], 16));
            if (p.length > 1 && !p[1].isEmpty()) {
                net.minecraft.resources.Identifier font = net.minecraft.resources.Identifier.tryParse(p[1]);
                if (font != null) st = st.withFont(new net.minecraft.network.chat.FontDescription.Resource(font));
            }
            return st;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static int learnTick;

    /// Every so often while a quest menu is up: the look of each difficulty and kind in it.
    static void learnStyles(ChestMenu menu) {
        if (++learnTick % 10 != 0) return;
        boolean changed = false;
        for (int i = 0; i < menu.getContainer().getContainerSize(); i++) {
            ItemStack st = menu.getSlot(i).getItem();
            if (st.isEmpty()) continue;
            String name = st.getHoverName().getString().trim();
            if (DIFFICULTIES.contains(name) || KINDS.contains(name)) changed |= learn(name, st.getHoverName());
            var lore = st.get(DataComponents.LORE);
            if (lore == null) continue;
            for (Component line : lore.lines()) {
                java.util.List<Object[]> parts = new java.util.ArrayList<>();
                line.visit((style, text) -> { parts.add(new Object[]{style, text}); return java.util.Optional.empty(); }, net.minecraft.network.chat.Style.EMPTY);
                for (Object[] part : parts) {
                    String t = ((String) part[1]).trim();
                    for (String k : KINDS) if (k.equalsIgnoreCase(t)) changed |= learn(k, (net.minecraft.network.chat.Style) part[0]);
                }
            }
        }
        if (changed) savePicks();
    }

    private static boolean learn(String name, Component c) {
        net.minecraft.network.chat.Style[] found = {null};
        c.visit((style, text) -> {
            if (!text.isBlank()) { found[0] = style; return java.util.Optional.of(Boolean.TRUE); }
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return found[0] != null && learn(name, found[0]);
    }

    private static boolean learn(String name, net.minecraft.network.chat.Style style) {
        if (style.getColor() == null) return false;
        String font = style.getFont() instanceof net.minecraft.network.chat.FontDescription.Resource r ? r.id().toString() : "";
        String v = String.format(Locale.ROOT, "%06X|%s", style.getColor().getValue() & 0xFFFFFF, font);
        return !v.equals(picks().put("_style:" + name, v));
    }
    //endregion

    //region Per slot: each quest slot restarts the quest it had last (an option in the Restart panel)
    public static boolean perSlot() {
        return "1".equals(picks().get("_perSlot"));
    }

    public static void setPerSlot(boolean on) {
        picks().put("_perSlot", on ? "1" : "0");
        savePicks();
    }

    private static int slotTick;

    /// Every so often while a quest menu is up: each slot's quest ("AMAZON_RIVER#12" → "HARD|Adult"), so a slot
    /// knows what it had once it's claimed, however that quest was started.
    static void learnSlots(ChestMenu menu) {
        if (++slotTick % 10 != 0) return;
        String place = place();
        if (place == null) return;
        boolean changed = false;
        for (int i = 0; i < menu.getContainer().getContainerSize(); i++) {
            ItemStack st = menu.getSlot(i).getItem();
            if (st.isEmpty()) continue;
            String name = st.getHoverName().getString().trim();
            if (!name.startsWith("Fishing Quest")) continue;
            String l = lore(st);
            if (emptyQuest(name, l)) continue;
            String d = difficultyOf(l), k = kindOf(l);
            if (d == null || k == null) continue;
            changed |= !(d + "|" + k).equals(places().put(place + "#" + i, d + "|" + k));
        }
        if (changed) savePlaces();
    }

    private static void savePlaces() {
        try {
            java.nio.file.Path f = FILE.get();
            java.nio.file.Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, new com.google.gson.Gson().toJson(places()));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    /// Package-private for tests: what a slot restarts with Per slot on: a finished quest its own kind (from its lore),
    /// an empty one the quest it had last; null when it isn't known (then as without Per slot).
    static String[] slotChoice(String place, int slot, String name, String lore) {
        if (doneQuest(name, lore)) {
            String d = difficultyOf(lore), k = kindOf(lore);
            if (d != null && k != null) return new String[]{d, k};
        }
        return place == null ? null : lastAt(place + "#" + slot);
    }

    /// What a right-click on this slot starts.
    static String[] choiceFor(ChestMenu menu, Slot slot) {
        if (perSlot()) {
            ItemStack st = slot.getItem();
            String[] own = slotChoice(place(), slot.index, st.getHoverName().getString().trim(), lore(st));
            if (own != null) return own;
        }
        return choice(menu);
    }
    //endregion

    public static List<String> difficulties() { return DIFFICULTIES; }
    public static List<String> kinds() { return KINDS; }
    public static boolean panelOn() { return on() && Configs.inventoryScreenConfig.questRestartPanel.get(); }
    public static boolean isQuestMenu(Screen s) { return questMenu(s); }
    //endregion

    /// What a right-click starts: the panel's picks, and for whatever is left on Default, the last quest started here
    /// ({@link #lastChoice}). Null when there's nothing to go on.
    static String[] choice(ChestMenu menu) {
        String[] base = lastChoice(menu);
        String[] p = picked();
        String d = !DEFAULT.equals(p[0]) ? p[0] : base == null ? null : base[0];
        String k = !DEFAULT.equals(p[1]) ? p[1] : base == null ? null : base[1];
        return d == null || k == null ? null : new String[]{d, k};
    }

    /// The kind of quest to start: the last one started in this location, else what most of the quests in this menu
    /// are, else the last one started anywhere.
    public static String[] lastChoice(ChestMenu menu) {
        String[] here = lastAt(place());
        if (here != null) return here;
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
        if (best != null) return best.split("\\|");
        return lastDifficulty != null && lastKind != null ? new String[]{lastDifficulty, lastKind} : null;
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
        if (event.button() == 1) {
            if (step != Step.NONE) return true;
            if (DIFFICULTIES.contains(name)) clickedDifficulty = name;
            if (KINDS.contains(name) && clickedDifficulty != null) started(place(), clickedDifficulty, name);
            return true;
        }
        String lr = lore(st);
        boolean done = doneQuest(name, lr);
        if (event.button() != 3 || !(done || emptyQuest(name, lr))) return true;
        String[] want = choiceFor(c.getMenu(), slot);
        if (want == null) {
            message(Component.literal("Start one quest by hand first, or pick a difficulty and rarity in the Restart panel beside the menu.").withStyle(ChatFormatting.GRAY));
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode == null || mc.player == null) return true;
        // a finished quest: claimed first (as a click on it does), then its empty slot starts the next one
        mc.gameMode.handleContainerInput(c.getMenu().containerId, slot.index, 0, ContainerInput.PICKUP, mc.player);
        wantDifficulty = want[0];
        wantKind = want[1];
        step = done ? Step.CLAIM : Step.DIFFICULTY;
        claimSlot = done ? slot.index : -1;
        stepSince = System.currentTimeMillis();
        lastContent = 0;
        return false;
    }

    /// Every tick: the next click of a quick start, once the server's next menu is up and has stopped changing.
    public static void tick() {
        Minecraft mc0 = Minecraft.getInstance();
        if (mc0.gui.screen() instanceof ContainerScreen c0 && questMenu(c0)) { learnStyles(c0.getMenu()); learnSlots(c0.getMenu()); }
        if (step == Step.NONE) return;
        long now = System.currentTimeMillis();
        if (now - stepSince > 5000L) { step = Step.NONE; return; }      // the server never showed it: give up
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof ContainerScreen c) || !questMenu(c) || mc.gameMode == null || mc.player == null) return;
        ChestMenu menu = c.getMenu();
        int h = 1;
        for (int i = 0; i < menu.getContainer().getContainerSize(); i++) h = h * 31 + ItemStack.hashItemAndComponents(menu.getSlot(i).getItem());
        h = h * 31 + menu.containerId;
        if (h != lastContent) { lastContent = h; contentSince = now; return; }
        if (now - contentSince < 120L) return;
        if (step == Step.CLAIM) {
            // claimed: once its slot is an empty quest again, that's clicked as a right-click on it would be
            if (claimSlot < 0 || claimSlot >= menu.getContainer().getContainerSize()) { step = Step.NONE; return; }
            ItemStack st = menu.getSlot(claimSlot).getItem();
            if (!emptyQuest(st.getHoverName().getString().trim(), lore(st))) return;
            mc.gameMode.handleContainerInput(menu.containerId, claimSlot, 0, ContainerInput.PICKUP, mc.player);
            step = Step.DIFFICULTY;
            stepSince = now;
            lastContent = 0;
            return;
        }
        String want = step == Step.DIFFICULTY ? wantDifficulty : wantKind;
        for (int i = 0; i < menu.getContainer().getContainerSize(); i++) {
            ItemStack st = menu.getSlot(i).getItem();
            if (st.isEmpty() || !st.getHoverName().getString().trim().equals(want)) continue;
            mc.gameMode.handleContainerInput(menu.containerId, i, 0, ContainerInput.PICKUP, mc.player);
            if (step == Step.DIFFICULTY) {
                step = Step.KIND;
                stepSince = now;
            } else {
                started(place(), wantDifficulty, wantKind);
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
        String nm = stack.getHoverName().getString().trim(), lr = lore(stack);
        boolean done = doneQuest(nm, lr);
        if (!questMenu(mc.gui.screen()) || !(done || emptyQuest(nm, lr))) return;
        ContainerScreen cs = (ContainerScreen) mc.gui.screen();
        String[] want = null;
        if (perSlot()) {
            for (Slot sl : cs.getMenu().slots) {
                if (sl.container == cs.getMenu().getContainer() && sl.getItem() == stack) { want = choiceFor(cs.getMenu(), sl); break; }
            }
        }
        if (want == null) want = choice(cs.getMenu());
        if (want == null) return;
        String what = want[0].charAt(0) + want[0].substring(1).toLowerCase(Locale.ROOT) + " " + want[1];
        lines.add(Component.literal(done ? "Right-click: claim it and start a " + what + " quest" : "Right-click: start a " + what + " quest").withStyle(ChatFormatting.AQUA));
    }

    private static void message(Component text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("[FOE+] ").withStyle(ChatFormatting.AQUA).append(text));
    }
}
