package dannypx.foe.screens;

import dannypx.foe.handler.io.StatsSnapshots;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/// Restore FOE+ Stats: every saved copy of your stats, newest first (when, why it was taken, its fish and pets), and
/// a Restore button on each. Your stats as they are now are copied before one is put back, so a restore can be undone
/// from here too.
public class StatsRestoreScreen extends Screen implements MenuScale.Fits {
    private static final int W = 340, ROW = 24;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", Locale.US);
    private final Screen parent;
    private int scroll = 0, left, top, bottom, rowsFit;
    private List<StatsSnapshots.Snapshot> snapshots = List.of();

    public StatsRestoreScreen(Screen parent) {
        super(Component.literal("Restore FOE+ Stats"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        snapshots = StatsSnapshots.list();
        left = width / 2 - W / 2;
        top = Math.max(8, height / 2 - 130);
        bottom = Math.min(height - 8, height / 2 + 130);
        rowsFit = Math.max(1, (bottom - top - 76) / ROW);
        scroll = Math.max(0, Math.min(scroll, snapshots.size() - rowsFit));
        int y = top + 48;
        for (int i = scroll; i < Math.min(snapshots.size(), scroll + rowsFit); i++) {
            StatsSnapshots.Snapshot s = snapshots.get(i);
            addRenderableWidget(Button.builder(Component.literal("Restore"), b -> confirm(s))
                    .bounds(left + W - 12 - 60, y + 2, 60, 18).build());
            y += ROW;
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(left + W - 12 - 60, bottom - 24, 60, 18).build());
    }

    private void confirm(StatsSnapshots.Snapshot s) {
        minecraft.gui.setScreen(new ConfirmScreen(yes -> {
            if (yes) {
                boolean ok = StatsSnapshots.restore(s, StatsSnapshots.BEFORE_RESTORE);
                message(ok ? Component.literal("Restored your FOE+ stats from " + when(s.at()) + ".").withStyle(ChatFormatting.GREEN)
                        : Component.literal("Couldn't read that copy of your stats; nothing was changed.").withStyle(ChatFormatting.RED));
            }
            minecraft.gui.setScreen(this);
        }, Component.literal("Restore your stats?").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                Component.literal("Your FOE+ stats and dry streaks go back to how they were on " + when(s.at())
                        + (s.fish() >= 0 ? " (" + String.format(Locale.ROOT, "%,d", s.fish()) + " fish)" : "")
                        + ". What you have now is saved first, so you can come back to it from this list."),
                Component.literal("Restore").withStyle(ChatFormatting.GOLD), Component.literal("Cancel")));
    }

    static void message(Component text) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("[FOE+] ").withStyle(ChatFormatting.AQUA).append(text));
    }

    static String when(long at) {
        return Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(WHEN);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        int next = Math.max(0, Math.min(scroll - (int) Math.signum(v), snapshots.size() - rowsFit));
        if (next != scroll) { scroll = next; rebuildWidgets(); }
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float d) {
        super.extractBackground(g, mx, my, d);
        g.fill(left, top, left + W, bottom, 0xC0101418);
        g.outline(left, top, W, bottom - top, 0xFF5A6770);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float d) {
        super.extractRenderState(g, mx, my, d);
        g.centeredText(font, Component.literal("RESTORE FOE+ STATS").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), width / 2, top + 8, 0xFFFFFFFF);
        g.centeredText(font, Component.literal("FOE+ saves a copy every half hour you play,").withStyle(ChatFormatting.GRAY), width / 2, top + 20, 0xFFFFFFFF);
        g.centeredText(font, Component.literal("and one before anything writes over your stats").withStyle(ChatFormatting.GRAY), width / 2, top + 30, 0xFFFFFFFF);
        if (snapshots.isEmpty()) {
            g.centeredText(font, Component.literal("No copies yet: the first is saved a few minutes after you join.").withStyle(ChatFormatting.DARK_GRAY), width / 2, top + 60, 0xFFFFFFFF);
            return;
        }
        int y = top + 48;
        for (int i = scroll; i < Math.min(snapshots.size(), scroll + rowsFit); i++) {
            StatsSnapshots.Snapshot s = snapshots.get(i);
            if ((i - scroll) % 2 == 0) g.fill(left + 6, y, left + W - 6, y + ROW - 2, 0x18FFFFFF);
            g.text(font, when(s.at()), left + 12, y + 3, 0xFFFFFFFF, true);
            String totals = s.fish() < 0 ? "unreadable" : String.format(Locale.ROOT, "%,d fish · %,d pets", s.fish(), Math.max(0, s.pets()));
            g.text(font, Component.literal(s.label()).withStyle(s.why().equals(StatsSnapshots.AUTO) ? ChatFormatting.GRAY : ChatFormatting.YELLOW), left + 12, y + 13, 0xFFFFFFFF, false);
            g.text(font, totals, left + W - 12 - 60 - 8 - font.width(totals), y + 3, 0xFF9ED8FF, false);
            y += ROW;
        }
        if (snapshots.size() > rowsFit) g.text(font, Component.literal("Scroll for more").withStyle(ChatFormatting.DARK_GRAY), left + 12, bottom - 19, 0xFFFFFFFF, false);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
