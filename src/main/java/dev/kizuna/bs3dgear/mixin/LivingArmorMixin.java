package dev.kizuna.bs3dgear.mixin;

import dev.kizuna.bs3dgear.server.armor.GearCombat;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 生物身上的 BS3D 穿戴物和玩家一样会磨。原版这里是空的；玩家整个重写了它，走 PlayerArmorMixin，不会磨两遍。 */
@Mixin(LivingEntity.class)
abstract class LivingArmorMixin {
    @Inject(method = "hurtArmor", at = @At("TAIL"))
    private void gear$hurtWornGear(DamageSource source, float damage, CallbackInfo callback) {
        GearCombat.hurtArmor((LivingEntity) (Object) this, source, damage);
    }
}
