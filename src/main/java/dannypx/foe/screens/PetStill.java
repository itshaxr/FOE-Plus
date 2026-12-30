package dannypx.foe.screens;

import com.mojang.blaze3d.platform.NativeImage;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.helper.Safe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A picture of a pet's 3D model, the whole animal from its left front (textures/gui/pets3d_stills, one for each model in
 * pets3d/pets.txt). Made to be exactly as many pixels as it's shown at, so it's sharp on every GUI scale.
 */
final class PetStill {
    private PetStill() {}

    private static final int MOST = 16;
    /// The ones made, by model and size (null: it couldn't be); the longest unused goes first.
    private static final Map<String, Identifier> MADE = new LinkedHashMap<>(16, 0.75f, true);
    private static int number = 0;

    /// Draws it `room` by `room`. False: there's no picture of it.
    static boolean draw(GuiGraphicsExtractor g, String file, int x, int y, int room) {
        if (file == null) return false;
        int size = Math.max(16, Math.min(512, (int) Math.round(room * MenuScale.gui())));
        String key = file + "/" + size;
        if (!MADE.containsKey(key)) {
            MADE.put(key, Safe.get("pet still", () -> make(file, size), null));
            if (MADE.size() > MOST) {
                var old = MADE.entrySet().iterator();
                Identifier gone = old.next().getValue();
                old.remove();
                if (gone != null) Minecraft.getInstance().getTextureManager().release(gone);
            }
        }
        Identifier id = MADE.get(key);
        if (id == null) return false;
        g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0f, 0f, room, room, size, size, size, size);
        return true;
    }

    private static Identifier make(String file, int size) {
        Identifier from = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/pets3d_stills/" + file + ".png");
        var found = Minecraft.getInstance().getResourceManager().getResource(from).orElse(null);
        if (found == null) return null;
        NativeImage to = new NativeImage(size, size, true);
        try (var in = found.open(); NativeImage img = NativeImage.read(in)) {
            int w = img.getWidth(), h = img.getHeight();
            for (int y = 0; y < size; y++) for (int x = 0; x < size; x++)
                to.setPixel(x, y, average(img, x * w / (float) size, y * h / (float) size, (x + 1) * w / (float) size, (y + 1) * h / (float) size));
        } catch (java.io.IOException e) {
            to.close();
            throw new java.io.UncheckedIOException(e);
        }
        Identifier id = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "pet_still/" + number++);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "FOE+ pet still", to));
        return id;
    }

    /// What a piece of a picture comes to, each pixel counting for as much of it as is in there.
    private static int average(NativeImage img, float x0, float y0, float x1, float y1) {
        double a = 0, r = 0, g = 0, b = 0, all = 0;
        for (int y = (int) y0; y < Math.min(img.getHeight(), Math.ceil(y1)); y++) for (int x = (int) x0; x < Math.min(img.getWidth(), Math.ceil(x1)); x++) {
            double part = (Math.min(x1, x + 1) - Math.max(x0, x)) * (Math.min(y1, y + 1) - Math.max(y0, y));
            if (part <= 0) continue;
            int c = img.getPixel(x, y);
            double s = part * (c >>> 24);
            all += part;
            a += s;
            r += s * (c >> 16 & 255);
            g += s * (c >> 8 & 255);
            b += s * (c & 255);
        }
        if (a <= 0 || all <= 0) return 0;
        return (int) Math.round(a / all) << 24 | (int) Math.round(r / a) << 16 | (int) Math.round(g / a) << 8 | (int) Math.round(b / a);
    }
}
