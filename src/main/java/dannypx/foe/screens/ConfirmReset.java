package dannypx.foe.screens;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/// Every reset and restore-to-default button asks first, in a window of its own (so it can't be clicked by mistake),
/// then goes back to the screen it came from.
public final class ConfirmReset {
    private ConfirmReset() {}

    /// "Restore defaults? This puts `what` back to how FOE+ starts."
    public static void restore(Screen back, String what, Runnable reset) {
        ask(back, "Restore defaults?", "This puts " + what + " back to how FOE+ starts. It can't be undone.", "Restore", reset);
    }

    /// Any reset: its own question, words and button.
    public static void ask(Screen back, String title, String message, String yes, Runnable reset) {
        Minecraft mc = Minecraft.getInstance();
        mc.gui.setScreen(new ConfirmScreen(ok -> {
            if (ok) reset.run();
            mc.gui.setScreen(back);
        }, Component.literal(title), Component.literal(message),
                Component.literal(yes).withStyle(ChatFormatting.RED), Component.literal("Cancel")));
    }
}
