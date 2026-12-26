package dev.kizuna.bs3dgear.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.kizuna.bs3dgear.client.DialogText;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.body.PlainMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 对话框里的文字和物品说明，建控件之前先按中文的规矩折好行。 */
@Mixin(targets = {"net.minecraft.client.gui.screens.dialog.body.DialogBodyHandlers$PlainMessageHandler",
        "net.minecraft.client.gui.screens.dialog.body.DialogBodyHandlers$ItemHandler"})
abstract class DialogTextMixin {
    @WrapOperation(method = "createControls*", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/dialog/body/PlainMessage;contents()Lnet/minecraft/network/chat/Component;"))
    private Component gear$wrapText(PlainMessage message, Operation<Component> original) {
        return DialogText.wrap(original.call(message), message.width(), Minecraft.getInstance().font);
    }
}
