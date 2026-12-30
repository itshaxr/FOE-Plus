package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.mixin.accessor.MinecraftAccessor;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Keeps FOE+'s hidden menus (/menu, /quests, /comp, /crew info) out of the way of the ones you open yourself. The server
 * has one menu open at a time: a chest clicked just before FOE+'s own /menu arrived was replaced by it (and /menu popped
 * up), and one clicked just after was closed along with it.
 * <ul>
 *   <li>No hidden menu is asked for within {@link #QUIET_MS} of a right click that could open something: the chest
 *   takes a moment to come back from the server, and until then no screen shows it's on its way.</li>
 *   <li>A right click made while a hidden menu is on its way waits for that to be read and closed (a round trip to the
 *   server), and is then made as usual, if you're still pointing at the same thing. A command you type waits the same way.</li>
 *   <li>Should one of FOE+'s still come while you have a server menu open (the server lagging), it's never shown: it's read
 *   and closed, and yours, which it took the place of, is opened again.</li>
 * </ul>
 * What was done in which order is kept by number ({@link #next()}), so a menu can be told for FOE+'s or yours.
 */
public final class YourClicks {
    private YourClicks() {}

    public static final long QUIET_MS = 3_000L;
    /// The longest a click waits.
    static final long HOLD_MS = 2_000L;

    /// What was clicked: a block's place, an entity's number or the item in your hand; and since when it's waited.
    private record Held(Object what, long since) {}

    /// Counts what you and FOE+ do that can open a menu; and the last of each of yours.
    private static long count = 0L, clicked = 0L, typed = 0L, inMenu = 0L;
    /// What the last click was on (to open it again), or null.
    private static Object lastOn = null;
    /// Whether a menu has opened since that click, and what the one on your screen was opened by (null: by the server).
    private static boolean answered = false;
    private static Object openedBy = null;
    private static final long ANSWER_MS = 5_000L;

    /// From the packet listener: a menu that isn't FOE+'s is opening.
    public static void menuOpened() {
        openedBy = waiting() ? lastOn : null;
        answered = true;
    }

    /// Your last right click hasn't opened anything yet, and still may.
    private static boolean waiting() {
        return lastOn != null && !answered && System.currentTimeMillis() - lastAt < ANSWER_MS;
    }

    private static final java.util.List<String> commands = new java.util.ArrayList<>();
    private static long commandsSince = 0L;
    private static boolean sending = false;
    /// The longest a command you type waits.
    static final long HOLD_COMMAND_MS = 4_000L;

    static long next() {
        return ++count;
    }

    private static void note(Object on) {
        lastAt = System.currentTimeMillis();
        clicked = next();
        lastOn = on;
        answered = false;
    }

    /// Whether you've done nothing since FOE+ did its thing number `mine` that could have opened a menu without one being
    /// open to click in. With a server menu open, that's what your last right click was for.
    static boolean nothingSince(long mine) {
        return typed < mine && inMenu < mine && (clicked < mine || serverMenuOpen());
    }

    /// The same, or all you've done is right-click something: that can be clicked again, so hiding what came loses nothing
    /// (was it yours, the click opens it again).
    static boolean nothingLost(long mine) {
        return nothingSince(mine) || typed < mine && inMenu < mine && (answered || waiting());
    }

    static boolean typedSince(long mine) {
        return typed > mine;
    }

    /// Whether FOE+'s menu, asked for as number `mine`, is taking the place of one of yours (open, or on its way).
    static boolean takesYours(long mine) {
        return serverMenuOpen() || clicked > mine && held == null && waiting();
    }

    /// A server menu on your screen (your own inventory isn't one).
    static boolean serverMenuOpen() {
        var s = Minecraft.getInstance().gui.screen();
        return s instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                && !(s instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen)
                && !(s instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen);
    }

    /// From MultiPlayerGameModeMixin: you clicked in a menu (a button there can open another).
    public static void inMenu() {
        inMenu = next();
    }

    /// A hidden menu of FOE+'s took the place of the one you had open, on the server: yours is dead there, so it's closed
    /// here too and what you clicked to open it (if you did) is clicked again.
    static void openYoursAgain() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null && !serverMenuOpen()) return;
        Object on = serverMenuOpen() ? openedBy : waiting() ? lastOn : null;
        if (serverMenuOpen()) mc.player.clientSideCloseContainer();
        if (on != null) held = new Held(on, System.currentTimeMillis());
        LoggerHandler.info("A hidden menu came while you had one open: kept hidden" + (held != null ? ", yours opened again" : ""));
    }

    /// A command about to be sent: false when it has to wait for a hidden menu (it's sent once that's closed).
    public static boolean allowCommand(String command) {
        return dannypx.foe.helper.Safe.get("your command", () -> {
            if (sending || SilentMenuHandler.instance().isOwn(command) || !ConnectionHandler.instance().isOnServer()
                    || !Configs.mainConfig.enableMod.get() || !onItsWay()) return true;
            if (commands.isEmpty()) commandsSince = System.currentTimeMillis();
            if (commands.size() < 8) commands.add(command);
            return false;
        }, true);
    }

    /// A command sent (yours or FOE+'s).
    public static void onCommandSent(String command) {
        if (!SilentMenuHandler.instance().isOwn(command)) typed = next();
    }

    private static void sendCommands(Minecraft mc) {
        if (commands.isEmpty() || onItsWay() && System.currentTimeMillis() - commandsSince < HOLD_COMMAND_MS) return;
        var all = java.util.List.copyOf(commands);
        commands.clear();
        if (mc.getConnection() == null) return;
        sending = true;
        try {
            for (String c : all) mc.getConnection().sendCommand(c);
        } finally {
            sending = false;
        }
    }

    private static long lastAt = 0L;
    private static Held held = null;
    private static boolean replaying = false;

    /// When you last right-clicked something that could open a menu.
    public static long lastAt() {
        return lastAt;
    }

    public static boolean justNow() {
        return held != null || System.currentTimeMillis() - lastAt < QUIET_MS;
    }

    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> on(player, level, hand, hit.getBlockPos(),
                !rod(player) || opens(level, hit.getBlockPos())));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> on(player, level, hand, entity.getId(), true));
        // (an item can open a menu too; casting your rod never does)
        UseItemCallback.EVENT.register((player, level, hand) -> on(player, level, hand, player.getMainHandItem().getItem(),
                !(player.getItemInHand(hand).getItem() instanceof FishingRodItem)));
        // (a left click can open one as well: a crate's contents)
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide()) note(null);
            return InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, level, hand, pos, side) -> {
            if (level.isClientSide() && opens(level, pos)) note(null);
            return InteractionResult.PASS;
        });
    }

    private static boolean rod(Player player) {
        return player.getMainHandItem().getItem() instanceof FishingRodItem;
    }

    private static boolean opens(Level level, BlockPos at) {
        return level.getBlockEntity(at) != null || level.getBlockState(at).getMenuProvider(level, at) != null;
    }

    private static InteractionResult on(Player player, Level level, InteractionHand hand, Object what, boolean opens) {
        if (!opens || !level.isClientSide() || player != Minecraft.getInstance().player) return InteractionResult.PASS;
        return dannypx.foe.helper.Safe.get("your click", () -> {
            if (!ConnectionHandler.instance().isOnServer() || !Configs.mainConfig.enableMod.get()) return InteractionResult.PASS;
            long now = System.currentTimeMillis();
            // (one that waits only counts once it's really made)
            lastAt = now;
            if (!replaying && onItsWay()) {
                // (the button held down clicks again and again: it still only waits from the first)
                if (hand == InteractionHand.MAIN_HAND || held == null) held = new Held(what, held == null ? now : held.since);
                return InteractionResult.FAIL;   // nothing's sent
            }
            held = null;
            CompSyncHandler.instance().makeRoom();
            note(what);   // (after that, so what opens now is yours)
            return InteractionResult.PASS;
        }, InteractionResult.PASS);
    }

    /// Whether one of FOE+'s hidden menus has been asked for and isn't read and closed yet.
    private static boolean onItsWay() {
        return SilentMenuHandler.instance().readBusy() || CompSyncHandler.instance().onItsWay() || FriendInfoHandler.instance().crewMenuOnItsWay();
    }

    /// Every tick, after the handlers above.
    public static void tick(Minecraft mc) {
        if (mc.player == null) commands.clear();
        else sendCommands(mc);
        // (swapping hands opens a menu on some servers)
        if (mc.gui.screen() == null && mc.options.keySwapOffhand.isDown()) note(null);
        Held click = held;
        if (click == null) return;
        if (mc.player == null || mc.gameMode == null || mc.gui.screen() != null) {
            held = null;
            return;
        }
        if (onItsWay() && System.currentTimeMillis() - click.since < HOLD_MS) return;
        held = null;
        if (!stillOn(mc, click.what)) return;
        CompSyncHandler.instance().makeRoom();
        replaying = true;
        try {
            ((MinecraftAccessor) mc).foe$startUseItem();
        } finally {
            replaying = false;
        }
    }

    private static boolean stillOn(Minecraft mc, Object what) {
        HitResult hit = mc.hitResult;
        if (what instanceof BlockPos at) return hit instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK && b.getBlockPos().equals(at);
        if (what instanceof Integer id) return hit instanceof EntityHitResult e && e.getEntity().getId() == id;
        ItemStack now = mc.player.getMainHandItem();
        return now.getItem() == what;
    }
}
