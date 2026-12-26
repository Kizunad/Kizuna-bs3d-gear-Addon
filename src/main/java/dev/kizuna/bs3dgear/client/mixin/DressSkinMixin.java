package dev.kizuna.bs3dgear.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.kizuna.bs3dgear.client.DressSkins;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 穿整身行头的生物，在取贴图这一步换成合好的皮肤；哪个渲染器画都一样，使用方不用写代码。 */
@Mixin(LivingEntityRenderer.class)
abstract class DressSkinMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;"
            + "Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void gear$rememberDress(LivingEntity entity, LivingEntityRenderState state, float partialTick,
            CallbackInfo callback) {
        DressSkins.extract(entity, state);
    }

    @ModifyExpressionValue(method = "getRenderType", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getTextureLocation("
                    + "Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)"
                    + "Lnet/minecraft/resources/Identifier;"))
    private Identifier gear$dressSkin(Identifier own, @Local(argsOnly = true) LivingEntityRenderState state) {
        return DressSkins.texture(state, own);
    }
}
