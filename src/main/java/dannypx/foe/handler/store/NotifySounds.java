package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dannypx.foe.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/// Every sound FOE+ plays, each with its own on/off, sound (any game or resource-pack sound), volume, pitch and
/// which of Minecraft's volume sliders it plays under; and your own sound triggers (a sound when a chat line
/// has some text). Set in O → Settings → Sounds. Saved in config/fishonmcextras/sounds.json.
///
/// The sound picker's lists and the idea of a sound per notification come from ChatNotify by TerminalMC
/// (https://github.com/TerminalMC/ChatNotify, Apache-2.0).
public final class NotifySounds {
    private NotifySounds() {}

    public enum Group {
        EVENTS("Event alerts"), SERVER("Server events"), ENDS("Event endings"), CATCHES("Catches"), SOCIAL("Social & chat"), WARNINGS("Warnings"), CUSTOM("Your own triggers");
        public final String label;
        Group(String label) { this.label = label; }
    }

    /// One of FOE+'s own sounds. {@code onByDefault}: whether it plays before you change anything.
    public record Kind(String id, String label, Group group, int color, boolean onByDefault) {}

    /// The kinds "Every notifier" turns on and off together: all but the server's catch sound (that one isn't FOE+'s).
    public static List<Kind> notifiers() {
        return KINDS.stream().filter(k -> !k.id().equals(dannypx.foe.handler.logic.CatchSound.ID)
                && !k.id().equals(dannypx.foe.handler.logic.CatchSound.SHARD_ID)).toList();
    }

    public static final List<Kind> KINDS = List.of(
            new Kind("witching_hour", "Witching Hour", Group.EVENTS, 0xE09A5B, true),
            new Kind("titanoboa", "Titanoboa", Group.EVENTS, 0x7CD67C, true),
            new Kind("bessie", "Bessie", Group.EVENTS, 0x7FC4F0, true),
            new Kind("rougarou", "Rougarou", Group.EVENTS, 0xB7A2EC, true),
            new Kind("garaboncias", "Garaboncias", Group.EVENTS, 0xD6A2EC, true),
            new Kind("fabled_event", "Fabled Fish event", Group.EVENTS, 0xFC3E35, true),

            new Kind("moon_rise", "A moon rises", Group.SERVER, 0x60C2E9, false),
            new Kind("blooming_oasis", "Blooming Oasis", Group.SERVER, 0xE87BD9, false),
            new Kind("gold_rush", "Gold Rush", Group.SERVER, 0xFFC93C, false),
            new Kind("fish_frenzy", "Fish Frenzy", Group.SERVER, 0x55FFFF, false),
            new Kind("booster", "Global booster", Group.SERVER, 0x55FF55, false),

            // when each one ends (all off to start; each has a sound ready)
            new Kind("witching_hour_end", "Witching Hour ends", Group.ENDS, 0xE09A5B, false),
            new Kind("titanoboa_end", "Titanoboa ends", Group.ENDS, 0x7CD67C, false),
            new Kind("bessie_end", "Bessie ends", Group.ENDS, 0x7FC4F0, false),
            new Kind("rougarou_end", "Rougarou ends", Group.ENDS, 0xB7A2EC, false),
            new Kind("garaboncias_end", "Garaboncias ends", Group.ENDS, 0xD6A2EC, false),
            new Kind("fabled_event_end", "Fabled Fish event ends (caught or over)", Group.ENDS, 0xFC3E35, false),
            new Kind("moon_set", "The moon sets", Group.ENDS, 0x60C2E9, false),
            new Kind("blooming_oasis_end", "Blooming Oasis ends", Group.ENDS, 0xE87BD9, false),
            new Kind("gold_rush_end", "Gold Rush ends", Group.ENDS, 0xFFC93C, false),
            new Kind("fish_frenzy_end", "Fish Frenzy ends", Group.ENDS, 0x55FFFF, false),
            new Kind("weather_rain_end", "Rain shower ends", Group.ENDS, 0x63B6EC, false),
            new Kind("weather_thunderstorm_end", "Thunderstorm ends", Group.ENDS, 0xFFFF55, false),
            new Kind("weather_supercell_end", "Supercell ends", Group.ENDS, 0xFCE211, false),
            new Kind("booster_end", "Global booster ends", Group.ENDS, 0x55FF55, false),

            new Kind("fish_bite", "Fish bite (BITE!)", Group.CATCHES, 0x55FFFF, true),
            new Kind(dannypx.foe.handler.logic.CatchSound.ID, "Fish caught", Group.CATCHES, 0x7CF07C, true),
            new Kind(dannypx.foe.handler.logic.CatchSound.SHARD_ID, "Shard caught", Group.CATCHES, 0x55FF55, true),
            // the big catch sounds, from tacklebox by landofif (MIT, used with permission)
            new Kind("fabled", "Fabled catch", Group.CATCHES, 0xFC3E35, true),
            new Kind("candycane", "Candy Cane catch", Group.CATCHES, 0xE8202A, true),
            new Kind("trophy", "Trophy", Group.CATCHES, 0xFFC93C, true),
            new Kind("mythical", "Mythical fish", Group.CATCHES, 0xE60B00, true),
            new Kind("gigantic", "Gigantic fish", Group.CATCHES, 0xFF5555, true),
            new Kind("albino", "Albino", Group.CATCHES, 0xF2F2F2, true),
            new Kind("melanistic", "Melanistic", Group.CATCHES, 0x8A8AA0, true),
            // a variant on your line (its badge at your bobber, before you've caught it): its own sound, then the
            // one above when you catch it
            new Kind("fabled_line", "Fabled on your line", Group.CATCHES, 0xFC3E35, true),
            new Kind("trophy_line", "Trophy on your line", Group.CATCHES, 0xFFC93C, true),
            new Kind("albino_line", "Albino on your line", Group.CATCHES, 0xF2F2F2, true),
            new Kind("melanistic_line", "Melanistic on your line", Group.CATCHES, 0x8A8AA0, true),
            new Kind("candycane_line", "Candy Cane on your line", Group.CATCHES, 0xE8202A, true),
            new Kind(dannypx.foe.handler.logic.SnappedFish.SOUND_ID, "Fish snapped", Group.CATCHES, 0xFF5555, true),
            new Kind("infusion_capsule", "Infusion Capsule", Group.CATCHES, 0xFF5555, false),
            new Kind("lightning_bottle", "Lightning Bottle", Group.CATCHES, 0xFFFF55, false),
            new Kind("prospecting_amulet", "Prospecting Amulet", Group.CATCHES, 0xB04CFF, false),
            new Kind("pet_pulled", "Pet pulled", Group.CATCHES, 0xB04CFF, false),
            new Kind("perfect_pet", "Perfect pet pulled", Group.CATCHES, 0xFF55FF, true),
            new Kind("reward_pet_contest", "Contest pet", Group.CATCHES, 0xFFAA00, false),
            new Kind("reward_pet_event", "Event pet", Group.CATCHES, 0xFFAA00, false),
            new Kind("reward_pet_quest", "Quest pet", Group.CATCHES, 0xFFAA00, false),
            new Kind("quest_complete", "Quest completed", Group.CATCHES, 0x55FF55, true),
            new Kind("pet_level_100", "Pet reaches level 100", Group.CATCHES, 0xB04CFF, true),
            new Kind("cryptid_dragged", "Cryptid: dragged back under", Group.CATCHES, 0xB7A2EC, false),
            new Kind("cryptid_snatched", "Cryptid: fish snatched", Group.CATCHES, 0xB7A2EC, false),
            new Kind("cryptid_swallowed", "Cryptid: swallowed whole", Group.CATCHES, 0xB7A2EC, false),
            new Kind("cryptid_conjured", "Cryptid: conjured away", Group.CATCHES, 0xB7A2EC, false),
            new Kind("cryptid_disappeared", "Cryptid: mysteriously disappeared", Group.CATCHES, 0xB7A2EC, false),

            new Kind("friend_online", "Friend online", Group.SOCIAL, 0x55FFFF, false),
            new Kind("friend_offline", "Friend offline", Group.SOCIAL, 0x55FFFF, false),
            new Kind("crew_online", "Crew member on/offline", Group.SOCIAL, 0xFFAA00, false),
            new Kind("contest_best", "Contest personal best", Group.SOCIAL, 0xFFAA00, false),
            new Kind("auto_tip", "Auto Tip", Group.SOCIAL, 0xFFAA00, false),
            new Kind("update", "FOE+ update", Group.SOCIAL, 0x55FF55, false),

            new Kind("inventory_full", "Inventory full", Group.WARNINGS, 0xFF5555, true),
            new Kind("daily_quest", "About to complete daily quest", Group.WARNINGS, 0xFF5555, false),
            new Kind("wrong_pet", "Wrong pet", Group.WARNINGS, 0xFF5555, false),
            new Kind("weather_rain", "Rain shower starts", Group.EVENTS, 0x63B6EC, false),
            new Kind("weather_thunderstorm", "Thunderstorm starts", Group.EVENTS, 0xFFFF55, false),
            new Kind("weather_supercell", "Supercell starts", Group.EVENTS, 0xFCE211, false),
            new Kind("tackle_reset", "Tackle Shop resets in 5m", Group.WARNINGS, 0xFFAA00, false),
            new Kind("tackle_unvisited", "Tackle Shop expiring, not visited", Group.WARNINGS, 0xFFAA00, false));

