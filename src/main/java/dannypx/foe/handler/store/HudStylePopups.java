package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.type.CatchPopupStyle;
import dannypx.foe.type.HudStyle;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * How a catch pops up, kept for each HUD Style: in FOE-R the notification boxes, in FOE+ the words that float up. Each
 * style starts with its own, and keeps what you change in it.
 */
public final class HudStylePopups {
    private HudStylePopups() {}

    /// Whether the notification boxes are on, and how a fish and a pet show.
    private static final class Ways {
        boolean boxes = true;
        CatchPopupStyle fish = CatchPopupStyle.BOX, pet = CatchPopupStyle.BOX;
        /// FOE+'s own inventory warning (null: not kept yet, by an older version), and whether Floating switched it on.
        Boolean warning = null;
        boolean warningByUs = false;

        boolean floats() {
            return fish == CatchPopupStyle.FOE && pet == CatchPopupStyle.FOE;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("hud_style_popups.json");
    }

    /// FOE+'s start: words that float up, and no boxes until they're switched on.
    private static Ways floating() {
        Ways w = new Ways();
        w.boxes = false;
        w.fish = w.pet = CatchPopupStyle.FOE;
        warn(w);
        return w;
    }

    /// Floating has no box to say your inventory is filling up: FOE+'s own warning does, switched on with it.
    private static void warn(Ways w) {
        w.warningByUs |= !Configs.hudConfig.showInventoryWarning.get();
        w.warning = true;
    }

    /// Once for each style, when it's first used in this version: with catches floating, no boxes (they were on to
    /// start with, and FOE-R's contests and the like came through in FOE+) and the inventory warning on.
    private static void settle(Ways w, HudStyle style) {
        // (in FOE+ with no boxes they float whatever they're set to: noBoxes)
        if (w.warning != null || !w.floats() && !(style == HudStyle.FOE_PLUS && !w.boxes)) return;
        w.boxes = false;
        warn(w);
    }

    /// A fish's words float up (else it's a notification box, and the floating ones aren't there to move or edit).
    public static boolean fishFloats() {
        return Configs.hudConfig.fishCatchStyle.get() != CatchPopupStyle.BOX || noBoxes();
    }

    public static boolean petFloats() {
        return Configs.hudConfig.petCatchStyle.get() != CatchPopupStyle.BOX || noBoxes();
    }

    /// A fish shows in a notification box (with Both, its words float up too), and so do shards, quests, contests, your
    /// crew and your inventory.
    public static boolean fishBoxes() {
        return Configs.hudConfig.fishCatchStyle.get() != CatchPopupStyle.FOE && !noBoxes();
    }

    public static boolean petBoxes() {
        return Configs.hudConfig.petCatchStyle.get() != CatchPopupStyle.FOE && !noBoxes();
    }

    /// In FOE+ with Notifications off there's no box to show a catch in: it floats up instead (else nothing would show).
    private static boolean noBoxes() {
        return !Configs.hudConfig.showNotifierElement.get() && !dannypx.foe.screens.element.hud.FoeRBoxes.on();
    }

    /// How catches show in this HUD Style.
    public static CatchPopupStyle now() {
        if (!fishFloats() && !petFloats()) return CatchPopupStyle.BOX;
        return Configs.hudConfig.showNotifierElement.get() && (fishFloats() && fishBoxes() || petFloats() && petBoxes()) ? CatchPopupStyle.BOTH : CatchPopupStyle.FOE;
    }

    /// The next (or the one before): Floating, Box, Both.
    public static void next(int d) {
        CatchPopupStyle[] all = CatchPopupStyle.values();
        set(all[Math.floorMod(now().ordinal() + (d < 0 ? -1 : 1), all.length)]);
    }

