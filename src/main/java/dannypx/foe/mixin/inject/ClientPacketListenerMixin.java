package dannypx.foe.mixin.inject;

import com.llamalad7.mixinextras.sugar.Local;
import dannypx.foe.handler.logic.CatchingHandler;
import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.logic.CrewHandler;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.TextDisplayHandler;
import dannypx.foe.nearby_dispatcher.NearbyDispatcher;
import dannypx.foe.nearby_dispatcher.types.HatType;
import dannypx.foe.nearby_dispatcher.types.ModUserType;
import dannypx.foe.nearby_dispatcher.types.RodType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Unique
    private List<UUID> uuids = new ArrayList<>();

    @Inject(method = "handleSetTime", at = @At("TAIL"))
    private void foe$serverTps(net.minecraft.network.protocol.game.ClientboundSetTimePacket packet, CallbackInfo ci) {
        dannypx.foe.helper.Safe.run("server tps", () -> dannypx.foe.handler.logic.ServerTpsHandler.instance().onTime(packet.gameTime()));
    }

    @Inject(method = "handlePlayerInfoUpdate", at = @At("TAIL"))
    private void injectHandlePlayerInfoUpdate(ClientboundPlayerInfoUpdatePacket packet, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.clientPacketListenerMixinHandlePlayerInfoUpdate.get()
            ) {
                dannypx.foe.helper.Safe.run("player joined", () -> {
                    for (ClientboundPlayerInfoUpdatePacket.Entry entry : packet.entries()) {
                        if (packet.actions().contains(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER)) {
                            CrewHandler.instance().onPlayerJoin(entry.profileId());
                            dannypx.foe.handler.logic.FriendsHandler.instance().onPlayerJoin(entry.profileId());
                        }
                    }
                });
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("ClientPacketListenerMixin.injectHandlePlayerInfoUpdate", foe$t);
        }
    }

    @Inject(method = "handlePlayerInfoRemove", at = @At("TAIL"))
    private void injectHandlePlayerInfoRemove(ClientboundPlayerInfoRemovePacket packet, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.clientPacketListenerMixinHandlePlayerInfoRemove.get()
            ) {
                dannypx.foe.helper.Safe.run("player left", () -> {
                    for (UUID uuid : packet.profileIds()) {
                        CrewHandler.instance().onPlayerLeave(uuid);
                        dannypx.foe.handler.logic.FriendsHandler.instance().onPlayerLeave(uuid);
                        HatType.onPlayerLeave(uuid);
                        RodType.onPlayerLeave(uuid);
                        ModUserType.onPlayerLeave(uuid);
                    }
                });
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("ClientPacketListenerMixin.injectHandlePlayerInfoRemove", foe$t);
        }
    }

    @Inject(method = "handleSetEntityData", at = @At("TAIL"))
    private void injectPostAddEntitySoundInstance(ClientboundSetEntityDataPacket clientboundSetEntityDataPacket, CallbackInfo ci, @Local Entity entity) {
        try {
        if (entity instanceof Display.TextDisplay lost)
            dannypx.foe.handler.logic.SnappedFish.onDisplay(lost.getUUID(), lost.getX(), lost.getZ(), lost.getText());
        if(entity instanceof Display.TextDisplay textDisplay
                && textDisplay.getText().getString().startsWith("CATCH SUMMARY")
                && !uuids.contains(textDisplay.getUUID())
        ) {
            String[] lines = textDisplay.getText().getString().split("\n");
            dannypx.foe.screens.element.hud.CatchPopupElement.onCatchSummary(textDisplay.getText().getString());

            if(lines.length > 6) {
                Arrays.stream(lines)
                        .filter(line -> {
                            if (line.isEmpty()) return false;
                            char c = line.charAt(line.length() - 1);
                            return c >= 0xE000 && c <= 0xE999;
                        })
                        .findFirst().ifPresent(found -> CatchingHandler.instance().scanFishListener(found));

                uuids.add(textDisplay.getUUID());
                // only the latest catch summaries matter (it used to keep every one for the whole session)
                if (uuids.size() > 64) uuids.subList(0, uuids.size() - 64).clear();
            }
        }
        } catch (Throwable t) {
            dannypx.foe.helper.Safe.report("catch summary", t);
        }
    }

    /// The Luck & Scale auto refresh reads /menu without showing it (see ProfileStatsHandler).
    @Inject(method = "handleOpenScreen", at = @At("HEAD"), cancellable = true)
    private void foe$silentMenuOpen(net.minecraft.network.protocol.game.ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (dannypx.foe.helper.Safe.get("menu open (friend info)", () -> dannypx.foe.handler.logic.FriendInfoHandler.instance().onOpenScreen(packet.getContainerId(), packet.getTitle().getString()), false)) { ci.cancel(); return; }
        if (dannypx.foe.helper.Safe.get("menu open (comp)", () -> dannypx.foe.handler.logic.CompSyncHandler.instance().onOpenScreen(packet.getContainerId(), packet.getTitle().getString()), false)) { ci.cancel(); return; }
        if (dannypx.foe.helper.Safe.get("menu open (silent)", () -> dannypx.foe.handler.logic.SilentMenuHandler.instance().onOpenScreen(packet.getContainerId(), packet.getTitle().getString()), false)) { ci.cancel(); return; }
        dannypx.foe.handler.logic.YourClicks.menuOpened();
    }

    @Inject(method = "handleContainerContent", at = @At("HEAD"))
    private void foe$silentMenuContent(net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        dannypx.foe.helper.Safe.run("menu content (friend info)", () -> dannypx.foe.handler.logic.FriendInfoHandler.instance().onContainerContent(packet.containerId(), packet.items()));
        dannypx.foe.helper.Safe.run("menu content (silent)", () -> dannypx.foe.handler.logic.SilentMenuHandler.instance().onContainerContent(packet.containerId(), packet.stateId(), packet.items()));
        dannypx.foe.helper.Safe.run("menu content (comp)", () -> dannypx.foe.handler.logic.CompSyncHandler.instance().onContent(packet.containerId(), packet.stateId(), packet.items()));
        dannypx.foe.helper.Safe.run("menu content (event)", () -> dannypx.foe.handler.logic.SeasonEventHandler.instance().onContent(packet.containerId(), packet.items()));
    }

    /// One slot of the /comp read changing (the Variant Tracker reads /comp in the background).
    @Inject(method = "handleContainerSetSlot", at = @At("HEAD"))
    private void foe$compSlot(net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        dannypx.foe.helper.Safe.run("menu slot (silent)", () -> dannypx.foe.handler.logic.SilentMenuHandler.instance().onContainerSlot(packet.getContainerId(), packet.getSlot(), packet.getItem()));
        dannypx.foe.helper.Safe.run("menu slot (comp)", () -> dannypx.foe.handler.logic.CompSyncHandler.instance().onSlot(packet.getContainerId(), packet.getStateId(), packet.getSlot(), packet.getItem()));
    }

    /// The server's click and page sounds for the menus FOE+ reads hidden: not played.
    @Inject(method = "handleSoundEvent", at = @At("HEAD"), cancellable = true)
    private void foe$compSound(net.minecraft.network.protocol.game.ClientboundSoundPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (dannypx.foe.helper.Safe.get("sound (hidden menu)", () -> dannypx.foe.handler.logic.HiddenSounds.mute(packet.getSound().value().location().toString()), false)) ci.cancel();
    }

    @Inject(method = "handleSoundEntityEvent", at = @At("HEAD"), cancellable = true)
    private void foe$compEntitySound(net.minecraft.network.protocol.game.ClientboundSoundEntityPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (dannypx.foe.helper.Safe.get("sound (hidden menu)", () -> dannypx.foe.handler.logic.HiddenSounds.mute(packet.getSound().value().location().toString()), false)) ci.cancel();
    }

    @Inject(method = "handleContainerClose", at = @At("HEAD"))
    private void foe$compClose(net.minecraft.network.protocol.game.ClientboundContainerClosePacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        dannypx.foe.helper.Safe.run("menu close (comp)", () -> dannypx.foe.handler.logic.CompSyncHandler.instance().onClose(packet.getContainerId()));
    }

    /// The trails fish leave coming to the bobbers: whose each is (for the catch ring), and other players' hidden when
    /// "Hide other players' fish trails" is on.
    @Inject(method = "handleParticleEvent", at = @At("HEAD"), cancellable = true)
    private void foe$fishTrail(net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        try {
            if (!Minecraft.getInstance().isSameThread()) return;
            var type = packet.getParticle().getType();
            if (type == net.minecraft.core.particles.ParticleTypes.FISHING) {
                if (dannypx.foe.handler.logic.FishApproach.onSplash(packet.getX(), packet.getY(), packet.getZ())) ci.cancel();
            } else if (type == net.minecraft.core.particles.ParticleTypes.BUBBLE) {
                if (dannypx.foe.handler.logic.FishApproach.onBubble(packet.getX(), packet.getY(), packet.getZ())) ci.cancel();
            } else if (type == net.minecraft.core.particles.ParticleTypes.SPLASH || type == net.minecraft.core.particles.ParticleTypes.BUBBLE_POP) {
                if (dannypx.foe.handler.logic.FishApproach.atOtherBobber(packet.getX(), packet.getY(), packet.getZ())) ci.cancel();
            } else {
                net.minecraft.world.phys.Vec3 foe$to = dannypx.foe.handler.renderer.Pet3D.trail(packet);
                if (foe$to != null) {
                    var foe$at = (dannypx.foe.mixin.accessor.LevelParticlesPacketAccessor) packet;
                    foe$at.foeplus$setX(foe$to.x);
                    foe$at.foeplus$setY(foe$to.y);
                    foe$at.foeplus$setZ(foe$to.z);
                }
            }
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("ClientPacketListenerMixin.foe$fishTrail", foe$t);
        }
    }

    @Inject(method = "handleBlockDestruction", at = @At("HEAD"))
    private void injectHandleBlockDestruction(ClientboundBlockDestructionPacket clientboundBlockDestructionPacket, CallbackInfo ci) {
        try {
            if (!Minecraft.getInstance().isSameThread()) return;
            dannypx.foe.helper.Safe.run("block destruction", () -> NearbyDispatcher.onBlockDestruction(clientboundBlockDestructionPacket.getId(), clientboundBlockDestructionPacket.getPos(), clientboundBlockDestructionPacket.getProgress()));
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("ClientPacketListenerMixin.injectHandleBlockDestruction", foe$t);
        }
    }
}