    /// "CRYPTID SIGHTING » Your fish was swallowed whole.": each of the server's five lines has its own sound.
    private static final String[][] CRYPTID_LINES = {
            {"dragged your fish back under", "cryptid_dragged"},
            {"your fish has been snatched", "cryptid_snatched"},
            {"your fish was swallowed whole", "cryptid_swallowed"},
            {"your fish was conjured away", "cryptid_conjured"},
            {"your fish has mysteriously disappeared", "cryptid_disappeared"}};

    /// Whether the line is the server's "CRYPTID SIGHTING »" line (not a player's chat with it pasted in).
    public static boolean isCryptidLine(String raw) {
        if (raw == null) return false;
        String text = net.minecraft.ChatFormatting.stripFormatting(raw);
        if (text == null) return false;
        String lower = text.replaceAll("[\\uE000-\\uF8FF]", " ").trim().toLowerCase(java.util.Locale.ROOT);
        return lower.startsWith("cryptid sighting");
    }

    /// Every chat line: a cryptid taking your fish plays that line's sound.
    public static void onChatLine(String raw) {
        if (raw == null) return;
        String text = net.minecraft.ChatFormatting.stripFormatting(raw);
        if (text == null) return;
        // the server's own line starts with it; a player's chat with it pasted in ("Name » CRYPTID SIGHTING ...")
        // never plays a sound
        String lower = text.replaceAll("[\\uE000-\\uF8FF]", " ").trim().toLowerCase(java.util.Locale.ROOT);
        if (!lower.startsWith("cryptid sighting")) return;
        dannypx.foe.handler.logic.SnappedFish.onCryptid();
        for (String[] l : CRYPTID_LINES) if (lower.contains(l[0])) { play(l[1]); return; }
    }

