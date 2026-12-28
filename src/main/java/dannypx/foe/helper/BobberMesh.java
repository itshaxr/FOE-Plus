package dannypx.foe.helper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A bobber model's faces (assets/fishonmcextras/bobber_models): one four-cornered face a line, its normal, then each
 * corner's x y z u v, in blocks from the bobber, its front to +z and its top where the line ties on.
 */
public final class BobberMesh {
    /// Numbers a face: the normal, then x y z u v for each corner.
    public static final int STRIDE = 3 + 4 * 5;
    public final float[] faces;
    private final float midY, midZ, radius;

    private BobberMesh(float[] faces) {
        this.faces = faces;
        float y0 = Float.MAX_VALUE, y1 = -Float.MAX_VALUE, z0 = Float.MAX_VALUE, z1 = -Float.MAX_VALUE;
        for (int f = 0; f < faces.length; f += STRIDE) for (int c = f + 3; c < f + STRIDE; c += 5) {
            y0 = Math.min(y0, faces[c + 1]); y1 = Math.max(y1, faces[c + 1]);
            z0 = Math.min(z0, faces[c + 2]); z1 = Math.max(z1, faces[c + 2]);
        }
        midY = (y0 + y1) / 2f;
        midZ = (z0 + z1) / 2f;
        float r = 0.01f;
        for (int f = 0; f < faces.length; f += STRIDE) for (int c = f + 3; c < f + STRIDE; c += 5) {
            float x = faces[c], y = faces[c + 1] - midY, z = faces[c + 2] - midZ;
            r = Math.max(r, (float) Math.sqrt(x * x + y * y + z * z));
        }
        radius = r;
    }

    private BobberMesh(float[] faces, float midY, float midZ, float radius) {
        this.faces = faces;
        this.midY = midY;
        this.midZ = midZ;
        this.radius = radius;
    }

