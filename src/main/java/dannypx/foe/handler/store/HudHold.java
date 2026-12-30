package dannypx.foe.handler.store;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.helper.HudFine;
import dannypx.foe.screens.element.hud.PanelElement;
import dannypx.foe.type.Alignment;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedChoice;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Which edge a HUD is held by. One at the top of the screen that's held by its bottom has nowhere to grow: every line
 * that comes or goes moves its top, and it looks like the HUD keeps moving. Such a HUD is held by the edge it's next to
 * instead (just where it is): once for each HUD already placed, and when one is dropped there.
 */
public final class HudHold {
    private HudHold() {}

    /// How close to the screen's edge (part of the screen) counts as next to it, and how far the other side must be.
    private static final float NEAR = 0.15f, FAR = 0.25f;
    /// How close another HUD's edge is to be "on" this one's.
    private static final int TOUCH = 7;

    /// The better way to hold a box {x, y, w, h}, or the same. `sideways`: its side too, not only top and bottom. A HUD
    /// held against another HUD (one under the other) stays so. No Minecraft in it, for tests.
    public static Alignment better(int[] r, Alignment a, int sw, int sh, List<int[]> others, boolean sideways) {
        int v = switch (a) { case TOP_LEFT, TOP, TOP_RIGHT -> 0; case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> 1; default -> -1; };
        int h = switch (a) { case TOP_LEFT, BOTTOM_LEFT -> 0; case TOP, BOTTOM -> 1; case TOP_RIGHT, BOTTOM_RIGHT -> 2; default -> -1; };
        if (v < 0 || h < 0) return a;
        int above = r[1], below = sh - r[1] - r[3], left = r[0], right = sw - r[0] - r[2];
        if (v == 1 && above <= sh * NEAR && below > sh * FAR && !against(r, others, true, r[1] + r[3])) v = 0;
        else if (v == 0 && below <= sh * NEAR && above > sh * FAR && !against(r, others, true, r[1])) v = 1;
        if (sideways) {
            if (h == 2 && left <= sw * NEAR && right > sw * FAR && !against(r, others, false, r[0] + r[2])) h = 0;
            else if (h == 0 && right <= sw * NEAR && left > sw * FAR && !against(r, others, false, r[0])) h = 2;
        }
        return v == 0 ? (h == 0 ? Alignment.TOP_LEFT : h == 1 ? Alignment.TOP : Alignment.TOP_RIGHT)
                : (h == 0 ? Alignment.BOTTOM_LEFT : h == 1 ? Alignment.BOTTOM : Alignment.BOTTOM_RIGHT);
    }

    /// Whether another box is right at this one's edge `at` (`down`: its top or bottom, else a side).
    private static boolean against(int[] r, List<int[]> others, boolean down, int at) {
        int p = down ? 1 : 0, o = 1 - p;
        for (int[] b : others) {
            if (b[o] >= r[o] + r[o + 2] || r[o] >= b[o] + b[o + 2]) continue;
            if (Math.abs(b[p] - at) <= TOUCH || Math.abs(b[p] + b[p + 2] - at) <= TOUCH) return true;
        }
        return false;
    }

    //region Once for each HUD placed before this
    private static Set<String> done;
    private static final Map<String, Integer> steady = new HashMap<>();
    private static final Map<String, int[]> seen = new HashMap<>();
    private static int ticks = 0;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("hud_held.txt");
    }

    /// This HUD was placed or set in Move HUDs (or put right here): it's left as it is from now on.
    public static void settled(String id) {
        try {
            if (done == null) done = new TreeSet<>(Files.exists(file()) ? Files.readAllLines(file()) : List.of());
            if (!done.add(id)) return;
            Files.createDirectories(file().getParent());
            Files.write(file(), done);
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    /// Every second, in the game: a HUD that has been on screen a while, the same size, is looked at once.
    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.gui.screen() != null || ++ticks % 20 != 0) return;
        try {
            if (done == null) done = new TreeSet<>(Files.exists(file()) ? Files.readAllLines(file()) : List.of());
            Map<String, int[]> now = PanelElement.drawnNow();
            boolean changed = false;
            for (var e : now.entrySet()) {
                String id = e.getKey();
                if (done.contains(id)) continue;
                int[] r = e.getValue(), was = seen.put(id, r);
                boolean same = was != null && was[0] == r[0] && was[1] == r[1] && was[2] == r[2] && was[3] == r[3];
                if (!same) { steady.remove(id); continue; }
                if (steady.merge(id, 1, Integer::sum) < 5) continue;
                List<int[]> others = new ArrayList<>();
                now.forEach((k, v) -> { if (!k.equals(id)) others.add(v); });
                // (one that's fine now is looked at again: with more lines it may reach the top)
                steady.remove(id);
                if (!look(id, r, others, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight())) continue;
                changed = true;
                settled(id);
            }
            if (changed) Configs.hudConfig.save();
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static boolean look(String id, int[] r, List<int[]> others, int sw, int sh) throws ReflectiveOperationException {
        String base = Character.toLowerCase(id.charAt(0)) + id.substring(1).replaceFirst("Element$", "");
        ValidatedChoice<Alignment> held = (ValidatedChoice<Alignment>) setting(base + "Alignment");
        if (held == null) held = (ValidatedChoice<Alignment>) setting((base = base.replaceFirst("Panel$", "")) + "Alignment");
        if (held == null || !(setting(base + "XPosition") instanceof ValidatedInt x) || !(setting(base + "YPosition") instanceof ValidatedInt y)) return false;
        Alignment a = held.get(), to = better(r, a, sw, sh, others, false);
        // by itself only a HUD at the top that's held by its bottom: anything else may be just how it was meant
        if (to == a || to != Alignment.TOP_LEFT && to != Alignment.TOP && to != Alignment.TOP_RIGHT) return false;
        boolean wasRight = a == Alignment.TOP_RIGHT || a == Alignment.BOTTOM_RIGHT, right = to == Alignment.TOP_RIGHT || to == Alignment.BOTTOM_RIGHT;
        if (wasRight != right) {
            // its lines and pictures stay on the side they're on
            boolean shown = HudLooks.get(id).onRight(wasRight);
            HudLooks.edit(id).side = shown == right ? "" : shown ? "RIGHT" : "LEFT";
            HudLooks.save();
        }
        held.accept(to);
        HudFine.set(x, right ? (sw - r[0] - r[2]) / (float) sw : to == Alignment.TOP || to == Alignment.BOTTOM ? HudFine.get(x) : r[0] / (float) sw);
        boolean bottom = to == Alignment.BOTTOM_LEFT || to == Alignment.BOTTOM || to == Alignment.BOTTOM_RIGHT;
        HudFine.set(y, bottom ? (sh - r[1] - r[3]) / (float) sh : r[1] / (float) sh);
        LoggerHandler.info("HUD " + id + ": held by its " + to + " instead of its " + a + ", so it stays put as it grows");
        return true;
    }

    private static Object setting(String name) throws IllegalAccessException {
        for (Field f : Configs.hudConfig.getClass().getFields()) if (f.getName().equals(name)) return f.get(Configs.hudConfig);
        return null;
    }
    //endregion
}
