package dannypx.foe.handler.logic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.helper.KeyBindHelper;
import dannypx.foe.helper.WholeFile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * Locked slots of your own inventory, armor and off hand too: with the mouse on a slot, L locks it or unlocks it. What's
 * in a locked slot stays there: no click, drag, shift-click, number key, Q or double click takes it out. It's the place
 * that's locked, not the item, and only for what you (and FOE+) click: the server can still put things there, and more
 * of the same item can still join it (a catch, or a shift-click elsewhere). Kept for each account in config/fishonmcextras/locked_slots.json.
 */
public final class SlotLocks {
    private SlotLocks() {}

    /// The off hand's place in an inventory; 36 to 39 are the boots to the helmet.
    public static final int OFF_HAND = 40;
    private static final Identifier LOCK = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "icons/slot_lock");
    /// How long a locked slot is red after a click on it.
    private static final long FLASH_MS = 350;

    public static Supplier<Path> FILE = () -> FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("locked_slots.json");
    private static Map<String, Set<Integer>> all = null;
    private static final long[] flashes = new long[OFF_HAND + 1];
    private static long saidAt = 0;

    //region Which are locked
    private static boolean on() {
        return ConnectionHandler.instance().isOnServer() && Configs.mainConfig.enableMod.get() && Configs.keyBindConfig.lockSlots.get();
    }

    private static Set<Integer> mine() {
        if (all == null) all = read();
        var player = Minecraft.getInstance().player;
        return player == null ? Set.of() : all.getOrDefault(player.getUUID().toString(), Set.of());
    }

    /// Whether a place in your inventory (0 to 8 the hotbar, to 35 the rest, then armor and the off hand) is locked.
    public static boolean locked(int place) {
        return on() && mine().contains(place);
    }

    public static boolean locked(Slot slot) {
        int place = place(slot);
        return place >= 0 && locked(place);
    }

    /// A slot's place in your own inventory, or -1: it isn't one of yours.
    private static int place(Slot slot) {
        var player = Minecraft.getInstance().player;
        if (slot == null || player == null || slot.container != player.getInventory()) return -1;
        int place = slot.getContainerSlot();
        return place >= 0 && place <= OFF_HAND ? place : -1;
    }

    private static void toggle(int place) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        Set<Integer> now = new TreeSet<>(mine());
        if (!now.remove(place)) now.add(place);
        if (now.isEmpty()) all.remove(player.getUUID().toString());
        else all.put(player.getUUID().toString(), now);
        flashes[place] = 0;
        try {
            Files.createDirectories(FILE.get().getParent());
            WholeFile.write(FILE.get(), new GsonBuilder().setPrettyPrinting().create().toJson(all));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    private static Map<String, Set<Integer>> read() {
        Map<String, Set<Integer>> out = new TreeMap<>();
        try {
            if (Files.exists(FILE.get())) {
                Map<String, Set<Integer>> read = new Gson().fromJson(Files.readString(FILE.get()), new TypeToken<TreeMap<String, TreeSet<Integer>>>() {}.getType());
                if (read != null) read.forEach((who, places) -> {
                    if (places == null) return;
                    places.removeIf(n -> n == null || n < 0 || n > OFF_HAND);
                    if (!places.isEmpty()) out.put(who, places);
                });
            }
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
        return out;
    }

    /// Read again from the file the next time. For tests.
    public static void forget() {
        all = null;
    }
    //endregion

    //region Keeping them as they are
    /// Whether a click in a menu would take something out of a locked slot or put something in: it's left out then, and
    /// the slot goes red for a moment.
    public static boolean blocks(AbstractContainerMenu menu, int slotId, int button, ContainerInput type, Inventory yours) {
        if (!on() || mine().isEmpty() || Minecraft.getInstance().gui.screen() instanceof CreativeModeInventoryScreen) return false;
        List<Integer> hit = hits(menu, slotId, button, type, yours, mine());
        hit.removeIf(BaitSorterHandler.instance()::mayUse);
        if (hit.isEmpty()) return false;
        long now = System.currentTimeMillis();
        boolean quiet = true;
        for (int place : hit) {
            if (now - flashes[place] > FLASH_MS) quiet = false;
            flashes[place] = now;
        }
        if (!quiet) play(SoundEvents.CHEST_LOCKED, 1.4f, 0.35f);
        return true;
    }

    /// The locked places a click would change. Package-private for tests.
    static List<Integer> hits(AbstractContainerMenu menu, int slotId, int button, ContainerInput type, Inventory yours, Set<Integer> locks) {
        List<Integer> out = new ArrayList<>();
        Slot slot = slotId >= 0 && slotId < menu.slots.size() ? menu.slots.get(slotId) : null;
        int place = slot != null && slot.container == yours ? slot.getContainerSlot() : -1;
        if (place >= 0 && locks.contains(place) && type != ContainerInput.CLONE && type != ContainerInput.PICKUP_ALL) out.add(place);
        // a number key (or F) trades the slot with one of the hotbar (or the off hand)
        if (type == ContainerInput.SWAP && (button >= 0 && button < 9 || button == OFF_HAND) && locks.contains(button) && button != place) out.add(button);
        // a double click gathers the same item from everywhere
        ItemStack held = menu.getCarried();
        if (type == ContainerInput.PICKUP_ALL && !held.isEmpty())
            for (Slot s : menu.slots)
                if (s.container == yours && locks.contains(s.getContainerSlot()) && ItemStack.isSameItemSameComponents(s.getItem(), held))
                    out.add(s.getContainerSlot());
        return out;
    }

    /// Dragging what you hold over a locked slot leaves it out.
    public static boolean dragsOver(Slot slot, ItemStack held) {
        return slot != null && !held.isEmpty() && locked(slot);
    }

    /// Outside a menu: whether Q (the slot in your hand) or F (that one and the off hand) would empty a locked slot.
    public static boolean blocksKey(boolean offHand) {
        var player = Minecraft.getInstance().player;
        if (player == null || !Configs.keyBindConfig.lockSlotsOutside.get()) return false;
        return locked(player.getInventory().getSelectedSlot()) || offHand && locked(OFF_HAND);
    }

    /// Right-clicking with armor in your hand puts it on and the other piece in your hand: not from or to a locked slot.
    public static boolean blocksWearing(ItemStack held, boolean offHand) {
        var player = Minecraft.getInstance().player;
        var worn = held.get(DataComponents.EQUIPPABLE);
        if (player == null || worn == null || !worn.swappable() || !Configs.keyBindConfig.lockSlotsOutside.get()) return false;
        int from = offHand ? OFF_HAND : player.getInventory().getSelectedSlot();
        int to = worn.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR ? 36 + worn.slot().getIndex() : -1;
        return locked(from) || to >= 0 && locked(to);
    }

    /// Says in chat why nothing happened (there's no slot to turn red).
    public static void say() {
        long now = System.currentTimeMillis();
        if (now - saidAt < 4000) return;
        saidAt = now;
        FoeChat.send(FoeChat.line("LOCKED", FoeChat.GOLD).append(FoeChat.text("That slot is locked. In your inventory, press "))
                .append(FoeChat.highlight(key())).append(FoeChat.text(" on it to unlock it.")));
    }
    //endregion

    //region The key and the lock
    /// The key is still down from the last time: holding it sends it again and again.
    private static boolean down = false;

    /// Every tick.
    public static void tick() {
        if (down && !KeyBindHelper.isPressed(Configs.keyBindConfig.lockSlotKeybind)) down = false;
    }

    /// The lock key on one of your slots. Whether it was that.
    public static boolean keyPressed(AbstractContainerScreen<?> screen, Slot over, KeyEvent event) {
        if (!on() || over == null || screen instanceof CreativeModeInventoryScreen || screen.getFocused() instanceof EditBox) return false;
        if (!Configs.keyBindConfig.lockSlotKeybind.relevant(event.key(), event.hasControlDown(), event.hasShiftDown(), event.hasAltDown())) return false;
        int place = place(over);
        if (place < 0 || covered(screen) || BaitSorterHandler.instance().sorting()) return false;
        if (down) return true;
        down = true;
        toggle(place);
        play(locked(place) ? SoundEvents.IRON_TRAPDOOR_CLOSE : SoundEvents.IRON_TRAPDOOR_OPEN, 1.6f, 0.35f);
        return true;
    }

    /// One of FOE+'s own screens is over the menu: what's under the mouse isn't the slot you see.
    private static boolean covered(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        double x = mc.mouseHandler.getScaledXPos(mc.getWindow()), y = mc.mouseHandler.getScaledYPos(mc.getWindow());
        return dannypx.foe.handler.renderer.TravelMapHandler.instance().covers(screen)
                || dannypx.foe.handler.renderer.MoneyOfferScreen.instance().covers(screen)
                || dannypx.foe.handler.renderer.PresetsPanelHandler.instance().covers(screen, x, y)
                || dannypx.foe.handler.renderer.TradeScreen.instance().covers(screen, x, y);
    }

    /// The little lock on a locked slot, over its item.
    public static void draw(GuiGraphicsExtractor g, Slot slot) {
        int place = place(slot);
        if (place < 0 || Minecraft.getInstance().gui.screen() instanceof CreativeModeInventoryScreen || !locked(place)) return;
        long since = System.currentTimeMillis() - flashes[place];
        if (since < FLASH_MS) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, (int) (0xA0 * (1 - since / (float) FLASH_MS)) << 24 | 0xFF3030);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, LOCK, slot.x - 1, slot.y + 8, 8, 9, 0xFFFEFEFE);
    }

    /// Under a locked item's tooltip: that it is, and how to unlock it.
    public static List<Component> tooltip(Slot over, List<Component> lines) {
        if (!locked(over)) return lines;
        List<Component> out = new ArrayList<>(lines);
        out.add(Component.literal("Slot locked").withColor(FoeChat.GOLD).append(Component.literal(" (" + key() + " to unlock)").withColor(0xAAAAAA)));
        return out;
    }

    private static String key() {
        String key = KeyBindHelper.getKeyString(Configs.keyBindConfig.lockSlotKeybind);
        return key.length() == 1 ? key.toUpperCase(java.util.Locale.ROOT) : key;
    }

    private static void play(net.minecraft.sounds.SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }
    //endregion
}
