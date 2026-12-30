package dannypx.foe.compat;

import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

/** Your computer's own window for picking a file or a folder. Call these from a thread of their own: they wait for your pick. */
public final class FileDialog {
    /// Whoever's waiting for the open window's answer.
    private static volatile CompletableFuture<String> waiting;
    /// Windows answers from a thread of its own and is still inside this when the pick arrives, so it's made once and never let go of.
    private static final SDL_DialogFileCallback ANSWER = SDL_DialogFileCallback.create((user, files, which) -> {
        long first = files == 0L ? 0L : MemoryUtil.memGetAddress(files);
        CompletableFuture<String> to = waiting;
        if (to != null) to.complete(first == 0L ? null : MemoryUtil.memUTF8(first));
    });

    private FileDialog() {}

    /// The file you picked, or null. {@code types} is the file endings, as "png;gif".
    public static String file(String name, String types) {
        return pick(false, name, types);
    }

    public static String folder(String startAt) {
        return pick(true, startAt, null);
    }

    private static synchronized String pick(boolean folder, String text, String types) {
        CompletableFuture<String> picked = new CompletableFuture<>();
        // SDL reads the filter while the window is open, so its memory is only let go of afterwards
        ByteBuffer name = folder ? null : MemoryUtil.memUTF8(text), pattern = folder ? null : MemoryUtil.memUTF8(types);
        SDL_DialogFileFilter.Buffer filter = folder ? null : SDL_DialogFileFilter.calloc(1);
        if (filter != null) filter.get(0).name(name).pattern(pattern);
        waiting = picked;
        try {
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> {
                try {
                    long window = mc.getWindow().handle();
                    if (folder) SDLDialog.SDL_ShowOpenFolderDialog(ANSWER, 0L, window, text, false);
                    else SDLDialog.SDL_ShowOpenFileDialog(ANSWER, 0L, window, filter, (CharSequence) null, false);
                } catch (Throwable t) {
                    picked.completeExceptionally(t);
                }
            });
            return picked.join();
        } catch (RuntimeException e) {
            dannypx.foe.handler.logic.LoggerHandler.error(e);
            return null;
        } finally {
            if (filter != null) filter.free();
            MemoryUtil.memFree(name);
            MemoryUtil.memFree(pattern);
        }
    }
}
