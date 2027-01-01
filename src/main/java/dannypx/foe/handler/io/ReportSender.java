package dannypx.foe.handler.io;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.LoggerHandler;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Sends a bug report or a suggestion from the O menu to the FOE+ team. It goes to a small service of FOE+'s own (its code is
 * in reports/ in the repository), which posts it in the team's private Discord: so no key to that Discord is in the mod.
 * Nothing is ever sent but what the player typed, picked and was shown, when they press Send.
 */
public final class ReportSender {
    private ReportSender() {}

    public static String SERVICE = "https://foe-plus-reports.maxicloudmoy.workers.dev/report";
    /// About how big all the pictures may be together: the service has little time for each report.
    private static final int PICTURES = 1_450_000, ONE = 800_000;

    public record Report(boolean bug, String title, String text, String about, String discord, List<Path> pictures, String log) {}

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    /// `done` is told, in the game's own thread: null when it arrived, else why not in words for the player.
    public static void send(Report r, Consumer<String> done) {
        Minecraft mc = Minecraft.getInstance();
        JsonObject o = new JsonObject();
        o.addProperty("kind", r.bug ? "bug" : "idea");
        o.addProperty("title", r.title);
        o.addProperty("text", r.text);
        o.addProperty("about", r.about);
        o.addProperty("discord", r.discord);
        o.addProperty("player", mc.getUser().getName());
        o.addProperty("foe", FishOnMCExtras.VERSION.replaceFirst("\\+.*$", ""));
        if (r.bug) {
            o.addProperty("mc", SharedConstants.getCurrentVersion().name());
            o.addProperty("style", Configs.hudConfig.hudStyle.get().displayName());
            o.addProperty("scale", String.valueOf((int) mc.getWindow().getGuiScale()));
        }
        Consumer<String> tell = why -> mc.execute(() -> done.accept(why));
        net.minecraft.util.Util.ioPool().execute(() -> {
            try {
                Parts p = new Parts();
                p.add("report", null, "application/json", o.toString().getBytes(StandardCharsets.UTF_8));
                int i = 0;
                for (Path picture : r.pictures) {
                    byte[] b = jpeg(picture, Math.min(ONE, PICTURES / r.pictures.size()));
                    if (b == null) {
                        tell.accept("One of the screenshots can't be read anymore. Take it off and try again.");
                        return;
                    }
                    p.add("pic" + i++, "picture.jpg", "image/jpeg", b);
                }
                if (r.bug) p.add("mods", "mods.txt", "text/plain", ReportLog.mods().getBytes(StandardCharsets.UTF_8));
                if (r.bug && r.log != null) p.add("log", "latest.log", "text/plain", r.log.getBytes(StandardCharsets.UTF_8));
                HttpRequest to = HttpRequest.newBuilder(URI.create(SERVICE)).timeout(Duration.ofSeconds(60)).header("User-Agent", "FOE-Plus/" + FishOnMCExtras.VERSION)
                        .header("X-FOE", "1").header("Content-Type", "multipart/form-data; boundary=" + p.edge).POST(HttpRequest.BodyPublishers.ofByteArray(p.end())).build();
                HTTP.sendAsync(to, HttpResponse.BodyHandlers.ofString()).whenComplete((a, error) -> {
                    String why = error != null ? "It couldn't be sent. Check your internet and try again." : answer(a.statusCode(), a.body());
                    LoggerHandler.info("Report: " + (why == null ? "sent" : "not sent, " + (error != null ? error.getClass().getSimpleName() : a.statusCode()) + ": " + why));
                    tell.accept(why);
                });
            } catch (Exception | LinkageError | OutOfMemoryError e) {
                LoggerHandler.info("Report: couldn't make it: " + e);
                tell.accept("It couldn't be made ready. Try it without the screenshots.");
            }
        });
    }

