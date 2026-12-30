package dannypx.foe.screens;

import dannypx.foe.handler.logic.FindHandler;
import dannypx.foe.handler.logic.FriendInfoHandler;
import dannypx.foe.handler.logic.FriendsHandler;
import dannypx.foe.handler.logic.InstanceJoinHandler;
import dannypx.foe.helper.StaffBadge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import dannypx.foe.compat.GLFW;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's Friends page (also /foe friend and its key): your friends, who's on and where. Add someone by name
 * (online players come up as you type). The friend you pick stands on the dock beside the list with their instance, ping,
 * crew and balance, and buttons to join, message or remove them; the bell mutes their coming and going. The Social HUD's
 * switches are under them. A narrow window has room for one of the two: the list, then the friend you picked.
 */
final class FriendsPage {
    /// The page's colour (the menu's Friends section), its row picked, and its panels.
    private static final int SEC = 0xFF6FD97A, SEC_ROW = 0xFF173F33, SEC_DARK = 0xFF1C5437, GREEN = 0xFF6BE37A, PANEL = 0xFF101F32, LINE = 0xFF1D3650;
    private static final int HEAD = 27, FIELD = 19, WIDE = 480;

    private final HudInk ink = new HudInk();
    private EditBox box;
    private int x, y, w, h;

    private static boolean onlineOnly = false;
    /// The friend picked, kept while the game runs; null takes the first.
    private static UUID selected = null;
    /// On a narrow window: their card is open, over the list.
    private boolean open = false;
    /// The friend whose Remove was clicked once (a second click removes), and when.
    private UUID confirming = null;
    private long confirmingAt = 0L;
    private int scroll = 0;
    /// The click being answered is a double one.
    private boolean twice = false;
    private Component status = null;
    private long statusAt = 0L;
    /// The online players that fit what's typed, and the one Enter adds.
    private List<PlayerInfo> found = List.of();
    private int pick = 0;
    /// Where the mouse was: it only takes the pick from the arrow keys when it moves.
    private int lastX = -1, lastY = -1;

    /// Skins seen this session, so a friend who goes offline keeps theirs.
    private static final Map<UUID, PlayerSkin> skins = new HashMap<>();
    static { dannypx.foe.handler.logic.MemoryGuard.register("friendSkins", skins::size, skins::clear); }

    /// Who's on, and their ping (-1 unknown): the game's player list (swappable for screenshots).
    static Predicate<UUID> ONLINE = FriendsHandler::isOnline;
    static java.util.function.ToIntFunction<UUID> PING = id -> {
        PlayerInfo i = info(id);
        return i == null ? -1 : i.getLatency();
    };

    //region Its place, and the name box
    /// Gives it its room in the menu, and returns the name box to add to the screen.
    EditBox place(Font font, int x, int y, int w, int h) {
        this.x = x; this.y = y; this.w = w; this.h = h;
        String typed = box == null ? "" : box.getValue();
        boolean focused = box != null && box.isFocused();
        box = new EditBox(font, x + 16, y + HEAD + 6, listW() - 18 - 52 - 14, 10, Component.literal("Name"));
        box.setBordered(false);
        box.setMaxLength(16);
        box.setHint(Component.literal("Add a friend by name").withColor(DIM));
        box.setTextColor(TITLE);
        box.setValue(typed);
        box.setFocused(focused);
        box.setResponder(t -> pick = 0);
        box.visible = wide() || !open;
        return box;
    }

    private boolean wide() { return w >= WIDE; }
    private int cardW() { return wide() ? Math.min(232, w * 42 / 100) : w; }
    private int listW() { return wide() ? w - cardW() - PAD : w; }

    boolean typing() {
        return box != null && box.visible && box.isFocused();
    }
    //endregion

    //region What it does
    private void add(String name) {
        name = name == null ? "" : name.trim();
        if (name.isEmpty()) return;
        for (Map.Entry<UUID, String> f : FriendsHandler.instance().all().entrySet()) {
            if (f.getValue().equalsIgnoreCase(name)) {
                say(f.getValue() + " is already a friend", 0xFFE0C060);
                selected = f.getKey();
                return;
            }
        }
        String added = FriendsHandler.instance().add(name);
        if (added == null) {
            say(name + " isn't online: add them while they're on", 0xFFFF6B6B);
            return;
        }
        say("Added " + added, GREEN);
        box.setValue("");
        for (Map.Entry<UUID, String> f : FriendsHandler.instance().all().entrySet()) if (f.getValue().equals(added)) selected = f.getKey();
    }

