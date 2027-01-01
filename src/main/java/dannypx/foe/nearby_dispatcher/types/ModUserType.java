package dannypx.foe.nearby_dispatcher.types;

import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.logic.TextDisplayHandler;
import dannypx.foe.nearby_dispatcher.NearbyDispatcher;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.*;

public class ModUserType {
    private static final int PACKET_TYPE = 4;
    /// FOE+ (this merged build) announces itself on its own type too, so it can be told apart from
    /// plain FOE-R. Older FOE-R clients ignore types they don't know.
    private static final int FOE_PLUS_TYPE = 43;
    private static final byte[] FOE_PLUS_PAYLOAD = {'F', '+'};
    /// The colour you picked for your + ({'C', index}). Its own type, so older FOE+ versions,
    /// which only know type 43, still see you as a FOE+ user.
    private static final int COLOR_TYPE = 44;
    /// Your 3D bobber preset ({'B', id}), so FOE+ users see each other's bobbers. A preset an
    /// older version doesn't have shows as Classic there.
    private static final int BOBBER_TYPE = 45;
    /// Your + in a colour of your own: 'R', 1 (or 0 for none), red, green, blue. FOE+ versions before it only read
    /// the list colour sent with it ({@link #COLOR_TYPE}), the nearest one.
    private static final int CUSTOM_COLOR_TYPE = 46;
    private static final Map<UUID, dannypx.foe.type.BobberStyle> bobberStyles = new java.util.concurrent.ConcurrentHashMap<>();
    /// Your bobber's shape ({'S', 0 Classic / 1 Round}), on its own so versions before it, which only read the
    /// preset ({@link #BOBBER_TYPE}), still see your colours (on the block).
    private static final int SHAPE_TYPE = 47;
    private static final Map<UUID, dannypx.foe.type.BobberShape> bobberShapes = new java.util.concurrent.ConcurrentHashMap<>();
    /// The bobber model a FOE+ user has on. Sent in their shape's message, as a number no shape has: versions before
    /// models read a shape they don't know and show the bobber.
    private static final Map<UUID, dannypx.foe.type.BobberModel> bobberModels = new java.util.concurrent.ConcurrentHashMap<>();
    /// Your Custom bobber's colours ({'K', body r g b, stripe r g b}). Versions before it see Classic.
    private static final int CUSTOM_BOBBER_TYPE = 48;
    private static final Map<UUID, int[]> bobberCustoms = new java.util.concurrent.ConcurrentHashMap<>();
    /// Your recolour of the preset you have on ({'P', preset id, main r g b, second r g b}; id 255: none).
    private static final int RECOLOUR_TYPE = 49;
    private static final Map<UUID, int[]> bobberRecolours = new java.util.concurrent.ConcurrentHashMap<>();

    private static final double NEARBY_RANGE = 24.0;
    private static final int NEWCOMER_DELAY_TICKS = 10;

    private static final Set<UUID> announcedTo = new HashSet<>();
    private static final Map<UUID, Integer> ticksInRange = new HashMap<>();

    /// Remembered FOE+ users whose FOE+ has answered this session, and how long each one that hasn't has
    /// been near you since you told it you're here. Near you this long with no answer: they don't use FOE+
    /// now, and their + goes.
    private static final Set<UUID> confirmed = new HashSet<>();
    private static final Map<UUID, Integer> unansweredTicks = new HashMap<>();
    /// Counted only while you stand still (FOE+ messages only go out while you do) and they're near you:
    /// a minute of that with no answer.
    static final int FORGET_AFTER_TICKS = 60 * 20;
    private static net.minecraft.core.BlockPos lastPos = null;
    /// When we last answered each FOE+ user's hello (we answer once a minute at most).
    private static final Map<UUID, Long> answeredAt = new java.util.concurrent.ConcurrentHashMap<>();
    /// Where each player near you is, and how many ticks they've stood still where FOE+ can send from.
    private static final Map<UUID, net.minecraft.core.BlockPos> theirPos = new HashMap<>();
    private static final Map<UUID, Integer> theirStill = new HashMap<>();
    /// FOE+ sends once you've stood still 5 ticks; a little more, so their answer has had time to go out.
    static final int CAN_ANSWER_TICKS = 10;
    /// Asking a remembered FOE+ user again, and anyone else (at most {@link #EXTRA_HELLOS} more times).
    static final long RETRY_MS = 20_000L, OTHERS_RETRY_MS = 120_000L;
    static final int EXTRA_HELLOS = 2;
    private static long lastRetryAt = 0L;
    /// Who said hello the way FOE-R does (FOE+ says its own hello right with it), and when. Nothing of FOE+'s this long
    /// after: they're on FOE-R now.
    private static final Map<UUID, Long> plainHello = new java.util.concurrent.ConcurrentHashMap<>();
    static long FOE_R_AFTER_MS = 5_000L;
    /// Each other player's extra hellos so far {count, when (s)}.
    private static final Map<UUID, int[]> retries = new HashMap<>();

