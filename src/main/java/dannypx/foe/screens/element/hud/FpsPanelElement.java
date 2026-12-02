package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.type.Alignment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

/// Your frames per second, in one line: "143 FPS" (green at 60 and up, yellow from 30, red below, unless that's off).
public class FpsPanelElement extends PanelElement {
    public FpsPanelElement() {
        this(false);
    }

    public FpsPanelElement(boolean isCopy) {
        super(dannypx.foe.helper.HudFine.get(Configs.hudConfig.fpsPanelXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.fpsPanelYPosition),
                Configs.hudConfig.fpsPanelAlignment.get(),
                Component.literal("FPS Panel"),
                isCopy);
    }

    @Override protected boolean enabled() { return Configs.hudConfig.showFpsPanel.get(); }
    @Override protected float configX() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.fpsPanelXPosition); }
    @Override protected float configY() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.fpsPanelYPosition); }
    @Override protected Alignment configAlignment() { return Configs.hudConfig.fpsPanelAlignment.get(); }
    @Override protected float scale() { return Configs.hudConfig.fpsPanelScale.get(); }
    @Override protected int opacityPercent() { return Configs.hudConfig.fpsPanelOpacity.get(); }
    @Override protected boolean alignTextToAnchor() { return false; }

    @Override
    protected Component title() {
        return Component.literal("ꜰᴘѕ").withStyle(ChatFormatting.BOLD);
    }

    @Override
    protected List<Component> lines() {
        return List.of(line(Minecraft.getInstance().getFps()));
    }

    @Override
    protected List<Component> previewLines() {
        return List.of(line(144));
    }

    /// Package-private for tests: "143 FPS", coloured by speed when that's on.
    static Component line(int fps) {
        int colour = !Configs.hudConfig.fpsPanelColour.get() ? 0xFFFFFF : fps >= 60 ? 0x55FF55 : fps >= 30 ? 0xFFFF55 : 0xFF5555;
        return Component.literal(String.valueOf(fps)).withColor(colour)
                .append(Component.literal(" FPS").withStyle(ChatFormatting.GRAY));
    }
}
