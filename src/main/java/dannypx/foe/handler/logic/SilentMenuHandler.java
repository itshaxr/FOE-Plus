package dannypx.foe.handler.logic;

import dannypx.foe.handler.fetch.GenericContainerScreenHandler;
import dannypx.foe.handler.fetch.QuestScreenHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Reads a server menu without showing it: sends the command, stops that menu from opening, reads
 * its items as they arrive and closes it again. /menu gives your profile (Luck & Scale) and the
 * Daily Missions; /quests gives the location quests for the Quests panel. Only runs while you
 * have no screen open, so nothing you're doing is interrupted. Requests made close together are
 * merged into one read.
 */
public class SilentMenuHandler {
    private static SilentMenuHandler INSTANCE = new SilentMenuHandler();

    /// What can be read: the command and the title of the menu it opens.
    public enum Target {
        MENU("menu", DailyQuestHandler.MAIN_MENU_SCREEN_CONTAINER),
        QUESTS("quests", GenericContainerScreenHandler.QUEST_SCREEN_CONTAINER),
        /// once, on your first join on this version (CollectionsSync)
        COLLECTIONS("collections", GenericContainerScreenHandler.GENERIC_SCREEN_CONTAINER),
        /// the seasonal event's menu (SeasonEventHandler)
        EVENT("event", SeasonEventHandler.TITLE);

        final String command;
        final String title;

        Target(String command, String title) {
            this.command = command;
            this.title = title;
        }
    }

    /// Ordinary reads (e.g. after catches) never come more often than this per menu. Every read
    /// opens a menu on the server for a moment, and while it is open the server ignores clicks
    /// and casting, so reads are kept rare.
    private static final long MIN_GAP_MS = 60_000L;
    /// Ordinary reads also wait this long after your last catch or cast (you're fishing).
    private static final long QUIET_AFTER_FISHING_MS = 20_000L;
    /// A location change is read right away (priority): it skips the two waits above, and only
    /// waits up to this long for a moment when your bobber isn't out.
    private static final long PRIORITY_WAIT_FOR_BOBBER_MS = 15_000L;
    private long lastFishingSeen = 0L;
    /// How long to wait for the server to answer.
    private static final long ANSWER_MS = 4_000L;
    /// A request that couldn't run (you were busy the whole time) waits up to this long.
    private static final long GIVE_UP_MS = 10 * 60_000L;

    private final Map<Target, Long> dueAt = new EnumMap<>(Target.class);
    private final Map<Target, Boolean> priority = new EnumMap<>(Target.class);
    /// How long a priority read may wait for your bobber to come in (shortest asked for wins).
    private final Map<Target, Long> bobberWait = new EnumMap<>(Target.class);
    private final Map<Target, Long> lastRead = new EnumMap<>(Target.class);
    /// The read in progress (sent, waiting for its menu), or null.
    private Target current = null;
    /// While > now, the next menu the server opens with current's title is our silent read.
    private long expectMenuUntil = 0L;
    /// Container id of the silent menu being read, or -1.
    private int containerId = -1;
    private long openedAt = 0L;

    /// The server makes you wait 5 s between some commands ("Wait 5 seconds."), so background
    /// commands keep at least this far from your own commands and from each other.
    private static final long QUIET_AFTER_ACTIVITY_MS = 6_000L;
    private static final long BACKGROUND_COMMAND_GAP_MS = 5_500L;
    private long lastBackgroundCommandAt = 0L;
    private String lastBackgroundCommand = "";
    /// …nor right after you closed a screen (or the chat box).
    private static final long QUIET_AFTER_SCREEN_MS = 1_500L;
    private long lastUserActivity = 0L;
    private long lastScreenSeen = 0L;
    private boolean sendingOwn = false;
    /// You sent the same command while we were waiting for its menu: the next one may be yours.
    private boolean userCommandDuringWait = false;

    /// Called for every command or chat message sent; ours are ignored.
    public void onMessageSent() {
        if (sendingOwn) return;
        CompSyncHandler.instance().onUserActivity();
        lastUserActivity = System.currentTimeMillis();
    }

    /// You sent a command (called after the above): the very one FOE+ is waiting for the menu of means it's yours to see.
    public void onCommandSent(String command) {
        if (current == null || isOwn(command) || System.currentTimeMillis() > expectMenuUntil) return;
        String word = command.trim().split(" ")[0];
        if (word.substring(word.indexOf(':') + 1).equalsIgnoreCase(current.command)) userCommandDuringWait = true;
    }

