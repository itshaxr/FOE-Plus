package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.helper.WholeFile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Players whose hat and rod you see where the server puts them, whatever place and size they gave them in FOE+
 * (/foe cosmetics off NAME). Only on your screen. Kept in config/fishonmcextras/cosmetics_off.json as uuid → name.
 */
public final class CosmeticsOff {
    private CosmeticsOff() {}

    public static Supplier<Path> FILE = () -> FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("cosmetics_off.json");
    private static volatile Map<UUID, String> off = null;

    public static boolean has(UUID uuid) {
        return uuid != null && !all().isEmpty() && all().containsKey(uuid);
    }

    /// Who, by name (a copy is made for every change, as it's read while drawing).
    public static Map<UUID, String> all() {
        Map<UUID, String> now = off;
        if (now == null) off = now = read();
        return now;
    }

    private static Map<UUID, String> read() {
        Map<UUID, String> out = new LinkedHashMap<>();
        try {
            Path file = FILE.get();
            if (Files.exists(file)) {
                Map<String, String> read = new Gson().fromJson(Files.readString(file), new TypeToken<LinkedHashMap<String, String>>() {}.getType());
                if (read != null) read.forEach((k, v) -> {
                    try {
                        out.put(UUID.fromString(k), v == null ? "?" : v);
                    } catch (IllegalArgumentException notOne) {
                        // (not a player's: left out)
                    }
                });
            }
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
        return out;
    }

    private static void set(Map<UUID, String> to) {
        off = to;
        try {
            Path file = FILE.get();
            Files.createDirectories(file.getParent());
            Map<String, String> out = new LinkedHashMap<>();
            to.forEach((k, v) -> out.put(k.toString(), v));
            WholeFile.write(file, new GsonBuilder().setPrettyPrinting().create().toJson(out));
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    /// Read again from the file the next time. For tests.
    public static void forget() {
        off = null;
    }

    /// /foe cosmetics off NAME: someone who's online.
    public static int off(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return 0;
        for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) {
            if (!p.getProfile().name().equalsIgnoreCase(name)) continue;
            UUID id = p.getProfile().id();
            if (mc.player != null && id.equals(mc.player.getUUID())) {
                say(FoeChat.text("That's you: your own are in O → My look."));
                return 0;
            }
            return off(id, p.getProfile().name());
        }
        say(FoeChat.highlight(name), FoeChat.text(" isn't online here."));
        return 0;
    }

    public static int off(UUID id, String name) {
        Map<UUID, String> to = new LinkedHashMap<>(all());
        to.put(id, name);
        set(to);
        say(FoeChat.highlight(name), FoeChat.text("'s hat and rod now show their normal way. Only you see this."));
        return 1;
    }

    /// /foe cosmetics on NAME.
    public static int on(String name) {
        for (Map.Entry<UUID, String> e : all().entrySet()) {
            if (!e.getValue().equalsIgnoreCase(name)) continue;
            Map<UUID, String> to = new LinkedHashMap<>(all());
            to.remove(e.getKey());
            set(to);
            say(FoeChat.highlight(e.getValue()), FoeChat.text("'s hat and rod show the way they set them again."));
            return 1;
        }
        say(FoeChat.highlight(name), FoeChat.text(" isn't on the list."));
        return 0;
    }

    /// /foe cosmetics: who's on it.
    public static int list() {
        if (all().isEmpty()) {
            say(FoeChat.text("Everyone's hat and rod show the way they set them. "), FoeChat.highlight("/foe cosmetics off <name>"), FoeChat.text(" for the normal way."));
            return 1;
        }
        say(FoeChat.text("Hat and rod shown the normal way: "), FoeChat.highlight(String.join(", ", all().values())));
        return 1;
    }

    private static void say(Component... parts) {
        MutableComponent line = FoeChat.line("COSMETICS", FoeChat.AQUA);
        for (Component c : parts) line.append(c);
        FoeChat.send(line);
    }
}