    /// What's saved for each sound.
    public static class Setting {
        public boolean on;
        /// Empty: no sound (what every sound FOE+ never had starts as, until you pick one).
        public String sound = "";
        public float volume = 1f;
        public float pitch = 1f;
        public String source = "MASTER";
        /// A second play straight after (pitch × echoPitch, volume × echoVolume; 0: none). FOE+'s own alert
        /// and inventory sounds always played twice; a sound you pick plays once.
        public float echoPitch = 0f, echoVolume = 0f;
        /// A third note with the other two (pitch × echo2Pitch, volume × echoVolume; 0: none): the trophy's chord.
        public float echo2Pitch = 0f;
        /// "None" picked: no sound at all, the server's own sound for it (the bite's, a shard's) silenced too.
        public boolean muted = false;

        Setting copy() {
            Setting s = new Setting();
            s.on = on; s.sound = sound; s.volume = volume; s.pitch = pitch; s.source = source; s.echoPitch = echoPitch; s.echoVolume = echoVolume;
            s.echo2Pitch = echo2Pitch; s.muted = muted;
            return s;
        }
    }

    /// Your own sound trigger: a sound when a chat line has {@code match} in it (any case), or matches it as a
    /// pattern when {@code regex}.
    public static class Custom extends Setting {
        public String name = "My trigger";
        /// The first versions' one trigger (moved into {@link #triggers} when read).
        public String match = "";
        public boolean regex = false;
        /// Like ChatNotify: it sounds when any trigger matches and no exception does.
        public List<Rule> triggers = new ArrayList<>();
        public List<Rule> exceptions = new ArrayList<>();
        /// Whose lines: ANYONE, PLAYERS (a player's chat) or SERVER (everything else).
        public String from = "ANYONE";
        public boolean caseSensitive = false;
        /// Leave out your own chat lines.
        public boolean skipOwn = true;
        /// Seconds before it can sound again (0: every time).
        public int cooldown = 0;
        /// Also: colour the matched words in chat (bold / underlined as picked), show the line on screen, flash the
        /// game's icon on your taskbar when it isn't the window in front.
        public boolean colorWords = false, bold = false, underline = false, title = false, flash = false;
        public int wordColor = 0xFFD866;
        transient long lastAt = 0L;
    }

    /// One trigger or exception: its text and how it's looked for.
    public static class Rule {
        public String text = "";
        /// CONTAINS, WORD (a whole word), STARTS (the line starts with it), REGEX (a pattern), KEY (the server's
        /// message key, for game messages that have one).
        public String mode = "CONTAINS";

        public Rule() {}

        public Rule(String text, String mode) {
            this.text = text;
            this.mode = mode;
        }
    }

    public static final String[] MODES = {"CONTAINS", "WORD", "STARTS", "REGEX", "KEY"};

    public static String modeName(String mode) {
        return switch (mode == null ? "" : mode) {
            case "WORD" -> "Whole word";
            case "STARTS" -> "Starts with";
            case "REGEX" -> "Pattern";
            case "KEY" -> "Key";
            default -> "Contains";
        };
    }

    public static String nextMode(String mode) {
        for (int i = 0; i < MODES.length; i++) if (MODES[i].equals(mode)) return MODES[(i + 1) % MODES.length];
        return MODES[1];
    }

    static final class Saved {
        int version = 1;
        /// The variant sounds have had the big catch sounds put in (once, 1.1.3). Null in older files.
        Boolean bigCatchSounds;
        /// "Fish caught" has had its pling put in (once, 1.1.11). Null in older files.
        Boolean catchPling;
        /// "Fish bite" has had its chime put in (once, 1.1.11). Null in older files.
        Boolean biteChime;
        /// "Fish caught" and "Fish bite" are back to the server's own sounds (once, 1.1.12): the pling and chime 1.1.11
        /// gave them go, a sound you picked stays. Null in older files.
        Boolean serverOwn;
        Map<String, Setting> sounds = new LinkedHashMap<>();
        List<Custom> custom = new ArrayList<>();
    }

