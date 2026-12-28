package dannypx.foe.handler.logic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.helper.FoeChat;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Your friends list (FOE had one): players you add with /foe friend add, shown on the Timers &
 * Crew panel next to your crew, with a chat line when they come online or go offline. Saved in
 * config/fishonmcextras/friends.json as uuid → name.
 */
public class FriendsHandler {
    private static FriendsHandler INSTANCE = new FriendsHandler();

    public static FriendsHandler instance() {
        if (INSTANCE == null) INSTANCE = new FriendsHandler();
        return INSTANCE;
    }

    private LinkedHashMap<UUID, String> friends;
    /// Leaves wait 10 seconds: someone switching instance (or going to their crew island) leaves the list and comes
    /// back on it a few seconds later, which is neither a leave nor a join.
    private final Map<UUID, Long> pendingLeaves = new HashMap<>();
    private static final long LEAVE_DELAY_MS = 10_000L;

    /// While you switch instance or go to your crew island yourself, everyone drops off the player list and comes
    /// back on it: no online or offline lines for anyone until this long after your own join.
    private static final long QUIET_AFTER_OWN_JOIN_MS = 10_000L;
    private static long quietUntil = 0L;

    /// You joined (the server, another instance, your crew island).
    public static void onOwnJoin() {
        quietUntil = System.currentTimeMillis() + QUIET_AFTER_OWN_JOIN_MS;
    }

    /// True while your own instance switch is still settling: joins and leaves seen now aren't told.
    public static boolean ownSwitchSettling() {
        return System.currentTimeMillis() < quietUntil;
    }

    java.util.function.Supplier<Path> fileLocation =
            () -> FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("friends.json");

    private LinkedHashMap<UUID, String> friends() {
        if (friends == null) {
            friends = new LinkedHashMap<>();
            try {
                Path file = fileLocation.get();
                if (Files.exists(file)) {
                    Map<String, String> read = new Gson().fromJson(Files.readString(file), new TypeToken<LinkedHashMap<String, String>>() {}.getType());
                    if (read != null) read.forEach((k, v) -> {
                        try {
                            friends.put(UUID.fromString(k), v);
                        } catch (IllegalArgumentException ignored) {
                        }
                    });
                }
            } catch (Exception | LinkageError e) {
                LoggerHandler.error(e instanceof Exception ex ? ex : new RuntimeException(e));
            }
        }
        return friends;
    }

    private void save() {
        try {
            Path file = fileLocation.get();
            Files.createDirectories(file.getParent());
            Map<String, String> out = new LinkedHashMap<>();
            friends().forEach((k, v) -> out.put(k.toString(), v));
            dannypx.foe.helper.WholeFile.write(file, new GsonBuilder().setPrettyPrinting().create().toJson(out));
        } catch (Exception | LinkageError e) {
            LoggerHandler.error(e instanceof Exception ex ? ex : new RuntimeException(e));
        }
    }

    /// Friends whose coming online and going offline you don't want told (the bell on their card in the Friends
    /// menu), kept in config/fishonmcextras/friends_muted.json.
    private Set<UUID> muted;
    java.util.function.Supplier<Path> mutedLocation =
            () -> FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("friends_muted.json");

