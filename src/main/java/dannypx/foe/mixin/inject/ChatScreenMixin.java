package dannypx.foe.mixin.inject;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.store.ProfileDataHandler;
import dannypx.foe.interfaces.ICrewInputHolder;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Shadow
    protected EditBox input;

    /// What FOE+'s grey "[item]" hint still has to type (null: no hint up).
    @org.spongepowered.asm.mixin.Unique
    private String foe$tagRest;

    /// Typing "[" (or "[it"...) at the end of a chat line: the rest of "[item]" shows in grey, and Tab types it.
    @Inject(method = "onEdited", at = @At("TAIL"))
    private void injectTagHint(String value, CallbackInfo ci) {
        try {
            foe$tagRest = null;
            if (!ConnectionHandler.instance().isOnServer() || !Configs.mainConfig.enableMod.get()) return;
            String text = this.input.getValue();
            if (text.startsWith("/") || this.input.getCursorPosition() != text.length()) return;
            String word = text.substring(text.lastIndexOf(' ') + 1);
            if (word.isEmpty()) return;
            for (String tag : dannypx.foe.handler.logic.ChatCompletionsHandler.TAGS) {
                if (tag.length() > word.length() && tag.regionMatches(true, 0, word, 0, word.length())) {
                    foe$tagRest = tag.substring(word.length());
                    this.input.setSuggestion(foe$tagRest);
                    return;
                }
            }
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("ChatScreenMixin.injectTagHint", foe$t);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void injectTagTab(net.minecraft.client.input.KeyEvent event, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        try {
            if (event.key() != dannypx.foe.compat.GLFW.GLFW_KEY_TAB || foe$tagRest == null) return;
            if (this.input.getCursorPosition() != this.input.getValue().length()) return;
            String rest = foe$tagRest;
            foe$tagRest = null;
            this.input.insertText(rest);        // onEdited runs again: the hint goes, the tag being whole
            cir.setReturnValue(true);
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("ChatScreenMixin.injectTagTab", foe$t);
        }
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void injectInit(CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.chatScreenMixinInit.get()
                    && Configs.rendererConfig.showCrewChatMarker.get()
                    && ProfileDataHandler.instance().getProfileData().isInCrewChat
            ) {
                ((ICrewInputHolder) this.input).foer$setChatInput(true);
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("ChatScreenMixin.injectInit", foe$t);
        }
    }
}
