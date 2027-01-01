package dannypx.foe.compat;

import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Your computer's own window for picking a file or a folder. Call these from a thread of their own: they wait for your pick. */
public final class FileDialog {
    /// Whoever's waiting for the open window's answer.
    private static volatile CompletableFuture<List<String>> waiting;
    /// Windows answers from a thread of its own and is still inside this when the pick arrives, so it's made once and never let go of.
    private static final SDL_DialogFileCallback ANSWER = SDL_DialogFileCallback.create((user, files, which) -> {
        // (their addresses one after the other, and a zero)
        List<String> all = new ArrayList<>();
        for (long at = files, one; files != 0L && (one = MemoryUtil.memGetAddress(at)) != 0L; at += org.lwjgl.system.Pointer.POINTER_SIZE) all.add(MemoryUtil.memUTF8(one));
        CompletableFuture<List<String>> to = waiting;
        if (to != null) to.complete(all);
    });

    private FileDialog() {}

    /// The file you picked, or null. {@code types} is the file endings, as "png;gif".
    public static String file(String name, String types) {
        return first(pick(false, name, types, false));
    }

    public static String folder(String startAt) {
        return first(pick(true, startAt, null, false));
    }

    /// The same as `file` for more than one: none when you picked nothing.
    public static List<String> files(String name, String types) {
        return pick(false, name, types, true);
    }

    private static String first(List<String> all) {
        return all.isEmpty() ? null : all.getFirst();
    }

    private static synchronized List<String> pick(boolean folder, String text, String types, boolean many) {
        CompletableFuture<List<String>> picked = new CompletableFuture<>();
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
                    else SDLDialog.SDL_ShowOpenFileDialog(ANSWER, 0L, window, filter, (CharSequence) null, many);
                } catch (Throwable t) {
                    picked.completeExceptionally(t);
                }
            });
            return picked.join();
        } catch (RuntimeException e) {
            dannypx.foe.handler.logic.LoggerHandler.error(e);
            return List.of();
        } finally {
            if (filter != null) filter.free();
            MemoryUtil.memFree(name);
            MemoryUtil.memFree(pattern);
        }
    }
}