    public static void init() {
        NearbyDispatcher.register(PACKET_TYPE, ModUserType::onReceive);
        NearbyDispatcher.register(FOE_PLUS_TYPE, ModUserType::onReceiveFoePlus);
        NearbyDispatcher.register(COLOR_TYPE, ModUserType::onReceiveColor);
        NearbyDispatcher.register(BOBBER_TYPE, ModUserType::onReceiveBobber);
        NearbyDispatcher.register(SHAPE_TYPE, ModUserType::onReceiveShape);
        NearbyDispatcher.register(CUSTOM_BOBBER_TYPE, ModUserType::onReceiveCustomBobber);
        NearbyDispatcher.register(RECOLOUR_TYPE, ModUserType::onReceiveRecolour);
        NearbyDispatcher.register(CUSTOM_COLOR_TYPE, ModUserType::onReceiveCustomColor);
        ClientTickEvents.END_CLIENT_TICK.register(ModUserType::tick);
    }

    private static void tick(Minecraft minecraft) {
        LocalPlayer self = minecraft.player;
        if (self == null || minecraft.level == null || !ConnectionHandler.instance().isOnServer()) {
            announcedTo.clear();
            ticksInRange.clear();
            bobberStyles.clear();
            bobberShapes.clear();
            bobberModels.clear();
            bobberCustoms.clear();
            bobberRecolours.clear();
            confirmed.clear();
            unansweredTicks.clear();
            answeredAt.clear();
            theirPos.clear();
            theirStill.clear();
            retries.clear();
            plainHello.clear();
            return;
        }
        long now = System.currentTimeMillis();

        for (var e : plainHello.entrySet()) {
            if (now - e.getValue() < FOE_R_AFTER_MS) continue;
            plainHello.remove(e.getKey());
            notFoePlus(e.getKey());
        }

        // how long each player near you has stood still where FOE+ can send from (standing up, not crouched,
        // not sitting in a boat or a seat): only then could their FOE+ answer you
        Set<UUID> here = new HashSet<>();
        for (Player other : minecraft.level.players()) {
            if (other == self) continue;
            UUID id = other.getUUID();
            here.add(id);
            net.minecraft.core.BlockPos at = other.blockPosition();
            boolean same = at.equals(theirPos.put(id, at));
            boolean upright = other.getPose() == net.minecraft.world.entity.Pose.STANDING && !other.isPassenger();
            theirStill.put(id, same && upright ? theirStill.getOrDefault(id, 0) + 1 : 0);
        }
        theirPos.keySet().retainAll(here);
        theirStill.keySet().retainAll(here);

        // a remembered FOE+ user near you who you've said hello to, and who hasn't answered in a minute
        boolean still = self.blockPosition().equals(lastPos);
        lastPos = self.blockPosition();
        for (Player other : still ? minecraft.level.players() : List.<Player>of()) {
            UUID id = other.getUUID();
            if (other == self || confirmed.contains(id) || !announcedTo.contains(id)
                    || !TextDisplayHandler.instance().isFoePlusUser(id)
                    || other.distanceToSqr(self) >= NEARBY_RANGE * NEARBY_RANGE) continue;
            // only while they could answer: crouched or in a boat their FOE+ can't send, and they still use it
            if (theirStill.getOrDefault(id, 0) < CAN_ANSWER_TICKS) continue;
            if (unansweredTicks.merge(id, 1, Integer::sum) >= FORGET_AFTER_TICKS) {
                unansweredTicks.remove(id);
                notFoePlus(id);
                // and they're asked again next time (if they do use FOE+, the answer brings their + back)
                announcedTo.remove(id);
            }
        }

        // a hello can get lost (they were moving, crouched or sitting when it came, or it didn't arrive whole): a
        // FOE+ user you remember, near you and not heard from, is asked again every 20 s while they could answer;
        // anyone else near you a couple more times, 2 minutes apart
        if (still && now - lastRetryAt >= RETRY_MS) {
            boolean again = false;
            for (Player other : minecraft.level.players()) {
                UUID id = other.getUUID();
                if (other == self || confirmed.contains(id) || !announcedTo.contains(id)
                        || other.distanceToSqr(self) >= NEARBY_RANGE * NEARBY_RANGE
                        || theirStill.getOrDefault(id, 0) < CAN_ANSWER_TICKS) continue;
                if (TextDisplayHandler.instance().isFoePlusUser(id)) { again = true; continue; }
                // counted from the first time they could answer (the first hello went out then, or before)
                int[] r = retries.computeIfAbsent(id, k -> new int[]{0, (int) (now / 1000L)});
                if (r[0] < EXTRA_HELLOS && now / 1000L - r[1] >= OTHERS_RETRY_MS / 1000L) {
                    r[0]++;
                    r[1] = (int) (now / 1000L);
                    again = true;
                }
            }
            if (again) {
                lastRetryAt = now;
                hello();
            }
        }

        Set<UUID> loaded = new HashSet<>();
        Set<UUID> readyNewcomers = new HashSet<>();
        for (Player other : minecraft.level.players()) {
            if (other == self) continue;
            UUID otherUuid = other.getUUID();
            loaded.add(otherUuid);
            if (announcedTo.contains(otherUuid)) continue;

            if (other.distanceToSqr(self) < NEARBY_RANGE * NEARBY_RANGE) {
                if (ticksInRange.merge(otherUuid, 1, Integer::sum) >= NEWCOMER_DELAY_TICKS) {
                    readyNewcomers.add(otherUuid);
                }
            } else {
                ticksInRange.remove(otherUuid);
            }
        }

        ticksInRange.keySet().retainAll(loaded);
        if (readyNewcomers.isEmpty()) return;

        announcedTo.addAll(readyNewcomers);
        readyNewcomers.forEach(ticksInRange::remove);
        hello();
    }

