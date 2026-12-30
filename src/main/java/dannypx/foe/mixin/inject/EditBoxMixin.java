package dannypx.foe.mixin.inject;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.ConnectionHandler;
import dannypx.foe.handler.store.ProfileDataHandler;
import dannypx.foe.helper.TextHelper;
import dannypx.foe.interfaces.ICrewInputHolder;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
public abstract class EditBoxMixin extends AbstractWidget implements ICrewInputHolder, dannypx.foe.compat.Edit.Filtered {
    //region Text a box doesn't take (dannypx.foe.compat.Edit)
    @Unique
    private java.util.function.Predicate<String> foe$allowed;
    @Shadow private String value;
    @Shadow private int maxLength;
    @Shadow private int cursorPos;
    @Shadow private int highlightPos;

    @Unique
    @Override
    public void foe$filter(java.util.function.Predicate<String> allowed) {
        foe$allowed = allowed;
    }

    @Inject(method = "setValue", at = @At("HEAD"), cancellable = true)
    private void foe$filterSet(String text, CallbackInfo ci) {
        if (foe$allowed != null && !foe$allowed.test(text)) ci.cancel();
    }

    /// What the box would hold after it, worked out as the game does.
    @Inject(method = "insertText", at = @At("HEAD"), cancellable = true)
    private void foe$filterInsert(String text, CallbackInfo ci) {
        if (foe$allowed == null) return;
        int from = Math.min(cursorPos, highlightPos), to = Math.max(cursorPos, highlightPos);
        int room = maxLength - value.length() - (from - to);
        if (room <= 0) return;
        String in = net.minecraft.util.StringUtil.filterText(text);
        if (room < in.length()) in = in.substring(0, Character.isHighSurrogate(in.charAt(room - 1)) ? room - 1 : room);
        if (!foe$allowed.test(new StringBuilder(value).replace(from, to, in).toString())) ci.cancel();
    }

    @Inject(method = "deleteCharsToPos", at = @At("HEAD"), cancellable = true)
    private void foe$filterDelete(int pos, CallbackInfo ci) {
        // with text selected the game deletes by inserting nothing: insertText's to check
        if (foe$allowed == null || value.isEmpty() || highlightPos != cursorPos) return;
        int from = Math.min(pos, cursorPos), to = Math.max(pos, cursorPos);
        if (from != to && !foe$allowed.test(new StringBuilder(value).delete(from, to).toString())) ci.cancel();
    }
    //endregion

    @Final
    @Shadow
    private Font font;

    @Unique
    private boolean chatInput;

    @Unique
    private int origX;

    @Unique
    private int origW;

    @Unique
    private boolean shifted;

    @Unique
    private final Component badge = Component.literal(TextHelper.smallCaps("crew"));

    @Shadow
    public abstract String getValue();

    public EditBoxMixin(int i, int j, int k, int l, Component component) {
        super(i, j, k, l, component);
    }

    @Unique
    private int badgeWidth() {
        return this.font.width(badge) + 6;
    }

    @Unique
    private boolean shouldShowBadge() {
        return this.chatInput
                && ProfileDataHandler.instance().getProfileData().isInCrewChat
                && !this.getValue().startsWith("/");
    }

    @Unique
    @Override
    public void foer$setChatInput(boolean v) {
        this.chatInput = v;
    }

    @Unique
    private void push() {
        if (!this.shouldShowBadge() || this.shifted) return;

        int off = this.badgeWidth() + 3;
        this.origX = this.getX();
        this.origW = this.getWidth();
        this.setX(this.origX + off);
        this.setWidth(this.origW - off);
        this.shifted = true;
    }

    @Unique
    private void pop() {
        if (!this.shifted) return;
        this.setX(this.origX);
        this.setWidth(this.origW);
        this.shifted = false;
    }

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void injectRenderWidgetHead(GuiGraphicsExtractor guiGraphics, int i, int j, float f, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.editBoxMixinRenderWidgetHead.get()
                    && Configs.rendererConfig.showCrewChatMarker.get()
                    && ProfileDataHandler.instance().getProfileData().isInCrewChat
            ) {
                this.push();
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("EditBoxMixin.injectRenderWidgetHead", foe$t);
        }
    }

    @Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
    private void injectRenderWidgetReturn(GuiGraphicsExtractor guiGraphics, int i, int j, float f, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.editBoxMixinRenderWidgetReturn.get()
                    && Configs.rendererConfig.showCrewChatMarker.get()
                    && ProfileDataHandler.instance().getProfileData().isInCrewChat
            ) {
                boolean was = this.shifted;
                this.pop();

                if (!was) return;

                int x = this.getX() - 2, y = this.getY() - 2;

                guiGraphics.fill(x, y, x + this.badgeWidth(), y + this.getHeight(), 0xFF4B724A);
                guiGraphics.text(this.font, this.badge, x + 3, getY(), CommonColors.WHITE, false);
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("EditBoxMixin.injectRenderWidgetReturn", foe$t);
        }
    }

    @Inject(method = "onClick", at = @At("HEAD"))
    private void injectOnClickHead(MouseButtonEvent mouseButtonEvent, boolean bl, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.editBoxMixinOnClickHead.get()
                    && Configs.rendererConfig.showCrewChatMarker.get()
                    && ProfileDataHandler.instance().getProfileData().isInCrewChat
            ) {
                this.push();
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("EditBoxMixin.injectOnClickHead", foe$t);
        }
    }
    @Inject(method = "onClick", at = @At("RETURN"))
    private void injectOnClickReturn(MouseButtonEvent mouseButtonEvent, boolean bl, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.editBoxMixinOnClickReturn.get()
                    && Configs.rendererConfig.showCrewChatMarker.get()
                    && ProfileDataHandler.instance().getProfileData().isInCrewChat
            ) {
                this.pop();
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("EditBoxMixin.injectOnClickReturn", foe$t);
        }
    }

    @Inject(method = "onDrag", at = @At("HEAD"))
    private void injectOnDragHead(MouseButtonEvent e, double dx, double dy, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.editBoxMixinOnDragHead.get()
                    && Configs.rendererConfig.showCrewChatMarker.get()
                    && ProfileDataHandler.instance().getProfileData().isInCrewChat
            ) {
                this.push();
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("EditBoxMixin.injectOnDragHead", foe$t);
        }
    }
    @Inject(method = "onDrag", at = @At("RETURN"))
    private void injectOnDragReturn(MouseButtonEvent e, double dx, double dy, CallbackInfo ci) {
        try {
            if(ConnectionHandler.instance().isOnServer()
                    && Configs.mainConfig.enableMod.get()
                    && Configs.mixinConfig.editBoxMixinOnDragReturn.get()
                    && Configs.rendererConfig.showCrewChatMarker.get()
                    && ProfileDataHandler.instance().getProfileData().isInCrewChat
            ) {
                this.pop();
            }
    
        } catch (Throwable foe$t) {
            if (foe$t instanceof VirtualMachineError foe$e) throw foe$e;
            dannypx.foe.helper.Safe.report("EditBoxMixin.injectOnDragReturn", foe$t);
        }
    }
}
