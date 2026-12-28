package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.type.Alignment;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedChoice;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Where your HUDs are, kept for each HUD Style: switching from FOE+ to FOE-R keeps a copy of where every HUD was
 * (its corner and place), and switching back puts them all back there; the same the other way. The first time you
 * switch to a style there's no copy for it yet: FOE-R then moves the panels in the top corners down below its boxes.
 */
public final class HudStyleLayouts {
    private HudStyleLayouts() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static dannypx.foe.type.HudStyle last = null;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("hud_layouts.json");
    }

    /// The exact places, in a style's copy.
    private static final String EXACT = "exact";

    /// Package-private for tests: whether a HUD setting is part of where a HUD is (its corner and place).
    static boolean isPlace(String field) {
        return field.endsWith("XPosition") || field.endsWith("YPosition") || field.endsWith("Alignment");
    }

    /// Every tick: notices the HUD Style changing (in the O menu, the settings, anywhere) and swaps the layouts.
    /// A setup was put in from a share code: its HUD Style is taken as it is, with the places that came with it (no
    /// swapping in the places last kept for that style).
    public static void adopt() {
        last = Configs.hudConfig.hudStyle.get();
        HudStylePopups.adopted(last);
    }

    public static void tick() {
        dannypx.foe.type.HudStyle now = Configs.hudConfig.hudStyle.get();
        if (last == null) { last = now; HudStylePopups.start(now); return; }
        if (now == last) return;
        dannypx.foe.type.HudStyle from = last;
        last = now;
        HudStylePopups.changed(from, now);
        try {
            JsonObject all = read();
            all.add(from.name(), snapshot());
            JsonObject saved = all.has(now.name()) && all.get(now.name()).isJsonObject() ? all.getAsJsonObject(now.name()) : null;
            if (saved != null) restore(saved);
            else if (now == dannypx.foe.type.HudStyle.FOE_R) dannypx.foe.screens.element.hud.FoeRBoxes.makeRoom();
            Files.createDirectories(file().getParent());
            dannypx.foe.helper.WholeFile.write(file(), GSON.toJson(all));
            Configs.hudConfig.save();
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    private static JsonObject read() {
        try {
            if (Files.exists(file())) {
                JsonObject o = GSON.fromJson(Files.readString(file()), JsonObject.class);
                if (o != null) return o;
            }
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
        return new JsonObject();
    }

    /// Where every HUD is now.
    static JsonObject snapshot() throws IllegalAccessException {
        JsonObject out = new JsonObject();
        for (Field f : Configs.hudConfig.getClass().getFields()) {
            if (!isPlace(f.getName())) continue;
            Object v = f.get(Configs.hudConfig);
            if (v instanceof ValidatedInt i) out.add(f.getName(), new JsonPrimitive(i.get()));
            else if (v instanceof ValidatedChoice<?> c && c.get() instanceof Alignment a) out.add(f.getName(), new JsonPrimitive(a.name()));
        }
        // to the pixel too (whole percents alone put them back a few pixels off)
        out.add(EXACT, dannypx.foe.helper.HudFine.shareExport());
        return out;
    }

    /// Puts every HUD back where a copy has it (a setting the copy doesn't have stays as it is).
    @SuppressWarnings("unchecked")
    static void restore(JsonObject saved) throws IllegalAccessException {
        for (Field f : Configs.hudConfig.getClass().getFields()) {
            if (!isPlace(f.getName()) || !saved.has(f.getName())) continue;
            Object v = f.get(Configs.hudConfig);
            try {
                if (v instanceof ValidatedInt i) i.accept(saved.get(f.getName()).getAsInt());
                else if (v instanceof ValidatedChoice<?> c && c.get() instanceof Alignment) {
                    Alignment a = Alignment.valueOf(saved.get(f.getName()).getAsString());
                    ((ValidatedChoice<Alignment>) c).accept(a);
                }
            } catch (RuntimeException e) {
                // a value this version can't take: that HUD stays where it is
            }
        }
        if (saved.has(EXACT)) dannypx.foe.helper.HudFine.shareImport(saved.get(EXACT));
    }

    /// For a share code: the places kept for the HUD Styles you're not using now, each only where it differs from
    /// where your HUDs are now (`full`, a backup: all of them).
    static JsonObject shareExport(boolean full) {
        JsonObject out = new JsonObject();
        try {
            JsonObject now = snapshot(), all = read();
            String current = Configs.hudConfig.hudStyle.get().name();
            for (var e : all.entrySet()) {
                if (e.getKey().equals(current) || !e.getValue().isJsonObject()) continue;
                JsonObject diff = new JsonObject();
                for (var f : e.getValue().getAsJsonObject().entrySet())
                    if (!f.getKey().equals(EXACT) && (full || !f.getValue().equals(now.get(f.getKey())))) diff.add(f.getKey(), f.getValue());
                out.add(e.getKey(), diff);
            }
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
        return out;
    }

    /// From a share code (after its places are put in): the places for the other HUD Styles, so switching style puts
    /// the HUDs where they had them. A style the code has none for gets none (FOE-R then makes room, as at the start).
    static void shareImport(JsonObject styles) {
        try {
            JsonObject now = snapshot(), all = new JsonObject();
            String current = Configs.hudConfig.hudStyle.get().name();
            if (styles != null) for (var e : styles.entrySet()) {
                if (e.getKey().equals(current) || !e.getValue().isJsonObject()) continue;
                JsonObject one = now.deepCopy();
                for (var f : e.getValue().getAsJsonObject().entrySet()) if (one.has(f.getKey())) one.add(f.getKey(), f.getValue());
                all.add(e.getKey(), one);
            }
            Files.createDirectories(file().getParent());
            dannypx.foe.helper.WholeFile.write(file(), GSON.toJson(all));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    /// The places kept for `style` (as you last had them in it), or null when there are none.
    static JsonObject copyOf(dannypx.foe.type.HudStyle style) {
        JsonObject all = read();
        return all.has(style.name()) && all.get(style.name()).isJsonObject() ? all.getAsJsonObject(style.name()) : null;
    }

    /// Puts `places` in as the copy for `style` (the style you're not using now), so switching to it puts them there.
    static void putCopy(dannypx.foe.type.HudStyle style, JsonObject places) {
        try {
            JsonObject all = read();
            JsonObject one = all.has(style.name()) && all.get(style.name()).isJsonObject() ? all.getAsJsonObject(style.name()) : snapshot();
            for (var e : places.entrySet()) one.add(e.getKey(), e.getValue());
            all.add(style.name(), one);
            Files.createDirectories(file().getParent());
            dannypx.foe.helper.WholeFile.write(file(), GSON.toJson(all));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }
}