    public static BobberMesh read(InputStream in) throws IOException {
        List<float[]> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] p = line.trim().split(" +");
                if (p.length != STRIDE) continue;
                float[] f = new float[STRIDE];
                for (int i = 0; i < STRIDE; i++) f[i] = Float.parseFloat(p[i]);
                out.add(f);
            }
        }
        float[] all = new float[out.size() * STRIDE];
        for (int i = 0; i < out.size(); i++) System.arraycopy(out.get(i), 0, all, i * STRIDE, STRIDE);
        return new BobberMesh(all);
    }

    /// A bobber as faces, for its pictures in the menu: the block or the ball, its nub and its hook. Its texture is the
    /// bobber's (64 by 36) with one more row under it, in the hook's colour ({@link #TEX_H}).
    public static final int TEX_W = 64, TEX_H = 37;
    static final float BALL_R = 1.7f;

    /// Where each of the block's faces is on the texture: -x, +x, -y, +y, -z, +z.
    private static final int[][] SIDES = {{0, 12}, {24, 12}, {24, 0}, {12, 0}, {36, 12}, {12, 12}};

    public static BobberMesh bobber(boolean round) {
        return bobber(round, false, List.of());
    }

    /// The same with `parts` on it (faces in bobber pixels and texture pixels); `faced`: a ball of the six faces rounded out,
    /// not the four sides wrapped round.
    static BobberMesh bobber(boolean round, boolean faced, List<float[]> parts) {
        List<float[]> out = new ArrayList<>();
        float[][] dark = {{-0.3f, 1.4f, -0.3f, 0.3f, 2.3f, 0.3f}, {-0.3f, -2.6f, -0.3f, 0.3f, -1.4f, 0.3f},
                {-1.2f, -3.1f, -0.3f, 0.3f, -2.5f, 0.3f}, {-1.4f, -2.8f, -0.3f, -0.8f, -2.2f, 0.3f}};
        for (float[] b : dark) block(out, b, null);
        List<float[]> body = new ArrayList<>(parts);
        if (!round) block(body, new float[]{-1.5f, -1.5f, -1.5f, 1.5f, 1.5f, 1.5f}, SIDES);
        else if (faced) body.addAll(ball(12));
        else body.addAll(wrapped(20, 40));
        for (float[] f : body) {
            f = f.clone();
            for (int c = 3; c < STRIDE; c += 5) {
                f[c + 3] /= TEX_W;
                f[c + 4] /= TEX_H;
            }
            out.add(f);
        }
        float[] all = new float[out.size() * STRIDE];
        for (int i = 0; i < out.size(); i++) System.arraycopy(out.get(i), 0, all, i * STRIDE, STRIDE);
        // (every bobber as big as the next, but a tall one a little smaller, so its top is never cut off)
        float mid = MID, r = RADIUS, cp = (float) Math.cos(PITCH), sp = (float) Math.sin(PITCH), top = 0f, wide = 0f;
        for (int f = 0; f < all.length; f += STRIDE) for (int c = f + 3; c < f + STRIDE; c += 5) {
            float h = (float) Math.sqrt(all[c] * all[c] + all[c + 2] * all[c + 2]);
            top = Math.max(top, all[c + 1] * cp + h * sp);
            wide = Math.max(wide, h);
        }
        float edge = 0.5f / FILL, low = MID * cp - RADIUS * edge;
        if (top > MID * cp + RADIUS * edge) {
            r = (top - low) / 2f / edge * 1.015f;
            mid = (top + low) / 2f / cp;
        }
        return new BobberMesh(all, mid, 0f, Math.max(r, wide / edge));
    }

    /// How a bobber sits in its picture: the height in the middle, how far out the picture goes, how much of it that fills,
    /// and how far from above it's seen.
    private static final float MID = -0.3f, RADIUS = 3.15f, FILL = 0.48f, PITCH = 0.35f;

    /// Where something this far down an ordinary bobber's picture (0-1) is on this one's.
    public float down(float share) {
        float y = MID + (0.5f - share) * RADIUS / FILL;
        return 0.5f - (y - midY) * FILL / radius;
    }

    /// The ball with the four sides wrapped round it, their rows from its top to its bottom: in the texture's order (-x, +z,
    /// +x, -z), so pictures read the right way round. In bobber pixels and texture pixels.
    public static List<float[]> wrapped(int vs, int us) {
        List<float[]> out = new ArrayList<>();
        for (int j = 0; j < vs; j++) for (int i = 0; i < us; i++) {
            float[] f = new float[STRIDE];
            int[][] at = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
            double ma = 1.25 * Math.PI - (i + 0.5) / us * 2 * Math.PI, mb = (j + 0.5) / vs * Math.PI;
            f[0] = (float) (Math.sin(mb) * Math.cos(ma));
            f[1] = (float) Math.cos(mb);
            f[2] = (float) (Math.sin(mb) * Math.sin(ma));
            for (int c = 0; c < 4; c++) {
                double a = 1.25 * Math.PI - (double) at[c][0] / us * 2 * Math.PI, b = (double) at[c][1] / vs * Math.PI;
                int k = 3 + c * 5;
                f[k] = (float) (BALL_R * Math.sin(b) * Math.cos(a));
                f[k + 1] = (float) (BALL_R * Math.cos(b));
                f[k + 2] = (float) (BALL_R * Math.sin(b) * Math.sin(a));
                f[k + 3] = (float) at[c][0] / us * 48f;
                f[k + 4] = 12f + (float) at[c][1] / vs * 12f;
            }
            out.add(f);
        }
        return out;
    }

    /// The ball made of the block's six faces, each rounded out, `n` by `n` pieces a face.
    static List<float[]> ball(int n) {
        List<float[]> box = new ArrayList<>(), out = new ArrayList<>();
        block(box, new float[]{-1f, -1f, -1f, 1f, 1f, 1f}, SIDES);
        for (float[] b : box) for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
            float[] f = new float[STRIDE], mid = onBall(b, (i + 0.5f) / n, (j + 0.5f) / n);
            System.arraycopy(mid, 0, f, 0, 3);
            int[][] at = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
            for (int c = 0; c < 4; c++) {
                float s = (float) at[c][0] / n, t = (float) at[c][1] / n;
                float[] p = onBall(b, s, t);
                int k = 3 + c * 5;
                for (int q = 0; q < 3; q++) f[k + q] = p[q] * BALL_R;
                f[k + 3] = b[6] + (b[11] - b[6]) * s;
                f[k + 4] = b[7] + (b[22] - b[7]) * t;
            }
            out.add(f);
        }
        return out;
    }

    /// Which way from the middle a spot on a box's face is (`s` across, `t` down, evenly spread over the ball).
    private static float[] onBall(float[] face, float s, float t) {
        double a = Math.tan((s * 2 - 1) * Math.PI / 4) / 2 + 0.5, b = Math.tan((t * 2 - 1) * Math.PI / 4) / 2 + 0.5;
        float[] p = new float[3];
        double len = 0;
        for (int q = 0; q < 3; q++) {
            p[q] = (float) (face[3 + q] + (face[8 + q] - face[3 + q]) * a + (face[18 + q] - face[3 + q]) * b);
            len += p[q] * p[q];
        }
        for (int q = 0; q < 3; q++) p[q] /= (float) Math.sqrt(len);
        return p;
    }

    /// A box's six faces (-x, +x, -y, +y, -z, +z), each from its 12 by 12 on the texture (`tex`: its corner, in texture
    /// pixels), or all the hook's colour (0-1).
    private static void block(List<float[]> out, float[] b, int[][] tex) {
        for (int face = 0; face < 6; face++) {
            float[] f = new float[STRIDE];
            f[face / 2] = face % 2 == 0 ? -1f : 1f;
            for (int c = 0; c < 4; c++) {
                float u = c == 1 || c == 2 ? 1f : 0f, v = c >= 2 ? 1f : 0f, x, y, z;
                switch (face) {
                    case 0 -> { x = b[0]; z = b[2] + u * (b[5] - b[2]); y = b[4] - v * (b[4] - b[1]); }
                    case 1 -> { x = b[3]; z = b[5] - u * (b[5] - b[2]); y = b[4] - v * (b[4] - b[1]); }
                    case 2 -> { y = b[1]; x = b[0] + u * (b[3] - b[0]); z = b[2] + v * (b[5] - b[2]); }
                    case 3 -> { y = b[4]; x = b[0] + u * (b[3] - b[0]); z = b[2] + v * (b[5] - b[2]); }
                    case 4 -> { z = b[2]; x = b[3] - u * (b[3] - b[0]); y = b[4] - v * (b[4] - b[1]); }
                    default -> { z = b[5]; x = b[0] + u * (b[3] - b[0]); y = b[4] - v * (b[4] - b[1]); }
                }
                int k = 3 + c * 5;
                f[k] = x;
                f[k + 1] = y;
                f[k + 2] = z;
                f[k + 3] = tex == null ? 2f / TEX_W : tex[face][0] + u * 12f;
                f[k + 4] = tex == null ? (TEX_H - 0.5f) / TEX_H : tex[face][1] + v * 12f;
            }
            out.add(f);
        }
    }

    /// Draws it turned by `yaw` and seen from a little above (`pitch`), into `out` (`size` by `size`, ARGB, clear
    /// where there's nothing), with `depth` as scratch.
    public void draw(int[] out, float[] depth, int size, float yaw, float pitch, int[] tex, int tw, int th) {
        Arrays.fill(out, 0);
        Arrays.fill(depth, -Float.MAX_VALUE);
        float s = size * FILL / radius, half = size / 2f;
        float cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw), cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        float[] px = new float[4], py = new float[4], pz = new float[4];
        for (int f = 0; f < faces.length; f += STRIDE) {
            for (int c = 0; c < 4; c++) {
                int i = f + 3 + c * 5;
                float x = faces[i], y = faces[i + 1] - midY, z = faces[i + 2] - midZ;
                float x1 = x * cy + z * sy, z1 = -x * sy + z * cy;
                px[c] = half + x1 * s;
                py[c] = half - (y * cp - z1 * sp) * s;
                pz[c] = y * sp + z1 * cp;
            }
            // lit from the upper left, in front
            float nx = faces[f] * cy + faces[f + 2] * sy, nz1 = -faces[f] * sy + faces[f + 2] * cy;
            float ny = faces[f + 1] * cp - nz1 * sp, nz = faces[f + 1] * sp + nz1 * cp;
            if (nz <= 0f) continue;            // facing away
            float light = 0.5f + 0.5f * Math.max(0f, -0.37f * nx + 0.62f * ny + 0.69f * nz);
            triangle(out, depth, size, px, py, pz, f, 0, 1, 2, light, tex, tw, th);
            triangle(out, depth, size, px, py, pz, f, 0, 2, 3, light, tex, tw, th);
        }
    }

    private void triangle(int[] out, float[] depth, int size, float[] px, float[] py, float[] pz, int f, int a, int b, int c,
                          float light, int[] tex, int tw, int th) {
        float d = (px[b] - px[a]) * (py[c] - py[a]) - (px[c] - px[a]) * (py[b] - py[a]);
        if (Math.abs(d) < 1e-6f) return;
        int x0 = Math.max(0, (int) Math.floor(Math.min(px[a], Math.min(px[b], px[c])))), x1 = Math.min(size - 1, (int) Math.ceil(Math.max(px[a], Math.max(px[b], px[c]))));
        int y0 = Math.max(0, (int) Math.floor(Math.min(py[a], Math.min(py[b], py[c])))), y1 = Math.min(size - 1, (int) Math.ceil(Math.max(py[a], Math.max(py[b], py[c]))));
        int ua = f + 6 + a * 5, ub = f + 6 + b * 5, uc = f + 6 + c * 5;
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            float qx = x + 0.5f - px[a], qy = y + 0.5f - py[a];
            float w1 = (qx * (py[c] - py[a]) - (px[c] - px[a]) * qy) / d;
            float w2 = ((px[b] - px[a]) * qy - qx * (py[b] - py[a])) / d;
            if (w1 < 0f || w2 < 0f || w1 + w2 > 1f) continue;
            float z = pz[a] + w1 * (pz[b] - pz[a]) + w2 * (pz[c] - pz[a]);
            int at = y * size + x;
            if (z <= depth[at]) continue;
            float u = faces[ua] + w1 * (faces[ub] - faces[ua]) + w2 * (faces[uc] - faces[ua]);
            float v = faces[ua + 1] + w1 * (faces[ub + 1] - faces[ua + 1]) + w2 * (faces[uc + 1] - faces[ua + 1]);
            int t = tex[Math.max(0, Math.min(th - 1, (int) (v * th))) * tw + Math.max(0, Math.min(tw - 1, (int) (u * tw)))];
            if (t >>> 24 < 26) continue;       // see-through, as in the world
            depth[at] = z;
            out[at] = 0xFF000000 | (int) ((t >> 16 & 0xFF) * light) << 16 | (int) ((t >> 8 & 0xFF) * light) << 8 | (int) ((t & 0xFF) * light);
        }
    }
}