    /// Tell the players around you that you use FOE+, with your + colour and bobber.
    private static void hello() {
        NearbyDispatcher.queue(PACKET_TYPE, new byte[]{1});
        NearbyDispatcher.queue(FOE_PLUS_TYPE, FOE_PLUS_PAYLOAD);
        NearbyDispatcher.queue(COLOR_TYPE, colorPayload());
        NearbyDispatcher.queue(CUSTOM_COLOR_TYPE, customColorPayload());
        NearbyDispatcher.queue(BOBBER_TYPE, bobberPayload());
        NearbyDispatcher.queue(SHAPE_TYPE, shapePayload());
        NearbyDispatcher.queue(CUSTOM_BOBBER_TYPE, customBobberPayload());
        NearbyDispatcher.queue(RECOLOUR_TYPE, recolourPayload());
    }

    /// They don't use FOE+ (any more): no + and no bobber of FOE+'s.
    private static void notFoePlus(UUID id) {
        confirmed.remove(id);
        forgetBobber(id);
        TextDisplayHandler.instance().forgetFoePlusUser(id);
    }

    private static void forgetBobber(UUID id) {
        bobberStyles.remove(id);
        bobberShapes.remove(id);
        bobberModels.remove(id);
        bobberCustoms.remove(id);
        bobberRecolours.remove(id);
    }

    private static byte[] recolourPayload() {
        var style = dannypx.foe.config.Configs.rendererConfig.bobberStyle.get();
        int[] c = style == dannypx.foe.type.BobberStyle.CUSTOM ? null : dannypx.foe.type.CustomBobber.own(style);
        int n = dannypx.foe.type.CustomBobber.MAX_PARTS;
        byte[] out = new byte[2 + 3 * n];
        out[0] = 'P';
        if (c == null) { out[1] = (byte) 255; return out; }
        out[1] = (byte) style.id();
        for (int k = 0; k < n; k++) {
            int v = k < c.length ? c[k] : 0;
            out[2 + 3 * k] = (byte) (v >> 16); out[3 + 3 * k] = (byte) (v >> 8); out[4 + 3 * k] = (byte) v;
        }
        return out;
    }

