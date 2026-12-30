package dannypx.foe.handler.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.logic.FoeProfiler;
import dannypx.foe.handler.logic.InventoryHandler;
import dannypx.foe.helper.BobberMesh;
import dannypx.foe.helper.Safe;
import dannypx.foe.interfaces.IEntityIdHolder;
import dannypx.foe.item.PetTagObject;
import dannypx.foe.item.ValidateItem;
import dannypx.foe.type.Pet3DStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The pets that follow players, in 3D (O → My look → 3D Pets). The server shows a pet as a player head an unseen armor
 * stand holds. A head is told by its own texture, so a pet wearing a skin (another texture), or one with no model yet, is
 * left as it is. The 3D head goes exactly where the head was; the whole animal stands on the ground under it, looking
 * the same way, and gets along its own way: a hop, a trot, a frog's leap, a bird
 * flying (one from the sea swims through the air). Only drawn on your screen.
 */
public final class Pet3D {
    private Pet3D() {}

    /// A pet there's a model of: its file, whether it's a skin, its name.
    public record Made(String file, boolean skin, String name) {}

    /// The pets there are models of (pets3d/pets.txt), by their head's texture (as the game names it: "skins/" and this).
    /// A head that isn't here, a new pet's or a new skin's, is never touched.
    private static volatile Map<String, Made> bySkin = null;