    static Supplier<Path> FILE = () -> net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
            .resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("sounds.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Saved saved;

    //region Settings
    /// A sound's settings (made from FOE+'s defaults the first time).
    public static Setting get(String id) {
        load();
        Setting s = saved.sounds.get(id);
        if (s == null && RARE_SPLIT.contains(id) && saved.sounds.get("rare_catch") != null) {
            // these were one sound ("Capsule / Lightning Bottle") before: each starts as you had it
            s = saved.sounds.get("rare_catch").copy();
            saved.sounds.put(id, s);
            save();
        }
        // (not Candy Cane: its line and catch sounds were always two, the jingle and the fanfare)
        if (s == null && id.endsWith("_line") && !id.equals("candycane_line")
                && saved.sounds.get(id.substring(0, id.length() - "_line".length())) != null) {
            // a variant's sound used to play when it was on your line: that sound stays there, as you had it
            s = saved.sounds.get(id.substring(0, id.length() - "_line".length())).copy();
            saved.sounds.put(id, s);
            save();
        }
        if (s == null && id.startsWith("reward_pet_") && saved.sounds.get("reward_pet") != null) {
            // these were one sound ("Contest / event / quest pet") before: each starts as you had it
            s = saved.sounds.get("reward_pet").copy();
            saved.sounds.put(id, s);
            save();
        }
        if (s == null) {
            s = defaults(id);
            saved.sounds.put(id, s);
        }
        return s;
    }

    /// Whether one of FOE+'s sounds is set differently from how it starts.
    public static boolean isChanged(String id) {
        Setting now = get(id), start = defaults(id);
        return now.on != start.on || now.muted != start.muted || !java.util.Objects.equals(blank(now.sound), blank(start.sound))
                || Math.abs(now.volume - start.volume) > 0.004f || Math.abs(now.pitch - start.pitch) > 0.004f
                || !java.util.Objects.equals(now.source, start.source);
    }

    private static String blank(String s) {
        return s == null ? "" : s.trim();
    }

    /// The sound one of FOE+'s sounds starts with ("" for none).
    public static String defaultSound(String id) {
        return blank(defaults(id).sound);
    }

    /// Puts one of FOE+'s sounds back to how it starts (Restore default in Sounds).
    public static void restore(String id) {
        load();
        saved.sounds.put(id, defaults(id));
        save();
    }

    /// Puts every one of FOE+'s own sounds back to how they start (your own sound triggers are left as they are).
    public static void restoreAll() {
        load();
        for (Kind k : KINDS) saved.sounds.put(k.id(), defaults(k.id()));
        save();
    }

    /// What "Capsule / Lightning Bottle" (rare_catch) became: a sound each.
    static final List<String> RARE_SPLIT = List.of("infusion_capsule", "lightning_bottle", "prospecting_amulet");

    /// The catches with a big catch sound, in the order one is picked when a fish is several of them.
    public static final List<String> BIG_CATCH = List.of("fabled", "candycane", "trophy", "mythical", "gigantic", "albino", "melanistic");

    /// A fish was caught: the sound of the first of its big catch kinds whose sound is on (one sound, never a pile).
    public static void playCatch(String rarity, String variant, String size) {
        String r = rarity == null ? "" : rarity.toLowerCase(Locale.ROOT);
        String v = variant == null ? "" : variant.toLowerCase(Locale.ROOT).trim();
        String z = size == null ? "" : size.toLowerCase(Locale.ROOT);
        for (String id : BIG_CATCH) {
            boolean is = switch (id) {
                case "mythical" -> r.equals("mythical") || r.equals("mythic");
                case "gigantic" -> z.equals("gigantic");
                case "candycane" -> v.replaceAll("[^a-z]", "").equals("candycane");
                default -> !v.isEmpty() && v.equals(id);
            };
            if (!is) continue;
            try {
                if (!Configs.mainConfig.enableMod.get()) return;
                Setting s = get(id);
                if (s.on && !s.muted && s.sound != null && !s.sound.isBlank()) {
                    dannypx.foe.handler.logic.LoggerHandler.info("Sound played: " + labelOf(id) + " (" + s.sound.trim() + ")");
                    play(s, false);
                    return;
                }
                // in the log, so "my sound didn't play" can be traced
                dannypx.foe.handler.logic.LoggerHandler.info("Sound not played: " + labelOf(id) + " ("
                        + (!s.on ? "turned off" : s.muted ? "set to None" : "no sound picked") + ")");
            } catch (Throwable ignored) {
                return;
            }
        }
    }

    /// An albino, melanistic, trophy or fabled fish bit your line (its badge at your bobber): its sound, if it's on
    /// and has one. Only for a variant: nothing else plays these.
    public static void playVariant(String variant) {
        if (variant == null || !List.of("albino", "melanistic", "trophy", "fabled", "candycane").contains(variant)) return;
        try {
            if (!Configs.mainConfig.enableMod.get()) return;
            Setting s = get(variant + "_line");
            if (s.on && !s.muted && s.sound != null && !s.sound.isBlank()) {
                dannypx.foe.handler.logic.LoggerHandler.info("Sound played: " + labelOf(variant + "_line") + " (" + s.sound.trim() + ")");
                play(s, false);
            }
        } catch (Throwable ignored) {
            // not now
        }
    }

    public static List<Custom> custom() {
        load();
        return saved.custom;
    }

    public static Custom addCustom() {
        Custom c = new Custom();
        c.on = true;
        c.triggers.add(new Rule());
        custom().add(c);
        save();
        return c;
    }

    public static void removeCustom(Custom c) {
        custom().remove(c);
        save();
    }

    /// FOE+'s sound before you change it: the alerts and the inventory warning as their old settings had them
    /// (note block, played twice); everything else had no sound, so it has none until you pick one.
    static Setting defaults(String id) {
        Setting s = new Setting();
        Kind kind = KINDS.stream().filter(k -> k.id().equals(id)).findFirst().orElse(null);
        s.on = kind != null && kind.onByDefault();
        try {
            switch (kind == null ? Group.CUSTOM : kind.group()) {
                case EVENTS -> {
                    {
                        s.on = Configs.hudConfig.alertSound.get();
                        s.sound = soundId(Configs.hudConfig.alertSoundType.get());
                        s.echoPitch = 1.2f;
                        s.echoVolume = 1f;
                    }
                }
                case WARNINGS -> {
                    if (id.equals("inventory_full")) {
                        s.on = Configs.hudConfig.inventoryWarningSound.get();
                        s.sound = soundId(Configs.hudConfig.inventoryWarningSoundType.get());
                        s.echoPitch = 1f;
                        s.echoVolume = 0.5f;
                    }
                }
                case ENDS -> s.sound = "minecraft:block.beacon.deactivate";
                default -> {
                    // a perfect pet: a fanfare from the start (pick another in Sounds)
                    if (id.equals("perfect_pet")) s.sound = "minecraft:ui.toast.challenge_complete";
                    // the big catch sounds (tacklebox's); a variant on your line starts with its catch's sound
                    switch (id.endsWith("_line") ? id.substring(0, id.length() - "_line".length()) : id) {
                        case "fabled" -> { s.sound = "minecraft:block.conduit.activate"; s.volume = 0.9f; s.pitch = 0.9f; }
                        case "trophy" -> { s.sound = "minecraft:block.note_block.bell"; s.volume = 0.7f; s.pitch = 1.0f;
                            s.echoPitch = 1.26f; s.echoVolume = 1f; s.echo2Pitch = 1.5f; }
                        case "mythical" -> { s.sound = "minecraft:entity.player.levelup"; s.volume = 0.8f; }
                        case "quest_complete" -> { s.sound = "minecraft:block.note_block.bell"; s.volume = 0.7f; s.pitch = 1.2f;
                            s.echoPitch = 1.5f; s.echoVolume = 1f; }
                        case "pet_level_100" -> { s.sound = "minecraft:ui.toast.challenge_complete"; s.volume = 0.8f; }
                        case dannypx.foe.handler.logic.SnappedFish.SOUND_ID -> { s.sound = "foeplus:wah_wah_fail"; s.volume = 0.35f; s.pitch = 0.75f; }
                        case "gigantic" -> { s.sound = "minecraft:block.amethyst_block.chime"; s.pitch = 0.8f; }
                        // Fish caught and Fish bite: no sound of FOE+'s, the server's own plays (until you pick one)
                        // the Christmas event's: an 8-bit Jingle Bells of FOE+'s own
                        // on your line: 8-bit Jingle Bells; caught: no sound until you pick one
                        case "candycane" -> {
                            if (id.endsWith("_line")) { s.sound = "foeplus:candy_cane_jingle"; s.volume = 0.8f; }
                        }
                        case "albino", "melanistic" -> { s.sound = "minecraft:block.note_block.chime"; s.volume = 0.6f;
                            s.pitch = 1.2f; s.echoPitch = 1.25f; s.echoVolume = 1f; }
                        default -> {}
                    }
                }
            }
        } catch (Throwable ignored) {
            // config not loaded (tests): the plain defaults
        }
        return s;
    }

    private static String soundId(dannypx.foe.type.WarningSound sound) {
        return sound.sound.value().location().getPath();
    }

    //region Share codes
    /// A sound of your own file ("foeplus:file/..."): only on your computer.
    public static boolean ownFile(String sound) {
        return sound != null && sound.startsWith("foeplus:file/");
    }

    /// FOE+'s sounds as a share code has them: each one changed from FOE+'s own start. `full` (a backup): every one, your
    /// own sound files too; else a sound set to a file of yours is left out and named in `skipped`.
    public static com.google.gson.JsonObject shareExport(boolean full, java.util.List<String> skipped) {
        load();
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        for (Kind k : KINDS) {
            Setting s = get(k.id());
            if (!full && ownFile(s.sound)) { if (skipped != null) skipped.add(k.id()); continue; }
            com.google.gson.JsonElement now = GSON.toJsonTree(s), start = GSON.toJsonTree(defaults(k.id()));
            if (full || !now.equals(start)) out.add(k.id(), now);
        }
        return out;
    }

    /// Puts in the sounds from a share code: each sound becomes the code's, or FOE+'s own start when it hasn't got it.
    /// The ones in `keep` (the sharer's own files) stay as you have them, and so does any sound the code sets to a file
    /// you haven't got.
    public static void shareImport(com.google.gson.JsonObject in, java.util.Collection<String> keep) {
        load();
        for (Kind k : KINDS) {
            if (keep != null && keep.contains(k.id())) continue;
            Setting next = defaults(k.id());
            if (in != null && in.has(k.id())) {
                try {
                    Setting read = GSON.fromJson(in.get(k.id()), Setting.class);
                    if (read != null) next = read.copy();
                } catch (RuntimeException ignored) {
                    // FOE+'s own start then
                }
            }
            if (next.sound == null) next.sound = "";
            if (ownFile(next.sound) && FileSounds.byId(next.sound) == null) continue;
            next.volume = Math.max(0f, Math.min(2f, next.volume));
            next.pitch = Math.max(0.5f, Math.min(2f, next.pitch));
            saved.sounds.put(k.id(), next);
        }
        save();
    }

    /// A sound's name as the Sounds screen shows it ("Fish bite (BITE!)").
    public static String kindName(String id) {
        for (Kind k : KINDS) if (k.id().equals(id)) return k.label();
        return id;
    }
    //endregion

    public static void save() {
        load();
        try {
            Path f = FILE.get();
            Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, GSON.toJson(saved));
        } catch (Throwable ignored) {
            // kept for this session
        }
    }

