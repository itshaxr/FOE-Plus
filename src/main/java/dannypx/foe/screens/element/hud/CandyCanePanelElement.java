package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.SeasonEventHandler;
import dannypx.foe.type.Alignment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Your Candy Canes on their own (the Event panel's Candy Canes line, split out). Shown while "Candy Canes in their own
 * panel" is on and the event has been read.
 */
public class CandyCanePanelElement extends PanelElement {
    @Override public boolean usesBadges() { return true; }

    public CandyCanePanelElement() {
        this(false);
    }

    public CandyCanePanelElement(boolean isCopy) {
        super(dannypx.foe.helper.HudFine.get(Configs.hudConfig.candyCanePanelXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.candyCanePanelYPosition),
                Configs.hudConfig.candyCanePanelAlignment.get(),
                Component.literal("Candy Canes"),
                isCopy);
    }

    @Override protected boolean enabled() { return Configs.hudConfig.seasonEventCandyOwnPanel.get(); }
    @Override protected float configX() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.candyCanePanelXPosition); }
    @Override protected float configY() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.candyCanePanelYPosition); }
    @Override protected Alignment configAlignment() { return Configs.hudConfig.candyCanePanelAlignment.get(); }
    @Override protected float scale() { return Configs.hudConfig.candyCanePanelScale.get(); }
    @Override protected int opacityPercent() { return Configs.hudConfig.candyCanePanelOpacity.get(); }

    @Override
    protected Component title() {
        return Component.literal("ᴄᴀɴᴅʏ ᴄᴀɴᴇs").withStyle(ChatFormatting.BOLD);
    }

    @Override
    protected List<Component> lines() {
        List<Component> lines = new ArrayList<>();
        SeasonEventHandler e = SeasonEventHandler.instance();
        if (!e.active()) return lines;
        lines.addAll(SeasonEventPanelElement.candyLines(e.candyCanes()));
        return lines;
    }

    @Override
    protected List<Component> previewLines() {
        return new ArrayList<>(List.of(SeasonEventPanelElement.candy(12), SeasonEventPanelElement.unique(40, 355)));
    }
}
