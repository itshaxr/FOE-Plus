package dannypx.foe.mixin.inject;

import dannypx.foe.config.Configs;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Short badges in chat (HUD settings → Short badges in chat): every line that reaches the chat, the server's, other
 * players' and FOE+'s own, has its rank, rarity and variant badges drawn short (a letter on the badge's colour).
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @org.spongepowered.asm.mixin.Unique
    private static final java.util.regex.Pattern REWARD = java.util.regex.Pattern.compile("^\\s*\\+\\s*[┗└]");
    @org.spongepowered.asm.mixin.Unique
    private static final java.util.regex.Pattern KEEP = java.util.regex.Pattern.compile(
            "chum|bait\\s*box|\\bpets?\\b", java.util.regex.Pattern.CASE_INSENSITIVE);

    @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"), argsOnly = true)
    private Component foeplus$shortBadges(Component message, Component same, MessageSignature signature, net.minecraft.client.multiplayer.chat.GuiMessageSource source, GuiMessageTag tag) {
        if (message == null) return message;
        boolean shortBadges = Configs.hudConfig.chatShortRarityBadges.get();
        // a staff member who's a designer too: their STAFF badge half pink, half blue
        Component duo = dannypx.foe.helper.Safe.get("chat duo badge", () -> dannypx.foe.helper.DuoBadge.apply(message, shortBadges), message);
        if (!shortBadges) return duo;
        // a mini event's reward line ("+ ┗ COMMON Cape Cod"), and any line about a chummer, a bait box or a pet:
        // their rarity badges stay full, only players' ranks go short
        if (REWARD.matcher(duo.getString()).find() || KEEP.matcher(duo.getString()).find())
            return dannypx.foe.helper.Safe.get("chat short badges", () -> dannypx.foe.helper.SimpleTagFont.apply(duo, true, false), duo);
        return dannypx.foe.helper.Safe.get("chat short badges", () -> dannypx.foe.screens.element.hud.PanelElement.shortBadges(
                dannypx.foe.helper.SimpleTagFont.apply(duo, true, true)), duo);
    }
}
