package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.RareCatchHandler;
import dannypx.foe.handler.logic.SessionStatsHandler;
import dannypx.foe.handler.store.ConstantDataHandler;
import dannypx.foe.type.Alignment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

import static dannypx.foe.screens.element.hud.StatsPanelElement.*;

/// The All-Time Stats panel for this session only: fish caught (and the share that were fish),
/// fish/hour and fish time this session, quests, pets, shards, capsules and bottles, then each
/// rarity, gigantic and each variant with their share and the fish since the last one this
/// session. Counted from the catches themselves and kept until you close the game.
public class SessionStatsPanelElement extends PanelElement {
    @Override public boolean usesBadges() { return true; }

    public SessionStatsPanelElement() {
        this(false);
    }

    public SessionStatsPanelElement(boolean isCopy) {
        super(dannypx.foe.helper.HudFine.get(Configs.hudConfig.sessionStatsPanelXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.sessionStatsPanelYPosition),
                Configs.hudConfig.sessionStatsPanelAlignment.get(),
                Component.literal("Session Stats Panel"),
                isCopy);
    }

    @Override protected boolean enabled() { return Configs.hudConfig.showSessionStatsPanel.get(); }
    @Override protected float configX() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.sessionStatsPanelXPosition); }
    @Override protected float configY() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.sessionStatsPanelYPosition); }
    @Override protected Alignment configAlignment() { return Configs.hudConfig.sessionStatsPanelAlignment.get(); }
    @Override protected float scale() { return Configs.hudConfig.sessionStatsPanelScale.get(); }
    @Override protected int opacityPercent() { return Configs.hudConfig.sessionStatsPanelOpacity.get(); }

    @Override
    protected Component title() {
        return Component.literal("ѕᴇѕѕɪᴏɴ ѕᴛᴀᴛѕ").withStyle(ChatFormatting.BOLD);
    }

    @Override
    protected List<Component> lines() {
        SessionStatsHandler s = SessionStatsHandler.instance();
        List<Component> lines = new ArrayList<>();
        int fish = s.fish();
        int capsules = s.rare(RareCatchHandler.INFUSION_CAPSULE);
        int bottles = s.rare(RareCatchHandler.LIGHTNING_BOTTLE);

        lines.add(join(total("Caught", CAUGHT_COLOR, ROD), white(fish + " "),
                Configs.hudConfig.statsPanelShowCatchRate.get() ? Component.literal(fishShare(fish, s.pets() + capsules + bottles)).withStyle(ChatFormatting.GREEN) : Component.empty()));
        lines.add(join(plain("Fish/Hour "), white(String.format("%.1f", s.fishPerHour()))));
        lines.add(join(plain("Fish Time "), white(formatTime(s.fishTimeMs()))));
        lines.add(join(plain("Total Quests "), white(String.valueOf(s.quests()))));
        lines.add(Component.empty());

        lines.add(totalLine("Pets", PET_COLOR, PAW, s.petsShown(), s.since("pet")));
        lines.add(totalLine("Shards", SHARD_COLOR, SHARD, s.shardsShown(), s.since("shard")));
        if (Configs.hudConfig.statsPanelShowCapsules.get()) {
            lines.add(totalLine("Infusion", CAPSULE_COLOR, CAPSULE, capsules, s.since("rare:" + RareCatchHandler.INFUSION_CAPSULE)));
        }
        if (Configs.hudConfig.statsPanelShowBottles.get()) {
            lines.add(totalLine("Bottle", BOTTLE_COLOR, BOLT, bottles, s.since("rare:" + RareCatchHandler.LIGHTNING_BOTTLE)));
        }
        lines.add(Component.empty());

        boolean rarityDry = Configs.hudConfig.statsPanelShowRarityDry.get();
        for (String rarity : RARITIES) {
            int amount = s.rarity(rarity);
            if (!rarityDry) {
                lines.add(join(ConstantDataHandler.instance().getConstantFishComponent(rarity),
                        white(" " + amount + " "), share(amount, fish, false)));
                continue;
            }
            lines.add(join(ConstantDataHandler.instance().getConstantFishComponent(rarity),
                    white(" " + amount + " "), share(amount, fish, true),
                    Component.literal("(" + s.since("rarity:" + rarity) + ")").withStyle(ChatFormatting.GRAY)));
        }
        if (Configs.hudConfig.statsPanelShowGigantic.get()) {
            int amount = s.size("gigantic");
            lines.add(join(GIGANTIC_BADGE, white(" " + amount + " "), share(amount, fish, Configs.hudConfig.statsPanelShowVariantDry.get()),
                    Configs.hudConfig.statsPanelShowVariantDry.get() ? Component.literal("(" + s.since("size:gigantic") + ")").withStyle(ChatFormatting.GRAY) : Component.empty()));
        }
        lines.add(Component.empty());

        for (String variant : VARIANTS) {
            int amount = s.variant(variant);
            if (variant.equals("candycane") && amount == 0 && !StatsPanelElement.christmas()) continue;
            lines.add(join(StatsPanelElement.badge(variant),
                    white(" " + amount + " "), share(amount, fish, Configs.hudConfig.statsPanelShowVariantDry.get()),
                    Configs.hudConfig.statsPanelShowVariantDry.get() ? Component.literal("(" + s.since("variant:" + variant) + ")").withStyle(ChatFormatting.GRAY) : Component.empty()));
        }
        return lines;
    }

    @Override
    protected List<Component> previewLines() {
        return lines();
    }
}