    private static void onReceiveRecolour(UUID sender, byte[] payload) {
        if (payload.length < 8 || (payload.length - 2) % 3 != 0 || payload[0] != 'P') return;
        int id = payload[1] & 0xFF;
        if (id == 255) { bobberRecolours.remove(sender); return; }
        int n = Math.min(dannypx.foe.type.CustomBobber.MAX_PARTS, (payload.length - 2) / 3);
        int[] r = new int[1 + n];
        r[0] = id;
        for (int k = 0; k < n; k++)
            r[1 + k] = dannypx.foe.type.CustomBobber.tame((payload[2 + 3 * k] & 0xFF) << 16 | (payload[3 + 3 * k] & 0xFF) << 8 | (payload[4 + 3 * k] & 0xFF));
        bobberRecolours.put(sender, r);
    }

    /// Another FOE+ user's colours for the bobber they have on: their Custom colours, or their recolour of this preset;
    /// null for a preset as it comes.
    public static int[] bobberColoursOf(UUID player, dannypx.foe.type.BobberStyle style) {
        if (player == null || style == null) return null;
        if (style == dannypx.foe.type.BobberStyle.CUSTOM) return bobberCustoms.get(player);
        int[] r = bobberRecolours.get(player);
        if (r == null || r[0] != style.id() || !dannypx.foe.type.CustomBobber.recolourable(style)) return null;
        int[] out = dannypx.foe.type.CustomBobber.originals(style);
        for (int k = 0; k < Math.min(out.length, r.length - 1); k++) out[k] = r[1 + k];
        return out;
    }

    private static byte[] customBobberPayload() {
        int b = dannypx.foe.type.CustomBobber.ownBody(), s = dannypx.foe.type.CustomBobber.ownStripe();
        return new byte[]{'K', (byte) (b >> 16), (byte) (b >> 8), (byte) b, (byte) (s >> 16), (byte) (s >> 8), (byte) s};
    }

    private static void onReceiveCustomBobber(UUID sender, byte[] payload) {
        if (payload.length != 7 || payload[0] != 'K') return;
        int b = (payload[1] & 0xFF) << 16 | (payload[2] & 0xFF) << 8 | (payload[3] & 0xFF);
        int s = (payload[4] & 0xFF) << 16 | (payload[5] & 0xFF) << 8 | (payload[6] & 0xFF);
        // toned down here too: no neon bobbers on your screen, whatever their config says
        bobberCustoms.put(sender, new int[]{dannypx.foe.type.CustomBobber.tame(b), dannypx.foe.type.CustomBobber.tame(s)});
    }

    /// Another FOE+ user's Custom bobber colours (body, stripe), or null if they haven't sent them.
    public static int[] bobberCustomOf(UUID player) {
        return player == null ? null : bobberCustoms.get(player);
    }