    private static Map<String, Made> bySkin() {
        Map<String, Made> read = bySkin;
        if (read != null) return read;
        Map<String, Made> out = new java.util.LinkedHashMap<>();
        try (InputStream in = Pet3D.class.getResourceAsStream("/assets/" + FishOnMCExtras.MOD_ID + "/pets3d/pets.txt")) {
            if (in != null) for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String[] p = line.trim().split(" +", 4);
                if (p.length == 4 && !line.startsWith("#")) out.put(p[0], new Made(p[1], p[2].equals("skin"), p[3]));
            }
        } catch (Exception e) {
            Safe.report("Pet3D.pets", e);
        }
        return bySkin = out;
    }

    /// Every pet and skin with a model, in order.
    public static List<Made> made() {
        return List.copyOf(bySkin().values());
    }

    /// The model for a pet item: by its head's texture, else the one with just that name. Null: none (a new pet or skin).
    public static String fileOf(net.minecraft.world.item.ItemStack head, String name) {
        var profile = head == null ? null : head.get(net.minecraft.core.component.DataComponents.PROFILE);
        if (profile != null) for (var p : profile.partialProfile().properties().get("textures")) try {
            String json = new String(java.util.Base64.getDecoder().decode(p.value()), StandardCharsets.UTF_8);
            String url = com.google.gson.JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN").get("url").getAsString();
            Made made = bySkin().get(com.google.common.hash.Hashing.sha1().hashUnencodedChars(url.substring(url.lastIndexOf('/') + 1)).toString());
            if (made != null) return made.file;
        } catch (RuntimeException ignored) {
            // (a texture written some other way: by its name)
        }
        for (Made m : bySkin().values()) if (m.name.equalsIgnoreCase(name)) return m.file;
        return null;
    }

    //region The models
    /// A part of a model: the point it turns round, its faces in the pet's own skin and in its fur, and what's on it.
    /// `bulbs`: the lights in one group along a string of them (0-3; -1: it isn't lights), as they are lit or out.
    private record Part(String name, float x, float y, float z, float[] skin, float[] fur, String on, List<Part> held, int bulbs, boolean lit) {}

    /// How a whole animal gets about.
    private enum Move { HOP, TROT, SWIM, SWIMUP, PADDLE, FLY, LEAP }

    /// A model: how it moves (and how high it hops, 1 the usual), the parts that aren't on another, and its fur's picture.
    /// A bird's (move "fly", or "head" with the same numbers): how fast it beats its wings (1: an eagle), how far they're
    /// tilted when folded, and how far it leans forward in the air (degrees).
    /// `frog`: its joints are the game's frog's (it has a throat to croak with), so it moves as that does.
    private record Model(Move move, float high, List<Part> parts, Identifier fur, float beat, float tilt, float lean, boolean frog) {}

    private static final Model NONE = new Model(Move.HOP, 1f, List.of(), null, 0f, 0f, 0f, false);
    private static final Map<String, Model> MODELS = new java.util.concurrent.ConcurrentHashMap<>();

    /// Reads them all as the game starts, off its own thread (2 MB of text), so the first time you meet a pet there's
    /// no hitch.
    public static void ready() {
        for (Made m : bySkin().values()) {
            model(m.file);
            model(m.file + "_head");
        }
    }

    /// A model by its file (no parts: it couldn't be read, and the head shows).
    private static Model model(String file) {
        return MODELS.computeIfAbsent(file, f -> {
            List<Part> all = new ArrayList<>();
            Move move = Move.HOP;
            float high = 1f;
            float[] wings = {0f, 0f, 0f};
            try (InputStream in = Pet3D.class.getResourceAsStream("/assets/" + FishOnMCExtras.MOD_ID + "/pets3d/" + f + ".txt")) {
                if (in == null) return NONE;
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                String[] head = null;
                List<float[]> skin = new ArrayList<>(), fur = new ArrayList<>();
                for (String line; (line = r.readLine()) != null; ) {
                    if (line.startsWith("#") || line.isBlank()) continue;
                    String[] p = line.trim().split(" +");
                    if (p[0].equals("move")) {
                        if (!p[1].equals("head")) move = Move.valueOf(p[1].toUpperCase(java.util.Locale.ROOT));
                        if (p.length > 4) for (int i = 0; i < 3; i++) wings[i] = Float.parseFloat(p[i + 2]);
                        else if (p.length > 2) high = Float.parseFloat(p[2]);
                        continue;
                    }
                    if (p[0].equals("part")) {
                        if (head != null) all.add(part(head, skin, fur));
                        head = p;
                        skin.clear();
                        fur.clear();
                        continue;
                    }
                    float[] face = new float[BobberMesh.STRIDE];
                    for (int i = 0; i < face.length; i++) face[i] = Float.parseFloat(p[i + 1]);
                    (p[0].equals("s") ? skin : fur).add(face);
                }
                if (head != null) all.add(part(head, skin, fur));
            } catch (Exception e) {
                Safe.report("Pet3D.model", e);
                return NONE;
            }
            // each on the part it's held by
            List<Part> top = new ArrayList<>();
            for (Part p : all) {
                Part on = null;
                for (Part q : all) if (q != p && q.name.equals(p.on)) on = q;
                (on == null ? top : on.held).add(p);
            }
            return new Model(move, high, top, Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/entity/pets3d/" + f + ".png"), wings[0], wings[1], wings[2],
                    all.stream().anyMatch(p -> p.name.equals("croak")));
        });
    }

    private static Part part(String[] p, List<float[]> skin, List<float[]> fur) {
        // ("lit0head", "out3body")
        int bulbs = (p[1].startsWith("lit") || p[1].startsWith("out")) && p[1].length() > 3 && Character.isDigit(p[1].charAt(3)) ? p[1].charAt(3) - '0' : -1;
        return new Part(p[1], Float.parseFloat(p[2]), Float.parseFloat(p[3]), Float.parseFloat(p[4]), flat(skin), flat(fur),
                p.length > 5 ? p[5] : "-", new ArrayList<>(), bulbs, p[1].startsWith("lit"));
    }

    private static float[] flat(List<float[]> faces) {
        float[] all = new float[faces.size() * BobberMesh.STRIDE];
        for (int i = 0; i < faces.size(); i++) System.arraycopy(faces.get(i), 0, all, i * BobberMesh.STRIDE, BobberMesh.STRIDE);
        return all;
    }
    //endregion

    //region Which pet
    /// What holds the item being drawn now: an armor stand or a floating item in the world, else null.
    private static EntityRenderState holder = null;

    public static void on(EntityRenderState state) {
        holder = state;
    }

    /// The same for a head worn by an armor stand.
    public static boolean worn(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector collector, int light) {
        on(state);
        // where a head sits on a head: from its middle and turned since 26, from its corner before (which draw goes by)
        pose.pushPose();
        pose.scale(1f, -1f, -1f);
        pose.translate(-0.5, 0.0, -0.5);
        try {
            return draw(Minecraft.getInstance().playerSkinRenderCache().getOrDefault(state.wornHeadProfile).playerSkin(), pose, collector, light);
        } finally {
            pose.popPose();
            on(null);
        }
    }

    private static org.joml.Matrix4fc turn;

    /// What the item being drawn was turned by, from its own file (ItemLayerMixin).
    public static void turned(org.joml.Matrix4fc by) {
        turn = by;
    }

    /// The same for a head in a hand, without the turn its item's file gives it.
    public static boolean inHand(PlayerSkin head, PoseStack pose, SubmitNodeCollector collector, int light) {
        if (holder == null) return false;
        pose.pushPose();
        if (turn != null) pose.last().mulPose(turn.invert(new org.joml.Matrix4f()));
        try {
            return draw(head, pose, collector, light);
        } finally {
            pose.popPose();
        }
    }

    /// Draws the pet with this head in 3D. False: it's not one (or 3D pets are off), and its head shows. `pose` is where
    /// that head would be drawn: half a block each way, its middle at 0.5 0.25 0.5, its front to +z.
    public static boolean draw(PlayerSkin head, PoseStack pose, SubmitNodeCollector collector, int light) {
        EntityRenderState of = holder;
        if (of == null || head == null) return false;
        long measured = FoeProfiler.mark();
        try {
            // (FishOnMC has 3D pets of its own: the server's are the only ones, then)
            if (dannypx.foe.handler.logic.ServerLooks.pets()) return false;
            if (!ConnectionHandler.instance().isOnServer() || !Configs.mainConfig.enableMod.get()) return false;
            Pet3DStyle style = Configs.rendererConfig.pets3d.get();
            if (style == Pet3DStyle.OFF) return false;
            Identifier skin = head.body().texturePath();
            String path = skin.getPath();
            if (!path.startsWith("skins/")) return false;   // (still loading)
            Made made = bySkin().get(path.substring(6));
            if (made == null) {
                Pets3DMissing.saw(of, path.substring(6));
                return false;
            }
            Follower pet = follower(((IEntityIdHolder) of).foe$entityId());
            if (Configs.rendererConfig.pets3dMine.get() && !pet.mine()) {
                pet.drop = Double.NaN;
                return false;
            }
            String file = style == Pet3DStyle.HEAD ? made.file + "_head" : made.file;
            Model model = model(file);
            if (model.parts.isEmpty()) return false;
            Look look = new Look(skin, model.fur, light, lights(pet.id));
            pet.moved(of.x, of.y, of.z);
            if (style == Pet3DStyle.HEAD) {
                Matrix4f m = pose.last().pose();
                Vector3f mid = m.transformPosition(new Vector3f(0.5f, 0.25f, 0.5f)), front = m.transformDirection(new Vector3f(0f, 0f, 1f));
                Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
                pet.trailAt(camera.x + mid.x, camera.y + mid.y, camera.z + mid.z, front.length(), camera.y + mid.y, front.x, front.z);
                if (model.beat > 0f) pet.wings(model.beat, false);
                if (model.frog) {
                    pet.frogs(false);
                    for (Part p : model.parts) submit(p, pose, collector, look, null, pet.frog);
                } else for (Part p : model.parts) submit(p, pose, collector, look, part -> pet.headTurn(part, model));
            } else animal(pet, model, pose, collector, look);
            return true;
        } catch (Throwable t) {
            if (t instanceof VirtualMachineError e) throw e;
            Safe.report("Pet3D.draw", t);
            return false;
        } finally {
            FoeProfiler.end("3D pets", measured);
        }
    }
    //endregion

    //region Drawing
    /// The textures and the light a pet's drawn with, and which groups of its lights are on (a bit each).
    private record Look(Identifier skin, Identifier fur, int light, int lights) {}

    /// A string of lights' show, twelve seconds round: every other one, swapping; two running along it; coming on group by
    /// group; and all of them flashing. Which of the four groups are on now (a bit each).
    static int lights(int id) {
        double t = (System.nanoTime() / 1e9 + id * 0.37) % 12;
        if (t < 4) return (int) (t / 0.5) % 2 == 0 ? 0b0101 : 0b1010;
        if (t < 7.5) {
            int at = (int) ((t - 4) / 0.175) % 4;
            return 1 << at | 1 << (at + 1) % 4;
        }
        if (t < 10) return (1 << Math.min(4, 1 + (int) ((t - 7.5) / 0.4))) - 1;
        return (int) ((t - 10) / 0.25) % 2 == 0 ? 0 : 0b1111;
    }

    /// How far a part's turned (degrees): its front up, to its left, and rolled over to its left side.
    private record Turn(float up, float left, float roll) {}

    private static final Turn STILL = new Turn(0f, 0f, 0f);

    /// A part and what's on it, each turned round its own point.
    private static void submit(Part p, PoseStack pose, SubmitNodeCollector collector, Look look, java.util.function.Function<String, Turn> turns) {
        submit(p, pose, collector, look, turns, null);
    }

    /// (a frog's parts are where the game's own frog has them)
    private static void submit(Part p, PoseStack pose, SubmitNodeCollector collector, Look look, java.util.function.Function<String, Turn> turns, FrogMoves frog) {
        if (p.bulbs >= 0) {
            if ((look.lights >> p.bulbs & 1) == 1 != p.lit) return;
            // (one that's lit shines, however dark it is)
            if (p.lit) look = new Look(look.skin, look.fur, net.minecraft.util.LightCoordsUtil.FULL_BRIGHT, look.lights);
        }
        pose.pushPose();
        if (frog != null && !frog.put(p.name, p.x, p.y, p.z, pose)) {
            pose.popPose();
            return;
        }
        Turn t = frog != null ? STILL : turns.apply(p.name);
        if (t != STILL) {
            pose.translate(p.x, p.y, p.z);
            if (t.left != 0f) pose.rotate(Axis.YP.rotationDegrees(t.left));
            if (t.up != 0f) pose.rotate(Axis.XP.rotationDegrees(-t.up));
            if (t.roll != 0f) pose.rotate(Axis.ZP.rotationDegrees(t.roll));
            pose.translate(-p.x, -p.y, -p.z);
        }
        if (p.skin.length > 0) BobberModels.faces(pose, collector, RenderTypes.entityCutoutCull(look.skin), look.light, p.skin);
        if (p.fur.length > 0) BobberModels.faces(pose, collector, RenderTypes.entityCutoutCull(look.fur), look.light, p.fur);
        for (Part q : p.held) submit(q, pose, collector, look, turns, frog);
        pose.popPose();
    }

    /// The whole animal, looking the way its head does: on the ground under where that would be, or (one that swims) in the
    /// air where it is.
    private static void animal(Follower pet, Model model, PoseStack head, SubmitNodeCollector collector, Look look) {
        Matrix4f m = head.last().pose();
        Vector3f mid = m.transformPosition(new Vector3f(0.5f, 0.25f, 0.5f)), front = m.transformDirection(new Vector3f(0f, 0f, 1f)),
                tall = m.transformDirection(new Vector3f(0f, 1f, 0f));
        float size = tall.length();
        Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
        pet.looks(front.x, front.z);
        boolean swims = model.move == Move.SWIM || model.move == Move.SWIMUP || model.move == Move.PADDLE, hops = model.move == Move.HOP;

        boolean bird = model.move == Move.FLY, frog = model.move == Move.LEAP;
        if (bird) pet.wings(model.beat, true);
        Vector3f own = new Vector3f(mid);
        if (frog) {
            pet.leap();
            // (it's drawn where its leap has it, not sliding along the ground under it)
            mid.add(pet.goX * pet.ahead, 0f, pet.goZ * pet.ahead);
        }
        pet.ground(camera.x + mid.x, camera.y + mid.y, camera.z + mid.z, size);
        float air = hops ? pet.air() : bird ? pet.fly : frog ? Math.min(1f, pet.leapUp * 1.6f) : 0f, y = (float) (pet.floor - camera.y);
        PoseStack pose = new PoseStack();
        if (pet.stands && Minecraft.getInstance().options.entityShadows().get()) {
            pose.pushPose();
            pose.translate(mid.x, y, mid.z);
            shadow(pet, camera.x + mid.x, pet.floor, camera.z + mid.z, (swims ? 0.36f : 0.42f) * size * (1f - 0.3f * air), pose, collector);
            pose.popPose();
        }
        // (where its trail goes: a swimmer is where its head was, the others are down by the ground, or up in a leap)
        pet.trailAt(camera.x + own.x, camera.y + own.y, camera.z + own.z, size,
                swims ? camera.y + mid.y : pet.floor + (MIDDLE + (bird ? 0.4f * pet.fly : frog ? pet.leapUp : 0f)) * size, front.x, front.z);
        if (swims) {
            pose.translate(mid.x, mid.y + 0.03f * size * (float) Math.sin(pet.swum * 0.8), mid.z);
            pose.rotate(Axis.YP.rotation(pet.yaw));
            pose.rotate(Axis.ZP.rotationDegrees(3f * (float) Math.sin(pet.swum * 0.5)));
            pose.scale(size, size, size);
            for (Part p : model.parts) submit(p, pose, collector, look, part -> pet.swimTurn(part, model.move));
            return;
        }
        if (bird) {
            bird(pet, model, pose, collector, look, mid, y, size);
            return;
        }
        if (frog) {
            frog(pet, model, pose, collector, look, mid, y, size);
            return;
        }
        float lift = hops ? air * pet.high * model.high : 0.07f * Math.abs((float) Math.sin(Math.PI * 2 * pet.step)) * pet.walk;
        pose.translate(mid.x, y + lift * size, mid.z);
        pose.rotate(Axis.YP.rotation(pet.yaw));
        // a little squash as it lands, and breathing while it sits
        float squash = hops ? pet.squash() : pet.breath() * (1f - pet.walk);
        pose.scale(size * (1f + squash * 0.5f), size * (1f - squash), size * (1f + squash * 0.5f));
        // its front up as it takes off, down as it lands
        float swing = pet.swing(), tilt = hops ? 13f * swing : 2.5f * pet.walk * (float) Math.sin(Math.PI * 4 * pet.step);
        pose.translate(0f, 0.25f, 0f);
        pose.rotate(Axis.XP.rotationDegrees(-tilt));
        pose.translate(0f, -0.25f, 0f);
        for (Part p : model.parts) submit(p, pose, collector, look, part -> hops ? pet.hopTurn(part, tilt) : pet.trotTurn(part, tilt));
    }

    /// The middle of an animal, off the ground (for one of size 1).
    private static final float MIDDLE = 0.4f;
    /// How far from a pet its trail is sent at most: sideways, and over or under its head (real ones come within 0.03 of
    /// it; a totem's or a villager's sparks near a pet don't).
    private static final double TRAIL_NEAR = 0.8, TRAIL_OVER = 0.5;
    /// The kinds of particles written to the log this session (each once), to see from a log how a trail was taken.
    private static final java.util.Set<String> TRAILS = new java.util.HashSet<>();

    /// Where the particles the server sent go when they're a 3D pet's trail (null: they're not, and stay). It sends a
    /// trail from the unseen stand holding the pet, which is to one side of it: how far that is gets learned from the
    /// trail itself and taken off, so it comes from right behind the pet. And it sends it at head height: a whole
    /// animal on the ground has it come down to it, one that swims keeps it up there.
    public static Vec3 trail(net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket sent) {
        if (FOLLOWERS.isEmpty() || dannypx.foe.handler.logic.ServerLooks.pets() || Configs.rendererConfig.pets3d.get() == Pet3DStyle.OFF || !ConnectionHandler.instance().isOnServer()
                || !Configs.mainConfig.enableMod.get()) return null;
        var level = Minecraft.getInstance().level;
        // (a burst over a wide area isn't a trail)
        if (level == null || Math.max(sent.xDist(), sent.zDist()) > 0.8f) return null;
        Follower of = null;
        double best = TRAIL_NEAR, headX = 0, headY = 0, headZ = 0;
        for (Follower pet : FOLLOWERS.values()) {
            if (Double.isNaN(pet.drop)) continue;
            Entity e = level.getEntity(pet.id);
            if (e == null) continue;
            // (where the server has it now: it's drawn a little behind that)
            Vec3 at = e.getPositionCodec().getBase();
            if (Math.abs(sent.y() - at.y - pet.headUp) > TRAIL_OVER) continue;
            double far = Math.min(Math.hypot(sent.x() - at.x, sent.z() - at.z),
                    Math.hypot(sent.x() - at.x - pet.headX, sent.z() - at.z - pet.headZ));
            if (far < best) {
                best = far;
                of = pet;
                headX = at.x + pet.headX; headY = at.y + pet.headUp; headZ = at.z + pet.headZ;
            }
        }
        if (of == null) return null;
        // how far ahead of the pet, and to its left, this one is; and how far they are on the whole
        double dx = sent.x() - headX, dz = sent.z() - headZ, ahead = dx * of.frontX + dz * of.frontZ, left = dx * of.frontZ - dz * of.frontX;
        of.trails = Math.min(of.trails + 1, 40);
        of.trailAhead += (ahead - of.trailAhead) / of.trails;
        of.trailLeft += (left - of.trailLeft) / of.trails;
        double back = -Math.max(0, of.trailAhead), side = -of.trailLeft;
        double over = sent.y() - headY, y = of.drop < 0.15 ? sent.y() : headY - of.drop + Mth.clamp(over, -0.25 * of.size, 0.25 * of.size);
        if (of.trails == 25 && TRAILS.size() < 24) {
            String kind = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(sent.particle().getType()));
            if (TRAILS.add(kind)) FishOnMCExtras.LOGGER.info(String.format(java.util.Locale.ROOT,
                    "3D Pets: trail %s, sent %.2f to the pet's left and %.2f ahead of it (its stand is %.2f and %.2f), %.2f over its head; down %.2f", kind, of.trailLeft, of.trailAhead,
                    -of.headX * of.frontZ + of.headZ * of.frontX, -of.headX * of.frontX - of.headZ * of.frontZ, over, sent.y() - y));
        }
        return new Vec3(sent.x() + of.frontX * back + of.frontZ * side, y, sent.z() + of.frontZ * back - of.frontX * side);
    }

    /// A bird: flying after you, or on the ground, walking and sitting, its wings folded.
    private static void bird(Follower pet, Model model, PoseStack pose, SubmitNodeCollector collector, Look look, Vector3f mid, float y, float size) {
        float step = (float) Math.sin(Math.PI * 2 * pet.step) * pet.walk * (1f - pet.fly);
        // it rises on each beat down and sinks on the way up
        float lift = pet.fly * (0.4f + 0.035f * pet.flap * (float) Math.cos(pet.beat)) + 0.03f * Math.abs(step);
        pose.translate(mid.x, y + lift * size, mid.z);
        pose.rotate(Axis.YP.rotation(pet.yaw));
        float breath = pet.breath() * (1f - pet.walk) * (1f - pet.fly);
        pose.scale(size * (1f + breath * 0.5f), size * (1f - breath), size * (1f + breath * 0.5f));
        // leaning into it as it flies, waddling as it walks
        float tilt = -model.lean * pet.fly;
        pose.translate(0f, 0.25f, 0f);
        pose.rotate(Axis.ZP.rotationDegrees(5f * step - pet.bank * pet.fly));
        pose.rotate(Axis.XP.rotationDegrees(-tilt));
        pose.translate(0f, -0.25f, 0f);
        for (Part p : model.parts) submit(p, pose, collector, look, part -> pet.birdTurn(part, model));
    }

    /// A frog: long leaps when you're on the move, the game's own frog walk when you're slow, and sitting, croaking now
    /// and then ({@link FrogMoves}).
    private static void frog(Follower pet, Model model, PoseStack pose, SubmitNodeCollector collector, Look look, Vector3f mid, float y, float size) {
        pet.frogs(true);
        pose.translate(mid.x, y + pet.leapUp * size, mid.z);
        pose.rotate(Axis.YP.rotation(pet.yaw));
        float squash = pet.leapSquash + pet.breath() * (1f - pet.walk);
        pose.scale(size * (1f + squash * 0.5f), size * (1f - squash), size * (1f + squash * 0.5f));
        pose.translate(0f, 0.2f, 0f);
        pose.rotate(Axis.XP.rotationDegrees(-pet.leapTilt));
        pose.translate(0f, -0.2f, 0f);
        for (Part p : model.parts) submit(p, pose, collector, look, null, pet.frog);
    }

    /// The game's round shadow, on the full blocks under it.
    private static void shadow(Follower pet, double x, double y, double z, float radius, PoseStack pose, SubmitNodeCollector collector) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        List<EntityRenderState.ShadowPiece> on = new ArrayList<>(4);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int floor = Mth.floor(y - 0.01);
        for (int bx = Mth.floor(x - radius); bx <= Mth.floor(x + radius); bx++) for (int bz = Mth.floor(z - radius); bz <= Mth.floor(z + radius); bz++) {
            at.set(bx, floor, bz);
            BlockState under = level.getBlockState(at);
            if (!under.isCollisionShapeFullBlock(level, at)) continue;
            on.add(new EntityRenderState.ShadowPiece((float) (bx - x), (float) (floor + 1 - y), (float) (bz - z), under.getShape(level, at), 0.32f));
        }
        if (!on.isEmpty()) collector.submitShadow(pose, radius, on);
    }
    //endregion

    //region How each one moves
    private static final Map<Integer, Follower> FOLLOWERS = new HashMap<>();
    private static long tidied = 0L;
    static { dannypx.foe.handler.logic.MemoryGuard.register("pets3d", FOLLOWERS::size, FOLLOWERS::clear); }

    private static Follower follower(int id) {
        long now = System.nanoTime();
        // (the ones not seen for a while are gone)
        if (now - tidied > 5_000_000_000L) {
            tidied = now;
            // (kept a while when you look away: its trail still goes where it is)
            FOLLOWERS.values().removeIf(f -> now - f.at > 30_000_000_000L);
        }
        return FOLLOWERS.computeIfAbsent(id, Follower::new);
    }

    /// One pet: how fast it goes, how far through a hop it is, which way it looks and what it stands on.
    private static final class Follower {
        final int id;
        long at = System.nanoTime();
        private boolean seen = false;
        private double x, y, z;
        private float speed = 0f, dt = 0f;
        /// Which way it's going.
        private float goX = 0f, goZ = 0f;
        /// Through a hop: 0 to 1, in the air until AIR. How high this one goes (blocks, for a pet of size 1).
        private float hop = 0f;
        float high = 0.2f;
        float yaw = 0f;
        private boolean looked = false;
        double floor = 0;
        boolean stands = false;
        private boolean grounded = false;
        private double floorAt = 0;
        private boolean water = false;
        private long groundAt = 0L, mineAt = 0L;
        private double groundX, groundY, groundZ;
        private boolean mine = false;

        private static final float AIR = 0.72f;

        /// For its trail: where its head is off the stand that holds it, how far under that its middle is drawn (not a
        /// number: it isn't drawn as the whole animal), and its size.
        double headX, headUp, headZ, drop = Double.NaN;
        float size = 1f;

        /// Which way it looks (a length of 1), how far to its left and ahead of it its trail is sent, and how many that's from.
        double frontX = 0, frontZ = 1, trailLeft = 0, trailAhead = 0;
        int trails = 0;

        void trailAt(double hx, double hy, double hz, float size, double middle, double fx, double fz) {
            double long_ = Math.hypot(fx, fz);
            if (long_ > 1e-4) { frontX = fx / long_; frontZ = fz / long_; }
            headX = hx - x; headUp = hy - y; headZ = hz - z;
            drop = hy - middle;
            this.size = size;
        }

        Follower(int id) {
            this.id = id;
        }

        /// Where it is this frame.
        void moved(double nx, double ny, double nz) {
            long now = System.nanoTime();
            dt = Math.min(0.1f, (now - at) / 1e9f);
            boolean gone = now - at > 1_000_000_000L;
            at = now;
            double far = Math.sqrt((nx - x) * (nx - x) + (nz - z) * (nz - z));
            if (!seen || gone || far > 3 || Math.abs(ny - y) > 4) {
                // just here, or moved there at once: no hopping across, and it stands there straight away
                speed = goX = goZ = 0f;
                hop = 0f;
                looked = grounded = false;
                groundAt = 0L;
            } else if (dt > 0f) {
                float soon = 1f - (float) Math.exp(-dt * 9f);
                speed += ((float) far / dt - speed) * soon;
                if (far > 0.0005) {
                    goX += ((float) ((nx - x) / far) - goX) * soon;
                    goZ += ((float) ((nz - z) / far) - goZ) * soon;
                }
            }
            seen = true;
            x = nx; y = ny; z = nz;
            // (a frog crawls until you're properly walking)
            boolean going = speed > (leaps ? 1.5f : 0.4f) && stands;
            steps(speed > 0.4f);
            if (going || hop > 0f) {
                float was = hop;
                if (was == 0f) high = Mth.clamp(0.14f + 0.035f * speed, 0.14f, 0.36f);
                hop += dt * (leaps ? leapRate() : Mth.clamp(1.3f + 0.35f * speed, 1.5f, 3.6f));
                if (hop >= 1f) {
                    // (one it's in is always finished: it never stops in the air)
                    hop = going ? hop % 1f : 0f;
                    high = Mth.clamp(0.14f + 0.035f * speed, 0.14f, 0.36f);
                }
            }
        }

        /// Through its steps (a trot: 0 to 1, all four feet), how much it's walking (0 sitting, 1 going), and how far it's swum.
        float step = 0f, walk = 0f;
        double swum = 0;

        private void steps(boolean going) {
            walk += ((going ? 1f : 0f) - walk) * (1f - (float) Math.exp(-dt * 7f));
            if (walk < 0.01f) walk = 0f;
            if (walk > 0f) step = (step + dt * Mth.clamp(0.9f + 0.4f * speed, 1.1f, 3.2f)) % 1f;
            else step = 0f;
            swum += dt * Mth.clamp(2.2f + 1.3f * speed, 2.2f, 11f);
            // (kept small: a big number moves in jumps)
            if (swum > 6283.185307179586) swum -= 6283.185307179586;
        }

        /// A bird: how much it's flying (0 on the ground, 1 in the air), where in a beat its wings are, how hard they beat
        /// (less as it glides), how far they're open, and how far it leans into a turn (degrees).
        float fly = 0f, flap = 1f, open = 0f, bank = 0f;
        double beat = 0;
        private boolean flying = false, whole = true;
        private float yawWas = 0f;

        /// `whole`: the animal flies when you're on the move (its head alone only flutters).
        void wings(float rate, boolean whole) {
            this.whole = whole;
            // (it doesn't change its mind at each little stop, and one with nothing under it is in the air anyway)
            flying = !stands && whole && grounded || speed > (flying ? 0.9f : 1.9f);
            float to = flying ? 1f : 0f;
            fly += (to - fly) * (1f - (float) Math.exp(-dt * (flying ? 6f : 4.5f)));
            if (Math.abs(to - fly) < 0.004f) fly = to;
            // wings open first to take off, and fold last once it's down
            float wide = flying ? 1f : Math.min(1f, fly * 1.6f);
            open += (wide - open) * (1f - (float) Math.exp(-dt * 9f));
            if (open < 0.004f && wide == 0f) open = 0f;
            // big birds beat a while, then glide; quick ones never do
            double t = at / 1e9 * 0.95 + id * 1.3;
            float glide = rate > 1.3f || fly < 0.95f ? 0f : Mth.clamp((float) Math.sin(t) * 3f - 1.2f, 0f, 1f);
            flap += (1f - 0.86f * glide - flap) * (1f - (float) Math.exp(-dt * 5f));
            // (harder to get up; slower while gliding)
            beat += dt * 13.5 * rate * (1.0 + 0.35 * (flying ? 1f - fly : 0f)) * (0.45 + 0.55 * flap);
            if (beat > 6283.185307179586) beat -= 6283.185307179586;
            float turned = (float) Math.toDegrees(Math.atan2(Math.sin(yaw - yawWas), Math.cos(yaw - yawWas)));
            yawWas = yaw;
            float lean = dt > 0f ? Mth.clamp(turned / dt * 0.12f, -22f, 22f) : 0f;
            bank += (lean - bank) * (1f - (float) Math.exp(-dt * 5f));
        }

        /// A bird's parts. Its wings are made folded: the arm rolls out from the shoulder and beats, the wrist bends a little
        /// behind it, and the hand swings out from over the arm (half in again on the way up).
        Turn birdTurn(String part, Model m) {
            int s = part.endsWith("L") ? 1 : -1;
            if (part.startsWith("wing")) {
                // (sitting, it settles them now and then)
                float shuffle = fly == 0f ? Math.max(0f, twitch(part)) * 0.7f : 0f;
                if (open == 0f && shuffle == 0f) return STILL;
                float beats = 38f * flap * (float) Math.sin(beat) + 9f * (1f - flap);
                // (near the ground they can't go down so far)
                if (whole && beats < 0f) beats *= 0.35f + 0.65f * fly;
                return new Turn(m.lean * open, -s * (m.tilt + 4f) * open, s * (open * (90f + beats) + shuffle));
            }
            if (part.startsWith("wrist")) return open == 0f ? STILL : new Turn(0f, 0f, s * open * flap * 22f * (float) Math.sin(beat - 1.1));
            if (part.startsWith("hand")) return open == 0f ? STILL : new Turn(open * (90f - 26f * flap * Math.max(0f, (float) Math.cos(beat))), 0f, 0f);
            float step = walk * (1f - fly) * (float) Math.sin(Math.PI * 2 * this.step);
            return switch (part) {
                case "head" -> new Turn(m.lean * 0.92f * fly + 4f * Math.abs(step), 0f, bank * 0.6f * fly);
                case "tail" -> new Turn(m.lean * 0.95f * fly + 4f * fly * flap * (float) Math.sin(beat), 5f * step - 0.5f * bank * fly, 0f);
                // legs: one after the other, or tucked up behind
                case "hindL" -> new Turn(-72f * fly + 30f * step, 0f, 0f);
                case "hindR" -> new Turn(-72f * fly - 30f * step, 0f, 0f);
                default -> STILL;
            };
        }

        /// A frog's leap, off the same clock as a hop: it crouches until OFF, is in the air until DOWN and sinks into its
        /// landing. How high it is, how far it leans (degrees, its front up) and squashes; how far ahead of the pet's own
        /// place it is, along its way: that glides on evenly, and a leap only gets anywhere in the air.
        boolean leaps = false;
        float leapUp = 0f, leapTilt = 0f, leapSquash = 0f, crawl = 0f, ahead = 0f;
        private static final float OFF = 0.14f, DOWN = 0.84f;
        final FrogMoves frog = new FrogMoves();
        /// How far into its walk it is, and how long it's sat (seconds; less than 0 when it isn't just sitting).
        private float frogStep = 0f;
        private double sat = -1;

        /// Leaps a second.
        private float leapRate() {
            return Mth.clamp(0.8f + 0.22f * speed, 1.1f, 2.4f);
        }

        void leap() {
            leaps = true;
            crawl += ((hop > 0f ? 0f : 1f) - crawl) * (1f - (float) Math.exp(-dt * 12f));
            leapUp = leapTilt = leapSquash = ahead = 0f;
            if (hop <= 0f) return;
            float u = Mth.clamp((hop - OFF) / (DOWN - OFF), 0f, 1f);
            // (not quite all the way: it keeps up with you better)
            ahead = Mth.clamp(speed / leapRate() * (u - hop) * 0.8f, -0.45f, 0.45f);
            if (hop < OFF) leapSquash = 0.07f * (float) Math.sin(Math.PI / 2 * hop / OFF);
            else if (hop < DOWN) {
                // (its legs straightening push it up as well: they never go into the ground)
                leapUp = Mth.clamp(0.2f + 0.085f * speed, 0.25f, 0.75f) * 4f * u * (1f - u) + 0.32f * FrogMoves.stretch(u);
                leapTilt = 13f * (float) Math.cos(Math.PI * u) * Math.min(1f, Math.min(u, 1f - u) / 0.12f);
                leapSquash = 0.07f * (1f - Math.min(1f, u / 0.1f)) - 0.05f * (float) Math.sin(Math.PI * u);
            } else leapSquash = 0.1f * (float) Math.sin(Math.PI * Math.pow((hop - DOWN) / (1f - DOWN), 0.6));
        }

        /// Its pose this frame. `whole`: the animal, not just its head.
        void frogs(boolean whole) {
            boolean still = hop <= 0f && walk < 0.05f || !whole;
            // (it doesn't croak the moment it sits down, and no two do at once)
            sat = !still ? -1 : sat < 0 ? 5 + id * 0.37 % 4 : sat + dt;
            frogStep = (frogStep + dt * Mth.clamp(speed / 0.55f, 0.8f, 3f)) % 1000f;
            float breath = -0.03f + 0.07f * (float) Math.sin(at / 1e9 * 5 + id);
            frog.pose(whole, whole ? walk * crawl : 0f, frogStep, whole ? hop : 0f, OFF, DOWN, sat, breath);
        }

        /// How a part's turned while it hops: hind legs kicked out behind then under it to land, front ones tucked back then
        /// reaching for the ground, ears flopping.
        Turn hopTurn(String part, float tilt) {
            if (part.startsWith("ear")) return new Turn(24f * air() + twitch(part), 0f, 0f);
            float swing = swing();
            if (swing == 0f) return STILL;
            return switch (part) {
                case "head" -> new Turn(-tilt * 0.6f, 0f, 0f);
                case "hindL", "hindR" -> new Turn(-46f * swing, 0f, 0f);
                case "frontL", "frontR" -> new Turn(-30f * swing, 0f, 0f);
                case "tail" -> new Turn(10f * air(), 0f, 0f);
                default -> STILL;
            };
        }

        /// The same for a trot: two legs across from each other at a time.
        Turn trotTurn(String part, float tilt) {
            if (part.startsWith("ear")) return new Turn(twitch(part), 0f, 0f);
            float beat = walk * (float) Math.sin(Math.PI * 2 * step), far = Math.min(34f, 20f + 3f * speed);
            return switch (part) {
                case "frontL", "hindR" -> new Turn(far * beat, 0f, 0f);
                case "frontR", "hindL" -> new Turn(-far * beat, 0f, 0f);
                case "head" -> new Turn(-tilt * 0.8f, 0f, 0f);
                case "tail" -> new Turn(6f * walk, 7f * (float) Math.sin(at / 1e9 * (walk > 0f ? 9 : 1.6) + id), 0f);
                default -> STILL;
            };
        }

        /// Swimming: its tail from side to side (a dolphin's up and down), a turtle rowing with its flippers.
        Turn swimTurn(String part, Move how) {
            float hard = Math.min(1f, 0.55f + 0.12f * speed);
            boolean left = part.endsWith("L");
            if (how == Move.PADDLE) {
                float row = (float) Math.sin(swum * 0.7);
                if (part.startsWith("fin")) return new Turn(0f, (left ? -1 : 1) * 14f * hard * (float) Math.cos(swum * 0.7), (left ? 1 : -1) * 26f * hard * row);
                if (part.startsWith("hind")) return new Turn(0f, 0f, (left ? -1 : 1) * 10f * hard * row);
                return part.equals("head") ? new Turn(3f * row * hard, 0f, 0f) : STILL;
            }
            if (part.startsWith("fin")) return new Turn(0f, 0f, (left ? 1 : -1) * 8f * (float) Math.sin(swum * 0.6));
            float behind = switch (part) { case "tail" -> 0.7f; case "tail2" -> 1.4f; case "tail3" -> 2.1f; default -> -1f; };
            if (behind < 0f && !part.equals("head")) return STILL;
            float bend = (part.equals("head") ? 3f : 9f + 3f * behind) * hard * (float) Math.sin(swum - Math.max(0f, behind));
            return how == Move.SWIMUP ? new Turn(bend, 0f, 0f) : new Turn(0f, bend, 0f);
        }

        /// The 3D head on its own: an ear flicks, fins and wings stir.
        Turn headTurn(String part, Model m) {
            if (part.startsWith("ear")) return new Turn(twitch(part), 0f, 0f);
            boolean left = part.endsWith("L");
            if (part.startsWith("fin")) return new Turn(0f, 0f, (left ? 1 : -1) * 7f * (float) Math.sin(swum * 0.6));
            if (m.beat > 0f) return birdTurn(part, m);
            return STILL;
        }

        float breath() {
            return 0.012f * (float) Math.sin(at / 1e9 * 2.4 + id);
        }

        /// How far off the ground: 0 on it, 1 at the top of a hop.
        float air() {
            return hop <= 0f || hop >= AIR ? 0f : (float) Math.sin(Math.PI * hop / AIR);
        }

        /// 1 as it takes off, -1 as it lands, 0 while it sits.
        float swing() {
            if (hop <= 0f) return 0f;
            if (hop >= AIR) return -(1f - (hop - AIR) / (1f - AIR));
            // (up to it quickly from sitting, not all at once)
            return (float) Math.cos(Math.PI * hop / AIR) * Math.min(1f, hop / 0.08f);
        }

        float squash() {
            if (hop >= AIR) return 0.09f * (float) Math.sin(Math.PI * (hop - AIR) / (1f - AIR));
            if (hop > 0f) return 0f;
            return breath();
        }

        /// An ear flicks now and then: how far (degrees).
        float twitch(String ear) {
            double every = ear.endsWith("L") ? 5.3 : 7.9, t = (at / 1e9 + id * 1.7) % every;
            return t < 0.36 ? 15f * (float) Math.sin(Math.PI * t / 0.18) * (t < 0.18 ? 1f : 0.6f) : 0f;
        }

        void looks(float dx, float dz) {
            if (dx * dx + dz * dz < 0.0004f) {
                if (looked) return;
                dz = 1f;
            }
            // while it hops along, where it's going (a head can look at you as it circles you: it hopped sideways)
            boolean going = speed > 0.9f && goX * goX + goZ * goZ > 0.2f;
            float to = going ? (float) Math.atan2(goX, goZ) : (float) Math.atan2(dx, dz);
            if (!looked) yaw = to;
            else {
                float by = (float) Math.atan2(Math.sin(to - yaw), Math.cos(to - yaw));
                yaw += by * (1f - (float) Math.exp(-dt * 9f));
            }
            looked = true;
        }

        /// What's under its head (looked for again as it moves, and ten times a second): the ground or the water, or
        /// nothing near, and then it's in the air where its head was.
        /// How high a step it goes up at once.
        private static final double STEP = 1.3;
        /// The ground it's on its way to: the step just ahead, or what it's on.
        private double nextAt = 0;

        private static BlockHitResult under(net.minecraft.client.multiplayer.ClientLevel level, double x, double y, double z, double down) {
            return level.clip(new ClipContext(new Vec3(x, y, z), new Vec3(x, y - down, z), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        }

        void ground(double hx, double hy, double hz, float size) {
            long now = System.nanoTime();
            if (now - groundAt > 100_000_000L || Math.abs(hx - groundX) + Math.abs(hz - groundZ) > 0.05 || Math.abs(hy - groundY) > 0.3) {
                groundAt = now;
                groundX = hx; groundY = hy; groundZ = hz;
                stands = water = false;
                var level = Minecraft.getInstance().level;
                if (level != null) {
                    BlockHitResult hit = under(level, hx, hy + 0.1, hz, 2.85);
                    if (hit.getType() == HitResult.Type.BLOCK) {
                        stands = true;
                        water = !level.getFluidState(hit.getBlockPos()).isEmpty()
                                && level.getBlockState(hit.getBlockPos()).getCollisionShape(level, hit.getBlockPos()).isEmpty();
                        floorAt = nextAt = hit.getLocation().y;
                        // a step up just ahead of it (none higher than it could climb): it starts up that before it gets there
                        if (!water && speed > 0.4f && goX * goX + goZ * goZ > 0.2f) {
                            double far = 0.25 * size + Mth.clamp(speed * 0.1f, 0.1f, 0.6f);
                            BlockHitResult next = under(level, hx + goX * far, floorAt + STEP + 0.05, hz + goZ * far, STEP + 0.1);
                            // (from inside a wall it stops where it began)
                            if (next.getType() == HitResult.Type.BLOCK && !next.isInside() && next.getLocation().y < floorAt + STEP) nextAt = Math.max(floorAt, next.getLocation().y);
                        }
                    }
                }
            }
            // (in water it swims: its legs under)
            double to = stands ? nextAt - (water ? 0.22 * size : 0) : hy - 0.6 * size;
            if (!grounded || Math.abs(to - floor) > 2) floor = to;
            else floor += (to - floor) * (1 - Math.exp(-dt * (stands ? to > floor ? 24 : 12 : 20)));
            // never down in a step it's on
            if (stands && !water && floor < floorAt - 0.04) floor = floorAt - 0.04;
            grounded = true;
            if (water) stands = true;
        }

        /// Whether it's your pet: it's the one you have out, or it has your name on it.
        boolean mine() {
            if (at - mineAt < 1_000_000_000L && mineAt != 0L) return mine;
            mineAt = System.nanoTime();
            mine = false;
            Minecraft mc = Minecraft.getInstance();
            Entity e = mc.level == null || mc.player == null ? null : mc.level.getEntity(id);
            if (e == null) return false;
            if (e.getCustomName() != null && e.getCustomName().getString().contains(mc.player.getGameProfile().name() + "'s")) return mine = true;
            PetTagObject out = InventoryHandler.instance().getCurrentPet();
            if (out == null || out.getItemStack().isEmpty()) return false;
            List<ItemStack> has = new ArrayList<>();
            if (e instanceof LivingEntity l) for (EquipmentSlot s : EquipmentSlot.values()) has.add(l.getItemBySlot(s));
            if (e instanceof net.minecraft.world.entity.Display.ItemDisplay d) has.add(d.getItemStack());
            for (ItemStack s : has) {
                if (s.isEmpty()) continue;
                var pet = ValidateItem.isPet(s);
                if (pet.value1() && out.contains("id") && out.getID() != null && out.getID().equals(pet.value2().getID())) return mine = true;
            }
            return false;
        }
    }
    //endregion
}
