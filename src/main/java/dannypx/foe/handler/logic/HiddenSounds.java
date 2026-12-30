package dannypx.foe.handler.logic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * The sounds the server plays for the menus FOE+ reads hidden (a page turning, a click): never heard.
 * <ul>
 *   <li>/comp, only read while you aren't playing: everything the server plays from a click of FOE+'s until its answer,
 *   however long that takes, and page and click sounds for as long as it's being read.</li>
 *   <li>/menu, /quests, /event and /crew info, read while you may be fishing: page and click sounds only, so a bite or a
 *   catch is always heard.</li>
 * </ul>
 * A menu you have open yourself always sounds as it should.
 */
public final class HiddenSounds {
    private HiddenSounds() {}

    /// The server's answer to a hidden menu being closed can come a moment after.
    private static final long AFTER_MS = 5_000L;
    private static final Set<String> TOLD = new HashSet<>();

    /// From the packet listener: true when this sound is for a hidden menu.
    public static boolean mute(String id) {
        long now = System.currentTimeMillis();
        CompSyncHandler comp = CompSyncHandler.instance();
        SilentMenuHandler silent = SilentMenuHandler.instance();
        boolean mute;
        if (comp.waitingForItsSounds() || silent.readingCollections() && now - comp.ownActionAt() < 1_500L) mute = true;
        else if (!ofMenus(id)) return false;
        else if (comp.running()) mute = true;
        else {
            long last = Math.max(comp.ownActionAt(), silent.lastClosedAt());
            mute = !(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?>)
                    && (silent.readBusy() || FriendInfoHandler.instance().crewMenuOnItsWay() || now - last < AFTER_MS && YourClicks.lastAt() <= last);
        }
        if (mute && TOLD.size() < 40 && TOLD.add(id)) LoggerHandler.info("Hidden menu: its sound " + id + " muted");
        return mute;
    }

    /// Package-private for tests: a sound menus make (never the catch's own, "ui.toast.challenge_complete").
    static boolean ofMenus(String id) {
        String s = id == null ? "" : id.toLowerCase(Locale.ROOT);
        return s.contains("page") || s.contains("paper") || s.contains("book") || s.contains("ui.button") || s.contains("click");
    }
}
