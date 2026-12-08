package dev.kizuna.bs3dgear.mixin;

import dev.kizuna.bs3dgear.server.armor.GearCombat;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 原版磨完四个护甲槽后，接着磨身上的 BS3D 穿戴物。 */
@Mixin(Player.class)
abstract class PlayerArmorMixin {
    @Inject(method = "hurtArmor", at = @At("TAIL"))
    private void gear$hurtWornGear(DamageSource source, float damage, CallbackInfo callback) {
        if ((Object) this instanceof ServerPlayer player) {
            GearCombat.hurtArmor(player, source, damage);
        }
    }
}
