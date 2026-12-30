package dannypx.foe.handler.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;
import org.joml.Matrix4f;
import com.mojang.math.Axis;
import dannypx.foe.helper.BobberMesh;
import dannypx.foe.type.BobberModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/** The bobber models, drawn at a bobber in the world. */
public final class BobberModels {
    private BobberModels() {}

    private static final Map<BobberModel, Optional<BobberMesh>> meshes = new EnumMap<>(BobberModel.class);

    /// The model's faces, or null for Off or one that couldn't be read (the bobber shows, then).
    public static BobberMesh mesh(BobberModel model) {
        if (model == null || model == BobberModel.OFF) return null;
        return meshes.computeIfAbsent(model, m -> {
            try (InputStream in = BobberModels.class.getResourceAsStream(m.meshPath())) {
                if (in == null) return Optional.empty();
                BobberMesh mesh = BobberMesh.read(in);
                return mesh.faces.length == 0 ? Optional.empty() : Optional.of(mesh);
            } catch (Exception e) {
                dannypx.foe.helper.Safe.report("BobberModels.mesh", e);
                return Optional.empty();
            }
        }).orElse(null);
    }

    /// Draws it, turned this far round (radians). False when there's no model to draw.
    public static boolean submit(BobberModel model, PoseStack poseStack, SubmitNodeCollector collector, int light, float turn) {
        BobberMesh mesh = mesh(model);
        if (mesh == null) return false;
        poseStack.pushPose();
        turn(poseStack, turn);
        // outsides only: a flat piece's two sides are in the same place, and would flicker
        faces(poseStack, collector, RenderTypes.entityCutoutCull(model.texture()), light, mesh.faces);
        poseStack.popPose();
        return true;
    }

    /// Turns what's drawn next this far round (radians).
    public static void turn(PoseStack poseStack, float turn) {
        if (turn != 0f) poseStack.rotate(Axis.YP.rotation(turn));
    }

    /// The quarter turn that looks back at someone looking this way (degrees, as the game has it): square with the blocks.
    public static float square(float casterYaw) {
        double yaw = Math.toRadians(casterYaw);
        return (float) (Math.round(Math.atan2(Math.sin(yaw), -Math.cos(yaw)) / (Math.PI / 2)) * (Math.PI / 2));
    }

    /// The turn that looks from the bobber to its caster (`x` and `z`: how far off they are), or `rest` right on top of it.
    public static float towards(double x, double z, float rest) {
        return x * x + z * z > 0.01 ? (float) Math.atan2(x, z) : rest;
    }

    /// The corner being drawn (only ever used on the game's own thread).
    private static final Vector3f CORNER = new Vector3f();

    /// Draws these faces (BobberMesh's numbers).
    public static void faces(PoseStack poseStack, SubmitNodeCollector collector, net.minecraft.client.renderer.rendertype.RenderType type, int light, float[] f) {
        collector.submitCustomGeometry(poseStack, type, (pose, vc) -> {
            long measured = dannypx.foe.handler.logic.FoeProfiler.mark();
            // (the same sums as the game's own addVertex(pose, ...) and setNormal(pose, ...), with one vector for all of
            // them: those make two for every corner, over a megabyte a frame with a crowd of 3D pets about)
            Matrix4f place = pose.pose();
            for (int i = 0; i < f.length; i += BobberMesh.STRIDE) {
                Vector3f v = pose.transformNormal(f[i], f[i + 1], f[i + 2], CORNER);
                float nx = v.x, ny = v.y, nz = v.z;
                for (int c = i + 3; c < i + BobberMesh.STRIDE; c += 5) {
                    place.transformPosition(f[c], f[c + 1], f[c + 2], v);
                    vc.addVertex(v.x, v.y, v.z, -1, f[c + 3], f[c + 4], OverlayTexture.NO_OVERLAY, light, nx, ny, nz);
                }
            }
            dannypx.foe.handler.logic.FoeProfiler.end("3D shapes", measured);
        });
    }
}
