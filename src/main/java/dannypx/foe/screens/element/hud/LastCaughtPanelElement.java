package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.item.FishTagObject;
import dannypx.foe.item.LoreReader;
import dannypx.foe.type.Alignment;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The last fish you caught, each part only when it's switched on:
 * <pre>
 * [LEGENDARY] [ALBINO] Blue Marlin
 * ꜱɪᴢᴇ Gigantic · 512.4lb · 140.2in
 * ɢʀᴏᴜᴘ Billfishes
 * ɴᴀᴛᴜʀᴇ Hardy
 * </pre>
 * Hidden until you've caught one this session.
 */
public class LastCaughtPanelElement extends PanelElement {
    @Override public boolean usesBadges() { return true; }

    public LastCaughtPanelElement() {
        this(false);
    }

    public LastCaughtPanelElement(boolean isCopy) {
        super(dannypx.foe.helper.HudFine.get(Configs.hudConfig.lastCaughtPanelXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.lastCaughtPanelYPosition),
                Configs.hudConfig.lastCaughtPanelAlignment.get(),
                Component.literal("Last Caught Panel"),
                isCopy);
    }

    @Override protected boolean enabled() { return Configs.hudConfig.showLastCaughtPanel.get(); }
    @Override protected float configX() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.lastCaughtPanelXPosition); }
    @Override protected float configY() { return dannypx.foe.helper.HudFine.get(Configs.hudConfig.lastCaughtPanelYPosition); }
    @Override protected Alignment configAlignment() { return Configs.hudConfig.lastCaughtPanelAlignment.get(); }
    @Override protected float scale() { return Configs.hudConfig.lastCaughtPanelScale.get(); }
    @Override protected int opacityPercent() { return Configs.hudConfig.lastCaughtPanelOpacity.get(); }
    @Override protected boolean alignTextToAnchor() { return false; }

    @Override
    protected Component title() {
        return Component.literal("ʟᴀѕᴛ ᴄᴀᴜɢʜᴛ").withStyle(ChatFormatting.BOLD);
    }

    @Override
    protected List<Component> lines() {
        FishTagObject fish;
        try {
            fish = dannypx.foe.handler.logic.CatchingHandler.instance().getLastCaughtFish();
        } catch (RuntimeException e) {
            return List.of();
        }
        if (fish == null || fish.getItemStack().isEmpty()) return List.of();
        List<Component> lore = fish.getLore();
        Component rarity = fish.getRarityComponent();
        if (rarity == null || rarity.getString().isBlank()) {
            String r = fish.getRarity().toLowerCase(Locale.ROOT);
            rarity = r.isEmpty() ? Component.empty() : dannypx.foe.handler.store.ConstantDataHandler.instance().getConstantFishComponent(r);
        }
        Component variant = fish.getVariant().isBlank() ? Component.empty() : fish.getVariantComponent();
        Component size = fish.getFishSizeComponent();
        String group = fish.getString("group");
        if (group == null || group.isBlank()) group = LoreReader.valueAfter(LoreReader.findLine(lore, "group:"), "group:").getString();
        String nature = fish.getString("nature");
        if (nature == null || nature.isBlank()) nature = LoreReader.valueAfter(LoreReader.findLine(lore, "nature:"), "nature:").getString();
        return build(rarity, variant, fish.getName(), size, fish.getWeight(), fish.getLength(), group, nature);
    }

    @Override
    protected List<Component> previewLines() {
        Component rarity;
        try {
            rarity = dannypx.foe.handler.store.ConstantDataHandler.instance().getConstantFishComponent("legendary");
        } catch (RuntimeException e) {
            rarity = Component.literal("LEGENDARY").withColor(0xFFAA00);
        }
        return build(rarity, Component.empty(), Component.literal("Blue Marlin").withColor(0xFFAA00),
                Component.literal("ɢɪɢᴀɴᴛɪᴄ").withColor(0xFF5555), 512.4f, 140.2f, "billfishes", "hardy");
    }

    private static List<Component> build(Component rarity, Component variant, Component name, Component size,
                                         float weight, float length, String group, String nature) {
        var cfg = Configs.hudConfig;
        List<Component> out = new ArrayList<>();
        MutableComponent first = Component.empty();
        if (cfg.lastCaughtPanelShowTags.get()) {
            if (rarity != null && !rarity.getString().isBlank()) first.append(rarity).append(Component.literal(" "));
            if (variant != null && !variant.getString().isBlank()) first.append(variant).append(Component.literal(" "));
        }
        first.append(name);
        out.add(first);
        if (cfg.lastCaughtPanelShowSize.get()) {
            MutableComponent s = Component.empty().append(label("ѕɪᴢᴇ "));
            boolean any = false;
            if (size != null && !size.getString().isBlank()) { s.append(size); any = true; }
            var units = cfg.catchPopupUnits.get();
            if (weight > 0) {
                if (any) s.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
                s.append(CatchPopupElement.measurement(weight, "ʟʙ", weight * 0.453592f, "ᴋɢ", units));
                any = true;
            }
            if (length > 0) {
                if (any) s.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
                s.append(CatchPopupElement.measurement(length, "ɪɴ", length * 2.54f, "ᴄᴍ", units));
                any = true;
            }
            if (any) out.add(s);
        }
        if (cfg.lastCaughtPanelShowGroup.get() && group != null && !group.isBlank())
            out.add(Component.empty().append(label("ɢʀᴏᴜᴘ ")).append(Component.literal(words(group)).withStyle(ChatFormatting.WHITE)));
        if (cfg.lastCaughtPanelShowNature.get() && nature != null && !nature.isBlank())
            out.add(Component.empty().append(label("ɴᴀᴛᴜʀᴇ ")).append(Component.literal(words(nature)).withStyle(ChatFormatting.WHITE)));
        return out;
    }

    /// Package-private for tests: "blue_marlin" / "BILLFISHES" → "Blue Marlin" / "Billfishes"; small capitals and
    /// mixed case ("Billfishes") as they are.
    static String words(String raw) {
        String t = raw == null ? "" : raw.replace('_', ' ').trim();
        if (t.isEmpty() || !(t.equals(t.toLowerCase(Locale.ROOT)) || t.equals(t.toUpperCase(Locale.ROOT)))) return t;
        StringBuilder b = new StringBuilder();
        for (String w : t.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (w.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return b.toString();
    }
}
