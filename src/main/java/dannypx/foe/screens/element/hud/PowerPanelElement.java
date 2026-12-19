package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.PowerHandler;
import dannypx.foe.type.Alignment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Your Power as the server shows it on your profile in /menu, the last gain next to it for a minute, what you've
 * gained since you joined. Off by default.
 */
public class PowerPanelElement extends PanelElement {
    /// The profile's Power gold.
    public static final int POWER_COLOR = 0xFFAA00;

    public PowerPanelElement() {
        this(false);
    }

    public PowerPanelElement(boolean isCopy) {
        super(dannypx.foe.helper.HudFine.get(Configs.hudConfig.powerPanelXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.powerPanelYPosition),
                Configs.hudConfig.powerPanelAlignment.get(),
                Component.literal("Power Panel"),
                isCopy);
    }

    @Override protected boolean enabled() { return Configs.hudConfig.showPowerPanel.get(); }
    @Override protected float configX() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.powerPanelXPosition); }
    @Override protected float configY() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.powerPanelYPosition); }
    @Override protected Alignment configAlignment() { return Configs.hudConfig.powerPanelAlignment.get(); }
    @Override protected float scale() { return Configs.hudConfig.powerPanelScale.get(); }
    @Override protected int opacityPercent() { return Configs.hudConfig.powerPanelOpacity.get(); }

    @Override
    protected boolean alignTextToAnchor() {
        return false;
    }

    @Override
    protected Component title() {
        return Component.literal("ᴘᴏᴡᴇʀ").withStyle(ChatFormatting.BOLD);
    }

    @Override
    protected List<Component> lines() {
        List<Component> lines = new ArrayList<>();
        if (Minecraft.getInstance().player == null) return lines;
        PowerHandler p = PowerHandler.instance();
        if (!p.hasData()) {
            lines.add(powerLine("?", 0));
            lines.add(join(label("ᴏᴘᴇɴ "), Component.literal("/menu").withStyle(ChatFormatting.AQUA), label(" ᴛᴏ ʟᴏᴀᴅ")));
            return lines;
        }
        lines.add(powerLine(p.shown(), p.recentGain()));
        double session = p.sessionGain();
        lines.add(join(label("ᴛʜɪѕ ѕᴇѕѕɪᴏɴ "), Component.literal((session > 0 ? "+" : "") + PowerHandler.format(session))
                .withStyle(session > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY)));
        lines.add(join(label("ᴜᴘᴅᴀᴛᴇᴅ "), Component.literal(age(System.currentTimeMillis() - p.readAt())).withStyle(ChatFormatting.GREEN), label(" ᴀɢᴏ")));
        return lines;
    }

    /// "⚡ Power 316.48K  +1.2K"
    private static Component powerLine(String value, double gain) {
        Component line = join(Component.literal("⚡ ").withColor(POWER_COLOR), Component.literal("ᴘᴏᴡᴇʀ ").withColor(POWER_COLOR),
                Component.literal(value == null ? "-" : value).withStyle(ChatFormatting.WHITE));
        if (gain > 0) line = join(line, Component.literal("  +" + PowerHandler.format(gain)).withStyle(ChatFormatting.GREEN));
        return line;
    }

    private static String age(long ms) {
        long s = ms / 1000L;
        if (s < 60) return s + "s";
        if (s < 3600) return (s / 60) + "m";
        return (s / 3600) + "h " + (s / 60) % 60 + "m";
    }

    @Override
    protected List<Component> previewLines() {
        return List.of(powerLine("316.48K", 1240),
                join(label("ᴛʜɪѕ ѕᴇѕѕɪᴏɴ "), Component.literal("+4.31K").withStyle(ChatFormatting.GREEN)),
                join(label("ᴜᴘᴅᴀᴛᴇᴅ "), Component.literal("2m").withStyle(ChatFormatting.GREEN), label(" ᴀɢᴏ")));
    }
}
