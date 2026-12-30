package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import dannypx.foe.FishOnMCExtras;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * HUD presets: your whole HUD layout (where each HUD is, which are on, their sizes, which are combined) saved under a
 * name, to switch between with one click (O → HUDs → HUD Presets) or the "Next HUD preset" key (not set until you pick one).
 * Kept in config/fishonmcextras/hud_presets.json, apart from the settings, so resetting them leaves your presets.
 */
public final class HudPresets {
    private HudPresets() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Map<String, JsonObject> presets;
    /// The preset last put in (for the key: the next one after it).
    private static String current;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("hud_presets.json");
    }

    private static synchronized Map<String, JsonObject> all() {
        if (presets == null) {
            presets = new LinkedHashMap<>();
            try {
                if (Files.exists(file())) {
                    JsonObject root = GSON.fromJson(Files.readString(file()), JsonObject.class);
                    if (root != null) {
                        if (root.has("current")) current = root.get("current").getAsString();
                        Map<String, JsonObject> read = root.has("presets")
                                ? GSON.fromJson(root.get("presets"), new TypeToken<LinkedHashMap<String, JsonObject>>() {}.getType()) : null;
                        if (read != null) presets.putAll(read);
                    }
                }
            } catch (Exception e) {
                dannypx.foe.handler.logic.LoggerHandler.info("HUD presets: couldn't read hud_presets.json (" + e.getMessage() + ")");
            }
        }
        return presets;
    }

    private static synchronized void save() {
        try {
            JsonObject root = new JsonObject();
            if (current != null) root.addProperty("current", current);
            root.add("presets", GSON.toJsonTree(all()));
            Files.createDirectories(file().getParent());
            dannypx.foe.helper.WholeFile.write(file(), GSON.toJson(root));
        } catch (Exception e) {
            dannypx.foe.handler.logic.LoggerHandler.error(e);
        }
    }

    public static synchronized List<String> names() {
        return new ArrayList<>(all().keySet());
    }

    public static synchronized String current() {
        return current != null && all().containsKey(current) ? current : null;
    }

    /// Saves your layout as it is now under this name (replacing one with the same name).
    public static synchronized void saveAs(String name) {
        name = name == null ? "" : name.trim();
        if (name.isEmpty()) return;
        all().put(name, SetupShare.layoutSnapshot());
        current = name;
        save();
    }

    /// Puts a preset in.
    public static synchronized boolean load(String name) {
        JsonObject p = all().get(name);
        if (p == null) return false;
        // (whether catches show in boxes goes with the HUD Style, not with a preset)
        p = p.deepCopy();
        if (p.has("cfg") && p.get("cfg").isJsonObject()) p.getAsJsonObject("cfg").remove("hud.showNotifierElement");
        SetupShare.putLayout(p);
        current = name;
        save();
        return true;
    }

    public static synchronized void rename(String from, String to) {
        to = to == null ? "" : to.trim();
        if (to.isEmpty() || !all().containsKey(from) || all().containsKey(to)) return;
        Map<String, JsonObject> next = new LinkedHashMap<>();
        for (var e : all().entrySet()) next.put(e.getKey().equals(from) ? to : e.getKey(), e.getValue());
        presets = next;
        if (from.equals(current)) current = to;
        save();
    }

    public static synchronized void delete(String name) {
        if (all().remove(name) == null) return;
        if (name.equals(current)) current = null;
        save();
    }

    /// The key: the next preset after the last one put in (round to the first), and a line saying which.
    public static synchronized void next() {
        List<String> n = names();
        if (n.isEmpty()) {
            dannypx.foe.helper.FoeChat.info("No HUD presets yet: save one in O → HUDs → HUD Presets", dannypx.foe.helper.FoeChat.YELLOW);
            return;
        }
        int i = current == null ? -1 : n.indexOf(current);
        String to = n.get((i + 1) % n.size());
        if (load(to)) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            mc.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal("HUD: ").withStyle(net.minecraft.ChatFormatting.GRAY)
                    .append(net.minecraft.network.chat.Component.literal(to).withStyle(net.minecraft.ChatFormatting.GOLD)), false);
        }
    }
}