    private static byte[] customColorPayload() {
        int rgb = dannypx.foe.screens.element.hud.GameXpBar.parse(dannypx.foe.config.Configs.rendererConfig.foePlusCustomColor.get());
        return rgb < 0 ? new byte[]{'R', 0, 0, 0, 0} : new byte[]{'R', 1, (byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb};
    }

    private static void onReceiveCustomColor(UUID sender, byte[] payload) {
        if (payload.length != 5 || payload[0] != 'R') return;
        int rgb = payload[1] == 0 ? -1 : (payload[2] & 0xFF) << 16 | (payload[3] & 0xFF) << 8 | (payload[4] & 0xFF);
        TextDisplayHandler.instance().setFoePlusRgb(sender, rgb);
    }

    private static byte[] bobberPayload() {
        return new byte[]{'B', (byte) dannypx.foe.config.Configs.rendererConfig.bobberStyle.get().id()};
    }

    /// You picked a new bobber: tell the players around you (new arrivals get it anyway).
    public static void announceBobber() {
        if (!ConnectionHandler.instance().isOnServer()) return;
        NearbyDispatcher.queue(BOBBER_TYPE, bobberPayload());
        NearbyDispatcher.queue(SHAPE_TYPE, shapePayload());
        NearbyDispatcher.queue(CUSTOM_BOBBER_TYPE, customBobberPayload());
        NearbyDispatcher.queue(RECOLOUR_TYPE, recolourPayload());
    }

    private static byte[] shapePayload() {
        var model = dannypx.foe.config.Configs.rendererConfig.bobberModel.get();
        return new byte[]{'S', (byte) (model != dannypx.foe.type.BobberModel.OFF ? model.shareId() : dannypx.foe.config.Configs.rendererConfig.bobberShape.get().ordinal())};
    }

    private static void onReceiveShape(UUID sender, byte[] payload) {
        if (payload.length != 2 || payload[0] != 'S') return;
        dannypx.foe.type.BobberShape[] all = dannypx.foe.type.BobberShape.values();
        int i = payload[1] & 0xFF;
        if (i < all.length) bobberShapes.put(sender, all[i]);
        else bobberShapes.remove(sender);
        dannypx.foe.type.BobberModel model = dannypx.foe.type.BobberModel.byShareId(i);
        if (model == dannypx.foe.type.BobberModel.OFF) bobberModels.remove(sender);
        else bobberModels.put(sender, model);
    }

    /// The bobber model another FOE+ user has on (OFF: none, or they haven't told us).
    public static dannypx.foe.type.BobberModel bobberModelOf(UUID player) {
        return player == null ? dannypx.foe.type.BobberModel.OFF : bobberModels.getOrDefault(player, dannypx.foe.type.BobberModel.OFF);
    }

    /// The bobber shape another FOE+ user picked, or null if they haven't told us one (the block, then).
    public static dannypx.foe.type.BobberShape bobberShapeOf(UUID player) {
        return player == null ? null : bobberShapes.get(player);
    }

    private static void onReceiveBobber(UUID sender, byte[] payload) {
        if (payload.length != 2 || payload[0] != 'B') return;
        dannypx.foe.type.BobberStyle style = dannypx.foe.type.BobberStyle.byId(payload[1] & 0xFF);
        if (style == null) bobberStyles.remove(sender);
        else bobberStyles.put(sender, style);
    }

    /// The bobber preset another FOE+ user picked, or null if they haven't told us one.
    public static dannypx.foe.type.BobberStyle bobberStyleOf(UUID player) {
        return player == null ? null : bobberStyles.get(player);
    }

    private static byte[] colorPayload() {
        return new byte[]{'C', (byte) (int) dannypx.foe.config.Configs.rendererConfig.foePlusColor.get()};
    }

    /// You picked a new colour: tell the players around you (new arrivals get it anyway).
    public static void announceColor() {
        if (!ConnectionHandler.instance().isOnServer()) return;
        NearbyDispatcher.queue(COLOR_TYPE, colorPayload());
        NearbyDispatcher.queue(CUSTOM_COLOR_TYPE, customColorPayload());
    }

    private static void onReceiveColor(UUID sender, byte[] payload) {
        if (payload.length != 2 || payload[0] != 'C') return;
        TextDisplayHandler.instance().setFoePlusColor(sender, payload[1] & 0xFF);
    }

    private static void onReceiveFoePlus(UUID sender, byte[] payload) {
        if (!java.util.Arrays.equals(payload, FOE_PLUS_PAYLOAD)) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        Player player = minecraft.level.getPlayerByUUID(sender);
        if (player == null) return;
        String name = player.getName().getString();
        confirmed.add(sender);
        plainHello.remove(sender);
        unansweredTicks.remove(sender);
        TextDisplayHandler.instance().addModUser(sender, name);
        TextDisplayHandler.instance().addFoePlusUser(sender, name);
        // Answer, so a FOE+ that already said hello to us earlier in its session (before we relogged) hears
        // from us and answers in turn. Once a minute at most, so two FOE+ users never keep answering each other.
        long now = System.currentTimeMillis();
        Long last = answeredAt.get(sender);
        if (last == null || now - last > 60_000L) {
            answeredAt.put(sender, now);
            hello();
        }
    }

    private static void onReceive(UUID sender, byte[] payload) {
        if (payload.length != 1 || payload[0] != 1) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;

        Player player = minecraft.level.getPlayerByUUID(sender);
        if (player == null) return;

        TextDisplayHandler.instance().addModUser(sender, player.getName().getString());
        plainHello.put(sender, System.currentTimeMillis());
    }

    public static void onPlayerLeave(UUID playerUuid) {
        Minecraft.getInstance().execute(() -> {
            announcedTo.remove(playerUuid);
            ticksInRange.remove(playerUuid);
            retries.remove(playerUuid);
            unansweredTicks.remove(playerUuid);
            // (they may come back without FOE+: they're asked again)
            confirmed.remove(playerUuid);
            answeredAt.remove(playerUuid);
            plainHello.remove(playerUuid);
            forgetBobber(playerUuid);
            TextDisplayHandler.instance().removeModUser(playerUuid);
        });
    }
}
