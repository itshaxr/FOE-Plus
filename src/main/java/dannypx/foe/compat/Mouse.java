package dannypx.foe.compat;

import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLVideo;

/** The mouse on 26.3: its buttons have new numbers (left 1, middle 2, right 3), and SDL does what GLFW did. */
public final class Mouse {
    private Mouse() {}

    /// A button by its number before 26.3: 0 left, 1 right, 2 middle, 3 and 4 the side ones. Also what clicks in a chest are sent with.
    public static int old(int button) {
        return switch (button) {
            case 1 -> 0;
            case 3 -> 1;
            case 2 -> 2;
            default -> button - 1;
        };
    }

    public static boolean leftDown() {
        return down(1);
    }

    /// Whether a button (by its 26.3 number) is held now.
    public static boolean down(int button) {
        return button > 0 && (org.lwjgl.sdl.SDLMouse.nSDL_GetMouseState(0L, 0L) & 1 << button - 1) != 0;
    }

    /// Makes the game's icon flash in the taskbar until you come back to it.
    public static void askForAttention() {
        SDLVideo.SDL_FlashWindow(Minecraft.getInstance().getWindow().handle(), SDLVideo.SDL_FLASH_UNTIL_FOCUSED);
    }
}