    private static void load() {
        if (saved != null) return;
        saved = new Saved();
        saved.catchPling = true;
        saved.biteChime = true;
        saved.serverOwn = true;
        try {
            Path f = FILE.get();
            if (f != null && Files.exists(f)) {
                Saved s = GSON.fromJson(Files.readString(f), Saved.class);
                if (s != null) {
                    if (s.sounds == null) s.sounds = new LinkedHashMap<>();
                    if (s.custom == null) s.custom = new ArrayList<>();
                    for (Custom c : s.custom) upgrade(c);
                    // FOE+'s own sounds' ids from the test builds ("fishonmcextras:custom.mario_coin",
                    // "fishonmcextras:file/x") are "foeplus:mario_coin" and "foeplus:file/x" now
                    boolean renamed = false;
                    for (Setting t : s.sounds.values()) renamed |= rename(t);
                    for (Custom c : s.custom) renamed |= rename(c);
                    saved = s;
                    // sounds that were two of the same (1.1.13): "Thunderstorm" (from the boss bar) is "Thunderstorm
                    // starts", its end is "Thunderstorm ends", and "Fabled Fish caught" is "Fabled Fish event ends"
                    renamed |= moveSetting(s, "thunderstorm", "weather_thunderstorm");
                    renamed |= moveSetting(s, "thunderstorm_end", "weather_thunderstorm_end");
                    renamed |= moveSetting(s, "fabled_caught", "fabled_event_end");
                    if (renamed) save();
                    if (!Boolean.TRUE.equals(s.bigCatchSounds)) {
                        // these had no sound before 1.1.3: they get the big catch sounds once (one you picked stays)
                        for (String id : BIG_CATCH) {
                            Setting old = s.sounds.get(id);
                            if (old != null && (old.sound == null || old.sound.isBlank())) s.sounds.put(id, defaults(id));
                        }
                        s.bigCatchSounds = true;
                        save();
                    }
                    // (1.1.11 gave Fish caught a pling and Fish bite a chime; 1.1.12 takes them back, below)
                    s.catchPling = true;
                    s.biteChime = true;
                    if (!Boolean.TRUE.equals(s.serverOwn)) {
                        // Fish caught and Fish bite back to the server's own sounds: the pling and chime FOE+ put in go
                        // (a sound you picked yourself, or None, stays)
                        Setting c = s.sounds.get(dannypx.foe.handler.logic.CatchSound.ID);
                        if (c != null && !c.muted && "minecraft:block.note_block.pling".equals(c.sound)) { c.sound = ""; c.on = true; }
                        Setting b = s.sounds.get(dannypx.foe.handler.logic.CatchSound.BITE_ID);
                        if (b != null && !b.muted && "minecraft:block.note_block.chime".equals(b.sound)) { b.sound = ""; b.on = true; }
                        s.serverOwn = true;
                        save();
                    }
                }
            }
        } catch (Throwable ignored) {
            // a broken file: FOE+'s defaults
        }
    }

