package dev.kizuna.bs3dgear.mixin;

import dev.kizuna.bs3dgear.server.armor.GearCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import java.util.function.Consumer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 原版附魔只遍历装备槽；保护类附魔和受击后效果（荆棘）补上身上的 BS3D 穿戴物。 */
@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperMixin {
    @Inject(method = "getDamageProtection", at = @At("RETURN"), cancellable = true)
    private static void gear$wornProtection(ServerLevel level, LivingEntity entity, DamageSource source,
                                            CallbackInfoReturnable<Float> callback) {
        if (entity instanceof ServerPlayer player) {
            float worn = GearCombat.damageProtection(level, player, source);
            callback.setReturnValue(callback.getReturnValueF() + worn);
        }
    }

    @Inject(method = "doPostAttackEffectsWithItemSourceOnBreak", at = @At("TAIL"))
    private static void gear$wornPostAttack(ServerLevel level, Entity victim, DamageSource source,
                                            ItemStack weapon, Consumer<Item> onBreak,
                                            CallbackInfo callback) {
        if (victim instanceof ServerPlayer player) {
            GearCombat.postAttack(level, player, source);
        }
    }
}
