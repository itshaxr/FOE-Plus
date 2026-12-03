package dannypx.foe.mixin.inject;

import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * "Force my resource packs" (O → Settings): the server's resource pack goes under your own, so your packs (a font, say)
 * win where both change the same thing. The game puts the server's on top; this moves it to just below the lowest of
 * your packs. Off: the game's own order.
 */
@Mixin(PackRepository.class)
public abstract class PackRepositoryMixin {
    @Inject(method = "rebuildSelected", at = @At("RETURN"), cancellable = true)
    private void foeplus$ownPacksOnTop(Collection<String> ids, CallbackInfoReturnable<List<Pack>> cir) {
        try {
            if (!dannypx.foe.config.Configs.mainConfig.forceOwnResourcePacks.get()) return;
            List<Pack> selected = cir.getReturnValue();
            if (selected == null) return;
            // the list goes bottom to top: the server's packs go just below the first of yours
            List<Pack> server = new ArrayList<>(), rest = new ArrayList<>();
            for (Pack p : selected) (p.getPackSource() == PackSource.SERVER ? server : rest).add(p);
            if (server.isEmpty()) return;
            int firstOwn = -1;
            for (int i = 0; i < rest.size(); i++) if (rest.get(i).getPackSource() == PackSource.DEFAULT) { firstOwn = i; break; }
            if (firstOwn < 0) return;                       // none of your own selected: nothing to put on top
            List<Pack> out = new ArrayList<>(rest.subList(0, firstOwn));
            out.addAll(server);
            out.addAll(rest.subList(firstOwn, rest.size()));
            cir.setReturnValue(out);
        } catch (Throwable t) {
            if (t instanceof VirtualMachineError e) throw e;
            dannypx.foe.helper.Safe.report("PackRepositoryMixin", t);
        }
    }
}