    private void remove(UUID id, UUID asked) {
        if (!id.equals(asked)) {
            confirming = id;
            confirmingAt = System.currentTimeMillis();
            return;
        }
        String name = FriendsHandler.instance().all().get(id);
        if (name == null) return;
        FriendsHandler.instance().remove(name);
        say("Removed " + name, DIM);
        if (id.equals(selected)) selected = null;
        open = false;
        if (box != null) box.visible = true;
    }

    private void message(Friend f) {
        Minecraft.getInstance().gui.setScreen(new ChatScreen("/msg " + f.name() + " ", false));
    }

    /// To their instance: /instances, and theirs clicked for you.
    private void join(Friend f) {
        String where = FindHandler.instance().instanceOf(f.name());
        int n = InstanceJoinHandler.numberOf(where);
        if (where == null) say("Still finding " + f.name() + ", try again in a moment", 0xFFE0C060);
        else if (n < 0) say(f.name() + " is on " + where + ", which can't be joined from here", 0xFFE0C060);
        else if (where.equalsIgnoreCase(myInstance())) say("You're on " + where + " already", DIM);
        else InstanceJoinHandler.instance().join(n);
    }

    private void mute(Friend f) {
        boolean mute = !FriendsHandler.instance().isMuted(f.id());
        FriendsHandler.instance().setMuted(f.id(), mute);
        say(mute ? "Muted " + f.name() + "'s join and leave alerts" : f.name() + "'s join and leave alerts are back on", mute ? DIM : GREEN);
    }

    private void say(String s, int colour) {
        status = Component.literal(s).withColor(colour);
        statusAt = System.currentTimeMillis();
    }

    /// What the menu says along its foot: what just happened, what's pointed at, or what to do here.
    Component hint() {
        if (status != null && System.currentTimeMillis() - statusAt < 4000) return status;
        String s = ink.hint != null ? ink.hint : !found.isEmpty() ? "Enter adds " + found.get(Math.min(pick, found.size() - 1)).getProfile().name()
                : typing() && !box.getValue().isBlank() ? "Nobody by that name is on right now"
                : FriendsHandler.instance().all().isEmpty() ? "Add someone who's online to start your list"
                : wide() ? "Click a friend to see where they are, double-click to join them"
                : open ? "" : "Double-click a friend to join them";
        return Component.literal(s).withColor(DIM);
    }
    //endregion

    //region Pure helpers (tested)
    record Friend(UUID id, String name, boolean online) {}

    /// Package-private for tests: friends, online first, then by name; only the online ones when asked.
    static List<Friend> sorted(Map<UUID, String> all, Predicate<UUID> online, boolean onlineOnly) {
        List<Friend> out = new ArrayList<>();
        all.forEach((id, name) -> {
            boolean on = online.test(id);
            if (!onlineOnly || on) out.add(new Friend(id, name, on));
        });
        out.sort((a, b) -> a.online() != b.online() ? (a.online() ? -1 : 1) : a.name().compareToIgnoreCase(b.name()));
        return out;
    }

    /// Package-private for tests: online players matching what's typed (those starting with it first), who aren't
    /// friends yet, at most `max`.
    static List<String> suggest(String typed, List<String> online, Collection<String> friends, int max) {
        List<String> out = new ArrayList<>();
        String t = typed == null ? "" : typed.trim().toLowerCase(Locale.ROOT);
        if (t.isEmpty()) return out;
        Set<String> have = new HashSet<>();
        for (String f : friends) have.add(f.toLowerCase(Locale.ROOT));
        for (int pass = 0; pass < 2; pass++)
            for (String n : online) {
                if (out.size() >= max) return out;
                String l = n.toLowerCase(Locale.ROOT);
                boolean fits = pass == 0 ? l.startsWith(t) : !l.startsWith(t) && l.contains(t);
                if (fits && !have.contains(l) && !out.contains(n)) out.add(n);
            }
        return out;
    }

