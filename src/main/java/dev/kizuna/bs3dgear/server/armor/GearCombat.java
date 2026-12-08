package dev.kizuna.bs3dgear.server.armor;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.Stats;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentTarget;
import org.apache.commons.lang3.mutable.MutableFloat;

/** 原版只看装备槽的受击规则：护甲磨损、保护类附魔、荆棘，把身上 BS3D 穿戴物一并算进去。 */
public final class GearCombat {
    // 与原版 LivingEntity.doHurtEquipment 相同：每 4 点伤害磨 1 点耐久，至少 1 点。
    private static final float DAMAGE_PER_DURABILITY = 4.0F;
    private static final float BREAK_VOLUME = 0.8F;
    private static final float BREAK_PITCH = 0.8F;
    private static final float BREAK_PITCH_SPREAD = 0.4F;
    private static final int BREAK_PARTICLES = 5;
    private static final double PARTICLE_SPREAD = 0.3;
    private static final double PARTICLE_SPEED = 0.05;

    private GearCombat() {}

    public static void hurtArmor(ServerPlayer player, DamageSource source, float damage) {
        // 照原版护甲：免疫该伤害类型或不掉耐久的物品跳过；碎了的从层上卸下销毁。
        if (damage <= 0) {
            return;
        }
        int durability = (int) Math.max(1.0F, damage / DAMAGE_PER_DURABILITY);
        Map<String, ItemStack> changed = new HashMap<>();
        for (var worn : WornGear.read(player)) {
            var stack = worn.stack();
            if (!stack.isDamageableItem() || !stack.canBeHurtBy(source)) {
                continue;
            }
            var before = stack.copy();
            var breakSound = stack.get(DataComponents.BREAK_SOUND);
            stack.hurtAndBreak(durability, player.level(), player, item -> broken(player, item, breakSound));
            if (!ItemStack.matches(before, stack)) {
                changed.put(worn.id(), stack);
            }
        }
        WornGear.write(player, changed);
    }

    public static float damageProtection(ServerLevel level, ServerPlayer player, DamageSource source) {
        var protection = new MutableFloat();
        for (var worn : WornGear.read(player)) {
            var stack = worn.stack();
            forEachEnchantment(worn, (enchantment, enchantmentLevel, slot) -> enchantment.value()
                    .modifyDamageProtection(level, enchantmentLevel, stack, player, source, protection));
        }
        return protection.floatValue();
    }

    public static void postAttack(ServerLevel level, ServerPlayer victim, DamageSource source) {
        // 荆棘这类受击后效果会磨自己的耐久，效果跑完后把变动写回身上。
        Map<String, ItemStack> changed = new HashMap<>();
        for (var worn : WornGear.read(victim)) {
            var stack = worn.stack();
            var before = stack.copy();
            var breakSound = stack.get(DataComponents.BREAK_SOUND);
            forEachEnchantment(worn, (enchantment, enchantmentLevel, slot) -> {
                var inUse = new EnchantedItemInUse(stack, slot, victim, item -> broken(victim, item, breakSound));
                enchantment.value().doPostAttack(level, enchantmentLevel, inUse, EnchantmentTarget.VICTIM,
                        victim, source);
            });
            if (!ItemStack.matches(before, stack)) {
                changed.put(worn.id(), stack);
            }
        }
        WornGear.write(victim, changed);
    }

    private static void forEachEnchantment(WornGear.Worn worn, EnchantmentVisitor visitor) {
        // 一件覆盖几个部位也只算一次；槽取覆盖部位中第一个附魔认可的，例如摔落保护取脚。
        for (var entry : worn.stack().getEnchantments().entrySet()) {
            Holder<Enchantment> enchantment = entry.getKey();
            for (ArmorPart part : ArmorPart.values()) {
                if (worn.coverage().parts().contains(part) && enchantment.value().matchingSlot(part.slot())) {
                    visitor.accept(enchantment, entry.getIntValue(), part.slot());
                    break;
                }
            }
        }
    }

    private static void broken(ServerPlayer player, Item item, Holder<SoundEvent> breakSound) {
        // 原版护甲碎裂由客户端按装备槽播放；穿戴物不在槽里，改由服务端广播同样的声音和碎屑。
        var level = player.level();
        if (breakSound != null && !player.isSilent()) {
            float pitch = BREAK_PITCH + player.getRandom().nextFloat() * BREAK_PITCH_SPREAD;
            level.playSound(null /* except */, player.getX(), player.getY(), player.getZ(),
                    breakSound.value(), player.getSoundSource(), BREAK_VOLUME, pitch);
        }
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, item), player.getX(), player.getEyeY(),
                player.getZ(), BREAK_PARTICLES, PARTICLE_SPREAD, PARTICLE_SPREAD, PARTICLE_SPREAD, PARTICLE_SPEED);
        player.awardStat(Stats.ITEM_BROKEN.get(item));
    }

    @FunctionalInterface
    private interface EnchantmentVisitor {
        void accept(Holder<Enchantment> enchantment, int level, EquipmentSlot slot);
    }
}
