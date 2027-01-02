package dannypx.foe;

import dannypx.foe.command.CommandRegistry;
import dannypx.foe.entity.FishingHookEntityModel;
import dannypx.foe.entity.RodCubeLayer;
import dannypx.foe.handler.fetch.*;
import dannypx.foe.handler.io.ChangelogFetcherHandler;
import dannypx.foe.handler.logic.*;
import dannypx.foe.handler.renderer.*;
import dannypx.foe.handler.store.*;
import dannypx.foe.handler.io.DataFileHandler;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.PlaceholderHandler;
import dannypx.foe.nearby_dispatcher.types.ModUserType;
import dannypx.foe.nearby_dispatcher.types.NearbyBigType;
import dannypx.foe.nearby_dispatcher.NearbyDispatcher;
import dannypx.foe.nearby_dispatcher.types.HatType;
import dannypx.foe.nearby_dispatcher.types.RodType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class FishOnMCExtrasClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        // the bobbers' 3D parts, read now and off to the side, so the first cast never waits for them
        java.util.concurrent.CompletableFuture.runAsync(() -> dannypx.foe.helper.BobberParts.of(dannypx.foe.type.BobberStyle.CLASSIC));
        // and the 3D pets, the same way
        java.util.concurrent.CompletableFuture.runAsync(dannypx.foe.handler.renderer.Pet3D::ready);
        this.onInit();

        ClientLifecycleEvents.CLIENT_STARTED.register(this::onClientStarted);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> dannypx.foe.helper.Safe.run("join", () -> this.onJoin(handler, sender, mc)));
        ClientPlayConnectionEvents.DISCONNECT.register(this::onLeave);
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(this::onEndClientTick));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(dannypx.foe.screens.WelcomeBackScreen::tick));
        // Test builds: the map scan (/foe map scan), wherever you are.
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.logic.FoeProfiler.tick()));
        // the Session Summary's last-session lines once you're in game, and the trade being made (for Trade History)
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(dannypx.foe.handler.logic.SessionSummary::tick));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(dannypx.foe.handler.logic.TradeLog::tick));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(dannypx.foe.handler.logic.CatchRingLog::tick));
        // each HUD Style keeps where your HUDs are
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.store.HudStyleLayouts.tick()));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(dannypx.foe.handler.store.HudHold::tick));
        // water rings at your bobber (from tacklebox)
        dannypx.foe.handler.renderer.WaterRings.register();
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(dannypx.foe.handler.renderer.WaterRings::tick));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.logic.SpotHandler.instance().tick(mc)));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.logic.EventStats.tick()));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.logic.MiniWeekend.tick()));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.logic.ChristmasEvent.tick()));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.logic.Last24h.tick()));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> dannypx.foe.helper.Safe.run("session kept", dannypx.foe.handler.logic.SessionSummary::onClose));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> dannypx.foe.handler.logic.Last24h.flush());
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> dannypx.foe.handler.logic.MiniWeekend.flush());
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> dannypx.foe.handler.logic.ChristmasEvent.flush());
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> dannypx.foe.helper.Safe.run("mini weekend save", dannypx.foe.handler.logic.MiniWeekend::flush));
        // FOE+'s data files: changes written together every half minute, and when you leave or close the game
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.io.DataFileHandler.instance().flushIfDue()));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> dannypx.foe.handler.io.DataFileHandler.instance().flush(true));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> dannypx.foe.handler.store.History.save());
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> dannypx.foe.helper.PlayerLevels.save());
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.store.History.tick()));
        // your All time history from before you had it: your old logs, read once in the background
        dannypx.foe.helper.Safe.run("history from logs", dannypx.foe.handler.store.LogBackfill::startOnce);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> dannypx.foe.helper.Safe.run("tick MapScan", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.MapScanHandler.instance().tick(mc); dannypx.foe.handler.logic.FoeProfiler.end("tick MapScan", _p); }));
        // "[item]" in chat: Tab completes it.
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(dannypx.foe.handler.logic.ChatCompletionsHandler::tick));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.logic.StoreTimerHandler.instance().tick(mc)));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.logic.MinigameDumpHandler.instance().tick(mc)));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> { if (mc.player != null) dannypx.foe.handler.logic.CommunityRateHandler.instance().tick(); }));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> dannypx.foe.helper.Safe.run("tick QuestQuickStart", dannypx.foe.handler.logic.QuestQuickStart::tick));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> dannypx.foe.helper.Safe.run("tick Baitbox", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.BaitboxHandler.instance().tick(mc); dannypx.foe.handler.logic.FoeProfiler.end("tick Baitbox", _p); }));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(dannypx.foe.handler.logic.MemoryGuard::tick));
        // a trip from the crew island that landed at spawn: on to where it was going
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.renderer.TravelMapHandler.instance().tick()));
        ClientTickEvents.END_CLIENT_TICK.register(safeTick(mc -> dannypx.foe.handler.logic.InstanceJoinHandler.instance().tick(mc)));
        // where a new pet came from (fished, a contest, an event): every message, before anything hides one
        // moons and weather are read first of all, the moment the line comes (before anything, ours or another mod's,
        // can hide it), so their timers start on time
        net.minecraft.resources.Identifier early = net.minecraft.resources.Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "early");
        ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(early, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        ClientReceiveMessageEvents.ALLOW_GAME.register(early, (message, overlay) -> {
            if (overlay) return true;
            dannypx.foe.helper.Safe.run("chat player levels", () -> dannypx.foe.helper.PlayerLevels.onChat(message.getString()));
            // what a player says is never yours: nothing below is counted, started or ended by it
            if (said(message)) return true;
            dannypx.foe.helper.Safe.run("chat moon", () -> dannypx.foe.handler.logic.MoonTimerHandler.instance().onReceiveMessage(message));
            dannypx.foe.helper.Safe.run("chat weather", () -> dannypx.foe.handler.logic.WeatherEventHandler.instance().onChat(message.getString(), System.currentTimeMillis()));
            dannypx.foe.helper.Safe.run("chat rainbow", () -> dannypx.foe.handler.logic.AlertHandler.instance().onRainbowLine(message));
            dannypx.foe.helper.Safe.run("chat event teleport", () -> dannypx.foe.handler.logic.EventTeleport.onGameMessage(message));
            dannypx.foe.helper.Safe.run("chat reward shards", () -> dannypx.foe.handler.logic.RewardShards.onGameMessage(message.getString()));
            dannypx.foe.helper.Safe.run("chat contest rewards", () -> dannypx.foe.handler.logic.ContestRewards.onGameMessage(message.getString()));
            dannypx.foe.helper.Safe.run("chat trade log", () -> dannypx.foe.handler.logic.TradeLog.onGameMessage(message.getString()));
            dannypx.foe.helper.Safe.run("chat power", () -> dannypx.foe.handler.logic.PowerHandler.instance().onChat(message.getString()));
            return true;
        });
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) ->
                overlay || dannypx.foe.helper.Safe.get("chat pet source", () -> dannypx.foe.handler.logic.PetSourceHandler.instance().onGameMessage(message.getString()), true));
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            long _p = dannypx.foe.handler.logic.FoeProfiler.mark();
            // a reader that fails shows the line rather than crashing (or hiding it)
            // which of FOE+'s readers hides the line (null: none); the first one to claim it, as before
            String hider = overlay || said(message) ? null : dannypx.foe.helper.Safe.get("chat FOE+ readers", () -> {
                String t = message.getString();
                if (dannypx.foe.handler.renderer.TravelMapHandler.instance().onGameMessage(t)) return "travel";
                if (dannypx.foe.handler.logic.SilentMenuHandler.instance().hideCooldownReply(t)) return "background command wait";
                if (dannypx.foe.handler.logic.CommunityEventHandler.instance().onGameMessage(t)) return "community event";
                if (dannypx.foe.handler.logic.EventTimesHandler.instance().onGameMessage(message)) return "events";
                if (dannypx.foe.handler.logic.FindHandler.instance().onGameMessage(message)) return "find";
                if (dannypx.foe.handler.logic.FriendInfoHandler.instance().onGameMessage(message)) return "friend info";
                if (dannypx.foe.handler.logic.ActiveBoostersHandler.instance().onGameMessage(message)) return "boosters";
                if (dannypx.foe.handler.logic.MiniEventHandler.instance().onGameMessage(message)) return "mini event";
                if (dannypx.foe.handler.logic.AutotipHandler.instance().hidePayLine(t)) return "auto tip";
                if (!ContestTrackerHandler.instance().filterGameMessage(message)) return "contest";
                return null;
            }, null);
            boolean keep = hider == null;
            // every line FOE+ hides goes in the log, with what hid it (so a line that should have shown can be traced)
            // (FOE+'s own quiet /find answers come every few seconds: only logged just after you typed a command)
            if (!keep && (!"find".equals(hider) || System.currentTimeMillis() - lastTypedAt < 15_000L)) {
                String shown = net.minecraft.ChatFormatting.stripFormatting(message.getString());
                if (shown != null && !shown.isBlank())
                    dannypx.foe.handler.logic.LoggerHandler.info("Hid from chat (" + hider + "): " + shown.replace("\n", " / ").strip());
            }
            dannypx.foe.handler.logic.FoeProfiler.end("chat FOE+ readers", _p);
            return keep;
        });
        // the rare pulls (counted here, before any line is hidden); the server's own line for a pull or a fished pet
        // is hidden when FOE+ shows its own: what the shown line would have done still happens
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (overlay || said(message)) return true;
            boolean hide = dannypx.foe.helper.Safe.get("chat rare pulls", () -> dannypx.foe.handler.logic.RareCatchHandler.onGameMessage(message), false)
                    || dannypx.foe.helper.Safe.get("chat pet drop", () -> dannypx.foe.handler.logic.PetSourceHandler.hideDropLine(message.getString()), false)
                    || dannypx.foe.helper.Safe.get("chat cryptid", () -> dannypx.foe.config.Configs.hudConfig.hideCryptidChat.get()
                            && dannypx.foe.handler.store.NotifySounds.isCryptidLine(message.getString()), false);
            if (!hide) return true;
            this.receiveGameMessage(message, false);
            return false;
        });
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> dannypx.foe.helper.Safe.run("player chat", () -> {
            ContestTrackerHandler.instance().onChatMessageShown();
            // your own chat message: how your level is coloured (for the top bar)
            var player = net.minecraft.client.Minecraft.getInstance().player;
            if (player != null) dannypx.foe.handler.logic.LevelStyleHandler.instance().onChat(message, player.getGameProfile().name());
        }));
        // your sound triggers' "Colour the words in chat"
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? message
                : dannypx.foe.helper.Safe.get("chat sound trigger colors", () -> dannypx.foe.handler.store.NotifySounds.restyle(message), message));
        // the community goals after "Your Catches Contribution"
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? message
                : dannypx.foe.helper.Safe.get("chat community goals", () -> dannypx.foe.handler.logic.CommunityEventHandler.instance().withGoals(message), message));
        // a [Teleport] on "Tackle items restocked!"
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay || said(message) ? message
                : dannypx.foe.helper.Safe.get("chat tackle shop teleport", () -> dannypx.foe.handler.logic.EventTeleport.withShop(message), message));
        // short badges in chat: ChatComponentMixin (every line, players' chat and FOE+'s own too)
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> dannypx.foe.helper.Safe.run("game message", () -> this.receiveGameMessage(message, overlay)));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> { if (!overlay) dannypx.foe.helper.Safe.run("pet name color chat", () -> dannypx.foe.handler.store.PetNameColours.learnFromChat(message)); });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> dannypx.foe.helper.Safe.run("pet name color tick", dannypx.foe.handler.store.PetNameColours::tick));
        ClientSendMessageEvents.MODIFY_CHAT.register(message -> dannypx.foe.helper.Safe.get("chat send", () -> this.modifyChatMessage(message), message));
        ClientSendMessageEvents.ALLOW_COMMAND.register(dannypx.foe.handler.logic.YourClicks::allowCommand);
        ClientSendMessageEvents.COMMAND.register(command -> {
            if (!dannypx.foe.handler.logic.FindHandler.instance().isSending()) lastTypedAt = System.currentTimeMillis();
            dannypx.foe.handler.logic.SilentMenuHandler.instance().onMessageSent();
            dannypx.foe.helper.Safe.run("menu typed", () -> dannypx.foe.handler.logic.SilentMenuHandler.instance().onCommandSent(command));
            dannypx.foe.helper.Safe.run("command order", () -> dannypx.foe.handler.logic.YourClicks.onCommandSent(command));
            dannypx.foe.helper.Safe.run("find typed", () -> dannypx.foe.handler.logic.FindHandler.instance().onCommandSent(command));
            dannypx.foe.helper.Safe.run("communityevent typed", () -> dannypx.foe.handler.logic.CommunityEventHandler.instance().onCommandSent(command));
            dannypx.foe.helper.Safe.run("collections typed", () -> dannypx.foe.handler.fetch.CollectionsSync.onCommand(command));
        });
        dannypx.foe.handler.logic.YourClicks.register();
        // right-clicking another player can open their profile (and their collections): never read as yours
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && entity instanceof net.minecraft.world.entity.player.Player other && other != player)
                dannypx.foe.handler.fetch.CollectionsSync.lookingAtOther();
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> dannypx.foe.helper.Safe.run("collections whose", dannypx.foe.handler.fetch.CollectionsSync::tick));
        ClientSendMessageEvents.CHAT.register(message -> dannypx.foe.handler.logic.SilentMenuHandler.instance().onMessageSent());
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> dannypx.foe.helper.Safe.run("entity unload", () -> this.onEntityUnload(entity, level)));
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> dannypx.foe.helper.Safe.run("screen " + screen.getClass().getSimpleName(), () -> this.onAfterInitScreen(mc, screen, w, h)));
        ScreenEvents.BEFORE_INIT.register((minecraft, screen, w, h) -> {
            // FOE title screen (ported from FOECollab)
            if (screen instanceof net.minecraft.client.gui.screens.TitleScreen
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mainConfig.useCustomTitleScreen.get()) {
                minecraft.setScreen(new dannypx.foe.screens.FoeTitleScreen());
            }
        });
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
            long _p = dannypx.foe.handler.logic.FoeProfiler.mark();
            dannypx.foe.helper.Safe.run("item tooltip", () -> this.onItemTooltip(stack, context, type, lines));
            dannypx.foe.helper.Safe.run("quest start tooltip", () -> dannypx.foe.handler.logic.QuestQuickStart.tooltip(stack, lines));
            dannypx.foe.helper.Safe.run("item dump", () -> dannypx.foe.handler.logic.ItemDumpHandler.instance().onTooltip(stack));
            dannypx.foe.handler.logic.FoeProfiler.end("items: tooltips", _p);
        });
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register(this::onLivingEntityFeatureRenderingRegistrationCallback);

        this.initHudRenderer();
    }

    private void onLivingEntityFeatureRenderingRegistrationCallback(EntityType<? extends LivingEntity> entityType, LivingEntityRenderer<?,?,?> livingEntityRenderer, LivingEntityFeatureRendererRegistrationCallback.RegistrationHelper registrationHelper, EntityRendererProvider.Context context) {
        if (entityType == EntityType.PLAYER && livingEntityRenderer instanceof AvatarRenderer<?> avatarRenderer) {
            registrationHelper.register(RodCubeLayer.create(avatarRenderer));
        }
    }

    private void onItemTooltip(ItemStack itemStack, Item.TooltipContext tooltipContext, TooltipFlag tooltipType, List<Component> lines) {
        TooltipHandler.instance().fetchTooltip(itemStack, tooltipContext, tooltipType, lines);
    }

    private void onClientStarted(Minecraft minecraftClient) {
        if(minecraftClient.options.guiScale().get() == 0) {
            minecraftClient.options.guiScale().set(3);
            minecraftClient.options.save();
            minecraftClient.resizeDisplay();
        }
    }

    /// When you last typed a command (FOE+'s own quiet /find aside).
    private static volatile long lastTypedAt = 0L;

    /// Whether a chat line is something a player said (public chat, crew, party, staff, a message): it's never
    /// counted or acted on as the server's (a pet, shards, a quest, an event, a contest...).
    public static boolean said(Component message) {
        try {
            String plain = net.minecraft.ChatFormatting.stripFormatting(message.getString());
            return plain != null && dannypx.foe.handler.store.LogBackfill.playerSaid(plain);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void receiveGameMessage(Component message, boolean overlay) {
        long _p = dannypx.foe.handler.logic.FoeProfiler.mark();
        ChatHandler.instance().onReceiveMessage(message);
        if (!overlay && !said(message)) dannypx.foe.handler.logic.StoreTimerHandler.instance().onGameMessage(message.getString());
        if (!overlay) dannypx.foe.handler.store.NotifySounds.onChatLine(message.getString());
        if (!overlay && !said(message)) dannypx.foe.handler.renderer.TravelMapHandler.instance().onChat(message.getString());
        dannypx.foe.handler.logic.FoeProfiler.end("chat triggers", _p);
    }

    private String modifyChatMessage(String text) {
        return ChatHandler.instance().onModifyChatMessage(text);
    }

    private void onAfterInitScreen(Minecraft minecraft, Screen screen, int scaledWidth, int scaledHeight) {
        ScreenHander.instance().onAfterInitScreen(minecraft, screen, scaledWidth, scaledHeight);
        if (ConnectionHandler.instance().isOnServer()) dannypx.foe.handler.logic.StoreTimerHandler.instance().onScreenOpened(screen.getTitle().getString());
    }

    private void onEntityUnload(Entity entity, ClientLevel clientLevel) {
        ChummerHandler.instance().onEntityUnload(entity, clientLevel);
    }

    private void initHudRenderer() {
        HudRenderHandler.instance().initializeHudRenderer();
    }

    private void onInit() {
        this.registerEntityModels();
        CodeExecuterHandler.instance().init();
        CommandRegistry.init();
        ParticleHandler.instance().init();
        PlaceholderHandler.instance().init();
        ChangelogFetcherHandler.instance().fetch(false);
        // FOE+ updates: ask GitHub early so the answer is ready by the time you join.
        if (Configs.mainConfig.updateCheck.get()) dannypx.foe.handler.io.UpdateCheckHandler.instance().fetch();
        // whether FishOnMC has bobbers or 3D pets of its own by now (FOE+'s are off, then)
        dannypx.foe.handler.logic.ServerLooks.init();
        dannypx.foe.handler.logic.LastEvents.init();

        NearbyDispatcher.init();
    }

    private void onLeave(ClientPacketListener clientPacketListener, Minecraft minecraft) {
        dannypx.foe.handler.io.DataFileHandler.instance().flush(true);   // nothing left unwritten
        ConnectionHandler.instance().onLeave();
        LoadingHandler.instance().onLeave();
        // a session goes on until the game's closed (or ends here, when you've set it so)
        dannypx.foe.helper.Safe.run("last session", () -> {
            if (!dannypx.foe.handler.logic.SessionSummary.onLeave()) return;
            dannypx.foe.handler.logic.SessionStatsHandler.instance().reset();
            dannypx.foe.handler.logic.PowerHandler.instance().newSession();
        });
        dannypx.foe.handler.logic.TradeLog.onLeave();

        InventoryHandler.instance().onLeave();
        ChummerHandler.instance().onLeave();
        TextDisplayHandler.instance().onLeave();
        dannypx.foe.handler.io.UpdateCheckHandler.instance().onLeave();
        dannypx.foe.handler.logic.ServerLooks.onLeave();
        dannypx.foe.handler.logic.SnappedFish.onLeave();
        // what still held on to the world you've left
        dannypx.foe.handler.renderer.ContainerBoxes.forget();
        dannypx.foe.handler.renderer.InventoryScreenRenderHandler.instance().forget();
        dannypx.foe.handler.renderer.TravelMapHandler.instance().forgetScreens();
        dannypx.foe.handler.renderer.PresetsPanelHandler.instance().forgetScreens();
    }

    private void onJoin(ClientPacketListener clientPacketListener, PacketSender packetSender, Minecraft minecraft) {
        ConnectionHandler.instance().init();
        if(ConnectionHandler.instance().isOnServer()) {
            dannypx.foe.helper.Safe.run("session join", () -> dannypx.foe.handler.logic.SessionStatsHandler.instance().onJoin(minecraft.getUser().getProfileId()));
            dannypx.foe.handler.logic.SessionSummary.onJoin();
            dannypx.foe.handler.logic.TradeLog.preload();
            ProfileDataHandler.instance().init();
            StatsDataHandler.instance().init();
            dannypx.foe.handler.logic.ProfileStatsHandler.instance().onJoin();
            dannypx.foe.handler.logic.PowerHandler.instance().onJoin();
            dannypx.foe.helper.Safe.run("catch ledger join", dannypx.foe.handler.logic.CatchLedger::onJoin);
            dannypx.foe.helper.Safe.run("comp join", () -> dannypx.foe.handler.logic.CompSyncHandler.instance().onJoin());
            dannypx.foe.helper.Safe.run("collections once join", dannypx.foe.handler.fetch.CollectionsSync::onJoin);
            dannypx.foe.helper.Safe.run("season event join", () -> dannypx.foe.handler.logic.SeasonEventHandler.instance().onJoin());
            dannypx.foe.helper.Safe.run("presence quiet", dannypx.foe.handler.logic.FriendsHandler::onOwnJoin);
            ConstantDataHandler.instance().init();
            QuestDataHandler.instance().init();
            CrewDataHandler.instance().init();
            TextDisplayHandler.instance().init();
            CustomHudDataHandler.instance().init();
            CustomHudIconDataHandler.instance().init();
            CustomButtonDataHandler.instance().init();
            CustomNotificationDataHandler.instance().init();
            CustomChatTriggerDataHandler.instance().init();
            CustomChatNotificationDataHandler.instance().init();
            CustomTimerDataHandler.instance().init();
            CustomEventTriggerDataHandler.instance().init();
            CustomTrackerDataHandler.instance().init();
            CustomSnippetDataHandler.instance().init();

            ScoreboardHandler.instance().init();
            CrewHandler.instance().init();

            DataFileHandler.instance().init();
            LoadingHandler.instance().init();

            ChatHandler.instance().init();
            NotifierHandler.instance().init();
            TimerHandler.instance().init();
        }
    }

    /// A tick listener that can't crash the game: a failure is logged once and skipped (Safe).
    private static ClientTickEvents.EndTick safeTick(ClientTickEvents.EndTick tick) {
        return mc -> dannypx.foe.helper.Safe.run("tick " + tick.getClass().getSimpleName(), () -> tick.onEndTick(mc));
    }

    private void onEndClientTick(Minecraft minecraft) {
        if(!LoadingHandler.instance().isError()
                && minecraft.getCurrentServer() != null
                // Check if on server before ticking
                && ConnectionHandler.instance().isOnServer()
                && Configs.mainConfig.enableMod.get()
        ) {
            // Check if done loading
            if(LoadingHandler.instance().isLoadingDone()) {
                dannypx.foe.helper.Safe.run("tick FriendsHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.FriendsHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick FriendsHandler", _p); });
                dannypx.foe.helper.Safe.run("tick ServerLooks", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.ServerLooks.tick(minecraft); dannypx.foe.handler.logic.FoeProfiler.end("tick ServerLooks", _p); });
                dannypx.foe.helper.Safe.run("tick UpdateCheckHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.io.UpdateCheckHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick UpdateCheckHandler", _p); });
                // Fetch
                dannypx.foe.helper.Safe.run("tick TabOverlayHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.tabOverlayHandler.get()) TabOverlayHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick TabOverlayHandler", _p); });
                dannypx.foe.helper.Safe.run("tick ScoreboardHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.scoreboardHandler.get()) ScoreboardHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick ScoreboardHandler", _p); });
                dannypx.foe.helper.Safe.run("tick LocalPlayerHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.localPlayerHandler.get()) LocalPlayerHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick LocalPlayerHandler", _p); });
                dannypx.foe.helper.Safe.run("tick BossEventHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.bossEventHandler.get()) BossEventHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick BossEventHandler", _p); });
                dannypx.foe.helper.Safe.run("tick InventoryHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.inventoryHandler.get()) InventoryHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick InventoryHandler", _p); });
                dannypx.foe.helper.Safe.run("tick NetworkHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.networkHandler.get()) NetworkHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick NetworkHandler", _p); });

                // IO
                dannypx.foe.helper.Safe.run("tick DataFileHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.dataFileHandler.get()) DataFileHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick DataFileHandler", _p); });

                // Logic
                dannypx.foe.helper.Safe.run("tick KeyBindHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.keyBindHandler.get()) KeyBindHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick KeyBindHandler", _p); });
                dannypx.foe.helper.Safe.run("tick SlotLocks", dannypx.foe.handler.logic.SlotLocks::tick);
                dannypx.foe.helper.Safe.run("tick BaitSorterHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); BaitSorterHandler.instance().tick(minecraft); dannypx.foe.handler.logic.FoeProfiler.end("tick BaitSorterHandler", _p); });
                dannypx.foe.helper.Safe.run("tick ContestTrackerHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); ContestTrackerHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick ContestTrackerHandler", _p); });
                dannypx.foe.helper.Safe.run("tick ContestBaitSheetHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); ContestBaitSheetHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick ContestBaitSheetHandler", _p); });
                dannypx.foe.helper.Safe.run("tick AmuletStars", () -> dannypx.foe.handler.store.AmuletStars.tick(minecraft));
                dannypx.foe.helper.Safe.run("tick ItemPrices", () -> dannypx.foe.handler.store.ItemPrices.tick(minecraft));
                dannypx.foe.helper.Safe.run("tick RewardIcons", () -> dannypx.foe.handler.store.RewardIcons.tick(minecraft));
                dannypx.foe.helper.Safe.run("tick BaitPictures", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.store.BaitPictures.tick(minecraft); dannypx.foe.handler.logic.FoeProfiler.end("tick BaitPictures", _p); });
                dannypx.foe.helper.Safe.run("tick CatchSound", dannypx.foe.handler.logic.CatchSound::tick);
                dannypx.foe.helper.Safe.run("tick AutotipHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); AutotipHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick AutotipHandler", _p); });
                dannypx.foe.helper.Safe.run("tick FullInventoryHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); FullInventoryHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick FullInventoryHandler", _p); });
                dannypx.foe.helper.Safe.run("tick PetPriceSheetHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); /* the old online price sheet is no longer used: Pet Prices are your own */ dannypx.foe.handler.logic.FoeProfiler.end("tick PetPriceSheetHandler", _p); });
                dannypx.foe.helper.Safe.run("tick DailyQuestHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); DailyQuestHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick DailyQuestHandler", _p); });
                dannypx.foe.helper.Safe.run("tick QuestWarning", dannypx.foe.handler.renderer.QuestWarning::tick);
                dannypx.foe.helper.Safe.run("tick NotifySounds", dannypx.foe.handler.store.NotifySounds::tick);
                dannypx.foe.helper.Safe.run("tick PowerHandler", () -> dannypx.foe.handler.logic.PowerHandler.instance().tick());
                dannypx.foe.helper.Safe.run("tick ProfileStatsHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.ProfileStatsHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick ProfileStatsHandler", _p); });
                dannypx.foe.helper.Safe.run("tick SilentMenuHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.SilentMenuHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick SilentMenuHandler", _p); });
                dannypx.foe.helper.Safe.run("tick snapped fish", () -> dannypx.foe.handler.logic.SnappedFish.tick(minecraft));
                dannypx.foe.helper.Safe.run("tick CompSyncHandler", () -> dannypx.foe.handler.logic.CompSyncHandler.instance().tick());
                dannypx.foe.helper.Safe.run("tick collections once", dannypx.foe.handler.fetch.CollectionsSync::onceTick);
                dannypx.foe.helper.Safe.run("tick season event", () -> dannypx.foe.handler.logic.SeasonEventHandler.instance().tick());
                dannypx.foe.helper.Safe.run("tick AlertHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.AlertHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick AlertHandler", _p); });
                dannypx.foe.helper.Safe.run("tick CommunityEventHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.CommunityEventHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick CommunityEventHandler", _p); });
                dannypx.foe.helper.Safe.run("tick EventTimesHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.EventTimesHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick EventTimesHandler", _p); });
                dannypx.foe.helper.Safe.run("tick LastEvents", dannypx.foe.handler.logic.LastEvents::tick);
                dannypx.foe.helper.Safe.run("tick WeatherEventHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.WeatherEventHandler.instance().tick(dannypx.foe.handler.fetch.BossEventHandler.instance().barIcons(), dannypx.foe.handler.logic.WeatherEventHandler.here(), System.currentTimeMillis()); dannypx.foe.handler.logic.FoeProfiler.end("tick WeatherEventHandler", _p); });
                dannypx.foe.helper.Safe.run("tick FindHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.FindHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick FindHandler", _p); });
                dannypx.foe.helper.Safe.run("tick FriendInfoHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.FriendInfoHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick FriendInfoHandler", _p); });
                // (after the ones that read hidden menus: a click that waited for them goes now)
                dannypx.foe.helper.Safe.run("tick your clicks", () -> dannypx.foe.handler.logic.YourClicks.tick(minecraft));
                dannypx.foe.helper.Safe.run("tick ActiveBoostersHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.ActiveBoostersHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick ActiveBoostersHandler", _p); });
                dannypx.foe.helper.Safe.run("tick MiniEventHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.MiniEventHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick MiniEventHandler", _p); });
                dannypx.foe.helper.Safe.run("tick BobberTimerHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.BobberTimerHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick BobberTimerHandler", _p); });
                dannypx.foe.helper.Safe.run("tick SessionStatsHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.SessionStatsHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick SessionStatsHandler", _p); });
                dannypx.foe.helper.Safe.run("tick FishSessionHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); FishSessionHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick FishSessionHandler", _p); });
                dannypx.foe.helper.Safe.run("tick FoerStatsImporter", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.io.FoerStatsImporter.tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick FoerStatsImporter", _p); });
                dannypx.foe.helper.Safe.run("tick FoeStatsImporter", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.io.FoeStatsImporter.tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick FoeStatsImporter", _p); });
                dannypx.foe.helper.Safe.run("tick PetLocationHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); dannypx.foe.handler.logic.PetLocationHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick PetLocationHandler", _p); });
                dannypx.foe.helper.Safe.run("tick CatchingHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.catchingHandler.get()) CatchingHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick CatchingHandler", _p); });
                dannypx.foe.helper.Safe.run("tick HitResultHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.rayCastHandler.get()) HitResultHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick HitResultHandler", _p); });
                dannypx.foe.helper.Safe.run("tick NotifierHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.notifierHandler.get()) NotifierHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick NotifierHandler", _p); });
                dannypx.foe.helper.Safe.run("tick CrewHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.crewHandler.get()) CrewHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick CrewHandler", _p); });
                dannypx.foe.helper.Safe.run("tick LightHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.lightHandler.get()) LightHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick LightHandler", _p); });
                dannypx.foe.helper.Safe.run("tick TimerHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.timerHandler.get()) TimerHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick TimerHandler", _p); });
                dannypx.foe.helper.Safe.run("tick QuestHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.questHandler.get()) QuestHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick QuestHandler", _p); });

                // Renderer
                dannypx.foe.helper.Safe.run("tick HudRenderHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.hudRenderHandler.get()) HudRenderHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick HudRenderHandler", _p); });

                // Placeholder Engine
                dannypx.foe.helper.Safe.run("tick PlaceholderHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); PlaceholderHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick PlaceholderHandler", _p); });

            } else {
                dannypx.foe.helper.Safe.run("tick LoadingHandler", () -> { long _p = dannypx.foe.handler.logic.FoeProfiler.mark(); if(Configs.handlerConfig.loadingHandler.get()) LoadingHandler.instance().tick(); dannypx.foe.handler.logic.FoeProfiler.end("tick LoadingHandler", _p); });
            }
        }
    }

    private void registerEntityModels() {
        EntityModelLayerRegistry.registerModelLayer(FishingHookEntityModel.MODEL_LAYER, FishingHookEntityModel::generateModel);
        EntityModelLayerRegistry.registerModelLayer(FishingHookEntityModel.ROUND_LAYER, FishingHookEntityModel::generateRoundModel);
    }
}
