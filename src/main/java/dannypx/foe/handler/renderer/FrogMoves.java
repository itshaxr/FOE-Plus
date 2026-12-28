package dannypx.foe.handler.renderer;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.definitions.FrogAnimation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;

/**
 * How the 3D frogs move: the game's own frog animations (its walk, jump, croak and tongue), read from the game as it runs
 * and played on our frogs, whose joints are where the game's frog has them. What's added: a jump leans up as it takes off
 * and down as it lands, its feet trail behind it, and its eyes sink in as it blinks, as a frog's do.
 */
final class FrogMoves {
    /// Our parts, and the ones of the game's frog they are.
    private static final List<String> PARTS = List.of("body", "head", "eyes", "throat", "croak", "tongue", "armL", "armR", "handL", "handR",
            "legL", "legR", "footL", "footR", "shinL", "shinR");
    private static final Map<String, Integer> BONES = Map.of("body", 0, "head", 1, "croaking_body", 4, "tongue", 5, "left_arm", 6, "right_arm", 7,
            "left_leg", 10, "right_leg", 11);
    private static final int BODY = 0, HEAD = 1, EYES = 2, THROAT = 3, CROAK = 4, TONGUE = 5, HANDS = 8, LEGS = 10, FEET = 12, SHINS = 14;
    /// Ours is this much bigger than the game's; a pixel in blocks.
    private static final float SIZE = 1.2f / 16f;

    /// Each part's place (pixels), turn (radians) and size, off how it's made, as the game's frog has them (its y goes down).
    private final Vector3f[] place = new Vector3f[PARTS.size()], turn = new Vector3f[PARTS.size()], size = new Vector3f[PARTS.size()];
    private final Quaternionf[] spin = new Quaternionf[PARTS.size()];
    private final Vector3f at = new Vector3f();

    FrogMoves() {
        for (int i = 0; i < PARTS.size(); i++) {
            place[i] = new Vector3f();
            turn[i] = new Vector3f();
            size[i] = new Vector3f();
            spin[i] = new Quaternionf();
        }
    }

    /// Adds an animation as it is `t` seconds in: this much of it (0 to 1), its legs and arms turned this much of the way.
    private void play(AnimationDefinition moves, float t, float much, float limbs) {
        if (much <= 0f) return;
        for (var bone : moves.boneAnimations().entrySet()) {
            Integer part = BONES.get(bone.getKey());
            if (part == null) continue;
            for (AnimationChannel channel : bone.getValue()) {
                Keyframe[] keys = channel.keyframes();
                int from = 0;
                while (from + 1 < keys.length && keys[from + 1].timestamp() < t) from++;
                int to = Math.min(keys.length - 1, from + 1);
                float far = to == from ? 0f : Mth.clamp((t - keys[from].timestamp()) / (keys[to].timestamp() - keys[from].timestamp()), 0f, 1f);
                boolean turns = channel.target() == AnimationChannel.Targets.ROTATION;
                keys[to].interpolation().apply(at, far, keys, from, to, much * (turns && part >= 6 ? limbs : 1f));
                (turns ? turn : channel.target() == AnimationChannel.Targets.POSITION ? place : size)[part].add(at);
            }
        }
    }

