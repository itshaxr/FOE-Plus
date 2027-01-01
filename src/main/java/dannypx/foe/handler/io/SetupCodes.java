package dannypx.foe.handler.io;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.logic.LoggerHandler;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Share Setup's short codes ("FOE+K7M4QX"): FOE+'s small service (its code is in reports/ in the repository) keeps the setup
 * and gives it a short code; whoever puts that code in gets the setup from there. Nothing is kept there until you press Copy.
 */
public final class SetupCodes {
    private SetupCodes() {}

    public static String SERVICE = "https://foe-plus-reports.maxicloudmoy.workers.dev/setup";
    /// (no vowels and nothing that reads as something else, so it's never a word of somebody's message)
    private static final String CODE = "([BCDFGHJKMNPQRSTVWXYZ2-9]{6})";
    private static final Pattern IN_TEXT = Pattern.compile("FOE\\s?\\+\\s?" + CODE + "(?![A-Z0-9:_-])", Pattern.CASE_INSENSITIVE), ALONE = Pattern.compile("^\\W*" + CODE + "\\W*$", Pattern.CASE_INSENSITIVE);
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final String NOT_NOW = "FOE+'s short codes can't be reached right now. ";

    /// The short code somewhere in the text ("FOE+K7M4QX", or only its six letters), or null.
    public static String find(String text) {
        if (text == null) return null;
        Matcher m = IN_TEXT.matcher(text);
        if (m.find()) return m.group(1).toUpperCase(Locale.ROOT);
        m = ALONE.matcher(text);
        return m.matches() ? m.group(1).toUpperCase(Locale.ROOT) : null;
    }

    /// As it's shown and copied.
    public static String shown(String code) {
        return "FOE+" + code;
    }

    /// Keeps a setup (its long code): `done` gets its short code, or why there's none.
    public static void give(String setup, BiConsumer<String, String> done) {
        ask(HttpRequest.newBuilder(URI.create(SERVICE)).header("Content-Type", "text/plain").POST(HttpRequest.BodyPublishers.ofString(setup)), "code", done);
    }

    /// The setup under a short code: `done` gets its long code, or why there's none.
    public static void get(String code, BiConsumer<String, String> done) {
        ask(HttpRequest.newBuilder(URI.create(SERVICE + "/" + code)).GET(), "setup", done);
    }

    private static void ask(HttpRequest.Builder to, String what, BiConsumer<String, String> done) {
        HttpRequest r = to.timeout(Duration.ofSeconds(12)).header("User-Agent", "FOE-Plus/" + FishOnMCExtras.VERSION).header("X-FOE", "1").build();
        HTTP.sendAsync(r, HttpResponse.BodyHandlers.ofString()).whenComplete((a, error) -> {
            String got = error != null || a.statusCode() != 200 ? null : text(a.body(), what);
            if (got != null && (what.equals("code") ? find(got) == null : !got.startsWith("FOE+2:"))) got = null;
            String why = got != null ? null : error == null && a.statusCode() < 500 ? text(a.body(), "why") : null;
            if (got == null) LoggerHandler.info("Setup code: none (" + (error != null ? error.getClass().getSimpleName() : a.statusCode()) + ")");
            String g = got, w = got != null ? null : why == null || why.length() > 120 || why.startsWith("There's nothing here") ? NOT_NOW + (what.equals("code") ? "Copy the long code instead" : "Try again later, or ask for the long code") : why.replaceAll("[\\p{Cntrl}\u00a7]", " ");
            Minecraft.getInstance().execute(() -> done.accept(g, w));
        });
    }

    private static String text(String json, String key) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : null;
        } catch (RuntimeException notOurs) {
            return null;
        }
    }
}
