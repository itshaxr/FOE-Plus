package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.helper.KeyBindHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Lets you hide the wrong-gear / inventory warning box with a key (default -), at the location you're in: it stays
 * hidden there (through restarts) until you press the key there again, and still shows everywhere else.
 */
public class WarningDismissHandler {
    private static WarningDismissHandler INSTANCE = new WarningDismissHandler();

    public static WarningDismissHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new WarningDismissHandler();
        }
        return INSTANCE;
    }

    /// The location you're in, or null (the hub, a crew island, somewhere unknown).
    private static dannypx.foe.helper.FoeLocations.Location here() {
        try {
            return dannypx.foe.helper.FoeLocations.fromName(dannypx.foe.handler.fetch.BossEventHandler.instance().getLocation().getString());
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static java.util.Set<String> hiddenAt() {
        // the old "hidden everywhere" switch is cleared once: it hid the box at every place
        if (Configs.hudConfig.gearWarningDismissed.get()) {
            Configs.hudConfig.gearWarningDismissed.accept(false);
            Configs.hudConfig.save();
        }
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        for (String s : Configs.hudConfig.gearWarningHiddenAt.get().split(",")) if (!s.isBlank()) out.add(s.trim());
        return out;
    }

    /// True while the warning box is hidden here.
    public boolean isDismissed() {
        var loc = here();
        return loc != null && hiddenAt().contains(loc.name());
    }

    /// The dismiss key's name, as shown in the box ("-").
    public static String key() {
        try {
            return KeyBindHelper.getKeyString(Configs.keyBindConfig.dismissWarningKeybind);
        } catch (RuntimeException e) {
            return "-";
        }
    }

    public void toggle() {
        Minecraft mc = Minecraft.getInstance();
        var loc = here();
        if (loc == null) {
            if (mc.player != null) mc.player.displayClientMessage(Component.literal("The warning box is hidden or shown for each location: go to one first.")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        java.util.Set<String> at = hiddenAt();
        boolean hide = !at.contains(loc.name());
        if (hide) at.add(loc.name()); else at.remove(loc.name());
        Configs.hudConfig.gearWarningHiddenAt.accept(String.join(",", at));
        Configs.hudConfig.save();
        if (mc.player == null) return;
        String place = dannypx.foe.helper.FoeLocations.displayName(loc);
        if (hide) {
            mc.player.displayClientMessage(Component.literal("Warning box hidden at " + place + " (press " + key() + " here to show it again).")
                    .withStyle(ChatFormatting.GRAY), true);
        } else {
            mc.player.displayClientMessage(Component.literal("Warning box shown again at " + place + ".").withStyle(ChatFormatting.YELLOW), true);
        }
    }
}