    /// This frame's pose. `walk`: how much it's walking, `step` seconds into the walk; `leap` through a jump (0: it isn't
    /// jumping; it crouches until `off` and is down again at `down`); `sat`: seconds, while it's just sitting, else less than 0.
    /// `whole`: the animal, not just its head (whose mouth stays shut).
    void pose(boolean whole, float walk, float step, float leap, float off, float down, double sat, float breath) {
        for (int i = 0; i < PARTS.size(); i++) {
            place[i].zero();
            turn[i].zero();
            size[i].zero();
        }
        size[CROAK].set(-1f);
        play(FrogAnimation.FROG_WALK, step % FrogAnimation.FROG_WALK.lengthInSeconds(), walk, 0.7f);
        if (leap > 0f) {
            if (leap >= off && leap < down) {
                float u = (leap - off) / (down - off), up = ease(0f, 0.14f, u);
                float legs = stretch(u), arms = up * (1f - 0.75f * ease(0.6f, 0.95f, u)), lean = up * (1f - 1.45f * ease(0.15f, 0.95f, u));
                play(FrogAnimation.FROG_JUMP, 0f, 1f, 1f);
                turn[BODY].mul(lean);
                turn[HEAD].x -= turn[BODY].x * 0.35f;
                for (int s = 0; s < 2; s++) {
                    turn[LEGS + s].mul(legs * 1.25f);
                    // (its shins unfold and its feet trail out behind them, and it all folds up again to land)
                    turn[SHINS + s].x -= 1.05f * legs;
                    turn[FEET + s].x += 2.2f * legs;
                    turn[6 + s].mul(arms);
                    place[6 + s].mul(up);
                    turn[HANDS + s].x += 0.55f * arms;
                }
            } else {
                // down on its haunches before it goes, and as it lands
                float deep = leap < off ? (float) Math.sin(Math.PI / 2 * leap / off) : 1f - ease(0f, 1f, (leap - down) / (1f - down));
                place[BODY].y += 0.7f * deep;
                turn[BODY].x += (leap < off ? -0.10f : 0.12f) * deep;
                turn[HEAD].x += (leap < off ? 0.04f : -0.06f) * deep;
            }
        }
        float blink = 0f;
        if (sat >= 0) {
            // a croak now and then, and between those its tongue
            double round = sat % 14.0;
            if (round > 2 && round < 2 + FrogAnimation.FROG_CROAK.lengthInSeconds()) {
                // (its croaking throat is only there while it does)
                size[CROAK].zero();
                play(FrogAnimation.FROG_CROAK, (float) (round - 2), 1f, 1f);
                // (ours hangs under its chin, not up over its mouth)
                place[CROAK].zero();
                float puff = Math.max(0f, size[CROAK].y);
                turn[BODY].x -= 0.05f * puff;
            } else if (whole && round > 9.5 && round < 9.5 + FrogAnimation.FROG_TONGUE.lengthInSeconds()) {
                play(FrogAnimation.FROG_TONGUE, (float) (round - 9.5), 1f, 1f);
                size[TONGUE].mul(1f, 1f, 0.45f);
                size[HEAD].zero();
                turn[HEAD].mul(0.75f);
                blink = 1f;
            }
            double t = sat % 3.7;
            if (t < 0.22) blink = Math.max(blink, (float) Math.sin(Math.PI * t / 0.22));
        }
        if (!whole) turn[BODY].zero();
        place[EYES].y += 1.3f * blink;
        size[EYES].y -= 0.25f * blink;
        size[THROAT].add(0.4f * breath, breath, 0.6f * breath);
        for (int i = 0; i < PARTS.size(); i++) spin[i].rotationZYX(-turn[i].z, -turn[i].y, turn[i].x);
    }

    /// How straight its back legs are, `u` of the way through the air (0 to 1): they push it off, and fold up again to land.
    static float stretch(float u) {
        return ease(0f, 0.28f, u) * (1f - ease(0.5f, 0.88f, u));
    }

    private static float ease(float from, float to, float x) {
        float t = Mth.clamp((x - from) / (to - from), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    /// Puts a part where it is now, turned round its own point (x, y, z). False: it isn't to be seen.
    boolean put(String part, float x, float y, float z, com.mojang.blaze3d.vertex.PoseStack pose) {
        int i = PARTS.indexOf(part);
        if (i < 0) return true;
        Vector3f s = size[i], p = place[i];
        if (s.x <= -0.98f && s.y <= -0.98f) return false;
        pose.translate(x + p.x * SIZE, y - p.y * SIZE, z - p.z * SIZE);
        pose.mulPose(spin[i]);
        if (s.x != 0f || s.y != 0f || s.z != 0f) pose.scale(1f + s.x, 1f + s.y, 1f + s.z);
        pose.translate(-x, -y, -z);
        return true;
    }
}