    /// Package-private for tests: the ping's colour, green when good to red when bad.
    static int pingColor(int ms) {
        return ms < 0 ? 0xFF7F95AB : ms < 80 ? 0xFF6BE37A : ms < 160 ? 0xFFB9E36B : ms < 300 ? 0xFFE0C060 : 0xFFFF6B6B;
    }
    //endregion

    //region Drawing
    /// Everything but the name box itself (a widget, drawn after this).
    void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        Map<UUID, String> all = FriendsHandler.instance().all();
        List<Friend> everyone = sorted(all, ONLINE, false);
        for (Friend f : everyone) {
            PlayerInfo i = info(f.id());
            if (i != null) skins.put(f.id(), i.getSkin());
        }
        List<Friend> shown = onlineOnly ? everyone.stream().filter(Friend::online).toList() : everyone;
        if (selected != null && !all.containsKey(selected)) selected = null;
        if (selected == null && !shown.isEmpty()) selected = shown.getFirst().id();
        if (confirming != null && System.currentTimeMillis() - confirmingAt > 5000) confirming = null;
        Friend chosen = null;
        for (Friend f : everyone) if (f.id().equals(selected)) chosen = f;
        if (chosen == null) open = false;
        box.visible = wide() || !open;

        look(all.values());
        if (wide() || !open) list(everyone, shown);
        if (wide()) card(chosen, x + listW() + PAD, cardW());
        else if (open) card(chosen, x, w);
        if (!found.isEmpty()) suggestions();
    }

    /// The online players that fit what's typed.
    private void look(Collection<String> friends) {
        found = List.of();
        Minecraft mc = Minecraft.getInstance();
        if (!typing() || box.getValue().isBlank() || mc.getConnection() == null) return;
        Map<String, PlayerInfo> on = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) on.put(p.getProfile().name(), p);
        if (mc.player != null) on.remove(mc.player.getGameProfile().name());
        int most = Math.max(1, Math.min(5, (h - HEAD - FIELD - 20) / 20));
        found = suggest(box.getValue(), new ArrayList<>(on.keySet()), friends, most).stream().map(on::get).toList();
    }

    private int[] dropdown() {
        return new int[]{x + 9, y + HEAD + FIELD + 2, listW() - 18 - 52, 15 + found.size() * 20};
    }

    private void list(List<Friend> everyone, List<Friend> shown) {
        GuiGraphicsExtractor g = ink.g;
        Font font = ink.font;
        int w = listW(), r = x + w - 9;
        long on = everyone.stream().filter(Friend::online).count();
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w, y + 2, SEC);
        // whose they are, how many are on, and which to show
        int left = pill(r, y + 8, "Online", onlineOnly, "Only who's on", () -> { onlineOnly = true; scroll = 0; });
        left = pill(left - 3, y + 8, "All", !onlineOnly, "Every friend", () -> { onlineOnly = false; scroll = 0; });
        Component title = StudioScreen.bold("Your friends");
        g.text(font, title, x + 9, y + 11, TITLE, false);
        String count = on + " of " + everyone.size() + " on";
        int cx = x + 9 + font.width(title) + 8;
        if (!everyone.isEmpty() && cx + font.width(count) < left - 6) ink.text(count, cx, y + 11, on > 0 ? GREEN : DIM);

        // the name box
        int fy = y + HEAD;
        box(g, x + 9, fy, w - 18 - 52, FIELD, box.isFocused() ? SEC : 0xFF2D4C6A, 0xFF0A1624);
        ink.btn(r - 48, fy, 48, FIELD, "+ Add", false, true, true, "Add who you typed: they have to be online", () -> add(box.getValue()));

        // the friends
        // (a narrow window has the Social HUD's switches under the list: side by side)
        int foot = !wide() && h >= 110 ? 20 : 0;
        if (foot > 0) {
            List<FoeMainScreen.Switch> all = FoeMainScreen.switches(Section.FRIENDS);
            int each = (w - 18) / all.size(), sy = y + h - foot;
            g.fill(x + 9, sy, r, sy + 1, LINE);
            for (int i = 0; i < all.size(); i++) {
                FoeMainScreen.Switch s = all.get(i);
                int sx = x + 9 + i * each, sw = each - (i < all.size() - 1 ? 14 : 0);
                boolean o = ink.hot(sx, sy + 1, sw, foot - 1, null, () -> s.step().accept(1));
                ink.text(ink.fit(s.name(), sw - 32), sx, sy + 7, o ? 0xFFFFFFFF : TEXT);
                ToggleSwitch.draw(g, sx + sw - 24, sy + 5, 24, 12, s.on().getAsBoolean(), "friends:" + s.name());
            }
        }
        int top = fy + FIELD + 6, bottom = y + h - 4 - foot, least = h >= 230 ? 32 : 24, see = Math.max(1, (bottom - top) / least);
        int row = Math.min(32, (bottom - top) / see);
        scroll = Math.max(0, Math.min(scroll, shown.size() - see));
        if (shown.isEmpty()) {
            int mid = top + (bottom - top) / 2;
            ink.centre(everyone.isEmpty() ? "No friends yet" : "Nobody's on right now", x + w / 2, mid - 9, TEXT);
            ink.centre(everyone.isEmpty() ? "Type a name above while they're online" : "All shows everyone", x + w / 2, mid + 4, DIM);
            return;
        }
        boolean bar = shown.size() > see;
        int[] over = found.isEmpty() ? null : dropdown();
        boolean covered = over != null && ink.mx >= over[0] && ink.mx < over[0] + over[2] && ink.my >= over[1] && ink.my < over[1] + over[3];
        for (int i = 0; i < see && i + scroll < shown.size(); i++)
            row(shown.get(i + scroll), i, x + 4, top + i * row, w - 8 - (bar ? 6 : 0), row, covered);
        if (bar) {
            int track = see * row - 1, size = Math.max(14, track * see / shown.size());
            int at = top + (track - size) * scroll / (shown.size() - see);
            g.fill(x + w - 7, top, x + w - 4, top + track, 0xFF071220);
            g.fill(x + w - 7, at, x + w - 4, at + size, 0xFF34506C);
        }
    }

    private int pill(int right, int y, String text, boolean on, String tip, Runnable run) {
        int w = ink.font.width(text) + 14, x = right - w;
        boolean o = ink.hot(x, y, w, 15, tip, run);
        box(ink.g, x, y, w, 15, on ? SEC : o ? 0xFF3E6C94 : TILE_EDGE, on ? SEC_DARK : o ? TILE_HOT : TILE);
        ink.text(text, x + 7, y + 4, on ? TITLE : o ? TEXT : DIM);
        return x;
    }

    private void row(Friend f, int place, int x, int y, int w, int h, boolean covered) {
        GuiGraphicsExtractor g = ink.g;
        boolean picked = f.id().equals(selected) && (wide() || open), o = ink.hot(x, y, w, h - 1, null, () -> {
            selected = f.id();
            box.setFocused(false);
            if (twice && f.online()) { join(f); return; }
            if (!wide()) { open = true; box.visible = false; }
        }) && !covered;
        if (picked) {
            g.fill(x, y, x + w, y + h - 1, SEC_ROW);
            g.fill(x, y, x + 2, y + h - 1, SEC);
        } else {
            if (o) g.fill(x, y, x + w, y + h - 1, 0xFF152A42);
            if (place > 0) g.fill(x + 5, y - 1, x + w - 5, y, LINE);
        }
        int size = h >= 32 ? 21 : 17, fy = y + (h - 1 - size) / 2, tx = x + 8 + size + 9, ty = y + (h - 1 - 19) / 2;
        PlayerFaceExtractor.extractRenderState(g, skinOf(f.id()), x + 8, fy, size, f.online() ? 0xFFFFFFFF : 0xFF6A6A6A);
        int dx = x + 8 + size - 5, dy = fy + size - 5;
        g.fill(dx - 1, dy - 1, dx + 7, dy + 7, picked ? SEC_ROW : o ? 0xFF152A42 : PANEL);
        g.fill(dx, dy, dx + 6, dy + 6, f.online() ? 0xFF4CD964 : OFF);
        // their ping, and a crossed-out bell when they're muted, at the right
        int right = x + w - 8, mid = y + (h - 1 - 8) / 2;
        int ping = f.online() ? PING.applyAsInt(f.id()) : -1;
        if (ping >= 0) {
            ink.right(ping + " ms", right, mid, pingColor(ping));
            right -= ink.font.width(ping + " ms") + 8;
        }
        if (FriendsHandler.instance().isMuted(f.id()) && !StaffBadge.isStaff(f.id())) {
            bell(g, right - 7, mid, false, DIM);
            right -= 15;
        }
        ink.text(ink.fit(f.name(), right - 4 - tx), tx, ty, f.online() ? TITLE : DIM);
        String where = f.online() ? FindHandler.instance().instanceOf(f.name()) : null;
        ink.text(ink.fit(f.online() ? where == null ? "Online" : where : "Offline", right - 4 - tx), tx, ty + 11, f.online() ? GREEN : OFF);
    }

    /// Who's on that fits what's typed, under the name box: a click (or Enter) adds them.
    private void suggestions() {
        GuiGraphicsExtractor g = ink.g;
        g.nextStratum();
        int[] d = dropdown();
        // (a click between its rows isn't one on the friend behind it)
        ink.hot(d[0], d[1], d[2], d[3], null, () -> {});
        for (int i = 1; i <= 3; i++) box(g, d[0] - i, d[1] - i, d[2] + 2 * i, d[3] + 2 * i, 0x28000000, 0);
        box(g, d[0], d[1], d[2], d[3], SEC, 0xFF0D1C2E);
        ink.text(ink.fit("On the server now", d[2] - 14), d[0] + 7, d[1] + 5, DIM);
        pick = Math.max(0, Math.min(pick, found.size() - 1));
        boolean moved = ink.mx != lastX || ink.my != lastY;
        lastX = ink.mx;
        lastY = ink.my;
        for (int i = 0; i < found.size(); i++) {
            PlayerInfo p = found.get(i);
            String name = p.getProfile().name(), plus = "+ Add";
            int ry = d[1] + 15 + i * 20, n = i;
            if (ink.hot(d[0] + 1, ry, d[2] - 2, 19, null, () -> add(name)) && moved) pick = n;
            if (i == pick) g.fill(d[0] + 1, ry, d[0] + d[2] - 1, ry + 19, SEC_DARK);
            PlayerFaceExtractor.extractRenderState(g, p.getSkin(), d[0] + 7, ry + 3, 12);
            int right = d[0] + d[2] - 8 - ink.font.width(plus);
            ink.text(ink.fit(name, right - 6 - (d[0] + 25)), d[0] + 25, ry + 6, TITLE);
            ink.text(plus, right, ry + 6, i == pick ? GREEN : DIM);
        }
    }

    /// The friend picked: on the dock, what we know of them, what to do, and the Social HUD's switches.
    private void card(Friend f, int x, int w) {
        GuiGraphicsExtractor g = ink.g;
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w, y + 2, SEC);
        List<FoeMainScreen.Switch> switches = FoeMainScreen.switches(Section.FRIENDS);
        // a low, wide one: the dock on the left, the rest beside it
        boolean flat = !wide() && (w >= 290 || h < 170);
        int left = x + 9, top = y + 2, room = w - 18, rowH = 0;
        if (flat) {
            int dw = 104;
            dock(f, x, y + 2, dw, h - 2, false);
            left = x + dw + 9;
            room = w - dw - 18;
            words(f, left, y + 9, room - (wide() ? 0 : 50), false);
            top = y + 9 + 33;
        } else {
            int facts = f == null ? 0 : 58, buttons = f == null ? 0 : 25;
            rowH = !wide() ? 0 : h - facts - buttons - 100 >= switches.size() * 33 ? 33 : h - facts - buttons - 34 >= switches.size() * 22 ? 22 : 0;
            int stage = h - facts - buttons - switches.size() * rowH;
            if (stage >= 74) {
                dock(f, x, y, w, stage, true);
                g.fill(x, y, x + w, y + 2, SEC);
            } else words(f, left, y + Math.max(8, (stage - 25) / 2), room - (wide() ? 20 : 66), false);
            top = y + stage + 7;
        }
        if (rowH > 0) switches(switches, left, f == null ? top - 7 : top + 76, room, rowH);
        if (f == null) return;
        // the bell, and the way back to the list on a narrow window
        int bx = x + w - 22;
        if (!StaffBadge.isStaff(f.id())) {
            boolean muted = FriendsHandler.instance().isMuted(f.id());
            boolean o = ink.hot(bx, y + 7, 16, 16, muted ? "Their join and leave alerts are muted: click to turn them back on" : "You're told when they join and leave: click to mute it", () -> mute(f));
            box(g, bx, y + 7, 16, 16, o ? 0xFF7CC8FF : muted ? 0xFF7A3A3A : 0xFF3E6C94, muted ? 0xE02A1416 : 0xE014263A);
            bell(g, bx + 4, y + 11, !muted, muted ? 0xFFB06060 : 0xFFE0C060);
        } else bx += 18;
        if (!wide()) ink.btn(bx - 42, y + 7, 38, 16, "Back", false, false, true, "Back to your friends", () -> { open = false; box.visible = true; });

        // what we know of them (their crew and balance are asked for quietly while they're picked: /crew info, /bal)
        FriendInfoHandler.instance().want(f.name());
        FriendInfoHandler.Info known = FriendInfoHandler.instance().of(f.name());
        String crew = known == null ? null : known.crew(), bal = known == null ? null : known.balance();
        String where = f.online() ? FindHandler.instance().instanceOf(f.name()) : null;
        int ping = f.online() ? PING.applyAsInt(f.id()) : -1, col = room / 2;
        fact(left, top, col, "Instance", !f.online() ? "Not on" : where == null ? "Checking..." : where, where == null ? OFF : 0xFF7FD4FF);
        fact(left + col, top, col, "Ping", ping < 0 ? "-" : ping + " ms", ping < 0 ? OFF : pingColor(ping));
        fact(left, top + 25, col, "Crew", crew == null ? "Checking..." : crew, crew == null ? OFF : crew.equals("No crew") ? DIM : 0xFFE0C060);
        fact(left + col, top + 25, col, "Balance", bal == null ? "Checking..." : bal, bal == null ? OFF : GREEN);

        // what to do
        int by = top + 51;
        UUID asked = confirming;
        boolean sure = f.id().equals(asked);
        if (f.online()) {
            int each = (room - 8) / 3;
            boolean here = where != null && where.equalsIgnoreCase(myInstance());
            button(left, by, each, "Join", 0xFF2A8A5E, !here, here ? "You're on " + where + " already" : "Go to their instance", () -> join(f));
            button(left + each + 4, by, each, "Message", 0xFF2A78B8, true, "Opens chat with /msg " + f.name(), () -> message(f));
            button(left + 2 * (each + 4), by, room - 2 * (each + 4), sure ? "Sure?" : "Remove", sure ? 0xFF9E2A2A : 0xFF5A2226, true,
                    sure ? "Click again to remove them" : "Take them off your friends", () -> remove(f.id(), asked));
        } else button(left, by, room, sure ? "Click again to remove" : "Remove", sure ? 0xFF9E2A2A : 0xFF5A2226, true,
                sure ? "Click again to remove them" : "Take them off your friends", () -> remove(f.id(), asked));
    }

    /// The Social HUD's switches, one under the other.
    private void switches(List<FoeMainScreen.Switch> switches, int left, int sy, int room, int rowH) {
        GuiGraphicsExtractor g = ink.g;
        for (int i = 0; i < switches.size(); i++, sy += rowH) {
            FoeMainScreen.Switch s = switches.get(i);
            boolean o = ink.hot(left, sy + 1, room, rowH - 1, null, () -> s.step().accept(1));
            g.fill(left, sy, left + room, sy + 1, LINE);
            if (o) g.fill(left - 4, sy + 1, left + room + 4, sy + rowH, 0xFF152A42);
            boolean two = rowH >= 30;
            ink.text(s.name(), left, two ? sy + 7 : sy + 8, TITLE);
            if (two) ink.text(ink.fit(s.desc(), room - 34), left, sy + 18, DIM);
            ToggleSwitch.draw(g, left + room - 28, sy + (rowH - 14) / 2 + 1, 28, 14, s.on().getAsBoolean(), "friends:" + s.name());
        }
    }

    /// The dock at dusk with the friend on it, front on; `words`: their name beside them.
    private void dock(Friend f, int x, int y, int w, int h, boolean words) {
        GuiGraphicsExtractor g = ink.g;
        StudioScreen.dock(g, x, y, w, h, 28);
        if (f == null) {
            if (!words) return;
            g.fill(x, y, x + w, y + h, 0x70071220);
            ink.centre("Your friends show here", x + w / 2, y + h / 2 - 9, TITLE);
            ink.centre("with where they are", x + w / 2, y + h / 2 + 3, TEXT);
            return;
        }
        if (!f.online()) g.fill(x, y, x + w, y + h, 0x70071220);
        int k = h >= 108 ? 3 : 2, dx = words ? x + (k == 3 ? w * 32 / 232 : 18) : x + (w - 16 * k) / 2, dy = y + h - 32 * k - (k == 3 ? 8 : 6);
        int tx = dx + 16 * k + (k == 3 ? 24 : 18);
        if (words) {
            // darker behind the words
            int from = tx - 16, wide = x + w - from;
            for (int i = 0; i < wide; i += 4) g.fill(from + i, y, Math.min(x + w, from + i + 4), y + h, (int) (0xB0 * Math.min(1f, i / 40f)) << 24 | 0x071220);
        }
        for (int i = 0; i < 3; i++) g.fill(dx + 4 + i * 3, dy + 32 * k - 2 + i * 2, dx + 16 * k - 4 - i * 3, dy + 32 * k + i * 2, 0x48000000);
        doll(g, skinOf(f.id()), dx, dy, k, f.online() ? 0xFFFFFFFF : 0xFF7A7A7A);
        if (words) words(f, tx, Math.max(y + 9, y + (h - 44) / 2 + 4), x + w - 6 - tx, true);
    }

    /// Their name, whether they're on, and a word more when there's something to say.
    private void words(Friend f, int x, int y, int room, boolean third) {
        if (f == null) return;
        GuiGraphicsExtractor g = ink.g;
        Font font = ink.font;
        // (level with the bell: kept clear of it)
        int most = third && y < this.y + 26 ? room - 20 : room;
        Component name = StudioScreen.bold(f.name());
        if (font.width(name) <= most) g.text(font, name, x, y, 0xFFFFFFFF, true);
        else g.text(font, ink.fit(f.name(), most), x, y, 0xFFFFFFFF, true);
        String state = f.online() ? "Online" : "Offline";
        box(g, x, y + 12, font.width(state) + 17, 14, f.online() ? 0xFF2F8A4A : 0xFF3A4B5C, f.online() ? 0xFF173D25 : 0xFF17222E);
        g.fill(x + 5, y + 17, x + 9, y + 21, f.online() ? 0xFF4CD964 : DIM);
        ink.text(state, x + 12, y + 15, f.online() ? 0xFF8EF0A0 : DIM);
        if (!third) return;
        String where = f.online() ? FindHandler.instance().instanceOf(f.name()) : null;
        boolean muted = FriendsHandler.instance().isMuted(f.id()) && !StaffBadge.isStaff(f.id());
        String more = where != null && where.equalsIgnoreCase(myInstance()) ? "On your instance" : muted ? "Alerts muted" : null;
        if (more != null) g.text(font, ink.fit(more, room), x, y + 32, more.startsWith("On") ? TEXT : 0xFFD08080, true);
    }

    private void fact(int x, int y, int w, String label, String value, int colour) {
        ink.text(label, x, y, DIM);
        ink.text(ink.fit(value, w - 4), x, y + 11, colour);
    }

    private void button(int x, int y, int w, String text, int base, boolean active, String tip, Runnable run) {
        boolean o = active && ink.hot(x, y, w, FIELD, tip, run);
        if (!active) {
            if (ink.over(x, y, w, FIELD)) ink.hint = tip;
            base = 0xFF17283B;
        }
        int fill = o ? lighten(base, 22) : base;
        box(ink.g, x, y, w, FIELD, lighten(fill, 40), fill);
        if (active) ink.g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x30FFFFFF);
        ink.g.centeredText(ink.font, ink.fit(text, w - 4), x + w / 2, y + 6, active ? 0xFFFFFFFF : OFF);
    }

    private static int lighten(int c, int by) {
        return 0xFF000000 | Math.min(255, (c >> 16 & 255) + by) << 16 | Math.min(255, (c >> 8 & 255) + by) << 8 | Math.min(255, (c & 255) + by);
    }

    /// A little bell, 7 x 7, at (x, y): crossed out when its alerts are off.
    private static void bell(GuiGraphicsExtractor g, int x, int y, boolean on, int colour) {
        g.fill(x + 3, y, x + 4, y + 1, colour);
        g.fill(x + 2, y + 1, x + 5, y + 2, colour);
        g.fill(x + 1, y + 2, x + 6, y + 5, colour);
        g.fill(x, y + 5, x + 7, y + 6, colour);
        g.fill(x + 3, y + 6, x + 4, y + 7, colour);
        if (!on) for (int i = 0; i < 7; i++) g.fill(x + i, y + i, x + i + 1, y + i + 1, 0xFFFF5555);
    }

    /// A player's skin drawn flat, front on: head, body, arms and legs, each with its outer layer, `k` pixels a skin
    /// pixel (16 by 32 skin pixels in all).
    static void doll(GuiGraphicsExtractor g, PlayerSkin skin, int x, int y, int k, int tint) {
        Identifier tex = skin.body().texturePath();
        for (int[] p : DOLL[skin.model() == PlayerModelType.SLIM ? 1 : 0])
            g.blit(RenderPipelines.GUI_TEXTURED, tex, x + p[4] * k, y + p[5] * k, p[0], p[1], p[2] * k, p[3] * k, p[2], p[3], 64, 64, tint);
    }

    /// Package-private for tests: the doll's parts as {u, v, w, h, at x, at y} in skin pixels, each inner layer then
    /// its outer one; [0] classic arms, [1] slim.
    static final int[][][] DOLL = {dollParts(4), dollParts(3)};

    private static int[][] dollParts(int arm) {
        return new int[][]{
                {8, 8, 8, 8, 4, 0}, {40, 8, 8, 8, 4, 0},                               // head, hat
                {20, 20, 8, 12, 4, 8}, {20, 36, 8, 12, 4, 8},                          // body, jacket
                {44, 20, arm, 12, 4 - arm, 8}, {44, 36, arm, 12, 4 - arm, 8},          // right arm (on our left)
                {36, 52, arm, 12, 12, 8}, {52, 52, arm, 12, 12, 8},                    // left arm
                {4, 20, 4, 12, 4, 20}, {4, 36, 4, 12, 4, 20},                          // right leg
                {20, 52, 4, 12, 8, 20}, {4, 52, 4, 12, 8, 20},                         // left leg
        };
    }

    /// "Instance 5" for the instance you're on, as /find would say it, or "".
    private static String myInstance() {
        String mine = dannypx.foe.handler.fetch.TabOverlayHandler.instance().getInstance();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)").matcher(mine == null ? "" : mine);
        return m.find() ? "Instance " + Integer.parseInt(m.group(1)) : "";
    }

    private static PlayerInfo info(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        return mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(id);
    }

    static PlayerSkin skinOf(UUID id) {
        PlayerInfo on = info(id);
        PlayerSkin s = on != null ? on.getSkin() : skins.get(id);
        return s != null ? s : DefaultPlayerSkin.get(id);
    }
    //endregion

    //region The mouse and the keys
    boolean click(double mx, double my, boolean twice) {
        this.twice = twice;
        UUID asked = confirming;
        boolean hit = ink.click(mx, my);
        this.twice = false;
        // anything else clicked: no longer asking
        if (asked != null && asked.equals(confirming)) confirming = null;
        return hit;
    }

    boolean scrolled(double mx, double dy) {
        if (!wide() && open || mx < x || mx >= x + listW()) return false;
        scroll -= (int) Math.signum(dy);   // (kept within the list as it's drawn)
        return true;
    }

    boolean key(KeyEvent e) {
        if (!wide() && open && e.key() == GLFW.GLFW_KEY_ESCAPE) {
            open = false;
            box.visible = true;
            return true;
        }
        if (!typing()) return false;
        switch (e.key()) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> add(found.isEmpty() ? box.getValue() : found.get(Math.min(pick, found.size() - 1)).getProfile().name());
            case GLFW.GLFW_KEY_TAB -> {
                if (found.isEmpty()) return false;
                box.setValue(found.get(Math.min(pick, found.size() - 1)).getProfile().name());
            }
            case GLFW.GLFW_KEY_DOWN -> pick++;   // (kept within them as they're drawn)
            case GLFW.GLFW_KEY_UP -> pick--;
            case GLFW.GLFW_KEY_ESCAPE -> {
                if (box.getValue().isEmpty()) return false;
                box.setValue("");
            }
            default -> { return false; }
        }
        return true;
    }
    //endregion
}
