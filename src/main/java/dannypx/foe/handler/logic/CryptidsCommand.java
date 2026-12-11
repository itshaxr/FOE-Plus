package dannypx.foe.handler.logic;

import dannypx.foe.helper.FoeChat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;

/**
 * /cryptids (and /cryptid): every cryptid, where and when it spawns, one line each. One that can spawn right now goes
 * to the top in bright green with its time left and a [Teleport]; hovering a cryptid (not its [Teleport]) shows what
 * it drops and what it makes. The rules come from the Alerts list, so they change together.
 */
public final class CryptidsCommand {
    private CryptidsCommand() {}

    /// Bright, easy-to-read green for one that's on now.
    static final int ON_GREEN = 0x55FF55;

    /// One cryptid: its name, colour, the alerts that are its windows, when it spawns (in words), and what it drops.
    record Cryptid(String name, int colour, List<AlertHandler.Alert> windows, String when, List<String> details) {}

    static List<Cryptid> cryptids() {
        return List.of(
                new Cryptid("Bigfoot", AlertHandler.Alert.WITCHING_HOUR.color, List.of(AlertHandler.Alert.WITCHING_HOUR),
                        "1–3 AM (the Witching Hour)", List.of("Bigfoot: 1 in 300", "Steals a fish, leaves a gift")),
                new Cryptid("Titanoboa", AlertHandler.Alert.TITANOBOA.color, List.of(AlertHandler.Alert.TITANOBOA),
                        "2–4 AM", List.of("Titan's Fang: 1 in 1,500", "8 Fangs + a Fabled Shard: Titan's Graceful Necklace")),
                new Cryptid("Bessie", AlertHandler.Alert.BESSIE_NIGHT.color, List.of(AlertHandler.Alert.BESSIE_MOON, AlertHandler.Alert.BESSIE_NIGHT),
                        "4–6 AM, and Blue Moons", List.of("Silver Scale: 1 in 1,000 (1 in 500 in a Blue Moon)", "7 Scales + 2 Fabled Shards: Cryptid Amulet")),
                new Cryptid("Rougarou", AlertHandler.Alert.ROUGAROU.color, List.of(AlertHandler.Alert.ROUGAROU, AlertHandler.Alert.ROUGAROU_NIGHT),
                        "10 PM–12 AM, and Full Moons", List.of("Rougarou Blood or Claw (50/50): 1 in 300", "8 Claws + a Fabled Shard: Moon Amulet")),
                new Cryptid("Garaboncias", AlertHandler.Alert.GARABONCIAS.color, List.of(AlertHandler.Alert.GARABONCIAS),
                        "during a rainbow", List.of("Concoction or Essence (50/50): 1 in 250", "4 + an Infusion Capsule: Wizard's Infusion")));
    }

    private static final int[] RAINBOW = {0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5599FF, 0xD27BFF};

    /// When it spawns, coloured: times yellow, each moon in its own colour, "rainbow" in the rainbow's colours.
    static MutableComponent when(String words) {
        MutableComponent out = Component.empty();
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(Full Moons?|Blue Moons?|Super Moons?|Blood Moons?|rainbow|[0-9]+(?:–[0-9]+)? ?[AP]M(?:–[0-9]+ ?[AP]M)?|Witching Hour)")
                .matcher(words);
        int at = 0;
        while (m.find()) {
            if (m.start() > at) out.append(Component.literal(words.substring(at, m.start())).withStyle(ChatFormatting.GRAY));
            String w = m.group();
            String lower = w.toLowerCase(java.util.Locale.ROOT);
            if (lower.equals("rainbow")) {
                for (int i = 0; i < w.length(); i++) out.append(Component.literal(String.valueOf(w.charAt(i))).withColor(RAINBOW[i % RAINBOW.length]));
            } else if (lower.contains("moon")) {
                int colour = 0xFFFFFF;
                for (var moon : MoonTimerHandler.Moon.values())
                    if (lower.startsWith(moon.displayName.toLowerCase(java.util.Locale.ROOT))) colour = moon.color;
                out.append(Component.literal(w).withColor(colour));
            } else if (lower.equals("witching hour")) {
                out.append(Component.literal(w).withColor(AlertHandler.Alert.WITCHING_HOUR.color));
            } else {
                out.append(FoeChat.highlight(w));
            }
            at = m.end();
        }
        if (at < words.length()) out.append(Component.literal(words.substring(at)).withStyle(ChatFormatting.GRAY));
        return out;
    }

    public static void show() {
        List<AlertHandler.Active> on = AlertHandler.instance().active(true);
        List<Component> lines = new ArrayList<>();
        List<Component> off = new ArrayList<>();
        for (Cryptid c : cryptids()) {
            AlertHandler.Active now = null;
            for (var a : on) if (c.windows().contains(a.alert())) { now = a; break; }
            AlertHandler.Alert alert = now != null ? now.alert() : c.windows().getFirst();
            String place = AlertHandler.instance().locationLabel(alert);
            int colour = now != null ? ON_GREEN : c.colour();
            // the details on hover, for the name, place and when (not the [Teleport], which has its own)
            MutableComponent tip = Component.literal(c.name()).withColor(c.colour());
            for (String d : c.details()) tip.append(Component.literal("\n" + d).withStyle(ChatFormatting.GRAY));
            tip.append(Component.literal("\n" + place + " · " + c.when() + " (in game)").withStyle(ChatFormatting.DARK_GRAY));
            HoverEvent hover = new HoverEvent.ShowText(tip);
            MutableComponent text = Component.literal(c.name()).withColor(colour)
                    .append(FoeChat.sep()).append(FoeChat.place(place))
                    .append(FoeChat.sep()).append(when(c.when()));
            if (now != null && now.msLeft() >= 0) text.append(FoeChat.sep()).append(Component.literal(AlertHandler.timeLeft(now.msLeft()) + " left").withColor(ON_GREEN));
            text.withStyle(st -> st.withHoverEvent(hover));
            MutableComponent line = Component.literal("  ").append(text);
            if (now != null) line.append(EventTeleport.inline(AlertHandler.instance().locationOf(alert)));
            (now != null ? lines : off).add(line);
        }
        FoeChat.send(FoeChat.line("CRYPTIDS", 0xC77DFF).append(Component.literal("times in game").withStyle(ChatFormatting.DARK_GRAY)));
        for (Component l : lines) FoeChat.send(l);   // the ones on now first
        for (Component l : off) FoeChat.send(l);
    }
}