    public static SilentMenuHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new SilentMenuHandler();
        }
        return INSTANCE;
    }

    /// True when a background command (a silent read, the contest refresh) may be sent now: no
    /// screen of any kind is open (inventory, chest, Auction House, chat...), you closed the last
    /// one a moment ago at least, you haven't just typed a command, and no silent read is in
    /// progress. Anything that can't run now waits and tries again.
    public boolean isQuietForBackgroundCommand() {
        // a /menu or /quests read that can go now goes first: the server takes one command every 5 seconds, and
        // the other quiet commands on joining (/communityevent, /active, /events, /minievent, the contest) used to
        // put Luck & Scale and the Daily Quests 20 to 30 seconds back
        return quiet() && !readReady(System.currentTimeMillis());
    }

    /// Whether a read is due (or nearly) and could be sent: one the other background commands wait for.
    private boolean readReady(long now) {
        Minecraft mc = Minecraft.getInstance();
        boolean bobberOut = mc.player != null && mc.player.fishing != null;
        for (Target target : Target.values()) {
            Long due = dueAt.get(target);
            if (due != null && due <= now + 2_500L && sendable(target, now, Math.max(0L, now - due), bobberOut)) return true;
        }
        return false;
    }

    /// Whether a due read may be sent now (a priority one between casts, an ordinary one not too soon after the
    /// last nor while you're fishing).
    /// Where the server said "You cannot access quests here!" to our own /quests (your crew island): no /quests is
    /// sent there again, until you're somewhere else.
    private String questsDeniedAt = null;

    private static String here() {
        try {
            return dannypx.foe.handler.fetch.BossEventHandler.instance().getLocation().getString().replaceAll("[\\uE000-\\uF8FF]", "").trim();
        } catch (RuntimeException e) {
            return "";
        }
    }

    /// "QUEST » You cannot access quests here!" in answer to FOE+'s own /quests: hidden, and /quests isn't sent
    /// again at this place. Your own /quests' answer still shows.
    private boolean hideQuestsDenied(String text) {
        String plain = net.minecraft.ChatFormatting.stripFormatting(text);
        if (plain == null || !plain.toLowerCase(java.util.Locale.ROOT).contains("cannot access quests")) return false;
        long now = System.currentTimeMillis();
        boolean ours = now - lastRead.getOrDefault(Target.QUESTS, 0L) < 5_000L && lastUserActivity < lastRead.getOrDefault(Target.QUESTS, 0L);
        if (!ours) return false;
        questsDeniedAt = here();
        dueAt.remove(Target.QUESTS);
        priority.remove(Target.QUESTS);
        bobberWait.remove(Target.QUESTS);
        if (current == Target.QUESTS) { current = null; expectMenuUntil = 0L; }
        asked = null;
        return true;
    }

    private boolean sendable(Target target, long now, long sinceDue, boolean bobberOut) {
        if (target == Target.QUESTS && questsDeniedAt != null) {
            if (questsDeniedAt.equals(here())) return false;
            questsDeniedAt = null;   // somewhere else now: quests can be read again
        }
        if (Boolean.TRUE.equals(priority.get(target)))
            return !waitForBobber(bobberOut, sinceDue, bobberWait.getOrDefault(target, PRIORITY_WAIT_FOR_BOBBER_MS));
        return now - lastRead.getOrDefault(target, 0L) >= MIN_GAP_MS && now - lastFishingSeen >= QUIET_AFTER_FISHING_MS;
    }

    /// No screen open, nothing typed just now, no other background command just sent, no read under way.
    private boolean quiet() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (mc.player == null || mc.getConnection() == null || mc.gui.screen() != null) return false;
        if (now - lastScreenSeen < QUIET_AFTER_SCREEN_MS || now - lastUserActivity < QUIET_AFTER_ACTIVITY_MS) return false;
        if (now - lastBackgroundCommandAt < BACKGROUND_COMMAND_GAP_MS) return false;
        // you've just clicked a chest or someone: what that opens is still on its way, and ours would take its place
        if (YourClicks.justNow()) return false;
        return containerId == -1 && now > expectMenuUntil && !CompSyncHandler.instance().running();
    }

    /// For CompSyncHandler, which reads /comp behind FOE+'s own screens too: ms since you last typed a command or
    /// chat, since the last background command, since your bobber was last out; and whether a read is under way.
    public long sinceUserActivity() { return System.currentTimeMillis() - lastUserActivity; }
    public long sinceBackgroundCommand() { return System.currentTimeMillis() - lastBackgroundCommandAt; }
    public long sinceFishing() { return System.currentTimeMillis() - lastFishingSeen; }
    public boolean readBusy() { return containerId != -1 || System.currentTimeMillis() <= expectMenuUntil; }

    /// For a background command that opens no menu and isn't held up by one (/find): not while our own
    /// silent menu is on its way, nor just after you typed something or after another background command.
    public boolean isQuietForChatCommand(long gapMs) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (mc.player == null || mc.getConnection() == null) return false;
        if (now - lastUserActivity < 2_500L || now - lastBackgroundCommandAt < gapMs) return false;
        return containerId == -1 && now > expectMenuUntil && !CompSyncHandler.instance().running();
    }

    /// Sends a background command of FOE+'s own (not counted as yours).
    public void sendOwnCommand(String command) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return;
        noteBackgroundCommand(command);
        sendingOwn = true;
        try {
            mc.getConnection().sendCommand(command);
        } finally {
            sendingOwn = false;
        }
    }

    /// Called just before a background command is sent.
    public void noteBackgroundCommand(String command) {
        lastBackgroundCommandAt = System.currentTimeMillis();
        lastBackgroundCommand = command;
    }

    /// "Data is still loading in. Please wait a moment before trying again."
    private static final java.util.regex.Pattern STILL_LOADING = java.util.regex.Pattern.compile(
            "(?i)^\\s*data is still loading in\\.?\\s*please wait a moment before trying again\\.?\\s*$");
    private static final java.util.regex.Pattern COOLDOWN = java.util.regex.Pattern.compile("^\\s*Wait (\\d+) seconds?\\.?\\s*$");

    /// The server's "Wait 5 seconds." answer to one of our background commands: hidden from chat,
    /// and the command is tried again once the wait is over. Your own commands' answers show.
    public boolean hideCooldownReply(String text) {
        if (hideQuestsDenied(text)) return true;
        if (System.currentTimeMillis() - lastBackgroundCommandAt > 3_000L) return false;
        if (lastUserActivity >= lastBackgroundCommandAt) return false; // the reply may be to your own command
        String plain = net.minecraft.ChatFormatting.stripFormatting(text);
        java.util.regex.Matcher m = COOLDOWN.matcher(plain == null ? "" : plain);
        long retryMs;
        if (m.matches()) retryMs = Long.parseLong(m.group(1)) * 1000L + 1_500L;
        // just after joining the server isn't ready for commands yet: try again in a few seconds (this used to
        // leave the Mini Event HUD empty until you typed /minievent yourself)
        else if (STILL_LOADING.matcher(plain == null ? "" : plain).matches()) retryMs = 3_000L;
        else return false;
        Target retry = null;
        for (Target t : Target.values()) if (t.command.equals(lastBackgroundCommand)) retry = t;
        if (retry != null) {
            expectMenuUntil = 0L;
            current = null;
            asked = null;
            schedule(retry, retryMs, true);
        } else if (lastBackgroundCommand.equals("contest")) {
            ContestTrackerHandler.instance().retryRefreshIn(retryMs);
        } else if (lastBackgroundCommand.equals("communityevent")) {
            CommunityEventHandler.instance().retryIn(retryMs);
        } else if (lastBackgroundCommand.equals("events")) {
            EventTimesHandler.instance().retryIn(retryMs);
        } else if (lastBackgroundCommand.equals("minievent")) {
            MiniEventHandler.instance().retryIn(retryMs);
        } else if (lastBackgroundCommand.equals("comp")) {
            CompSyncHandler.instance().retryIn(retryMs);
        } else if (lastBackgroundCommand.equals("active")) {
            ActiveBoostersHandler.instance().retryIn(retryMs);
        } else if (lastBackgroundCommand.startsWith("find ")) {
            FindHandler.instance().retryIn(retryMs);
        }
        lastBackgroundCommandAt = 0L;
        return true;
    }

    /// The one read of /collections (CollectionsSync): waits like an ordinary read (not while you're fishing).
    public void requestCollections() {
        schedule(Target.COLLECTIONS, 0L, false);
    }

    /// A read of /event (SeasonEventHandler); {@code soon}: between casts, not only once you've stopped fishing.
    public void requestEvent(long delayMs, boolean soon) {
        schedule(Target.EVENT, delayMs, soon);
        // you fish without a break: it waits up to a minute for your line to come in, then goes anyway
        if (soon) bobberWait.merge(Target.EVENT, 60_000L, Math::min);
    }

    /// When a read was last sent (0: never).
    public long lastSent(Target target) {
        return lastRead.getOrDefault(target, 0L);
    }

    /// An ordinary /menu read {@code delayMs} from now (after catches, on joining).
    public void request(long delayMs) {
        schedule(Target.MENU, delayMs, false);
    }

    /// A /menu read that can't wait for you to stop fishing (a booster started or ended, so Luck
    /// and Scale just changed): it waits at most a few seconds for a moment between casts.
    public void requestSoon(long delayMs) {
        schedule(Target.MENU, delayMs, true);
        bobberWait.merge(Target.MENU, PRIORITY_WAIT_FOR_BOBBER_MS, Math::min);
    }

    /// A /menu read in no hurry, for someone who fishes without a break: it goes the moment your line is in.
    public void requestBetweenCasts() {
        // (one that's waiting already, for something sooner, brings the same)
        if (Boolean.TRUE.equals(priority.get(Target.MENU))) return;
        schedule(Target.MENU, 0L, true);
        bobberWait.put(Target.MENU, GIVE_UP_MS * 2);
    }

    /// A /menu read for a change you just made yourself (you equipped or unequipped a pet), so
    /// Luck & Scale catch up within a few seconds: it waits only a moment for your bobber.
    public static final long PET_CHANGE_DELAY_MS = 1_000L;
    public static final long PET_CHANGE_BOBBER_WAIT_MS = 2_500L;

    /// What you're wearing (item and name of each armor piece), to notice a change; null = not seen yet.
    private String lastArmor = null;

    private static String armorKey(net.minecraft.world.entity.player.Player player) {
        StringBuilder key = new StringBuilder();
        for (net.minecraft.world.entity.EquipmentSlot slot : ARMOR_SLOTS) {
            net.minecraft.world.item.ItemStack stack = player.getItemBySlot(slot);
            key.append(stack.isEmpty() ? "-" : stack.getItem() + "/" + stack.getHoverName().getString()).append('|');
        }
        return key.toString();
    }

    private static final net.minecraft.world.entity.EquipmentSlot[] ARMOR_SLOTS = {
            net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};

    public void requestForPetChange() {
        schedule(Target.MENU, PET_CHANGE_DELAY_MS, true);
        Long wait = bobberWait.get(Target.MENU);
        if (wait == null || PET_CHANGE_BOBBER_WAIT_MS < wait) bobberWait.put(Target.MENU, PET_CHANGE_BOBBER_WAIT_MS);
    }

    /// Package-private for tests: true while a priority read due {@code sinceDueMs} ago should keep
    /// waiting for a moment between casts.
    static boolean waitForBobber(boolean bobberOut, long sinceDueMs, long maxWaitMs) {
        return bobberOut && sinceDueMs < maxWaitMs;
    }

    /// You arrived somewhere new: read /menu (Luck & Scale, Daily Quests) and, if wanted,
    /// /quests (Quests panel) right away, without the usual waits.
    public void requestLocationRefresh(long delayMs, boolean menu, boolean quests) {
        if (menu) requestSoon(delayMs);
        if (quests) schedule(Target.QUESTS, delayMs, true);
    }

    private void schedule(Target target, long delayMs, boolean isPriority) {
        long at = System.currentTimeMillis() + Math.max(0L, delayMs);
        Long due = dueAt.get(target);
        if (due == null || at < due) dueAt.put(target, at);
        if (isPriority) priority.put(target, true);
        else priority.putIfAbsent(target, false);
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (mc.player == null || mc.getConnection() == null) {
            dueAt.clear();
            priority.clear();
            bobberWait.clear();
            containerId = -1;
            current = null;
            asked = null;
            tookYours = false;
            lastArmor = null;
            return;
        }
        // Armor put on or taken off changes Luck & Scale: read /menu again in a few seconds.
        String armor = armorKey(mc.player);
        if (lastArmor != null && !armor.equals(lastArmor)) requestForPetChange();
        lastArmor = armor;
        // The server never sent the contents: close the menu anyway.
        if (containerId != -1 && now - openedAt > (current == Target.COLLECTIONS ? COLLECTIONS_ANSWER_MS : ANSWER_MS)) close(mc);
        // Asked, but the menu never came (e.g. the command doesn't exist here): stop waiting.
        if (current != null && containerId == -1 && now > expectMenuUntil) current = null;
        if (mc.gui.screen() != null) lastScreenSeen = now;
        boolean bobberOut = mc.player.fishing != null;
        if (bobberOut) lastFishingSeen = now;

        if (dueAt.isEmpty() || !quiet()) return;

        for (Target target : Target.values()) {
            Long due = dueAt.get(target);
            if (due == null || now < due) continue;
            if (now - due > GIVE_UP_MS) {
                dueAt.remove(target);
                priority.remove(target);
                bobberWait.remove(target);
                continue;
            }
            // a priority read prefers a moment between casts, but doesn't wait for ever
            if (!sendable(target, now, now - due, bobberOut)) continue;
            send(mc, target, now);
            return; // one at a time; the next one waits for the command gap
        }
    }

    private void send(Minecraft mc, Target target, long now) {
        dueAt.remove(target);
        priority.remove(target);
        bobberWait.remove(target);
        lastRead.put(target, now);
        current = target;
        clickedChooser = false;
        if (target == Target.COLLECTIONS) CompSyncHandler.instance().noteOwnAction();
        expectMenuUntil = now + (target == Target.COLLECTIONS ? COLLECTIONS_ANSWER_MS : ANSWER_MS);
        userCommandDuringWait = false;
        asked = target;
        askedNumber = YourClicks.next();
        askedAt = now;
        answeredAt = 0L;
        sendingOwn = true;
        noteBackgroundCommand(target.command);
        try {
            mc.getConnection().sendCommand(target.command);
        } finally {
            sendingOwn = false;
        }
    }

    /// From the packet listener: true when this menu is our silent read and must not open.
    /// Only a menu titled exactly like the one we asked for is ever held back. Any other menu
    /// (the Auction House from an NPC, /s, a crate) always opens: hiding it left the server
    /// thinking it was open, so clicks, casting and NPCs stopped working until another opened.
    public boolean onOpenScreen(int id, String title) {
        boolean ours = isOurs(title);
        // a menu shown while ours was still held (the loading screen) replaced it on the server: nothing to close now
        if (!ours && containerId != -1) {
            containerId = -1;
            current = null;
            tookYours = false;
        }
        if (ours) {
            if (current == null) current = asked;
            answeredAt = System.currentTimeMillis();
            tookYours |= YourClicks.takesYours(askedNumber);
            expectMenuUntil = 0L;
            containerId = id;
            openedAt = System.currentTimeMillis();
        }
        return ours;
    }

    /// The last read sent, its number (see YourClicks), and when its menu came (0: not yet).
    private Target asked = null;
    private long askedNumber = 0L, askedAt = 0L, answeredAt = 0L;
    /// Our menu came while you had one of the server's open: that one's gone on the server.
    private boolean tookYours = false;
    /// The server can take longer than FOE+ waits, or open a menu twice (once more when it has loaded).
    private static final long LATE_MS = 20_000L, TWICE_MS = 2_000L;

    /// Whether a menu that's opening is the answer to a read of ours. It never shows then, whatever's on your screen: only
    /// a /menu you asked for does (typed, or opened from someone or something you clicked).
    private boolean isOurs(String title) {
        long now = System.currentTimeMillis();
        // the first one to come after we asked is ours: the server answers in order. Unless you've typed the very same.
        if (current != null && now <= expectMenuUntil) return titled(current, title) && !userCommandDuringWait;
        // /collections opens its own second menu after our click, above; past that it's never waited for
        if (asked == null || asked == Target.COLLECTIONS || current != null && current != asked || !titled(asked, title)) return false;
        boolean soon = answeredAt == 0L ? now - askedAt < LATE_MS : now - answeredAt < TWICE_MS;
        return soon && YourClicks.nothingLost(askedNumber);
    }

    private static boolean titled(Target target, String title) {
        // /collections opens a chooser first (Fish Collections / Species Collections, "핐"): FOE+ clicks Fish
        // Collections in it, hidden, and the counts menu ("핒") opens. Both are held back.
        return target.title.equals(title) || target == Target.COLLECTIONS && COLLECTIONS_CHOOSER.equals(title);
    }

    /// Whether this command is one FOE+ is sending by itself right now.
    boolean isOwn(String command) {
        return sendingOwn || FindHandler.instance().isSending()
                || command.equals(lastBackgroundCommand) && System.currentTimeMillis() - lastBackgroundCommandAt < 100L;
    }

    /// From the packet listener: the silent menu's items arrived; hand them out and close it.
    public void onContainerContent(int id, List<ItemStack> items) {
        onContainerContent(id, 0, items);
    }

    public void onContainerContent(int id, int stateId, List<ItemStack> items) {
        if (containerId == -1 || id != containerId) return;
        // The packet lists the menu's own slots first, then your inventory (36 slots).
        List<ItemStack> menuItems = items.size() > 36 ? items.subList(0, items.size() - 36) : items;
        if (current == Target.COLLECTIONS) {
            collectionSlots = new java.util.ArrayList<>(menuItems);
            if (!dannypx.foe.handler.fetch.CollectionsSync.readSilently(menuItems)) {
                // the chooser: click Fish Collections (hidden) and wait for the counts menu
                int slot = -1;
                for (int i = 0; i < menuItems.size(); i++)
                    if (menuItems.get(i).getHoverName().getString().trim().equalsIgnoreCase("Fish Collections")) slot = i;
                if (slot >= 0 && !clickedChooser) {
                    clickedChooser = true;
                    Minecraft mc = Minecraft.getInstance();
                    CompSyncHandler.instance().noteOwnAction();
                    if (mc.getConnection() != null)
                        mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundContainerClickPacket(id, stateId,
                                (short) slot, (byte) 0, net.minecraft.world.inventory.ContainerInput.PICKUP,
                                new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>(), net.minecraft.network.HashedStack.EMPTY));
                }
                openedAt = System.currentTimeMillis();
                expectMenuUntil = openedAt + COLLECTIONS_ANSWER_MS;
                return;
            }
        } else if (current == Target.EVENT) {
            SeasonEventHandler.instance().readMenu(menuItems);
        } else if (current == Target.QUESTS) {
            QuestScreenHandler.instance().readItems(menuItems);
        } else {
            ProfileStatsHandler.instance().readMenu(menuItems);
            DailyQuestHandler.instance().readMenu(menuItems);
        }
        close(Minecraft.getInstance());
    }

    /// /collections' slots as they come in (its real menu can fill the loading screen slot by slot).
    private java.util.List<ItemStack> collectionSlots = new java.util.ArrayList<>();
    /// /collections can take a while to load: its read waits this long for the real menu.
    private static final long COLLECTIONS_ANSWER_MS = 10_000L;
    /// The menu /collections opens first: Fish Collections or Species Collections.
    private static final String COLLECTIONS_CHOOSER = "\uEEE4\uD550";
    private boolean clickedChooser = false;

    /// From the packet listener: one slot of the silent menu changed.
    public void onContainerSlot(int id, int slot, ItemStack item) {
        if (containerId == -1 || id != containerId || current != Target.COLLECTIONS) return;
        if (slot < 0 || slot >= collectionSlots.size()) return;
        collectionSlots.set(slot, item);
        if (dannypx.foe.handler.fetch.CollectionsSync.readSilently(collectionSlots)) close(Minecraft.getInstance());
    }

    /// When the last hidden menu was closed (its sounds can still come: HiddenSounds).
    private long closedAt = 0L;

    long lastClosedAt() {
        return closedAt;
    }

    boolean readingCollections() {
        return current == Target.COLLECTIONS;
    }

    private void close(Minecraft mc) {
        if (containerId == -1) return;
        closedAt = System.currentTimeMillis();
        if (mc.getConnection() != null) mc.getConnection().send(new ServerboundContainerClosePacket(containerId));
        containerId = -1;
        current = null;
        if (tookYours) {
            tookYours = false;
            asked = null;   // (what opens now is yours)
            YourClicks.openYoursAgain();
        }
    }
}
