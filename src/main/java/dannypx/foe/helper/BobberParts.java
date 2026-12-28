package dannypx.foe.helper;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.type.BobberStyle;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The drawn bobbers' 3D parts (ears, stems, bows...: assets/fishonmcextras/bobber_parts.txt), on the block and on the
 * ball. A bobber in that file has a front and a back, so its ball is the block's six faces rounded out (each keeps its
 * own picture), where a plain one's is its four sides wrapped round.
 */
public final class BobberParts {
    /// `front`: it has a front, which looks at its caster. `ball`: it's round in both shapes. `block` and `round`: for the menu, whole. The other two, for the world: what's
    /// drawn besides the plain model (the parts; and the ball's body with its parts), in BobberMesh's face numbers, blocks
    /// from the bobber.
    public record Look(boolean front, boolean ball, BobberMesh block, BobberMesh round, float[] onBlock, float[] onRound) {}

    private BobberParts() {}

    private static Map<BobberStyle, Look> looks;

    /// This bobber's parts, or null for a plain one.
    public static synchronized Look of(BobberStyle style) {
        if (looks == null) {
            Map<BobberStyle, Look> read = new EnumMap<>(BobberStyle.class);
            Safe.run("bobber parts", () -> read(read));
            looks = read;
        }
        return looks.get(style);
    }

    private static void read(Map<BobberStyle, Look> into) {
        try (InputStream in = BobberParts.class.getResourceAsStream("/assets/" + FishOnMCExtras.MOD_ID + "/bobber_parts.txt")) {
            if (in == null) return;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            BobberStyle style = null;
            boolean front = false, ball = false;
            List<float[]> block = new ArrayList<>(), round = new ArrayList<>();
            for (String line; (line = r.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.split(" ");
                if (p.length <= 3) {
                    if (style != null) into.put(style, look(front, ball, block, round));
                    style = null;
                    for (BobberStyle s : BobberStyle.values()) if (s.name().equals(p[0])) style = s;
                    front = p.length > 1 && p[1].equals("front");
                    ball = p.length > 2;
                    block = new ArrayList<>();
                    round = new ArrayList<>();
                    continue;
                }
                if (p[1].equals("o")) {
                    float[] o = new float[p.length - 2];
                    for (int i = 0; i < o.length; i++) o[i] = Float.parseFloat(p[i + 2]);
                    if (!p[0].equals("r")) blob(o, false, block);
                    if (!p[0].equals("b")) blob(o, true, round);
                    continue;
                }
                float[] f = new float[BobberMesh.STRIDE];
                for (int i = 0; i < f.length; i++) f[i] = Float.parseFloat(p[i + 1]);
                if (!p[0].equals("r")) block.add(f);
                if (!p[0].equals("b")) round.add(f);
            }
            if (style != null) into.put(style, look(front, ball, block, round));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    /// A round blob's faces, those inside the bobber's own body left out: `o` is its middle, how big it is, how many pieces across
    /// a side, where its shades are (four, light at the top) and its shine (below 0: none).
    private static void blob(float[] o, boolean round, List<float[]> into) {
        for (float[] b : BobberMesh.ball((int) o[4])) {
            float[] f = b.clone();
            boolean inside = true, shine = o[7] >= 0 && -0.45f * f[0] + 0.62f * f[1] + 0.64f * f[2] > 0.93f;
            for (int c = 3; c < BobberMesh.STRIDE; c += 5) {
                float up = f[c + 1] / BobberMesh.BALL_R, far = 0f, wide = 0f;
                for (int q = 0; q < 3; q++) {
                    float v = o[q] + f[c + q] / BobberMesh.BALL_R * o[3];
                    f[c + q] = v;
                    far += v * v;
                    wide = Math.max(wide, Math.abs(v));
                }
                inside &= round ? far < 1.68f * 1.68f : wide < 1.49f;
                f[c + 3] = (shine ? o[7] : o[5]) + 0.5f;
                f[c + 4] = shine ? o[8] + 0.5f : o[6] + Math.max(0.05f, Math.min(3.95f, (1f - up) * 2f));
            }
            if (!inside) into.add(f);
        }
    }

    private static Look look(boolean front, boolean always, List<float[]> block, List<float[]> round) {
        List<float[]> ball = new ArrayList<>(BobberMesh.ball(8));
        ball.addAll(round);
        BobberMesh whole = BobberMesh.bobber(true, true, round);
        return new Look(front, always, always ? whole : BobberMesh.bobber(false, false, block), whole, world(block), world(ball));
    }

    /// From bobber pixels and texture pixels to blocks from the bobber (its body's middle is a pixel and a half up) and 0-1.
    public static float[] world(List<float[]> faces) {
        float[] out = new float[faces.size() * BobberMesh.STRIDE];
        int at = 0;
        for (float[] f : faces) {
            System.arraycopy(f, 0, out, at, 3);
            for (int k = 0; k < 4; k++) {
                // anticlockwise seen from outside: the game lights a face by which way round it's drawn
                int c = 3 + 5 * k, from = 3 + 5 * ((4 - k) % 4);
                out[at + c] = f[from] / 16f;
                out[at + c + 1] = (f[from + 1] + 1.5f) / 16f;
                out[at + c + 2] = f[from + 2] / 16f;
                out[at + c + 3] = f[from + 3] / BobberMesh.TEX_W;
                out[at + c + 4] = f[from + 4] / (BobberMesh.TEX_H - 1f);
            }
            at += BobberMesh.STRIDE;
        }
        return out;
    }
}