    /// An old sound's setting under its new id (unless the new one is set already, or the old one was never turned on).
    private static boolean moveSetting(Saved s, String from, String to) {
        Setting old = s.sounds.remove(from);
        if (old == null) return false;
        Setting now = s.sounds.get(to);
        if (old.on && (now == null || !now.on)) s.sounds.put(to, old);
        return true;
    }

    private static boolean rename(Setting t) {
        if (t == null || t.sound == null) return false;
        String old = t.sound;
        if (old.startsWith("fishonmcextras:custom.")) t.sound = "foeplus:" + old.substring("fishonmcextras:custom.".length());
        else if (old.startsWith("fishonmcextras:file/")) t.sound = "foeplus:file/" + old.substring("fishonmcextras:file/".length());
        t.sound = renamedSound(t.sound);
        return !old.equals(t.sound);
    }

    /// FOE+'s own sounds that have new names (named for what they sound like): the old ids, and the new.
    static final Map<String, String> RENAMED = Map.ofEntries(
            Map.entry("aah_yeah_yeah", "hype_horn"), Map.entry("let_s_go_gambling", "jackpot_spin"),
            Map.entry("night_squid", "deep_sea_bubbles"), Map.entry("yeti", "yeti_howl"),
            Map.entry("aww_dang_it", "wah_wah_fail"), Map.entry("puffball_victory", "victory_jingle"),
            Map.entry("animal_crossing_exclaim", "surprised_exclaim"),
            Map.entry("crab_rave", "crab_dance"),
            Map.entry("final_fantasy_victory", "victory_fanfare"),
            Map.entry("gaster_vanish", "glitchy_vanish"),
            Map.entry("jawbus", "sea_beast_roar"),
            Map.entry("kirby_death", "puffball_faint"),
            Map.entry("kirby_extra_life", "extra_life_jingle"),
            Map.entry("kirby_sleep", "sleepy_snore"),
            Map.entry("mario_1_up", "one_up_chime"),
            Map.entry("mario_coin", "coin_pickup"),
            Map.entry("mario_goomba_stomp", "stomp"),
            Map.entry("mario_jump", "boing_jump"),
            Map.entry("mario_pause", "pause_blip"),
            Map.entry("mario_power_up", "power_up"),
            Map.entry("megalovania", "battle_riff"),
            Map.entry("pikmin_throw", "tiny_toss"),
            Map.entry("shovel_knight_level_start", "knight_quest_start"),
            Map.entry("shovel_knight_victory", "knight_victory"),
            Map.entry("spider_man_2099", "web_hero_sting"),
            Map.entry("undertale_damage", "ouch_hit"),
            Map.entry("undertale_encounter", "encounter_alert"),
            Map.entry("undertale_rare_find", "rare_find"),
            Map.entry("undertale_save", "save_sparkle"),
            Map.entry("undertale_victory", "battle_won"),
            Map.entry("undertale_you_win", "you_win"),
            Map.entry("vulkan_dies", "fallen_giant"),
            Map.entry("yoshi_mount", "dino_mount"));

    /// Package-private for tests: "foeplus:mario_coin" → "foeplus:coin_pickup"; any other as it is.
    static String renamedSound(String id) {
        if (id == null || !id.startsWith("foeplus:")) return id;
        String now = RENAMED.get(id.substring("foeplus:".length()));
        return now == null ? id : "foeplus:" + now;
    }

    /// For tests.
    static void reset() { saved = new Saved(); }
    //endregion

    //region Playing
    private static SoundInstance last;

    /// Plays one of FOE+'s sounds, if it's on.
    /// When each sound last played: one event plays its sound once, however many times it's told (a line sent again,
    /// two handlers seeing the same thing).
    private static final java.util.Map<String, Long> lastPlayed = new java.util.HashMap<>();
    static final long ONCE_MS = 3_000L;

    /// A sound's name as the Sounds screen shows it ("About to complete daily quest"), for the log.
    static String labelOf(String id) {
        for (Kind k : KINDS) if (k.id().equals(id)) return k.label() + " [" + id + "]";
        return id;
    }

    public static void play(String id) {
        try {
            if (!Configs.mainConfig.enableMod.get()) return;
            Setting s = get(id);
            if (!s.on) return;
            long now = System.currentTimeMillis();
            Long last = lastPlayed.get(id);
            if (last != null && now - last < ONCE_MS) return;
            lastPlayed.put(id, now);
            if (!s.muted && s.sound != null && !s.sound.isBlank() && !id.equals("fish_bite"))
                dannypx.foe.handler.logic.LoggerHandler.info("Sound played: " + labelOf(id) + " (" + s.sound.trim() + ")");
            play(s, false);
        } catch (Throwable ignored) {
            // never let a sound break what called it
        }
    }

