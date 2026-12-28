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
 * Size Gigantic · 512.4lb · 140.2in
 * Group Billfishes
 * Nature Hardy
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
        // the size in normal letters (the server's are small capitals), in the server's colour for it
        Component sizeLore = fish.getFishSizeComponent();
        String sizeWord = fish.getFishSize();
        Component size = sizeWord == null || sizeWord.isBlank() ? sizeLore
                : sizeWord.trim().equalsIgnoreCase("gigantic") ? StatsPanelElement.GIGANTIC_BADGE
                : Component.literal(words(sizeWord)).withStyle(st -> st.withColor(colourOf(sizeLore)));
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
                StatsPanelElement.GIGANTIC_BADGE, 512.4f, 140.2f, "billfishes", "sassy");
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
            MutableComponent s = Component.empty().append(name("Size "));
            boolean any = false;
            if (size != null && !size.getString().isBlank()) { s.append(size); any = true; }
            var units = cfg.catchPopupUnits.get();
            if (weight > 0) {
                if (any) s.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
                s.append(measure(weight, "lb", weight * 0.453592f, "kg", units));
                any = true;
            }
            if (length > 0) {
                if (any) s.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
                s.append(measure(length, "in", length * 2.54f, "cm", units));
                any = true;
            }
            if (any) out.add(s);
        }
        if (cfg.lastCaughtPanelShowGroup.get() && group != null && !group.isBlank())
            out.add(Component.empty().append(name("Group ")).append(Component.literal(words(group)).withColor(GROUP_COLOUR)));
        if (cfg.lastCaughtPanelShowNature.get() && nature != null && !nature.isBlank())
            out.add(Component.empty().append(name("Nature ")).append(Component.literal(words(nature)).withColor(natureColour(nature))));
        return out;
    }

    /// A line's label in normal letters (small capitals sat smaller than the text beside them).
    private static Component name(String text) {
        return Component.literal(text).withStyle(ChatFormatting.GRAY);
    }

    /// "5.04lb (2.29kg)" in normal letters, by the catch popup's units setting.
    private static Component measure(float value, String unit, float metric, String metricUnit, dannypx.foe.type.PopupUnits units) {
        String a = dannypx.foe.helper.TextHelper.floatToString(value, 2), b = dannypx.foe.helper.TextHelper.floatToString(metric, 2);
        if (units == dannypx.foe.type.PopupUnits.IMPERIAL)
            return Component.literal(a).withStyle(ChatFormatting.WHITE).append(Component.literal(unit).withColor(0xAAAAAA));
        if (units == dannypx.foe.type.PopupUnits.METRIC)
            return Component.literal(b).withStyle(ChatFormatting.WHITE).append(Component.literal(metricUnit).withColor(0xAAAAAA));
        return Component.literal(a).withStyle(ChatFormatting.WHITE).append(Component.literal(unit).withColor(0xAAAAAA))
                .append(Component.literal(" (" + b + metricUnit + ")").withColor(0x888888));
    }

    /// The colour of a piece of text (its first coloured part), or white.
    private static int colourOf(Component c) {
        if (c == null) return 0xFFFFFF;
        return c.visit((style, text) -> text.isBlank() || style.getColor() == null ? java.util.Optional.<Integer>empty()
                : java.util.Optional.of(style.getColor().getValue() & 0xFFFFFF), net.minecraft.network.chat.Style.EMPTY).orElse(0xFFFFFF);
    }

    /// The fish group's colour (as the server shows groups: "CATFISHES").
    static final int GROUP_COLOUR = 0xC4F4A8;

    /// Package-private for tests: each nature's colour, as the server's table of natures shows them.
    static int natureColour(String nature) {
        return switch (words(nature).toLowerCase(Locale.ROOT)) {
            case "calm" -> 0x92C0D0;
            case "docile" -> 0x4086FC;
            case "relaxed" -> 0x7A8CFD;
            case "sassy" -> 0xFC5CFB;
            case "brave" -> 0xFC9A4D;
            case "hardy" -> 0x7B6766;
            case "hasty" -> 0xFCED33;
            case "impish" -> 0xFC5E5E;
            case "jolly" -> 0xFCF800;
            case "lonely" -> 0x787878;
            case "quirky" -> 0xFCA738;
            case "timid" -> 0x77C0C1;
            default -> 0xFFFFFF;
        };
    }

    /// Package-private for tests: "blue_marlin" / "BILLFISHES" → "Blue Marlin" / "Billfishes"; small capitals and
    /// mixed case ("Billfishes") as they are.
    static String words(String raw) {
        // small capitals (as lore has them) as normal letters first
        String t = raw == null ? "" : dannypx.foe.helper.TextHelper.normalLetter(raw).replace('ꞯ', 'q').replace('_', ' ').trim();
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
