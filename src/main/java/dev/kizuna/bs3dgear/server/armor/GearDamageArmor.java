package dev.kizuna.bs3dgear.server.armor;

import dev.kizuna.meridian.vanilla.fabric.DamageEquipmentOverrides;
import dev.kizuna.meridian.vanilla.fabric.VanillaDamageFabric;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * 把身上穿戴物按部位交给 Damage 的命中结算。头、身、腿、脚按 Damage 问的原版槽回答；颈归头槽，
 * 颈零件（护颈、护心镜这类挂在颈上的）加在头的读数上。臂（Damage 问时槽为空）分两段：
 * 上臂读臂甲加肩零件，前臂和手读臂甲加腕零件。上臂另看身甲：身甲本来就盖住上臂，没有臂甲时身甲加肩零件，
 * 有臂甲时取臂甲和身甲两边较强的一边，戴上臂甲或护肩不会让上臂反而变弱。
 * 某部位 Gear 只有零件、甲层空着时，原版槽里的那件护甲照样算进去。Gear 在该处什么都没有就不认领，
 * Damage 照原来读原版槽（上臂由 Damage 的回退槽交给身甲，前臂和手不受保护）。
 */
public final class GearDamageArmor implements DamageEquipmentOverrides.Provider {
    private static final String NECK = "neck";
    private static final Set<String> UPPER_ARMS = Set.of("left_upper_arm", "right_upper_arm");
    private static final Set<String> LOWER_ARMS = Set.of("left_forearm", "right_forearm", "left_hand", "right_hand");

    public static void register() {
        DamageEquipmentOverrides.register(new GearDamageArmor());
    }

    @Override
    public Optional<VanillaDamageFabric.LocalArmor> armor(LivingEntity target, String part,
                                                         Optional<EquipmentSlot> slot) {
        if (!(target instanceof ServerPlayer player)) {
            return Optional.empty();
        }
        var parts = GearArmor.parts(player);
        if (slot.isPresent()) {
            var reading = ofSlot(slot.get()).flatMap(gearPart -> Optional.ofNullable(parts.get(gearPart)))
                    .map(value -> withVanilla(value, player, slot.get()));
            if (slot.get() == EquipmentSlot.HEAD && NECK.equals(part)) {
                var neck = GearArmor.span(player, GearArmor.Span.NECK);
                if (neck.isPresent()) {
                    return Optional.of(plus(reading.orElseGet(() -> vanilla(player, EquipmentSlot.HEAD)),
                            neck.get()));
                }
            }
            return reading;
        }
        if (LOWER_ARMS.contains(part)) {
            return GearArmor.span(player, GearArmor.Span.LOWER_ARM)
                    .map(arm -> local(arm.armor(), arm.toughness(), arm.durability()));
        }
        if (!UPPER_ARMS.contains(part)) {
            return Optional.empty();
        }
        var upper = GearArmor.span(player, GearArmor.Span.UPPER_ARM);
        if (upper.isEmpty()) {
            return Optional.empty();
        }
        var arm = upper.get();
        var body = Optional.ofNullable(parts.get(ArmorPart.BODY))
                .map(reading -> withVanilla(reading, player, EquipmentSlot.CHEST))
                .orElseGet(() -> vanilla(player, EquipmentSlot.CHEST));
        // 身甲那一边只加肩零件，按身的总上限封顶。
        var underBody = stack(body, arm.pieceArmorCapped(), arm.pieceToughnessCapped(), arm.durability(),
                ArmorPart.BODY);
        if (arm.layerArmor() <= 0 && arm.layerToughness() <= 0) {
            return Optional.of(underBody);
        }
        var underGuard = local(arm.armor(), arm.toughness(), arm.durability());
        return Optional.of(underGuard.armor() >= underBody.armor() ? underGuard : underBody);
    }

    @Override
    public Optional<VanillaDamageFabric.WeaponDamageCap> weapon(VanillaDamageFabric.DamageProvider source) {
        return Optional.empty();
    }

    private static Optional<ArmorPart> ofSlot(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> Optional.of(ArmorPart.HEAD);
            case CHEST -> Optional.of(ArmorPart.BODY);
            case LEGS -> Optional.of(ArmorPart.LEGS);
            case FEET -> Optional.of(ArmorPart.FEET);
            default -> Optional.empty();
        };
    }

    private static VanillaDamageFabric.LocalArmor withVanilla(GearArmor.PartArmor reading, ServerPlayer player,
                                                             EquipmentSlot slot) {
        // 甲层有 Gear 的甲时原版槽穿不上东西；只有零件时，原版那件照常保护，耐久取它的。
        if (reading.layerArmor() > 0 || reading.layerToughness() > 0) {
            return local(reading.armor(), reading.toughness(), reading.durability());
        }
        var vanilla = vanilla(player, slot);
        return stack(vanilla, reading.armor(), reading.toughness(), reading.durability(),
                ofSlot(slot).orElseThrow());
    }

    /** 在一处读数上加一段零件；耐久照旧取原来那件，原来那处没有可损耗的才取零件的。 */
    private static VanillaDamageFabric.LocalArmor plus(VanillaDamageFabric.LocalArmor base,
                                                      GearArmor.PartArmor pieces) {
        return stack(base, pieces.armor(), pieces.toughness(), pieces.durability(), ArmorPart.HEAD);
    }

    /** 零件叠在一处读数上，合计不过这一部位的总上限；原来那处本身就更高的（下界合金的韧性）照留，不会被零件压低。 */
    private static VanillaDamageFabric.LocalArmor stack(VanillaDamageFabric.LocalArmor base, double armor,
                                                       double toughness, OptionalDouble durability, ArmorPart part) {
        var limits = GearArmor.limits();
        return local(Math.max(base.armor(), Math.min(base.armor() + armor, limits.partArmor(part))),
                Math.max(base.toughness(), Math.min(base.toughness() + toughness, limits.partToughness())),
                base.remainingDurability().isPresent() ? base.remainingDurability() : durability);
    }

    private static VanillaDamageFabric.LocalArmor vanilla(ServerPlayer player, EquipmentSlot slot) {
        ItemStack stack = player.getItemBySlot(slot);
        var modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        double armor = modifiers.compute(Attributes.ARMOR, 0, slot);
        double toughness = modifiers.compute(Attributes.ARMOR_TOUGHNESS, 0, slot);
        OptionalDouble durability = armor > 0 && stack.isDamageableItem()
                ? OptionalDouble.of(Math.clamp(1 - stack.getDamageValue() / (double) stack.getMaxDamage(), 0.0, 1.0))
                : OptionalDouble.empty();
        return local(armor, toughness, durability);
    }

    private static VanillaDamageFabric.LocalArmor local(double armor, double toughness, OptionalDouble durability) {
        return new VanillaDamageFabric.LocalArmor(Math.max(0, armor), Math.max(0, toughness), durability);
    }
}
