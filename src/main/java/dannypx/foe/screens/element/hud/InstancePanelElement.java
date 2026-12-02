package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.type.Alignment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// The instance you're on ("Instance 5"), from the server's tab list footer. Empty (hidden) when that isn't shown.
public class InstancePanelElement extends PanelElement {
    private static final Pattern NUMBER = Pattern.compile("(\\d+)");

    public InstancePanelElement() {
        this(false);
    }

    public InstancePanelElement(boolean isCopy) {
        super(dannypx.foe.helper.HudFine.get(Configs.hudConfig.instancePanelXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.instancePanelYPosition),
                Configs.hudConfig.instancePanelAlignment.get(),
                Component.literal("Instance Panel"),
                isCopy);
    }

    @Override protected boolean enabled() { return Configs.hudConfig.showInstancePanel.get(); }
    @Override protected float configX() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.instancePanelXPosition); }
    @Override protected float configY() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.instancePanelYPosition); }
    @Override protected Alignment configAlignment() { return Configs.hudConfig.instancePanelAlignment.get(); }
    @Override protected float scale() { return Configs.hudConfig.instancePanelScale.get(); }
    @Override protected int opacityPercent() { return Configs.hudConfig.instancePanelOpacity.get(); }
    @Override protected boolean alignTextToAnchor() { return false; }

    @Override
    protected Component title() {
        return Component.literal("ɪɴѕᴛᴀɴᴄᴇ").withStyle(ChatFormatting.BOLD);
    }

    @Override
    protected List<Component> lines() {
        var tab = dannypx.foe.handler.fetch.TabOverlayHandler.instance();
        if (!tab.isInInstance()) return List.of();
        String name = name(tab.getInstance());
        return name.isEmpty() ? List.of() : List.of(line(name));
    }

    @Override
    protected List<Component> previewLines() {
        return List.of(line("Instance 5"));
    }

    /// Package-private for tests: "instance5" / "5" → "Instance 5"; anything without a number as it is.
    static String name(String raw) {
        String t = raw == null ? "" : raw.trim();
        Matcher m = NUMBER.matcher(t);
        return m.find() ? "Instance " + Integer.parseInt(m.group(1)) : t;
    }

    private static Component line(String name) {
        return Component.literal(name).withColor(0x55FFFF);
    }
}
