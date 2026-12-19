package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your Power, for the Power panel. The server shows it on your profile in /menu ("Power 316.48K", your player
 * head's tooltip) and when you reach a new tier ("POWER ↑ tier up! [21] (302.63K/300K)"). FOE+ takes it from
 * either, from any /menu read (yours, or its own quiet ones), and while the panel is on reads /menu quietly
 * every few minutes (between casts) so the number keeps up as you fish.
 */
public class PowerHandler {
    private static final PowerHandler INSTANCE = new PowerHandler();

    public static PowerHandler instance() {
        return INSTANCE;
    }

    /// "Power 316.48K" on the profile (letters already made plain).
    static final Pattern PROFILE = Pattern.compile("(?i)(?<![a-z])power(?![a-z])\\s*[:»]?\\s*([\\d,]+(?:\\.\\d+)?)\\s*([kmb])?(?![a-z])");
    /// "POWER ↑ tier up! [21] (302.63K/300K)"
    static final Pattern TIER_UP = Pattern.compile("(?i)^\\s*POWER\\b.*?tier\\s*up!?\\s*\\[(\\d+)]\\s*\\(\\s*([\\d,]+(?:\\.\\d+)?)\\s*([kmb])?\\s*/");

    /// How long a gain shows next to the number.
    static final long GAIN_SHOWN_MS = 60_000L;

    private double power = -1;
    private String shown = null;
    private long readAt = 0L;
    /// The first value seen since you joined (what "this session" counts from).
    private double sessionStart = -1;
    private double lastGain = 0;
    private long lastGainAt = 0L;
    private long requestedAt = 0L;

    public boolean hasData() { return power >= 0; }
    public String shown() { return shown; }
    public long readAt() { return readAt; }
    public double sessionGain() { return power >= 0 && sessionStart >= 0 ? power - sessionStart : 0; }

    /// The latest gain while it's still fresh (0 otherwise).
    public double recentGain() {
        return System.currentTimeMillis() - lastGainAt <= GAIN_SHOWN_MS ? lastGain : 0;
    }

    /// Joining (also each instance switch and crew island trip, which rejoin): only a fresh read is due.
    public void onJoin() {
        requestedAt = 0L;
    }

    /// Leaving the server for real (disconnecting): "this session" starts over next time.
    public void onLeave() {
        sessionStart = -1;
        lastGain = 0;
        lastGainAt = 0L;
    }

    /// Your profile's lore (plain letters, frame off): its Power line, if it has one.
    public void fromProfile(List<String> lore) {
        for (String raw : lore) {
            String line = raw.replaceAll("[\\uE000-\\uF8FF]", " ");
            Matcher m = PROFILE.matcher(line);
            if (!m.find()) continue;
            double v = value(m.group(1), m.group(2));
            if (v >= 0) set(v, m.group(1) + (m.group(2) == null ? "" : m.group(2).toUpperCase(Locale.ROOT)));
            return;
        }
    }

    /// A chat line from the server: the tier-up line gives your power.
    public void onChat(String text) {
        if (text == null || !text.contains("POWER")) return;
        String plain = net.minecraft.ChatFormatting.stripFormatting(text);
        if (plain == null) return;
        Matcher m = TIER_UP.matcher(plain.replaceAll("[\\uE000-\\uF8FF]", " "));
        if (!m.find()) return;
        double v = value(m.group(2), m.group(3));
        if (v >= 0) set(v, m.group(2) + (m.group(3) == null ? "" : m.group(3).toUpperCase(Locale.ROOT)));
    }

    private void set(double v, String text) {
        long now = System.currentTimeMillis();
        if (power >= 0 && v > power + 1e-6) {
            lastGain = v - power;
            lastGainAt = now;
        }
        if (sessionStart < 0) sessionStart = v;
        power = v;
        shown = text;
        readAt = now;
    }

    /// While the panel is on: a quiet /menu read every few minutes (it waits for a moment between casts).
    public void tick() {
        if (!Configs.hudConfig.showPowerPanel.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !dannypx.foe.handler.fetch.TabOverlayHandler.instance().isInInstance()) return;
        long now = System.currentTimeMillis();
        long every = Configs.hudConfig.powerRefreshMinutes.get() * 60_000L;
        if (now - Math.max(readAt, requestedAt) < every) return;
        requestedAt = now;
        SilentMenuHandler.instance().requestSoon(0L);
    }

    /// "316.48", "K" → 316480; -1 when it isn't a number.
    static double value(String number, String suffix) {
        try {
            double v = Double.parseDouble(number.replace(",", ""));
            if (suffix == null) return v;
            return switch (Character.toLowerCase(suffix.charAt(0))) {
                case 'k' -> v * 1_000d;
                case 'm' -> v * 1_000_000d;
                case 'b' -> v * 1_000_000_000d;
                default -> v;
            };
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /// 1234 → "1.23K", 950 → "950".
    public static String format(double v) {
        double a = Math.abs(v);
        if (a >= 1_000_000_000d) return trim(v / 1_000_000_000d) + "B";
        if (a >= 1_000_000d) return trim(v / 1_000_000d) + "M";
        if (a >= 1_000d) return trim(v / 1_000d) + "K";
        return String.valueOf(Math.round(v));
    }

    private static String trim(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v);
        while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) s = s.substring(0, s.length() - 1);
        return s;
    }
}