    /// Has fish and pets float up, show in a box, or both, in this HUD Style: the other one keeps its own.
    public static void set(CatchPopupStyle to) {
        var hud = Configs.hudConfig;
        Map<String, Ways> all = read();
        Ways w = all.getOrDefault(hud.hudStyle.get().name(), new Ways());
        hud.fishCatchStyle.accept(to);
        hud.petCatchStyle.accept(to);
        if (to != CatchPopupStyle.BOX) {
            if (!hud.showCatchPopup.get() && !hud.showPetPopup.get()) {
                hud.showCatchPopup.accept(true);
                hud.showPetPopup.accept(true);
            }
        }
        if (to == CatchPopupStyle.FOE) {
            // no boxes at all, as FOE+ starts: only what comes through there comes through in FOE-R too
            hud.showNotifierElement.accept(false);
            warn(w);
            hud.showInventoryWarning.accept(true);
        } else {
            hud.showNotifierElement.accept(true);
            // (its box says it again)
            if (w.warningByUs) hud.showInventoryWarning.accept(false);
            w.warningByUs = false;
        }
        hud.save();
        all.put(hud.hudStyle.get().name(), current(w));
        write(all);
    }

    /// The game started in this style. (One who was in FOE-R before each style had its own gets the boxes now, once.)
    static void start(HudStyle now) {
        Map<String, Ways> all = read();
        // (two test builds kept FOE-R's boxes for FOE+ as well: FOE+ starts over)
        Path tested = file().resolveSibling("hud_popups.json");
        if (Files.exists(tested)) {
            try {
                Files.delete(tested);
            } catch (Exception e) {
                LoggerHandler.error(e);
            }
            if (now == HudStyle.FOE_PLUS && !all.containsKey(now.name())) put(floating());
        }
        Ways kept = all.get(now.name());
        if (kept != null) {
            // (as it's set now: it may have been changed since it was kept)
            Ways w = current(kept);
            if (kept.warning != null) return;
            w.warning = null;
            settle(w, now);
            put(w);
            all.put(now.name(), current(w));
            write(all);
            return;
        }
        if (now == HudStyle.FOE_R) {
            // (what's set now was set for FOE-R: never FOE+'s)
            all.putIfAbsent(HudStyle.FOE_PLUS.name(), floating());
            put(new Ways());
        }
        Ways w = current(null);
        w.warning = null;
        settle(w, now);
        put(w);
        all.put(now.name(), current(w));
        write(all);
    }

    /// A share code put this style in: as it came, but a first time in FOE-R gets its boxes.
    static void adopted(HudStyle now) {
        if (now != HudStyle.FOE_R) return;
        Map<String, Ways> all = read();
        if (all.containsKey(now.name())) return;
        put(new Ways());
        all.put(now.name(), current(null));
        write(all);
    }

    static void changed(HudStyle from, HudStyle now) {
        Map<String, Ways> all = read();
        all.put(from.name(), current(all.get(from.name())));
        Ways w = all.get(now.name());
        if (w == null) w = now == HudStyle.FOE_R ? new Ways() : floating();
        settle(w, now);
        put(w);
        all.put(now.name(), current(w));
        write(all);
    }

    /// As it's set now (`kept`: what was kept for this style before, or null).
    private static Ways current(Ways kept) {
        Ways w = new Ways();
        w.boxes = Configs.hudConfig.showNotifierElement.get();
        w.fish = Configs.hudConfig.fishCatchStyle.get();
        w.pet = Configs.hudConfig.petCatchStyle.get();
        w.warning = Configs.hudConfig.showInventoryWarning.get();
        // (switched off since: it's yours again)
        w.warningByUs = kept != null && kept.warningByUs && w.warning;
        return w;
    }

    private static void put(Ways w) {
        Configs.hudConfig.showNotifierElement.accept(w.boxes);
        Configs.hudConfig.fishCatchStyle.accept(w.fish == null ? CatchPopupStyle.FOE : w.fish);
        Configs.hudConfig.petCatchStyle.accept(w.pet == null ? CatchPopupStyle.FOE : w.pet);
        if (w.warning != null) Configs.hudConfig.showInventoryWarning.accept(w.warning);
        Configs.hudConfig.save();
    }

    private static Map<String, Ways> read() {
        try {
            if (Files.exists(file())) {
                Map<String, Ways> m = GSON.fromJson(Files.readString(file()), new TypeToken<LinkedHashMap<String, Ways>>() {}.getType());
                if (m != null) {
                    m.values().removeIf(java.util.Objects::isNull);
                    return m;
                }
            }
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
        return new LinkedHashMap<>();
    }

    private static void write(Map<String, Ways> all) {
        try {
            Files.createDirectories(file().getParent());
            dannypx.foe.helper.WholeFile.write(file(), GSON.toJson(all));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }
}
