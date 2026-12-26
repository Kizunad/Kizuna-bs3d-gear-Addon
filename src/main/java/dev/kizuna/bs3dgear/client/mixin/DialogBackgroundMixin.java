package dev.kizuna.bs3dgear.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** 对话框正文后面垫上原版选项列表那层暗底，白字压在天空和人身上也看得清。 */
@Mixin(DialogScreen.class)
abstract class DialogBackgroundMixin extends Screen {
    private static final Identifier LIST_BACKGROUND =
            Identifier.withDefaultNamespace("textures/gui/inworld_menu_list_background.png");
    @Shadow
    @Final
    private HeaderAndFooterLayout layout;

    private DialogBackgroundMixin(Component title) {
        super(title);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(context, mouseX, mouseY, partialTick);
        extractMenuBackgroundTexture(context, LIST_BACKGROUND, 0, layout.getHeaderHeight(), 0, 0, width,
                layout.getContentHeight());
    }
}
