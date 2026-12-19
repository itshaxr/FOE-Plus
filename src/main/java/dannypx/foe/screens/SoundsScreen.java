package dannypx.foe.screens;

import dannypx.foe.handler.store.NotifySounds;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * O → Tools → Sounds: every sound FOE+ plays, and your own sound triggers. Groups down the left (with On / Changed /
 * Muted to narrow them), the group's sounds in the middle (each with ▶ and an on/off switch, and one switch for the
 * whole group), and the open sound on the right: its sound picked from FOE+'s, Minecraft's, your own files or every
 * sound, its volume and pitch, Test, Mute and Reset. The search at the top finds a sound by its name or by the sound it
 * plays.
 * <p>
 * The quick-pick lists and the picker's idea come from ChatNotify by TerminalMC
 * (https://github.com/TerminalMC/ChatNotify, Apache-2.0).
 */
public class SoundsScreen extends Screen {
    /// The quick picks (by group), with names to read: FOE+'s own sounds, then ChatNotify's.
    static final String[][] QUICK = {
            // FOE+'s own sounds, all made from scratch for FOE+ and shipped with it (assets/foeplus/sounds, made by tools/foe_sounds.py)
            {"FOE+ sounds",
                    "foeplus:one_up_chime", "1-Up Chime",
                    "foeplus:battle_riff", "Battle Riff",
                    "foeplus:battle_won", "Battle Won",
                    "foeplus:boing_jump", "Boing Jump",
                    "foeplus:chompy", "Chompy",
                    "foeplus:coin_pickup", "Coin Pickup",
                    "foeplus:candy_cane_catch", "Candy Cane Catch",
                    "foeplus:candy_cane_jingle", "Candy Cane Jingle",
                    "foeplus:crab_dance", "Crab Dance",
                    "foeplus:deep_sea_bubbles", "Deep Sea Bubbles",
                    "foeplus:dino_mount", "Dino Mount",
                    "foeplus:encounter_alert", "Encounter!",
                    "foeplus:extra_life_jingle", "Extra Life Jingle",
                    "foeplus:fallen_giant", "Fallen Giant",
                    "foeplus:glitchy_vanish", "Glitchy Vanish",
                    "foeplus:golden_fish", "Golden Fish",
                    "foeplus:honk", "Honk",
                    "foeplus:hype_horn", "Hype Horn",
                    "foeplus:jackpot_spin", "Jackpot Spin",
                    "foeplus:knight_quest_start", "Knight Quest Start",
                    "foeplus:knight_victory", "Knight Victory",
                    "foeplus:level_start", "Level Start",
                    "foeplus:money", "Money",
                    "foeplus:mystery_sound", "Mystery Sound",
                    "foeplus:ouch_hit", "Ouch Hit",
                    "foeplus:pause_blip", "Pause Blip",
                    "foeplus:power_up", "Power-Up",
                    "foeplus:puffball_faint", "Puffball Faint",
                    "foeplus:rare_drop", "Rare Drop",
                    "foeplus:rare_find", "Rare Find",
                    "foeplus:save_sparkle", "Save Sparkle",
                    "foeplus:sea_beast_roar", "Sea Beast Roar",
                    "foeplus:sleepy_snore", "Sleepy Snore",
                    "foeplus:snipe", "Snipe",
                    "foeplus:squeak", "Squeak",
                    "foeplus:stomp", "Stomp",
                    "foeplus:surprised_exclaim", "Surprised Exclaim",
                    "foeplus:tiny_toss", "Tiny Toss",
                    "foeplus:victory_fanfare", "Victory Fanfare",
                    "foeplus:victory_jingle", "Victory Jingle",
                    "foeplus:wah_wah_fail", "Wah Wah Fail",
                    "foeplus:web_hero_sting", "Web Hero Sting",
                    "foeplus:yeti_howl", "Yeti Howl",
                    "foeplus:you_win", "You Win"},
            {"Note blocks", "block.note_block.bell", "Bell", "block.note_block.chime", "Chime", "block.note_block.pling", "Pling",
                    "block.note_block.didgeridoo", "Didgeridoo", "block.note_block.bit", "Bit", "block.note_block.flute", "Flute",
                    "block.note_block.harp", "Harp", "block.note_block.xylophone", "Xylophone", "block.note_block.iron_xylophone", "Iron Xylophone",
                    "block.note_block.cow_bell", "Cow Bell", "block.note_block.guitar", "Guitar", "block.note_block.bass", "Bass",
                    "block.note_block.banjo", "Banjo", "block.note_block.basedrum", "Bass Drum", "block.note_block.snare", "Snare",
                    "block.note_block.hat", "Hat"},
            {"Power", "block.beacon.activate", "Beacon On", "block.beacon.deactivate", "Beacon Off", "block.conduit.activate", "Conduit On",
                    "block.beacon.power_select", "Beacon Power", "block.portal.trigger", "Portal", "block.end_portal_frame.fill", "Eye Placed",
                    "entity.enderman.teleport", "Enderman Teleport", "item.trident.return", "Trident Return",
                    "entity.elder_guardian.curse", "Elder Guardian", "entity.warden.sonic_boom", "Sonic Boom",
                    "entity.evoker.cast_spell", "Evoker Spell", "entity.zombie_villager.converted", "Villager Cured"},
            {"Explosions", "entity.firework_rocket.blast", "Firework Blast", "entity.firework_rocket.large_blast", "Large Firework",
                    "entity.firework_rocket.twinkle", "Firework Twinkle", "entity.lightning_bolt.thunder", "Thunder",
                    "entity.tnt.primed", "TNT Primed", "entity.generic.explode", "Explosion", "item.firecharge.use", "Fire Charge",
                    "block.fire.extinguish", "Fire Out"},
            {"Villagers", "entity.villager.ambient", "Villager", "entity.villager.yes", "Villager Yes", "entity.villager.no", "Villager No",
                    "entity.villager.trade", "Villager Trade", "entity.pillager.ambient", "Pillager", "entity.vindicator.celebrate", "Vindicator"},
            {"Misc", "block.bell.use", "Bell (village)", "block.amethyst_block.hit", "Amethyst", "block.amethyst_cluster.place", "Amethyst Cluster",
                    "entity.player.levelup", "Level Up", "item.totem.use", "Totem", "entity.experience_orb.pickup", "XP Orb",
                    "entity.arrow.hit_player", "Arrow Ding", "entity.allay.item_thrown", "Allay", "entity.iron_golem.repair", "Golem Repair",
                    "block.anvil.land", "Anvil", "item.shield.block", "Shield", "entity.goat.screaming.prepare_ram", "Goat Scream",
                    "ui.button.click", "Click"}};

    /// The quick picks with your own sound files (config/fishonmcextras/sounds) as a group of their own, first.
    /// "None" at the top of the quick picks: no sound at all.
    static final String[] MUTE = {"No sound", "", "None (muted)"};
    /// "Server's own" in the quick picks of Fish caught, Fish bite and Shard caught: no sound of FOE+'s, the
    /// server's own plays (as before FOE+ gave them sounds).
    static final String SERVER_OWN = "#server_own";

    static String[][] quick() {
        List<dannypx.foe.handler.store.FileSounds.Entry> files = dannypx.foe.handler.store.FileSounds.all();
        if (files.isEmpty()) {
            String[][] out = new String[QUICK.length + 1][];
            out[0] = MUTE;
            System.arraycopy(QUICK, 0, out, 1, QUICK.length);
            return out;
        }
        String[] mine = new String[1 + files.size() * 2];
        mine[0] = "Your sound files";
        for (int i = 0; i < files.size(); i++) {
            mine[1 + i * 2] = files.get(i).id();
            mine[2 + i * 2] = files.get(i).name();
        }
        String[][] out = new String[QUICK.length + 2][];
        out[0] = MUTE;
        out[1] = mine;
        System.arraycopy(QUICK, 0, out, 2, QUICK.length);
        return out;
    }

    private final Screen parent;

    //region Look
    static final int BG = 0xF20B0F15, CARD = 0xFF18202B, CARD2 = 0xFF1E2835, LINE = 0xFF263241, TXT = 0xFFE8EEF5,
            DIM = 0xFF8592A3, FAINT = 0xFF5A6676, ACC = 0xFF4FC3F7, GREEN = 0xFF3DDC84, GOLD = 0xFFFFC857, OFF = 0xFF3A4553,
            INK = 0xFF0B0F15,
            /// The accent as a fill (deeper, so white words on it read cleanly), and pointed at.
            FILL = 0xFF2A7AB0, FILL_HOT = 0xFF3389C2;

    /// A box with its corners cut by a pixel (a softer edge).
    static void card(GuiGraphics g, int x, int y, int w, int h, int c) {
        if (w <= 2 || h <= 2) { g.fill(x, y, x + w, y + h, c); return; }
        g.fill(x + 1, y, x + w - 1, y + h, c);
        g.fill(x, y + 1, x + 1, y + h - 1, c);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    static void outline(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x + 1, y, x + w - 1, y + 1, c);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, c);
        g.fill(x, y + 1, x + 1, y + h - 1, c);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    public static final int TOGGLE_W = 22, TOGGLE_H = 12;

    /// Each switch's knob, 0 (off) to 1 (on), and when it was last drawn: it slides to where it should be.
    private static final java.util.Map<Object, float[]> KNOBS = new java.util.HashMap<>();
    private static final java.util.Map<Object, Long> KNOB_AT = new java.util.HashMap<>();

    /// A switch: green with the knob on the right when on, grey with it on the left when off.
    static void toggle(GuiGraphics g, int x, int y, boolean on) {
        toggle(g, x, y, on, x + ":" + y);
    }

    /// A switch whose knob slides (and colour fades) when it's flipped; `key` is what it's the switch of, so the
    /// slide follows it when the list scrolls.
    public static void toggle(GuiGraphics g, int x, int y, boolean on, Object key) {
        long now = System.nanoTime();
        float target = on ? 1f : 0f;
        float[] k = KNOBS.get(key);
        Long last = KNOB_AT.get(key);
        if (k == null || last == null || now - last > 250_000_000L) {
            // not drawn just now (first time, or the screen was away): where it should be, no slide
            k = new float[]{target};
            KNOBS.put(key, k);
        } else {
            float dt = (now - last) / 1_000_000_000f;
            // eased: quick at first, settling in (about 0.15 s)
            k[0] += (target - k[0]) * Math.min(1f, dt * 18f);
            if (Math.abs(target - k[0]) < 0.01f) k[0] = target;
        }
        KNOB_AT.put(key, now);
        if (KNOBS.size() > 512) { KNOBS.clear(); KNOB_AT.clear(); }
        float t = k[0];
        card(g, x, y, TOGGLE_W, TOGGLE_H, mix(OFF, GREEN, t));
        int kx = x + 1 + Math.round(t * (TOGGLE_W - 12));
        // the knob: white, with a darker edge so it stands out on either colour
        card(g, kx, y + 1, 10, 10, 0xFF0B0F15);
        card(g, kx + 1, y + 2, 8, 8, 0xFFFFFFFF);
    }

    /// Between two colours (ARGB), `t` of the way.
    static int mix(int a, int b, float t) {
        int out = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int ca = (a >>> sh) & 0xFF, cb = (b >>> sh) & 0xFF;
            out |= (Math.round(ca + (cb - ca) * t) & 0xFF) << sh;
        }
        return out;
    }

    /// Words centred on `cx`, flat (no drop shadow: shadowed words look smudged on the screen's flat colours).
    static void centered(GuiGraphics g, net.minecraft.client.gui.Font font, String text, int cx, int y, int color) {
        g.drawString(font, text, cx - font.width(text) / 2, y, color, false);
    }

    static void centered(GuiGraphics g, net.minecraft.client.gui.Font font, Component text, int cx, int y, int color) {
        g.drawString(font, text, cx - font.width(text) / 2, y, color, false);
    }

    /// A small play triangle (drawn in pixels: the font's ▶ is blocky).
    static void playIcon(GuiGraphics g, int x, int y, int color) {
        for (int i = 0; i < 4; i++) g.fill(x + i, y + i, x + i + 1, y + 7 - i, color);
    }

    /// A small rounded label ("7"), filled in `fill`, the words in `text`.
    private void pill(GuiGraphics g, int x, int y, String s, int fill, int text) {
        int w = font.width(s) + 6;
        card(g, x, y, w, 10, fill);
        g.drawString(font, s, x + 3, y + 1, text, false);
    }
    //endregion

    //region Groups (the left side)
    /// The groups down the left. Cryptids, Weather and Pets gather sounds from across FOE+'s own groups.
    enum Side {
        ALL("All sounds", 0x4FC3F7), EVENTS("Event alerts", 0xFF9F43), CRYPTIDS("Cryptids", 0xB7A2EC),
        SERVER("Server events", 0x55FFFF), WEATHER("Weather", 0x63B6EC), ENDS("Event endings", 0x8592A3),
        CATCHES("Catches", 0x7CF07C), PETS("Pets", 0xB04CFF), SOCIAL("Social & chat", 0xFFAA00),
        WARNINGS("Warnings", 0xFF6B6B), MINE("Your triggers", 0xFF7AC8);
        final String label;
        final int color;
        Side(String label, int color) { this.label = label; this.color = color; }
    }

    static boolean weather(String id) { return id.startsWith("weather_") && !id.endsWith("_end"); }
    static boolean cryptid(String id) { return id.startsWith("cryptid_"); }
    static boolean pet(String id) {
        return id.startsWith("reward_pet") || id.equals("pet_pulled") || id.equals("perfect_pet") || id.equals("pet_level_100");
    }

    /// Package-private for tests: whether one of FOE+'s sounds is in a group.
    static boolean in(Side side, NotifySounds.Kind k) {
        String id = k.id();
        return switch (side) {
            case ALL -> true;
            case MINE -> false;
            case WEATHER -> weather(id);
            case CRYPTIDS -> cryptid(id);
            case PETS -> pet(id);
            case EVENTS -> k.group() == NotifySounds.Group.EVENTS && !weather(id);
            case SERVER -> k.group() == NotifySounds.Group.SERVER && !weather(id);
            case ENDS -> k.group() == NotifySounds.Group.ENDS;
            case CATCHES -> k.group() == NotifySounds.Group.CATCHES && !cryptid(id) && !pet(id);
            case SOCIAL -> k.group() == NotifySounds.Group.SOCIAL;
            case WARNINGS -> k.group() == NotifySounds.Group.WARNINGS;
        };
    }

    /// One sound in the list: one of FOE+'s, or one of your triggers.
    record Entry(NotifySounds.Kind kind, NotifySounds.Custom custom, int index) {
        String key() { return kind != null ? kind.id() : "custom:" + index; }
        String name() { return kind != null ? kind.label() : custom.name == null || custom.name.isBlank() ? "Trigger " + (index + 1) : custom.name; }
        int color() { return kind != null ? kind.color() : 0xFF7AC8; }
        NotifySounds.Setting setting() { return kind != null ? NotifySounds.get(kind.id()) : custom; }
        boolean changed() { return kind != null && NotifySounds.isChanged(kind.id()); }
        String groupLabel() {
            if (kind == null) return "Your triggers";
            for (Side s : Side.values()) if (s != Side.ALL && in(s, kind)) return s.label;
            return kind.group().label;
        }
    }

    private static List<Entry> everything() {
        List<Entry> out = new ArrayList<>();
        for (NotifySounds.Kind k : NotifySounds.KINDS) out.add(new Entry(k, null, -1));
        List<NotifySounds.Custom> mine = NotifySounds.custom();
        for (int i = 0; i < mine.size(); i++) out.add(new Entry(null, mine.get(i), i));
        return out;
    }

    private static List<Entry> of(Side side) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : everything()) if (e.kind() == null ? side == Side.MINE || side == Side.ALL : in(side, e.kind())) out.add(e);
        return out;
    }

    /// What the middle shows: the group's sounds (or, while you search, every sound whose name or sound has the words),
    /// narrowed by the On / Changed / Muted chips.
    private List<Entry> shown() {
        String q = find == null ? "" : find.getValue().trim().toLowerCase(Locale.ROOT);
        List<Entry> base = q.isEmpty() ? of(side) : everything();
        List<Entry> out = new ArrayList<>();
        for (Entry e : base) {
            NotifySounds.Setting s = e.setting();
            if (!q.isEmpty()) {
                String hay = (e.name() + " " + soundName(s.sound) + " " + (s.sound == null ? "" : s.sound) + " " + e.groupLabel()).toLowerCase(Locale.ROOT);
                boolean all = true;
                for (String w : q.split("\\s+")) if (!hay.contains(w)) { all = false; break; }
                if (!all) continue;
            }
            if (onlyOn && !s.on) continue;
            if (onlyChanged && !changed(e)) continue;
            if (onlyMuted && !s.muted) continue;
            out.add(e);
        }
        return out;
    }

    private Side side = Side.EVENTS;
    private boolean onlyOn = false, onlyChanged = false, onlyMuted = false;
    //endregion

    //region State
    private int px, py, pw, ph, sx, sw, mx, mw, ix, iw, bodyTop, bodyBottom;
    /// buildMatch / buildAlso lay out from these (the editing side, with 8 of room either side).
    private int rx, rw;
    private int listScroll = 0, gridScroll = 0;
    /// The open sound: a FOE+ sound's id, or "custom:<index>".
    private String selected = "witching_hour";
    /// Where the picker is: 0 FOE+, 1 Minecraft, 2 your files, 3 every sound.
    private int tab = 0;
    /// Your own trigger's page: 0 Match (when it sounds), 1 Sound, 2 Also (what else it does).
    private int customTab = 1;
    private EditBox find, filter, nameBox;
    /// Small grey headings on the editing side ({x, y} and the words), drawn with the page.
    private final List<Object[]> labels = new ArrayList<>();
    static final int[] COOLDOWNS = {0, 1, 3, 5, 10, 30, 60};
    static final int MAX_TRIGGERS = 4, MAX_EXCEPTIONS = 3;
    /// The slider being dragged: 0 none, 1 volume, 2 pitch.
    private int dragging = 0;
    static final int ROW_H = 26, ROW_GAP = 3, CHIP_H = 14, SIDE_TOP = 38;
    /// A group's line height (smaller on a short screen, so they all fit).
    private int sideRow = 15;

    public SoundsScreen(Screen parent) {
        super(Component.literal("Sounds"));
        this.parent = parent;
    }

    private Entry current() {
        // straight to it (this is asked many times a frame): your trigger by its number, else FOE+'s sound by its id
        if (selected.startsWith("custom:")) {
            try {
                int i = Integer.parseInt(selected.substring(7));
                List<NotifySounds.Custom> mine = NotifySounds.custom();
                if (i >= 0 && i < mine.size()) return new Entry(null, mine.get(i), i);
            } catch (NumberFormatException ignored) {}
        } else {
            for (NotifySounds.Kind k : NotifySounds.KINDS) if (k.id().equals(selected)) return new Entry(k, null, -1);
        }
        return new Entry(NotifySounds.KINDS.getFirst(), null, -1);
    }

    //region Counts, worked out a few times a second (not every frame)
    private long statsAt = 0L;
    private int statAll, statOn, statChanged;
    private final java.util.Map<Side, Integer> sideCounts = new java.util.EnumMap<>(Side.class);
    private final java.util.Set<String> changedKeys = new java.util.HashSet<>();

    private void refreshStats() {
        long now = System.currentTimeMillis();
        if (now - statsAt < 250L) return;
        statsAt = now;
        List<Entry> all = everything();
        statAll = all.size();
        statOn = 0;
        changedKeys.clear();
        for (Entry e : all) {
            if (e.setting().on) statOn++;
            if (e.changed()) changedKeys.add(e.key());
        }
        statChanged = changedKeys.size();
        for (Side sd : Side.values()) sideCounts.put(sd, of(sd).size());
    }

    private boolean changed(Entry e) {
        return changedKeys.contains(e.key());
    }

    /// The list as shown, worked out once a frame.
    private List<Entry> frameShown;
    //endregion

    private NotifySounds.Setting setting() {
        return current().setting();
    }

    private void change(java.util.function.Consumer<NotifySounds.Setting> edit) {
        edit.accept(setting());
        NotifySounds.save();
    }

    /// Picking a sound: it's set, played, and turned on; FOE+'s old played-twice echo goes (your sound plays once).
    /// Whether a sound is one the server plays its own sound for (Fish caught, Fish bite, Shard caught).
    static boolean serverOwnFits(Entry e) {
        if (e == null || e.kind() == null) return false;
        String k = e.kind().id();
        return k.equals(dannypx.foe.handler.logic.CatchSound.ID) || k.equals(dannypx.foe.handler.logic.CatchSound.BITE_ID)
                || k.equals(dannypx.foe.handler.logic.CatchSound.SHARD_ID);
    }

    private void pick(String id) {
        if (SERVER_OWN.equals(id)) {
            // no sound of FOE+'s: the server's own plays
            change(s -> {
                s.sound = "";
                s.muted = false;
                s.on = true;
                s.echoPitch = 0f;
                s.echoVolume = 0f;
            });
            rebuildWidgets();
            return;
        }
        change(s -> {
            s.sound = id;
            // None: no sound at all (the server's own for it silenced too); any sound: on, and heard
            s.muted = id.isEmpty();
            s.on = true;
            s.echoPitch = 0f;
            s.echoVolume = 0f;
        });
        if (!id.isEmpty()) NotifySounds.play(setting(), true);
        rebuildWidgets();
    }
    //endregion

    //region Names
    static String soundName(String id) {
        if (id == null || id.isBlank()) return "None";
        var file = dannypx.foe.handler.store.FileSounds.byId(id.trim());
        if (file != null) return file.name();
        if (id.startsWith(dannypx.foe.handler.store.FileSounds.PREFIX)) return "Missing file";
        String bare = id.startsWith("minecraft:") ? id.substring(10) : id;
        for (String[] g : QUICK) for (int i = 1; i + 1 < g.length; i += 2) if (g[i].equals(bare)) return g[i + 1];
        String last = bare.substring(bare.lastIndexOf('.') + 1).replace('_', ' ');
        last = last.substring(last.lastIndexOf(':') + 1);
        return last.isEmpty() ? bare : Character.toUpperCase(last.charAt(0)) + last.substring(1);
    }

    /// What a row says it plays ("Chompy", "Server's own", "None (muted)"), with its volume when it isn't full.
    private static String playsLabel(Entry e, NotifySounds.Setting s) {
        String label = soundName(s.sound);
        if (serverOwnFits(e) && (s.sound == null || s.sound.isBlank()))
            label = s.on || !e.kind().id().equals(dannypx.foe.handler.logic.CatchSound.SHARD_ID) ? "Server's own" : "Muted";
        if (s.muted) label = "None (muted)";
        if (s.sound != null && !s.sound.isBlank() && s.volume < 0.995f) label += "  " + Math.round(s.volume * 100) + "%";
        return label;
    }

    private static String sourceName(String source) {
        String s = NotifySounds.sourceOf(source).getName();
        String name = Component.translatable("soundCategory." + s).getString();
        return name.endsWith(" Volume") ? name.substring(0, name.length() - " Volume".length()) : name;
    }
    //endregion

    //region Layout
    @Override
    protected void init() {
        statsAt = 0L;
        pw = Math.min(width - 12, 760);
        ph = Math.min(height - 12, 440);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        bodyTop = py + 44;
        bodyBottom = py + ph - 10;
        sx = px + 10;
        sw = 126;
        iw = Math.max(190, Math.min(260, pw * 34 / 100));
        ix = px + pw - 10 - iw;
        mx = sx + sw + 10;
        mw = ix - 10 - mx;
        rx = ix - 8;
        rw = iw + 16;
        labels.clear();
        wells.clear();

        // the groups fit the height there is
        sideRow = Math.max(11, Math.min(15, (bodyBottom - bodyTop - SIDE_TOP - 34) / Side.values().length));

        // the buttons on the right of the top, each as wide as its words
        int hb = 18, hy = py + 10;
        int doneW = fit("Done"), filesW = fit("Sound folder"), restoreW = fit("Restore all");
        int bx = px + pw - 10 - doneW;
        addRenderableWidget(new Flat(bx, hy, doneW, hb, Component.literal("Done"), true, b -> onClose()));
        bx -= 4 + filesW;
        addRenderableWidget(new Flat(bx, hy, filesW, hb, Component.literal("Sound folder"), false, b -> openFolder(),
                "Opens your sounds folder: put .ogg, .mp3, .mp4/.m4a or .wav files in it and they show under Files, ready to pick for any sound"));
        bx -= 4 + restoreW;
        addRenderableWidget(new Flat(bx, hy, restoreW, hb, Component.literal("Restore all"), false, b -> confirm(
                "every one of FOE+'s sounds (your own triggers stay)", NotifySounds::restoreAll),
                "Puts every one of FOE+'s sounds back to how it starts (your own triggers stay)"));

        // the main way to add your own: at the top of the groups
        addRenderableWidget(new Flat(sx, bodyTop, sw, 18, Component.literal("+ New sound trigger"), true, b -> newTrigger(),
                "A sound of your own when a chat line says what you pick (like ChatNotify)"));

        // the search across every sound, at the top
        String q = find == null ? "" : find.getValue();
        boolean findFocused = find != null && find.isFocused();
        // between the heading and the buttons, as wide as there's room for (up to 240)
        int gapL = px + 150, gapR = bx - 8;
        int fw = Math.max(90, Math.min(240, gapR - gapL));
        find = new EditBox(font, gapL + Math.max(0, (gapR - gapL - fw) / 2) + 16, py + 15, fw - 20, 12, Component.literal("Search"));
        find.setBordered(false);
        find.setMaxLength(60);
        find.setHint(Component.literal("Search any sound or trigger...").withColor(FAINT & 0xFFFFFF));
        find.setValue(q);
        find.setResponder(v -> listScroll = 0);
        addRenderableWidget(find);
        if (findFocused) { setFocused(find); find.setFocused(true); }

        Entry e = current();
        NotifySounds.Custom custom = e.custom();
        // the open sound's buttons along the bottom of the right side
        if (custom == null || customTab == 1) {
            String[] bl = {"Test", setting().muted ? "Unmute" : "Mute", custom != null ? "Delete" : "Reset"};
            int by = controlsTop() + 44, gap = 4, each = (iw - 2 * gap) / 3;
            for (int i = 0; i < 3; i++) {
                int x = ix + i * (each + gap), w = i == 2 ? iw - 2 * (each + gap) : each;
                final int k = i;
                Look look = i == 0 ? Look.MAIN : i == 2 && custom != null ? Look.DANGER : Look.NORMAL;
                Flat btn = new Flat(x, by, w, 16, Component.literal(bl[i]), look, b -> bottomButton(k));
                addRenderableWidget(i == 0 ? btn.play() : btn);
            }
        }
        if (custom != null && customTab != 1) {
            int y = bodyTop + 54;
            if (customTab == 0) buildMatch(custom, y); else buildAlso(custom, y);
            addRenderableWidget(new Flat(ix + iw - fit("Delete trigger"), bodyBottom - 16, fit("Delete trigger"), 16,
                    Component.literal("Delete trigger"), Look.DANGER, b -> bottomButton(2)));
            return;
        }
        // the picker's filter
        String fv = filter == null ? "" : filter.getValue();
        boolean ff = filter != null && filter.isFocused();
        filter = new EditBox(font, ix + 14, pickerTop() + 3, iw - 18, 10, Component.literal("Filter"));
        filter.setBordered(false);
        filter.setMaxLength(60);
        filter.setValue(fv);
        filter.setHint(Component.literal(tab == 3 ? "Type to search every sound..." : "Filter these sounds...").withColor(FAINT & 0xFFFFFF));
        filter.setResponder(v -> gridScroll = 0);
        addRenderableWidget(filter);
        if (ff) { setFocused(filter); filter.setFocused(true); }
    }

    private void openFolder() {
        try {
            java.nio.file.Files.createDirectories(dannypx.foe.handler.store.FileSounds.folder());
            net.minecraft.util.Util.getPlatform().openPath(dannypx.foe.handler.store.FileSounds.folder());
        } catch (Exception ignored) {}
    }

    /// A new sound trigger of your own, opened on its Match page (what in chat sets it off).
    private void newTrigger() {
        NotifySounds.addCustom();
        side = Side.MINE;
        find.setValue("");
        customTab = 0;
        listScroll = Math.max(0, NotifySounds.custom().size() * (ROW_H + ROW_GAP) - (bodyBottom - listTop()) + ROW_H);
        select("custom:" + (NotifySounds.custom().size() - 1));
    }

    /// Test, Mute / Unmute, Reset (FOE+'s sounds) or Delete (your triggers).
    private void bottomButton(int i) {
        Entry e = current();
        if (i == 0) { NotifySounds.play(setting(), true); return; }
        if (i == 1) {
            if (setting().muted) change(s -> { s.muted = false; s.sound = e.kind() != null ? NotifySounds.defaultSound(e.kind().id()) : ""; });
            else pick("");
            rebuildWidgets();
            return;
        }
        if (e.kind() != null) { confirm("this sound's settings", () -> NotifySounds.restore(e.kind().id())); return; }
        NotifySounds.Custom c = e.custom();
        minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
            if (yes) {
                NotifySounds.removeCustom(c);
                customTab = 1;
                side = Side.MINE;
                selected = NotifySounds.custom().isEmpty() ? "witching_hour" : "custom:0";
                if (NotifySounds.custom().isEmpty()) side = Side.EVENTS;
            }
            minecraft.setScreen(this);
        }, Component.literal("Delete this trigger?"), Component.literal("\"" + e.name() + "\" and its sound are removed. It can't be undone."),
                Component.literal("Delete").withStyle(ChatFormatting.RED), Component.literal("Cancel")));
    }

    /// Where the picker's filter box sits (under the header card and the tabs).
    private int pickerTop() {
        return bodyTop + 34 + (current().custom() != null ? 18 : 0) + 16;
    }

    /// The sliders' and buttons' top.
    private int controlsTop() {
        return bodyBottom - 74;
    }

    private void confirm(String what, Runnable run) {
        minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
            if (yes) run.run();
            minecraft.setScreen(this);
        }, Component.literal("Restore defaults?"),
                Component.literal("This puts " + what + " back to how FOE+ starts. It can't be undone."),
                Component.literal("Restore").withStyle(ChatFormatting.RED), Component.literal("Cancel")));
    }

    /// The Files tab's first chip: opens your sounds folder.
    static final String ADD_FILES = "\u0001add-files";

    /// The picks on the picker's tab: {id, name} ("" is no sound at all).
    private List<String[]> picks() {
        List<String[]> out = new ArrayList<>();
        String q = filter == null ? "" : filter.getValue().trim().toLowerCase(Locale.ROOT);
        switch (tab) {
            case 0 -> {
                if (serverOwnFits(current())) out.add(new String[]{SERVER_OWN, "Server's own"});
                out.add(new String[]{"", "None (muted)"});
                for (int i = 1; i + 1 < QUICK[0].length; i += 2) out.add(new String[]{QUICK[0][i], QUICK[0][i + 1]});
            }
            case 1 -> {
                for (int g = 1; g < QUICK.length; g++)
                    for (int i = 1; i + 1 < QUICK[g].length; i += 2) out.add(new String[]{QUICK[g][i], QUICK[g][i + 1]});
            }
            case 2 -> {
                out.add(new String[]{ADD_FILES, "+ Add sound files"});
                for (var f : dannypx.foe.handler.store.FileSounds.all()) out.add(new String[]{f.id(), f.name()});
            }
            default -> {
                if (q.isEmpty()) return out;
                for (String id : search(q)) out.add(new String[]{id, id.startsWith("minecraft:") ? id.substring(10) : soundName(id)});
                return out;
            }
        }
        if (q.isEmpty()) return out;
        List<String[]> hit = new ArrayList<>();
        for (String[] p : out) if (p[0].equals(ADD_FILES) || p[1].toLowerCase(Locale.ROOT).contains(q) || p[0].toLowerCase(Locale.ROOT).contains(q)) hit.add(p);
        return hit;
    }
    //endregion

    /// The text boxes drawn in the screen's look (a dark well, outlined in the accent colour while typing in it).
    private final List<EditBox> wells = new ArrayList<>();

    /// A text box in a well: `x, y, w` the well (16 high), the words inside it.
    private EditBox well(int x, int y, int w, String value, String hint, int max, java.util.function.Consumer<String> changed) {
        EditBox box = new EditBox(font, x + 5, y + 4, w - 8, 10, Component.literal(hint));
        box.setBordered(false);
        box.setMaxLength(max);
        box.setValue(value == null ? "" : value);
        box.setHint(Component.literal(hint).withColor(FAINT & 0xFFFFFF));
        box.setResponder(changed);
        addRenderableWidget(box);
        wells.add(box);
        return box;
    }

    /// The Match page: the name (and on / off), the triggers (any of them sets it off), the exceptions (none of them
    /// may be in the line), and who / case / your own lines / wait.
    private void buildMatch(NotifySounds.Custom c, int y) {
        NotifySounds.upgrade(c);
        int x = rx + 8, w = rw - 16;
        labels.add(new Object[]{x, y, "NAME"});
        y += 10;
        nameBox = well(x, y, w - TOGGLE_W - 10, c.name, "My trigger", 40, v -> { c.name = v; NotifySounds.save(); });
        addRenderableWidget(new SwitchRow(x + w - TOGGLE_W - 6, y - 1, TOGGLE_W + 6, "", () -> c.on,
                b -> { c.on = !c.on; NotifySounds.save(); }).tipped(c.on ? "On: click to turn it off" : "Off: click to turn it on"));
        y += 22;
        y = rules(c, c.triggers, "PLAYS WHEN CHAT HAS (ANY OF THESE)", "+ Add text to listen for", MAX_TRIGGERS, x, y, w);
        y = rules(c, c.exceptions, "BUT NOT WHEN IT HAS", "+ Add an exception", MAX_EXCEPTIONS, x, y, w);
        labels.add(new Object[]{x, y, "OPTIONS"});
        y += 10;
        int tw = (w - 4) / 2;
        String from = switch (c.from == null ? "" : c.from) { case "PLAYERS" -> "Players' chat"; case "SERVER" -> "Server lines"; default -> "Anyone"; };
        addRenderableWidget(new Tile(x, y, tw, "From", Component.literal(from), b -> {
            c.from = "ANYONE".equals(c.from) ? "PLAYERS" : "PLAYERS".equals(c.from) ? "SERVER" : "ANYONE";
            NotifySounds.save(); rebuildWidgets();
        }).tip("Anyone, players' chat only, or the server's own lines only"));
        addRenderableWidget(new Tile(x + tw + 4, y, w - tw - 4, "Capitals", Component.literal(c.caseSensitive ? "Must match" : "Ignored"), b -> {
            c.caseSensitive = !c.caseSensitive; NotifySounds.save(); rebuildWidgets();
        }).tip("Must match: SHINY and shiny are different"));
        y += 28;
        addRenderableWidget(new Tile(x, y, tw, "Your own chat", Component.literal(c.skipOwn ? "Left out" : "Counted"), b -> {
            c.skipOwn = !c.skipOwn; NotifySounds.save(); rebuildWidgets();
        }).tip("Whether your own chat lines can set it off"));
        addRenderableWidget(new Tile(x + tw + 4, y, w - tw - 4, "Wait between", Component.literal(c.cooldown == 0 ? "None" : c.cooldown + "s"), b -> {
            int i = 0;
            while (i < COOLDOWNS.length && COOLDOWNS[i] != c.cooldown) i++;
            c.cooldown = COOLDOWNS[(i + 1) % COOLDOWNS.length];
            NotifySounds.save(); rebuildWidgets();
        }).tip("Seconds before it can sound again"));
    }

    /// A list of triggers or exceptions: the text, how it's looked for (click to change), and × to take it away.
    private int rules(NotifySounds.Custom c, List<NotifySounds.Rule> list, String heading, String add, int max, int x, int y, int w) {
        labels.add(new Object[]{x, y, heading});
        y += 10;
        int modeW = fit("Whole word") - 4;
        for (NotifySounds.Rule rule : List.copyOf(list)) {
            well(x, y, w - modeW - 4 - 16 - 4, rule.text,
                    "KEY".equals(rule.mode) ? "a message key" : "REGEX".equals(rule.mode) ? "a pattern (regex)" : "words in the chat line",
                    240, v -> { rule.text = v; NotifySounds.save(); });
            addRenderableWidget(new Flat(x + w - 16 - 4 - modeW, y, modeW, 16, Component.literal(NotifySounds.modeName(rule.mode)), Look.NORMAL, b -> {
                rule.mode = NotifySounds.nextMode(rule.mode); NotifySounds.save(); rebuildWidgets();
            }).tip("How it's looked for (click to change):\nContains: anywhere in the line\nWhole word: on its own, not inside another word\n"
                    + "Starts with: the line starts with it\nPattern: a regular expression\nKey: the game's message key (for its own messages)"));
            addRenderableWidget(new Flat(x + w - 16, y, 16, 16, Component.literal("×"), Look.DANGER, b -> {
                list.remove(rule); NotifySounds.save(); rebuildWidgets();
            }).tip("Take this one away"));
            y += 19;
        }
        if (list.size() < max) {
            addRenderableWidget(new Flat(x, y, Math.min(fit(add), w), 15, Component.literal(add), Look.GHOST, b -> {
                list.add(new NotifySounds.Rule()); NotifySounds.save(); rebuildWidgets();
            }));
            y += 18;
        }
        return y + 4;
    }

    /// The Also page: colour the matched words in chat (and bold / underline them), show the line on screen, flash the
    /// game's icon.
    private void buildAlso(NotifySounds.Custom c, int y) {
        int x = rx + 8, w = rw - 16;
        labels.add(new Object[]{x, y, "IN CHAT"});
        y += 10;
        addRenderableWidget(new SwitchRow(x, y, w, "Colour the words it found", () -> c.colorWords,
                b -> { c.colorWords = !c.colorWords; NotifySounds.save(); rebuildWidgets(); }));
        y += 20;
        if (c.colorWords) {
            int bw = (w - 8) / 3;
            addRenderableWidget(new Flat(x, y, bw, 16, Component.literal("■ Colour").withColor(c.wordColor & 0xFFFFFF), Look.NORMAL, b ->
                    minecraft.setScreen(new ColorPickerScreen(this, "Colour of the words in chat", String.format(java.util.Locale.ROOT, "#%06X", c.wordColor & 0xFFFFFF), 0xFFD866,
                            hex -> {
                                int col = dannypx.foe.screens.element.hud.GameXpBar.parse(hex);
                                c.wordColor = col < 0 ? 0xFFD866 : col;
                            }, NotifySounds::save))));
            addRenderableWidget(new Flat(x + bw + 4, y, bw, 16, Component.literal("Bold").withStyle(ChatFormatting.BOLD), c.bold ? Look.MAIN : Look.NORMAL,
                    b -> { c.bold = !c.bold; NotifySounds.save(); rebuildWidgets(); }));
            addRenderableWidget(new Flat(x + 2 * (bw + 4), y, w - 2 * (bw + 4), 16, Component.literal("Underline").withStyle(ChatFormatting.UNDERLINE),
                    c.underline ? Look.MAIN : Look.NORMAL, b -> { c.underline = !c.underline; NotifySounds.save(); rebuildWidgets(); }));
            y += 22;
        }
        y += 4;
        labels.add(new Object[]{x, y, "ON SCREEN"});
        y += 10;
        addRenderableWidget(new SwitchRow(x, y, w, "Show the line big on screen", () -> c.title,
                b -> { c.title = !c.title; NotifySounds.save(); }).tipped("At the top middle of the screen for 5 seconds"));
        y += 20;
        addRenderableWidget(new SwitchRow(x, y, w, "Flash the game on the taskbar", () -> c.flash,
                b -> { c.flash = !c.flash; NotifySounds.save(); }).tipped("When the game isn't the window in front"));
    }

    private static Component onOff(String what, boolean on) {
        return Component.literal(what + ": ").append(Component.literal(on ? "On" : "Off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    /// Every game and resource-pack sound with {@code text} in its name.
    private static List<String> search(String text) {
        String t = text.trim().toLowerCase(Locale.ROOT);
        // the game's own sounds, and every sound resource packs add
        java.util.Set<String> all = new java.util.TreeSet<>();
        for (Identifier id : net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.keySet()) all.add(id.toString());
        for (Identifier id : Minecraft.getInstance().getSoundManager().getAvailableSounds()) all.add(id.toString());
        List<String> out = new ArrayList<>();
        // your own sound files first, found by their names too
        for (var f : dannypx.foe.handler.store.FileSounds.all())
            if (f.name().toLowerCase(Locale.ROOT).contains(t) || f.id().contains(t)) out.add(f.id());
        // then FOE+'s own sounds, by their names too
        for (int i = 1; i + 1 < QUICK[0].length; i += 2)
            if (QUICK[0][i + 1].toLowerCase(Locale.ROOT).contains(t) || QUICK[0][i].contains(t)) out.add(QUICK[0][i]);
        for (String s : all) if (s.contains(t) && !out.contains(s)) out.add(s);
        return out;
    }
    //endregion

    //region Drawing
    private int[] sideRect(int i) { return new int[]{sx, bodyTop + SIDE_TOP + i * sideRow, sw, sideRow - 1}; }

    private int chipsTop() { return bodyTop + SIDE_TOP + Side.values().length * sideRow + 16; }

    private int[] chipRect(int i) {
        String[] labs = {"On", "Changed", "Muted"};
        int x = sx;
        for (int k = 0; k < i; k++) x += font.width(labs[k]) + 10 + 3;
        return new int[]{x, chipsTop(), font.width(labs[i]) + 10, 12};
    }

    private int listTop() { return bodyTop + 26; }

    private int[] groupSwitch() { return new int[]{mx + mw - TOGGLE_W - 2, bodyTop + 3, TOGGLE_W, TOGGLE_H}; }

    private int[] customTabRect(int i) {
        int w = (iw - 6) / 3;
        return new int[]{ix + i * (w + 3), bodyTop + 34, w, 14};
    }

    private int[] pickerTabRect(int i) {
        String[] labs = {"FOE+", "Minecraft", "Files", "Search all"};
        int x = ix;
        for (int k = 0; k < i; k++) x += font.width(labs[k]) + 10 + 3;
        return new int[]{x, pickerTop() - 16, font.width(labs[i]) + 10, 12};
    }

    private int gridTop() { return pickerTop() + 20; }

    private int gridBottom() { return controlsTop() - 16; }

    /// How many whole rows of sounds fit.
    private int gridRows() { return Math.max(1, (gridBottom() - gridTop() + 2) / (CHIP_H + 2)); }

    private int[] slider(int i) { return new int[]{ix, controlsTop() + 10 + i * 22, iw, 4}; }

    private static boolean inside(int[] r, double x, double y) { return x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3]; }

    private void icon(GuiGraphics g, int x, int y) {
        outline(g, x, y, 6, 6, DIM);
        g.fill(x + 5, y + 5, x + 6, y + 6, DIM);
        g.fill(x + 6, y + 6, x + 8, y + 8, DIM);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        g.fill(0, 0, width, height, 0x60000000);
        card(g, px, py, pw, ph, BG);
        outline(g, px, py, pw, ph, LINE);

        // heading
        g.pose().pushMatrix();
        g.pose().translate(px + 12, py + 10);
        g.pose().scale(1.25f, 1.25f);
        g.drawString(font, Component.literal("Sounds").withStyle(ChatFormatting.BOLD), 0, 0, TXT, false);
        g.pose().popMatrix();
        refreshStats();
        frameShown = shown();
        g.drawString(font, statAll + " sounds · " + statOn + " on · " + statChanged + " changed", px + 12, py + 24, DIM, false);
        // the search's well
        int fx = find.getX() - 16, fw = find.getWidth() + 20;
        card(g, fx, py + 11, fw, 16, CARD);
        outline(g, fx, py + 11, fw, 16, find.isFocused() ? ACC : LINE);
        icon(g, fx + 5, py + 15);
        g.fill(px + 10, py + 36, px + pw - 10, py + 37, LINE);

        drawSide(g, mouseX, mouseY);
        g.fill(mx - 5, bodyTop, mx - 4, bodyBottom, LINE);
        drawList(g, mouseX, mouseY);
        g.fill(ix - 5, bodyTop, ix - 4, bodyBottom, LINE);
        drawInspector(g, mouseX, mouseY);
    }

    private boolean searching() { return find != null && !find.getValue().isBlank(); }

    private void drawSide(GuiGraphics g, int mxs, int mys) {
        g.drawString(font, "GROUPS", sx, bodyTop + SIDE_TOP - 11, FAINT, false);
        Side[] sides = Side.values();
        for (int i = 0; i < sides.length; i++) {
            Side s = sides[i];
            int[] r = sideRect(i);
            boolean sel = s == side && !searching(), hot = inside(r, mxs, mys);
            if (sel || hot) card(g, r[0], r[1], r[2], r[3], sel ? CARD2 : 0x60263241);
            if (sel) g.fill(r[0], r[1], r[0] + 2, r[1] + r[3], ACC);
            int ty = r[1] + (r[3] - 8) / 2;
            card(g, r[0] + 6, ty + 1, 5, 5, 0xFF000000 | s.color);
            g.drawString(font, s.label, r[0] + 15, ty, sel ? TXT : 0xFFC3CCD8, false);
            String n = String.valueOf(sideCounts.getOrDefault(s, 0));
            pill(g, r[0] + r[2] - font.width(n) - 8, ty - 1, n, sel ? FILL : LINE, 0xFFFFFFFF);
        }
        g.drawString(font, "SHOW", sx, chipsTop() - 11, FAINT, false);
        String[] labs = {"On", "Changed", "Muted"};
        boolean[] ons = {onlyOn, onlyChanged, onlyMuted};
        for (int i = 0; i < 3; i++) {
            int[] r = chipRect(i);
            card(g, r[0], r[1], r[2], r[3], ons[i] ? FILL : inside(r, mxs, mys) ? LINE : CARD2);
            g.drawString(font, labs[i], r[0] + 5, r[1] + 2, ons[i] ? 0xFFFFFFFF : DIM, false);
        }
    }

    private void drawList(GuiGraphics g, int mxs, int mys) {
        List<Entry> list = frameShown != null ? frameShown : shown();
        int on = 0;
        for (Entry e : list) if (e.setting().on) on++;
        g.drawString(font, Component.literal(searching() ? "Results" : side.label).withStyle(ChatFormatting.BOLD), mx, bodyTop + 1, TXT, false);
        g.drawString(font, list.size() + (list.size() == 1 ? " sound" : " sounds") + " · " + on + " on", mx, bodyTop + 12, DIM, false);
        if (!list.isEmpty()) {
            int[] sw_ = groupSwitch();
            g.drawString(font, "All", sw_[0] - font.width("All") - 4, sw_[1] + 1, DIM, false);
            toggle(g, sw_[0], sw_[1], on == list.size(), "group:" + side + ":" + searching());
        }
        int top = listTop();
        g.enableScissor(mx, top, mx + mw, bodyBottom);
        int y = top - listScroll;
        for (Entry e : list) {
            if (y + ROW_H > top && y < bodyBottom) drawRow(g, e, y, mxs, mys);
            y += ROW_H + ROW_GAP;
        }
        if (side == Side.MINE && !searching()) {
            if (list.isEmpty()) {
                centered(g, font, "No triggers yet.", mx + mw / 2, y + 4, TXT);
                centered(g, font, font.plainSubstrByWidth("A trigger plays a sound when chat says something.", mw - 8), mx + mw / 2, y + 16, DIM);
                y += 32;
            }
            boolean hot = mys >= y && mys < y + ROW_H && mxs >= mx && mxs < mx + mw;
            card(g, mx, y, mw, ROW_H, hot ? 0xFF1C3547 : CARD);
            outline(g, mx, y, mw, ROW_H, hot ? ACC : 0xFF2E5C73);
            centered(g, font, "+ New sound trigger", mx + mw / 2, y + 9, ACC);
        } else if (list.isEmpty()) {
            centered(g, font, searching() ? "No sound or trigger matches" : "Nothing here with these filters", mx + mw / 2, top + 20, FAINT);
        }
        g.disableScissor();
    }

    private void drawRow(GuiGraphics g, Entry e, int y, int mxs, int mys) {
        NotifySounds.Setting s = e.setting();
        boolean sel = e.key().equals(selected), hot = mys >= y && mys < y + ROW_H && mxs >= mx && mxs < mx + mw;
        card(g, mx, y, mw, ROW_H, sel ? CARD2 : hot ? 0xFF1B2430 : CARD);
        if (sel) outline(g, mx, y, mw, ROW_H, ACC);
        card(g, mx + 6, y + 5, 3, 16, 0xFF000000 | e.color());
        int room = mw - 14 - 56;
        String name = font.plainSubstrByWidth(e.name(), room);
        g.drawString(font, name, mx + 14, y + 4, s.on ? TXT : DIM, false);
        if (changed(e)) card(g, mx + 14 + font.width(name) + 4, y + 6, 4, 4, GOLD);
        String plays = font.plainSubstrByWidth(playsLabel(e, s), room - 10);
        g.drawString(font, "♪", mx + 14, y + 15, s.on ? ACC : FAINT, false);
        g.drawString(font, plays, mx + 24, y + 15, s.on ? DIM : FAINT, false);
        int bx = mx + mw - 50;
        boolean playHot = mys >= y + 6 && mys < y + 20 && mxs >= bx && mxs < bx + 16;
        card(g, bx, y + 6, 16, 14, playHot ? FILL : LINE);
        playIcon(g, bx + 6, y + 9, 0xFFFFFFFF);
        toggle(g, mx + mw - TOGGLE_W - 6, y + 7, s.on, "row:" + e.key());
    }

    private void drawInspector(GuiGraphics g, int mxs, int mys) {
        Entry e = current();
        NotifySounds.Setting s = e.setting();
        card(g, ix, bodyTop, iw, 30, CARD);
        card(g, ix + 6, bodyTop + 7, 3, 16, 0xFF000000 | e.color());
        g.drawString(font, Component.literal(font.plainSubstrByWidth(e.name(), iw - 20)).withStyle(ChatFormatting.BOLD), ix + 14, bodyTop + 6, TXT, false);
        g.drawString(font, e.custom() != null ? "Your trigger · a sound when chat says…" : e.groupLabel(), ix + 14, bodyTop + 17, DIM, false);

        if (e.custom() != null) {
            String[] tabs = {"Match", "Sound", "Also"};
            for (int i = 0; i < 3; i++) {
                int[] r = customTabRect(i);
                boolean on = i == customTab;
                card(g, r[0], r[1], r[2], r[3], on ? FILL : inside(r, mxs, mys) ? LINE : CARD2);
                centered(g, font, tabs[i], r[0] + r[2] / 2, r[1] + 3, on ? 0xFFFFFFFF : DIM);
            }
            if (customTab != 1) {
                for (Object[] l : labels) g.drawString(font, (String) l[2], (int) l[0], (int) l[1], FAINT, false);
                for (EditBox b : wells) {
                    card(g, b.getX() - 5, b.getY() - 4, b.getWidth() + 8, 16, 0xFF0F151D);
                    outline(g, b.getX() - 5, b.getY() - 4, b.getWidth() + 8, 16, b.isFocused() ? ACC : LINE);
                }
                return;
            }
        }

        // the picker
        String[] labs = {"FOE+", "Minecraft", "Files", "Search all"};
        for (int i = 0; i < 4; i++) {
            int[] r = pickerTabRect(i);
            if (r[0] + r[2] > ix + iw) break;
            boolean on = i == tab;
            card(g, r[0], r[1], r[2], r[3], on ? FILL : inside(r, mxs, mys) ? LINE : CARD2);
            g.drawString(font, labs[i], r[0] + 5, r[1] + 2, on ? 0xFFFFFFFF : DIM, false);
        }
        card(g, ix, pickerTop(), iw, 16, CARD);
        if (filter != null) outline(g, ix, pickerTop(), iw, 16, filter.isFocused() ? ACC : CARD);
        icon(g, ix + 4, pickerTop() + 4);

        List<String[]> picks = picks();
        int top = gridTop(), bottom = gridBottom();
        int cw = (iw - 3) / 2;
        String cur = s.sound == null ? "" : s.sound.trim();
        int fit = gridRows();
        for (int i = 0; i < picks.size(); i++) {
            int col = i % 2, row = i / 2 - gridScroll;
            if (row < 0 || row >= fit) continue;               // only whole rows: none cut off at the bottom
            int x = ix + col * (cw + 3), y = top + row * (CHIP_H + 2);
            String id = picks.get(i)[0];
            boolean add = id.equals(ADD_FILES);
            boolean sel = !add && (SERVER_OWN.equals(id) ? !s.muted && (s.sound == null || s.sound.isBlank()) : id.isEmpty() ? s.muted : !cur.isEmpty() && (cur.equals(id) || ("minecraft:" + cur).equals(id) || cur.equals("minecraft:" + id)));
            boolean hot = mxs >= x && mxs < x + cw && mys >= y && mys < y + CHIP_H;
            card(g, x, y, cw, CHIP_H, sel ? 0xFF1C3547 : hot ? CARD2 : CARD);
            if (sel || add) outline(g, x, y, cw, CHIP_H, add && !hot ? 0xFF2E5C73 : ACC);
            else outline(g, x, y, cw, CHIP_H, hot ? 0xFF3C4A5C : 0xFF1F2834);
            String name = picks.get(i)[1];
            if (font.width(name) > cw - 8) name = font.plainSubstrByWidth(name, cw - 8 - font.width("…")) + "…";
            g.drawString(font, name, x + 4, y + 3, sel || add ? ACC : 0xFFC3CCD8, false);
        }
        // more below / above: a hint where the list goes on
        int rows = (picks.size() + 1) / 2;
        if (rows > fit) {
            String more = (gridScroll + fit < rows ? "▼ " : "") + "scroll for more (" + Math.min(rows, gridScroll + fit) + "/" + rows + " rows)";
            g.drawString(font, more, ix + iw - font.width(more), top + fit * (CHIP_H + 2), FAINT, false);
        }
        if (picks.isEmpty()) {
            String msg = tab == 3 && (filter == null || filter.getValue().isBlank()) ? "Type above to search every sound"
                    : tab == 2 ? "No files yet: Your files opens the folder" : "No sound matches";
            centered(g, font, msg, ix + iw / 2, top + 8, FAINT);
        }

        // volume and pitch
        String[] sl = {"Volume", "Pitch"};
        String[] val = {Math.round(s.volume * 100) + "%", String.format(Locale.ROOT, "%.2f", s.pitch)};
        float[] frac = {Math.max(0f, Math.min(1f, s.volume)), Math.max(0f, Math.min(1f, (s.pitch - 0.5f) / 1.5f))};
        for (int i = 0; i < 2; i++) {
            int[] r = slider(i);
            g.drawString(font, sl[i], r[0], r[1] - 10, DIM, false);
            g.drawString(font, val[i], r[0] + r[2] - font.width(val[i]), r[1] - 10, TXT, false);
            card(g, r[0], r[1], r[2], r[3], LINE);
            int fx = r[0] + Math.round(r[2] * frac[i]);
            card(g, r[0], r[1], Math.max(3, fx - r[0]), r[3], ACC);
            card(g, Math.max(r[0], Math.min(r[0] + r[2] - 8, fx - 4)), r[1] - 2, 8, 8, 0xFFFFFFFF);
        }
        String plays = "Volume channel: " + sourceName(s.source) + "  ›";
        boolean hot = mys >= controlsTop() + 63 && mys < controlsTop() + 73 && mxs >= ix && mxs < ix + font.width(plays);
        g.drawString(font, plays, ix, controlsTop() + 64, hot ? ACC : FAINT, false);
    }
    //endregion

    //region Input
    private void click() {
        statsAt = 0L;   // something changed: the counts are worked out again next frame
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    private void select(String key) {
        statsAt = 0L;
        selected = key;
        gridScroll = 0;
        rebuildWidgets();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        // a click away from the search boxes: typing no longer goes into them
        if (getFocused() instanceof EditBox box) { box.setFocused(false); setFocused(null); }
        double x = event.x(), y = event.y();
        // groups
        Side[] sides = Side.values();
        for (int i = 0; i < sides.length; i++) if (inside(sideRect(i), x, y)) {
            click();
            side = sides[i];
            listScroll = 0;
            find.setValue("");
            List<Entry> list = shown();
            if (!list.isEmpty() && list.stream().noneMatch(e -> e.key().equals(selected))) selected = list.getFirst().key();
            rebuildWidgets();
            return true;
        }
        for (int i = 0; i < 3; i++) if (inside(chipRect(i), x, y)) {
            click();
            if (i == 0) onlyOn = !onlyOn; else if (i == 1) onlyChanged = !onlyChanged; else onlyMuted = !onlyMuted;
            listScroll = 0;
            return true;
        }
        // the list
        List<Entry> list = shown();
        if (!list.isEmpty() && inside(groupSwitch(), x, y)) {
            click();
            boolean to = !list.stream().allMatch(e -> e.setting().on);
            for (Entry e : list) e.setting().on = to;
            NotifySounds.save();
            return true;
        }
        if (x >= mx && x < mx + mw && y >= listTop() && y < bodyBottom) {
            int ry = listTop() - listScroll;
            for (Entry e : list) {
                if (y >= ry && y < ry + ROW_H) {
                    click();
                    if (x >= mx + mw - 50 && x < mx + mw - 34) { NotifySounds.play(e.setting(), true); return true; }
                    if (x >= mx + mw - TOGGLE_W - 8) { e.setting().on = !e.setting().on; NotifySounds.save(); return true; }
                    customTab = 1;
                    select(e.key());
                    return true;
                }
                ry += ROW_H + ROW_GAP;
            }
            if (side == Side.MINE && list.isEmpty()) ry += 32;
            if (side == Side.MINE && !searching() && y >= ry && y < ry + ROW_H) {
                click();
                newTrigger();
            }
            return true;
        }
        // the editing side
        Entry e = current();
        if (e.custom() != null) {
            for (int i = 0; i < 3; i++) if (inside(customTabRect(i), x, y)) { click(); customTab = i; rebuildWidgets(); return true; }
            if (customTab != 1) return false;
        }
        for (int i = 0; i < 4; i++) {
            int[] r = pickerTabRect(i);
            if (r[0] + r[2] <= ix + iw && inside(r, x, y)) { click(); tab = i; gridScroll = 0; filter.setValue(""); rebuildWidgets(); return true; }
        }
        if (x >= ix && x < ix + iw && y >= gridTop() && y < gridBottom()) {
            List<String[]> picks = picks();
            int cw = (iw - 3) / 2;
            int col = x < ix + cw + 1 ? 0 : 1, row = (int) ((y - gridTop()) / (CHIP_H + 2)) + gridScroll;
            int i = row * 2 + col;
            if (row - gridScroll >= gridRows()) return true;
            if (i >= 0 && i < picks.size()) {
                click();
                if (picks.get(i)[0].equals(ADD_FILES)) openFolder();
                else pick(picks.get(i)[0]);
            }
            return true;
        }
        for (int i = 0; i < 2; i++) {
            int[] r = slider(i);
            if (x >= r[0] && x < r[0] + r[2] && y >= r[1] - 4 && y < r[1] + r[3] + 4) { dragging = i + 1; slide(x); return true; }
        }
        if (y >= controlsTop() + 63 && y < controlsTop() + 73 && x >= ix && x < ix + iw) {
            click();
            SoundSource[] all = SoundSource.values();
            SoundSource next = all[(NotifySounds.sourceOf(setting().source).ordinal() + 1) % all.length];
            change(t -> t.source = next.name());
            return true;
        }
        return false;
    }

    private void slide(double x) {
        int[] r = slider(dragging - 1);
        float f = (float) Math.max(0, Math.min(1, (x - r[0]) / r[2]));
        if (dragging == 1) { float v = Math.round(f * 100f) / 100f; setting().volume = v; }
        else { float p = Math.round((0.5f + f * 1.5f) * 20f) / 20f; setting().pitch = p; }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging != 0) { slide(event.x()); return true; }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != 0) { dragging = 0; NotifySounds.save(); return true; }
        return super.mouseReleased(event);
    }

    /// Sound files dropped on the menu go into your sounds folder (.ogg, .mp3, .mp4/.m4a, .wav), ready to pick.
    @Override
    public void onFilesDrop(java.util.List<java.nio.file.Path> paths) {
        int added = 0;
        for (java.nio.file.Path p : paths) {
            String name = p.getFileName().toString();
            String low = name.toLowerCase(java.util.Locale.ROOT);
            if (!(low.endsWith(".ogg") || low.endsWith(".mp3") || low.endsWith(".mp4") || low.endsWith(".m4a") || low.endsWith(".wav"))) continue;
            try {
                java.nio.file.Files.createDirectories(dannypx.foe.handler.store.FileSounds.folder());
                java.nio.file.Files.copy(p, dannypx.foe.handler.store.FileSounds.folder().resolve(name), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                added++;
            } catch (Exception e) {
                dannypx.foe.handler.logic.LoggerHandler.error(e);
            }
        }
        if (added > 0 && minecraft != null && minecraft.player != null)
            minecraft.player.displayClientMessage(dannypx.foe.helper.FoeChat.line("SOUNDS", dannypx.foe.helper.FoeChat.AQUA)
                    .append(Component.literal(added + " sound file" + (added == 1 ? "" : "s") + " added: they're under Files now").withStyle(ChatFormatting.GREEN)), false);
        rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        int step = v > 0 ? -1 : 1;
        if (x >= mx && x < mx + mw && y >= listTop()) {
            int total = shown().size() * (ROW_H + ROW_GAP) + (side == Side.MINE ? ROW_H + 32 : 0);
            int max = Math.max(0, total - (bodyBottom - listTop()));
            listScroll = Math.max(0, Math.min(max, listScroll + step * 29));
            return true;
        }
        if (x >= ix && x < ix + iw && y >= gridTop() && y < gridBottom()) {
            int rows = (picks().size() + 1) / 2, fit = gridRows();
            gridScroll = Math.max(0, Math.min(Math.max(0, rows - fit), gridScroll + step));
            return true;
        }
        return super.mouseScrolled(x, y, h, v);
    }

    @Override
    public void onClose() {
        NotifySounds.save();
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
    //endregion

    /// How a flat button looks: MAIN (the accent colour), NORMAL, DANGER (red), GHOST (accent words on an outline).
    enum Look { MAIN, NORMAL, DANGER, GHOST }

    /// A button as wide as its words need (with room either side).
    static int fit(String words) {
        return Minecraft.getInstance().font.width(words) + 16;
    }

    /// A flat button in the screen's look; words that don't fit end in "…".
    static class Flat extends Button {
        final Look look;

        Flat(int x, int y, int w, int h, Component msg, Look look, OnPress press) {
            super(x, y, w, h, msg, press, DEFAULT_NARRATION);
            this.look = look;
        }

        Flat(int x, int y, int w, int h, Component msg, boolean main, OnPress press) {
            this(x, y, w, h, msg, main ? Look.MAIN : Look.NORMAL, press);
        }

        Flat(int x, int y, int w, int h, Component msg, boolean main, OnPress press, String tip) {
            this(x, y, w, h, msg, main, press);
            tip(tip);
        }

        /// A play triangle before the words (the Test button).
        boolean play = false;

        Flat play() {
            play = true;
            return this;
        }

        Flat tip(String tip) {
            setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(tip)));
            return this;
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean hot = isHovered();
            int fill, edge, text;
            switch (look) {
                case MAIN -> { fill = hot ? FILL_HOT : FILL; edge = hot ? 0xFF55A9DC : 0xFF3B8FC6; text = 0xFFFFFFFF; }
                case DANGER -> { fill = hot ? 0xFF8C2F2F : 0xFF3A1A1E; edge = hot ? 0xFFE06464 : 0xFF6B2A2F; text = 0xFFFFC2C2; }
                case GHOST -> { fill = hot ? 0xFF1C3547 : CARD; edge = ACC; text = ACC; }
                default -> { fill = hot ? 0xFF2B3746 : CARD2; edge = hot ? 0xFF3C4A5C : LINE; text = TXT; }
            }
            card(g, getX(), getY(), width, height, fill);
            outline(g, getX(), getY(), width, height, edge);
            var font = Minecraft.getInstance().font;
            String words = getMessage().getString();
            int room = width - 8;
            if (font.width(words) > room) words = font.plainSubstrByWidth(words, room - font.width("…")) + "…";
            Component shown = font.width(getMessage()) <= room ? getMessage() : Component.literal(words);
            int ty = getY() + (height - 8) / 2 + 1;
            if (play) {
                int total = 4 + 5 + font.width(shown);
                int x0 = getX() + (width - total) / 2;
                playIcon(g, x0, ty, text);
                g.drawString(font, shown, x0 + 9, ty, text, false);
            } else centered(g, font, shown, getX() + width / 2, ty, text);
        }
    }

    /// A setting as a small card: its name on top (grey), what it's set to under it, and › (click for the next).
    static final class Tile extends Flat {
        final String name;

        Tile(int x, int y, int w, String name, Component value, OnPress press) {
            super(x, y, w, 24, value, Look.NORMAL, press);
            this.name = name;
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean hot = isHovered();
            card(g, getX(), getY(), width, height, hot ? 0xFF2B3746 : CARD2);
            outline(g, getX(), getY(), width, height, hot ? ACC : LINE);
            var font = Minecraft.getInstance().font;
            g.drawString(font, name, getX() + 6, getY() + 3, DIM, false);
            String v = font.plainSubstrByWidth(getMessage().getString(), width - 22);
            g.drawString(font, v, getX() + 6, getY() + 13, TXT, false);
            g.drawString(font, "›", getX() + width - 9, getY() + 8, hot ? ACC : FAINT, false);
        }
    }

    /// A line with words on the left and an on/off switch on the right; a click anywhere on it flips it.
    static final class SwitchRow extends Flat {
        final java.util.function.BooleanSupplier on;

        SwitchRow(int x, int y, int w, String words, java.util.function.BooleanSupplier on, OnPress press) {
            super(x, y, w, 18, Component.literal(words), Look.NORMAL, press);
            this.on = on;
        }

        SwitchRow tipped(String tip) {
            tip(tip);
            return this;
        }

        @Override
        protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
            boolean hot = isHovered();
            card(g, getX(), getY(), width, height, hot ? 0xFF222C39 : CARD);
            var font = Minecraft.getInstance().font;
            String w = font.plainSubstrByWidth(getMessage().getString(), width - TOGGLE_W - 16);
            g.drawString(font, w, getX() + 6, getY() + 5, TXT, false);
            toggle(g, getX() + width - TOGGLE_W - 4, getY() + 3, on.getAsBoolean(), getMessage().getString() + "@" + getX());
        }
    }
}