    /// What the service said: null when it arrived, else its own words for why not.
    public static String answer(int status, String body) {
        try {
            JsonObject o = JsonParser.parseString(body).getAsJsonObject();
            if (status == 200 && o.has("ok") && o.get("ok").getAsBoolean()) return null;
            if (o.has("why") && o.get("why").isJsonPrimitive()) {
                String why = o.get("why").getAsString().replaceAll("[\\p{Cntrl}\u00a7]", " ").strip();
                if (!why.isEmpty() && why.length() <= 120) return why;
            }
        } catch (RuntimeException notOurs) {
            // (a page of the internet's in between)
        }
        return "It couldn't be delivered right now. Please try again later.";
    }

    /// The parts of what's sent, each with its name.
    private static final class Parts {
        final String edge = "foeplus" + UUID.randomUUID().toString().replace("-", "");
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        void add(String name, String file, String type, byte[] what) throws IOException {
            out.write(("--" + edge + "\r\nContent-Disposition: form-data; name=\"" + name + "\"" + (file == null ? "" : "; filename=\"" + file + "\"\r\nContent-Type: " + type) + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            out.write(what);
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }

        byte[] end() throws IOException {
            out.write(("--" + edge + "--\r\n").getBytes(StandardCharsets.UTF_8));
            return out.toByteArray();
        }
    }

    /// A screenshot as a JPEG of at most `most` bytes: as it is if that fits, else a little less sharp, then a little smaller.
    public static byte[] jpeg(Path file, int most) throws IOException {
        BufferedImage in;
        try {
            in = ImageIO.read(file.toFile());
        } catch (IOException | RuntimeException gone) {
            return null;
        }
        if (in == null) return null;
        double size = Math.min(1, 1920.0 / Math.max(in.getWidth(), in.getHeight()));
        byte[] out = null;
        for (int step = 0; step < 6; step++, size *= 0.8) {
            BufferedImage at = smaller(in, Math.max(1, (int) Math.round(in.getWidth() * size)), Math.max(1, (int) Math.round(in.getHeight() * size)));
            for (float q : new float[]{0.92f, 0.85f, 0.75f, 0.65f}) {
                out = write(at, q);
                if (out.length <= most) return out;
            }
        }
        return out;
    }

    /// Whether it's a picture that can be sent: by what's in it, not by its name.
    public static boolean isPicture(Path file) {
        if (!java.nio.file.Files.isRegularFile(file)) return false;
        try (var in = ImageIO.createImageInputStream(file.toFile())) {
            return in != null && ImageIO.getImageReaders(in).hasNext();
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /// Any of those as the game wants a picture (it only reads PNG by itself).
    public static com.mojang.blaze3d.platform.NativeImage read(Path file) throws IOException {
        if (file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png")) try (var in = java.nio.file.Files.newInputStream(file)) {
            return com.mojang.blaze3d.platform.NativeImage.read(in);
        } catch (IOException | RuntimeException notReally) {
            // (something else with a PNG's name)
        }
        BufferedImage in = ImageIO.read(file.toFile());
        if (in == null) throw new IOException("not a picture");
        var out = new com.mojang.blaze3d.platform.NativeImage(in.getWidth(), in.getHeight(), false);
        for (int y = 0; y < in.getHeight(); y++) for (int x = 0; x < in.getWidth(); x++) out.setPixel(x, y, 0xFF000000 | in.getRGB(x, y));
        return out;
    }

    private static BufferedImage smaller(BufferedImage in, int w, int h) {
        BufferedImage from = in;
        // (by halves first, so small words stay as readable as they can)
        while (from.getWidth() / 2 >= w && from.getHeight() / 2 >= h) from = drawn(from, from.getWidth() / 2, from.getHeight() / 2);
        return drawn(from, w, h);
    }

    private static BufferedImage drawn(BufferedImage in, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(in, 0, 0, w, h, Color.BLACK, null);
        g.dispose();
        return out;
    }

    private static byte[] write(BufferedImage in, float quality) throws IOException {
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpg").next();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (var to = ImageIO.createImageOutputStream(b)) {
            ImageWriteParam p = w.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(quality);
            w.setOutput(to);
            w.write(null, new IIOImage(in, null, null), p);
        } finally {
            w.dispose();
        }
        return b.toByteArray();
    }
}
