package dannypx.foe.handler.renderer;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.helper.Safe;
import dannypx.foe.interfaces.IEntityIdHolder;
import dannypx.foe.item.ValidateItem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/**
 * The pets and pet skins you've come across that have no 3D model yet (a new one the server added): noted, once each, in
 * config/fishonmcextras/pets_without_3d.json, with the head's texture, so they can be made. They show as the server has
 * them.
 */
final class Pets3DMissing {
    private Pets3DMissing() {}

    private static final int MOST = 200;
    /// Looked at already (whether they were pets or not).
    private static final Set<String> SEEN = new HashSet<>();

    /// A head with no model, held by an armor stand or a floating item.
    static void saw(EntityRenderState holder, String texture) {
        if (SEEN.size() >= 4 * MOST || !SEEN.add(texture)) return;
        Safe.run("Pets3DMissing", () -> {
            Minecraft mc = Minecraft.getInstance();
            Entity e = mc.level == null ? null : mc.level.getEntity(((IEntityIdHolder) holder).foe$entityId());
            if (e == null) return;
            ItemStack pet = ItemStack.EMPTY;
            if (e instanceof LivingEntity l) for (EquipmentSlot s : EquipmentSlot.values())
                if (ValidateItem.isPet(l.getItemBySlot(s)).value1()) pet = l.getItemBySlot(s);
            String tag = e.getCustomName() == null ? "" : e.getCustomName().getString();
            // (only pets: other things hold heads too)
            if (pet.isEmpty() && !(tag.contains("'s") && tag.contains("Pet"))) return;
            Path file = FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("pets_without_3d.json");
            JsonObject all = new JsonObject();
            try {
                if (Files.exists(file)) all = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            } catch (Exception broken) {
                all = new JsonObject();
            }
            if (all.has(texture) || all.size() >= MOST) return;
            // the pet's name, never whose it is
            all.addProperty(texture, pet.isEmpty() ? tag.substring(tag.indexOf("'s") + 2).trim() : pet.getHoverName().getString());
            try {
                dannypx.foe.helper.WholeFile.write(file, new GsonBuilder().setPrettyPrinting().create().toJson(all));
            } catch (java.io.IOException notSaved) {
                dannypx.foe.handler.logic.LoggerHandler.error(notSaved);
            }
        });
    }
}