    private Set<UUID> muted() {
        if (muted == null) {
            muted = new LinkedHashSet<>();
            try {
                Path file = mutedLocation.get();
                if (Files.exists(file)) {
                    List<String> read = new Gson().fromJson(Files.readString(file), new TypeToken<List<String>>() {}.getType());
                    if (read != null) for (String s : read) {
                        try {
                            muted.add(UUID.fromString(s));
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                }
            } catch (Exception | LinkageError e) {
                LoggerHandler.error(e instanceof Exception ex ? ex : new RuntimeException(e));
            }
        }
        return muted;
    }

    /// Whether this friend's online and offline lines (and sounds) are muted.
    public boolean isMuted(UUID uuid) {
        return uuid != null && muted().contains(uuid);
    }

    /// Mutes or unmutes a friend's online and offline lines.
    public void setMuted(UUID uuid, boolean mute) {
        if (uuid == null || mute && dannypx.foe.helper.StaffBadge.isStaff(uuid)) return;
        if (mute ? !muted().add(uuid) : !muted().remove(uuid)) return;
        try {
            Path file = mutedLocation.get();
            Files.createDirectories(file.getParent());
            List<String> out = new ArrayList<>();
            for (UUID id : muted()) out.add(id.toString());
            dannypx.foe.helper.WholeFile.write(file, new GsonBuilder().setPrettyPrinting().create().toJson(out));
        } catch (Exception | LinkageError e) {
            LoggerHandler.error(e instanceof Exception ex ? ex : new RuntimeException(e));
        }
    }

    public boolean isFriend(UUID uuid) {
        return uuid != null && friends().containsKey(uuid);
    }

    /// Friends in the order you added them: uuid → name.
    public Map<UUID, String> all() {
        return Collections.unmodifiableMap(friends());
    }

    /// Adds an online player by name. Returns their exact name, or null when nobody online has it.
    public String add(String name) {
        PlayerInfo info = findOnline(name);
        if (info == null) return null;
        friends().put(info.getProfile().id(), info.getProfile().name());
        save();
        return info.getProfile().name();
    }

    /// Removes by name (online or not). Returns the removed name, or null.
    public String remove(String name) {
        for (Iterator<Map.Entry<UUID, String>> it = friends().entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, String> e = it.next();
            if (e.getValue().equalsIgnoreCase(name)) {
                it.remove();
                save();
                setMuted(e.getKey(), false);
                return e.getValue();
            }
        }
        return null;
    }

    public static boolean isOnline(UUID uuid) {
        Minecraft mc = Minecraft.getInstance();
        return mc.getConnection() != null && mc.getConnection().getPlayerInfo(uuid) != null;
    }

    private static PlayerInfo findOnline(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return null;
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            if (info.getProfile().name().equalsIgnoreCase(name)) return info;
        }
        return null;
    }

    /// A friend who's also in your crew gets the CREW alert (when that's on), so not a FRIEND
    /// one as well. Package-private for tests.
    static boolean announcedAsCrew(UUID uuid, String name) {
        if (!Configs.hudConfig.crewStatusChat.get()) return false;
        return inCrew(uuid, name, CrewHandler.instance().getCrewListOrdered());
    }

    static boolean inCrew(UUID uuid, String name, java.util.List<dannypx.foe.type.tuple.Pair<UUID, String>> crew) {
        for (var m : crew) {
            if (m.value1().equals(uuid)) return true;
            if (name != null && !name.isBlank() && name.equalsIgnoreCase(m.value2())) return true;
        }
        return false;
    }

    public void onPlayerJoin(UUID uuid) {
        if (!isFriend(uuid) || !ConnectionHandler.instance().isOnServer() || !LoadingHandler.instance().isLoadingDone()) return;
        if (pendingLeaves.remove(uuid) != null) return; // a server switch, not a real leave
        if (ownSwitchSettling()) return;                 // back on the list after your own switch, not a join
        // Keep the name up to date (name changes).
        PlayerInfo info = Minecraft.getInstance().getConnection() == null ? null : Minecraft.getInstance().getConnection().getPlayerInfo(uuid);
        if (info != null && !info.getProfile().name().equals(friends().get(uuid))) {
            friends().put(uuid, info.getProfile().name());
            save();
        }
        // told a moment later, once their name on the list (with any staff badge) has come in
        pendingJoins.put(uuid, System.currentTimeMillis());
    }

    /// Friends who just came online, to be told about once their badge is known.
    private final Map<UUID, Long> pendingJoins = new HashMap<>();
    /// When each friend's coming and going was last told: once a minute at most, so someone popping in and out
    /// (switching servers, testing) can't flood your chat.
    private final Map<UUID, Long> lastTold = new HashMap<>();
    static final long JOIN_DELAY_MS = 1_500L, TELL_EVERY_MS = 60_000L;

    /// Whether this friend's online or offline line can be told now: never for staff (their joins and leaves come
    /// again and again while they vanish or test), and once a minute at most for anyone.
    private boolean mayTell(UUID uuid, long now) {
        if (dannypx.foe.helper.StaffBadge.isStaff(uuid) || isMuted(uuid)) return false;
        Long last = lastTold.get(uuid);
        if (last != null && now - last < TELL_EVERY_MS) return false;
        lastTold.put(uuid, now);
        return true;
    }

    private void tellOnline(UUID uuid) {
        if (announcedAsCrew(uuid, friends().get(uuid))) return;
        dannypx.foe.handler.store.NotifySounds.play("friend_online");
        if (Configs.hudConfig.friendStatusChat.get())
            FoeChat.send(FoeChat.line("FRIEND", FoeChat.AQUA).append(FoeChat.white(friends().get(uuid))).append(FoeChat.text(" is online")));
    }

    public void onPlayerLeave(UUID uuid) {
        if (!isFriend(uuid) || !LoadingHandler.instance().isLoadingDone()) return;
        if (ownSwitchSettling()) return;
        pendingLeaves.put(uuid, System.currentTimeMillis());
    }

    public void tick() {
        dannypx.foe.helper.StaffBadge.tick();
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Long>> it = pendingJoins.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> e = it.next();
            if (now - e.getValue() < JOIN_DELAY_MS) continue;
            it.remove();
            if (isOnline(e.getKey()) && mayTell(e.getKey(), now)) tellOnline(e.getKey());
        }
        if (pendingLeaves.isEmpty()) return;
        for (Iterator<Map.Entry<UUID, Long>> it = pendingLeaves.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> e = it.next();
            if (now - e.getValue() < LEAVE_DELAY_MS) continue;
            it.remove();
            if (isOnline(e.getKey())) continue;
            if (pendingJoins.remove(e.getKey()) != null) continue;     // in and out before it was told: neither
            if (!mayTell(e.getKey(), now)) continue;
            if (!announcedAsCrew(e.getKey(), friends().get(e.getKey()))) dannypx.foe.handler.store.NotifySounds.play("friend_offline");
            if (Configs.hudConfig.friendStatusChat.get() && !announcedAsCrew(e.getKey(), friends().get(e.getKey()))) {
                FoeChat.send(FoeChat.line("FRIEND", FoeChat.AQUA).append(FoeChat.white(friends().get(e.getKey()))).append(FoeChat.text(" went offline")));
            }
        }
    }
}