    /// Plays a sound's settings (on or not: the ▶ buttons). {@code test}: stops the last test first.
    public static void play(Setting s, boolean test) {
        Minecraft mc = Minecraft.getInstance();
        if (s.muted || s.sound == null || s.sound.isBlank()) return;
        Identifier id = Identifier.tryParse(s.sound.trim());
        if (id == null || s.volume <= 0f) return;
        SoundSource source = sourceOf(s.source);
        if (test && last != null) mc.getSoundManager().stop(last);
        last = instance(id, source, s.volume, s.pitch);
        boolean was = dannypx.foe.handler.logic.CatchSound.own;
        dannypx.foe.handler.logic.CatchSound.own = true;     // FOE+'s own: never taken for the server's catch sound
        try {
            var result = mc.getSoundManager().play(last);
            if (result != net.minecraft.client.sounds.SoundEngine.PlayResult.STARTED)
                dannypx.foe.handler.logic.LoggerHandler.info("Sound " + id + " didn't play (" + result + ", volume " + s.volume + ", "
                        + source + " slider " + Math.round(mc.options.getSoundSourceVolume(source) * 100) + "%)");
            if (s.echoVolume > 0f && s.echoPitch > 0f) {
                mc.getSoundManager().play(instance(id, source, s.volume * s.echoVolume, s.pitch * s.echoPitch));
            }
            if (s.echoVolume > 0f && s.echo2Pitch > 0f) {
                mc.getSoundManager().play(instance(id, source, s.volume * s.echoVolume, s.pitch * s.echo2Pitch));
            }
        } finally {
            dannypx.foe.handler.logic.CatchSound.own = was;
        }
    }

    /// The server's bubble ("minecraft:block.bubble_column.bubble_pop"): it plays for catches, menu clicks and quest
    /// claims, so it's always muted, and FOE+ plays its own copy of it (the same sound under FOE+'s own name) wherever
    /// you've picked it, so yours is never caught up in muting the server's.
    public static final String SERVER_BUBBLE = "minecraft:block.bubble_column.bubble_pop";
    public static final Identifier OWN_BUBBLE = Identifier.fromNamespaceAndPath("fishonmcextras", "bubble_pop");

    private static SoundInstance instance(Identifier id, SoundSource source, float volume, float pitch) {
        if (id.toString().equals(SERVER_BUBBLE)) id = OWN_BUBBLE;
        // one of your own sound files
        FileSounds.Entry file = FileSounds.byId(id.toString());
        if (file != null) return FileSounds.instance(file, source, Math.max(0f, Math.min(1f, volume)), Math.max(0.5f, Math.min(2f, pitch)));
        if (id.toString().startsWith("foeplus:file/"))
            dannypx.foe.handler.logic.LoggerHandler.info("Sound file not found for " + id + " (moved, renamed or deleted from config/fishonmcextras/sounds?)");
        return new SimpleSoundInstance(id, source, Math.max(0f, Math.min(1f, volume)), Math.max(0.5f, Math.min(2f, pitch)),
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
    }

    public static SoundSource sourceOf(String name) {
        try {
            return SoundSource.valueOf(name == null ? "MASTER" : name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return SoundSource.MASTER;
        }
    }
    //endregion

    //region Your own triggers
    /// Called for every chat line from the server: plays the sound of each of your triggers it matches.
    /// The first versions' one trigger becomes the first of its triggers; missing lists are made.
    public static void upgrade(Custom c) {
        if (c.triggers == null) c.triggers = new ArrayList<>();
        if (c.exceptions == null) c.exceptions = new ArrayList<>();
        if (c.from == null) c.from = "ANYONE";
        if (c.triggers.isEmpty() && c.match != null && !c.match.isBlank()) {
            c.triggers.add(new Rule(c.match, c.regex ? "REGEX" : "CONTAINS"));
            c.match = "";
        }
    }

    public static void onChat(net.minecraft.network.chat.Component line) {
        if (line == null) return;
        String plain = line.getString();
        if (plain.isBlank()) return;
        try {
            if (!Configs.mainConfig.enableMod.get()) return;
            long now = System.currentTimeMillis();
            for (Custom c : List.copyOf(custom())) {
                if (!c.on || !matches(c, line, plain)) continue;
                if (c.cooldown > 0 && now - c.lastAt < c.cooldown * 1000L) continue;
                c.lastAt = now;
                play(c, false);
                if (c.title) dannypx.foe.handler.renderer.QuestWarning.flash(line.copy());
                if (c.flash) flashWindow();
                return; // one sound per line
            }
        } catch (Throwable ignored) {
            // a bad pattern: no sound
        }
    }

    private static void flashWindow() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isWindowActive()) return;
        org.lwjgl.glfw.GLFW.glfwRequestWindowAttention(mc.getWindow().handle());
    }

    /// A player's chat line ("! [227] Gorkinzola » awoooo"), not the server's.
    static final Pattern PLAYER_LINE = Pattern.compile("^\\s*(?:\\S\\s+)?\\[\\d+\\]\\s+\\S+.*?»");

    /// Package-private for tests: whether a line sets this trigger off (who it's from, any trigger, no exception).
    static boolean matches(Custom c, net.minecraft.network.chat.Component line, String plain) {
        upgrade(c);
        if (c.triggers.isEmpty()) return false;
        plain = plain.replaceAll("§.", "");
        boolean player = PLAYER_LINE.matcher(plain).find();
        if ("PLAYERS".equals(c.from) && !player) return false;
        if ("SERVER".equals(c.from) && player) return false;
        if (c.skipOwn && player) {
            Minecraft mc = Minecraft.getInstance();
            String me = mc == null || mc.player == null ? null : mc.player.getGameProfile().name();
            if (me != null && Pattern.compile("\\b" + Pattern.quote(me) + "\\s*»").matcher(plain).find()) return false;
        }
        boolean hit = false;
        for (Rule r : c.triggers) if (ruleMatches(r, c.caseSensitive, line, plain)) { hit = true; break; }
        if (!hit) return false;
        for (Rule r : c.exceptions) if (ruleMatches(r, c.caseSensitive, line, plain)) return false;
        return true;
    }

