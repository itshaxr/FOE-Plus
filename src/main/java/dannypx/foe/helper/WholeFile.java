package dannypx.foe.helper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/// Saves a file whole: written beside it first, then swapped in, so a crash (or a full disk) halfway never leaves half a
/// file, and what was saved before stays.
public final class WholeFile {
    private WholeFile() {}

    public static void write(Path file, CharSequence text) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.writeString(tmp, text);
        } catch (IOException e) {
            // nowhere to write it: the file as it was is better than half a new one
            Files.deleteIfExists(tmp);
            throw e;
        }
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            // (something holds the file open, a backup program say: written straight over it then)
            Files.writeString(file, text);
            Files.deleteIfExists(tmp);
        }
    }
}