    static boolean ruleMatches(Rule r, boolean caseSensitive, net.minecraft.network.chat.Component line, String plain) {
        if (r == null || r.text == null || r.text.isBlank()) return false;
        if ("KEY".equals(r.mode)) return line != null && hasKey(line, r.text.trim());
        return !spans(r, caseSensitive, plain).isEmpty();
    }

    /// Where a rule matches in the line, as {start, end} pairs (none for a Key rule). Package-private for tests.
    static List<int[]> spans(Rule r, boolean caseSensitive, String plain) {
        List<int[]> out = new ArrayList<>();
        if (r.text == null || r.text.isBlank() || "KEY".equals(r.mode)) return out;
        String regex = switch (r.mode == null ? "" : r.mode) {
            case "REGEX" -> r.text;
            case "WORD" -> "(?<![\\p{L}\\p{N}])" + Pattern.quote(r.text) + "(?![\\p{L}\\p{N}])";
            case "STARTS" -> "^\\s*" + Pattern.quote(r.text);
            default -> Pattern.quote(r.text);
        };
        try {
            var m = Pattern.compile(regex, caseSensitive ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(plain);
            while (m.find()) {
                if (m.end() > m.start()) out.add(new int[]{m.start(), m.end()});
                else if (m.end() >= plain.length()) break;
            }
        } catch (RuntimeException ignored) {
            // a bad pattern matches nothing
        }
        return out;
    }

    /// The message (or a part of it) is the game's translated message with this key.
    private static boolean hasKey(net.minecraft.network.chat.Component c, String key) {
        if (c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t) {
            if (t.getKey().equals(key)) return true;
            for (Object arg : t.getArgs()) if (arg instanceof net.minecraft.network.chat.Component a && hasKey(a, key)) return true;
        }
        for (net.minecraft.network.chat.Component sibling : c.getSiblings()) if (hasKey(sibling, key)) return true;
        return false;
    }

    /// Chat as it's shown: the words your triggers matched in their colour (bold / underlined as picked), for each
    /// trigger with "Colour the words in chat" on that this line sets off.
    public static net.minecraft.network.chat.Component restyle(net.minecraft.network.chat.Component line) {
        try {
            if (line == null || !Configs.mainConfig.enableMod.get()) return line;
            String plain = line.getString();
            net.minecraft.network.chat.Component out = line;
            for (Custom c : List.copyOf(custom())) {
                if (!c.on || !c.colorWords || !matches(c, line, plain)) continue;
                List<int[]> spans = new ArrayList<>();
                for (Rule r : c.triggers) spans.addAll(spans(r, c.caseSensitive, plain));
                if (!spans.isEmpty()) out = paint(out, spans, c);
            }
            return out;
        } catch (Throwable e) {
            return line;
        }
    }

    private static net.minecraft.network.chat.Component paint(net.minecraft.network.chat.Component line, List<int[]> spans, Custom c) {
        net.minecraft.network.chat.MutableComponent out = net.minecraft.network.chat.Component.empty();
        int[] at = {0};
        line.visit((style, text) -> {
            int start = at[0];
            int i = 0;
            while (i < text.length()) {
                boolean in = inSpan(spans, start + i);
                int j = i + 1;
                while (j < text.length() && inSpan(spans, start + j) == in) j++;
                net.minecraft.network.chat.Style st = style;
                if (in) {
                    st = st.withColor(c.wordColor & 0xFFFFFF);
                    if (c.bold) st = st.withBold(true);
                    if (c.underline) st = st.withUnderlined(true);
                }
                out.append(net.minecraft.network.chat.Component.literal(text.substring(i, j)).withStyle(st));
                i = j;
            }
            at[0] = start + text.length();
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return out;
    }

    private static boolean inSpan(List<int[]> spans, int pos) {
        for (int[] s : spans) if (pos >= s[0] && pos < s[1]) return true;
        return false;
    }
    //endregion

    //region Server events (sounds when one starts)
    private static final Map<String, Boolean> was = new LinkedHashMap<>();

    /// Called every tick: a sound for each server event that has just started. Nothing on the first look
    /// after joining (an event that was already on when you came in doesn't count as starting).
    public static void tick() {
        try {
            if (!dannypx.foe.handler.logic.ConnectionHandler.instance().isOnServer()) {
                was.clear();
                return;
            }
            var events = dannypx.foe.handler.logic.EventTimesHandler.instance();
            started("moon_rise", dannypx.foe.handler.logic.MoonTimerHandler.instance().getCurrentMoon() != null);
            started("blooming_oasis", events.oasisActive());
            started("gold_rush", events.goldRushActive());
            started("fish_frenzy", events.frenzyActive());
            var boosters = dannypx.foe.handler.logic.StoreTimerHandler.instance();
            for (String kind : List.of("money", "xp", "luck", "scale")) {
                started("booster:" + kind, boosters.boosterRemainingMs(kind) > 0);
            }
        } catch (Throwable ignored) {
            // not ready yet
        }
    }

    private static void started(String key, boolean now) {
        Boolean before = was.put(key, now);
        if (before == null) return;
        if (!before && now) play(key.startsWith("booster:") ? "booster" : key);
        // and its sound when it ends
        if (before && !now) play(endOf(key));
    }

    /// Package-private for tests: the sound for when this server event ends.
    static String endOf(String key) {
        if (key.startsWith("booster:")) return "booster_end";
        return key.equals("moon_rise") ? "moon_set" : key + "_end";
    }
    //endregion
}
