package dev.kizuna.bs3dgear.server.armor;

import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.item.WearableLayers;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * 身上穿戴物的防御按部位（头、身、臂、腿、脚）算：甲全额计入，零件按部位合计后封顶，
 * 两样相加再按部位封一道，叠多少件都不超过下界合金同部位的甲。
 * 伤害按命中部位读 {@link #parts}；人身上的原版护甲、韧性属性只放合计（零件韧性全身合计封顶，
 * 全身护甲、韧性再封顶），给原版护甲条和没有身体的结算用。
 */
public final class GearArmor {
    private static final Identifier ARMOR_ID = Identifier.fromNamespaceAndPath("bs3d_gear", "worn_armor");
    private static final Identifier TOUGHNESS_ID = Identifier.fromNamespaceAndPath("bs3d_gear", "worn_toughness");
    private static final Identifier KNOCKBACK_ID = Identifier.fromNamespaceAndPath("bs3d_gear", "worn_knockback");
    private static ArmorLimits limits = ArmorLimits.DEFAULTS;
    private static volatile Map<ArmorPart, Double> bestLayerCache;

    private GearArmor() {}

    public static void configure(ArmorLimits value) {
        limits = Objects.requireNonNull(value);
        bestLayerCache = null;
    }

    /**
     * 一个部位的「满格」护甲：已注册穿戴物里这一部位甲层护甲最高的那件，加这一部位的零件上限，
     * 不超过部位总上限。
     * 界面按 {@code parts(...).get(part).armor() / fullArmor(part)} 画填充比例，和伤害用同一份上限配置。
     * 物品注册冻结后才可调用；结果缓存到下次 {@link #configure}。
     */
    public static double fullArmor(ArmorPart part) {
        var table = bestLayerCache;
        if (table == null) {
            table = bestLayerArmor();
            bestLayerCache = table;
        }
        return Math.min(table.getOrDefault(part, 0.0) + limits.pieceArmor(part), limits.partArmor(part));
    }

    private static Map<ArmorPart, Double> bestLayerArmor() {
        var best = new EnumMap<ArmorPart, Double>(ArmorPart.class);
        for (var item : BuiltInRegistries.ITEM) {
            var stack = item.getDefaultInstance();
            var type = WearableItems.definition(stack);
            if (type == null) {
                continue;
            }
            var coverage = ArmorPart.coverage(type);
            if (coverage.kind() != ArmorPart.Kind.ARMOR) {
                continue;
            }
            parts(List.of(new WornGear.Worn("0", stack, coverage)), limits)
                    .forEach((part, reading) -> best.merge(part, reading.layerArmor(), Math::max));
        }
        return Map.copyOf(best);
    }

    /** 部位总封顶，给要把别处的甲和零件合起来算的结算用。 */
    static ArmorLimits limits() {
        return limits;
    }

    public static void refresh(LivingEntity wearer) {
        // 修饰为非持久化值：穿脱、加载和换实体后都从实际库存重算，固定 ID 保证重复通知幂等。
        var totals = totals(WornGear.read(wearer), limits);
        update(wearer, Attributes.ARMOR, ARMOR_ID, totals.armor());
        update(wearer, Attributes.ARMOR_TOUGHNESS, TOUGHNESS_ID, totals.toughness());
        update(wearer, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_ID, totals.knockback());
    }

    /** 身上每个部位的读数，给伤害结算和界面用；没有穿戴物的部位不在表里。 */
    public static Map<ArmorPart, PartArmor> parts(LivingEntity wearer) {
        return parts(WornGear.read(wearer), limits);
    }

    /**
     * 客户端用：按同步下来的穿戴栈（BS3D 的 WornEquipmentSync）算同样的读数，界面不另写相加规则。
     * 上限取本端已配置的值；客户端没收到服务端配置时就是默认上限。
     */
    public static Map<ArmorPart, PartArmor> parts(List<ItemStack> wornStacks) {
        List<WornGear.Worn> worn = new ArrayList<>();
        for (int index = 0; index < wornStacks.size(); index++) {
            var stack = wornStacks.get(index);
            var type = WearableItems.definition(stack);
            if (type != null) {
                worn.add(new WornGear.Worn(Integer.toString(index), stack, ArmorPart.coverage(type)));
            }
        }
        return parts(worn, limits);
    }

    /**
     * 臂和颈挨打时按那一段读：上臂读臂甲加肩零件，前臂和手读臂甲加腕零件，颈只读颈零件（颈零件归身，
     * 上限按身）。零件上限每段各自套所属部位的上限。这一段什么都没穿时为空。
     */
    public static Optional<PartArmor> span(LivingEntity wearer, Span span) {
        return span(WornGear.read(wearer), span, limits);
    }

    static Optional<PartArmor> span(List<WornGear.Worn> worn, Span span, ArmorLimits limits) {
        List<WornGear.Worn> covering = new ArrayList<>();
        for (var item : worn) {
            boolean piece = item.coverage().kind() == ArmorPart.Kind.PIECE;
            if (piece ? span.touches(item.stack()) : span.countsLayer) {
                covering.add(item);
            }
        }
        return Optional.ofNullable(parts(covering, limits).get(span.part));
    }

    static Map<ArmorPart, PartArmor> parts(List<WornGear.Worn> worn, ArmorLimits limits) {
        var sums = new EnumMap<ArmorPart, PartSums>(ArmorPart.class);
        for (var item : worn) {
            var modifiers = item.stack().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            for (var entry : modifiers.modifiers()) {
                GearComponents.partOf(entry, item.coverage()).ifPresent(part ->
                        sums.computeIfAbsent(part, ignored -> new PartSums()).add(item, entry));
            }
        }
        var result = new EnumMap<ArmorPart, PartArmor>(ArmorPart.class);
        sums.forEach((part, sum) -> result.put(part, sum.reading(part, limits)));
        return result;
    }

    static Totals totals(List<WornGear.Worn> worn, ArmorLimits limits) {
        // 合计就是各部位读数相加，再套全身上限；零件韧性另按全身合计封顶。
        double armor = 0;
        double toughness = 0;
        double pieceToughness = 0;
        for (var reading : parts(worn, limits).values()) {
            armor += reading.armor();
            double layer = Math.min(reading.layerToughness(), limits.partToughness());
            toughness += layer;
            pieceToughness += reading.toughness() - layer;
        }
        double knockback = 0;
        for (var item : worn) {
            var modifiers = item.stack().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            for (var entry : modifiers.modifiers()) {
                if (entry.attribute().equals(Attributes.KNOCKBACK_RESISTANCE)
                        && entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) {
                    knockback += entry.modifier().amount();
                }
            }
        }
        toughness += Math.min(pieceToughness, limits.pieceToughness());
        return new Totals(Math.min(armor, limits.totalArmor()), Math.min(toughness, limits.totalToughness()),
                knockback);
    }

    private static void update(LivingEntity wearer, Holder<Attribute> attribute, Identifier id, double amount) {
        // 只更新本附属的固定 ID，保留原版和其他附属的修饰；零值清除旧状态。
        var instance = wearer.getAttribute(attribute);
        if (instance == null) {
            throw new IllegalStateException(wearer + " 缺少防御属性：" + attribute);
        }
        var previous = instance.getModifier(id);
        if (amount == 0) {
            instance.removeModifier(id);
        } else if (previous == null || previous.amount() != amount) {
            instance.addOrUpdateTransientModifier(new AttributeModifier(
                    id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    record Totals(double armor, double toughness, double knockback) {}

    /** 一个部位里挨打时分开读的一段；layers 是归这一段的外观层，countsLayer 为这一段算不算部位的甲层。 */
    public enum Span {
        UPPER_ARM(ArmorPart.ARMS, true, Set.of(WearableLayers.LEFT_SHOULDER, "right_shoulder")),
        LOWER_ARM(ArmorPart.ARMS, true, Set.of("left_wrist", "right_wrist")),
        NECK(ArmorPart.BODY, false, Set.of("neck"));

        private final ArmorPart part;
        private final boolean countsLayer;
        private final Set<String> layers;

        Span(ArmorPart part, boolean countsLayer, Set<String> layers) {
            this.part = part;
            this.countsLayer = countsLayer;
            this.layers = layers;
        }

        boolean touches(ItemStack stack) {
            var type = WearableItems.definition(stack);
            return type != null && type.slots().stream().anyMatch(binding -> layers.contains(binding.getLayer()));
        }
    }

    /**
     * 一个部位的读数。layerArmor 是甲层那一件（或几件整甲在这一部位）的护甲；pieceArmor 是零件合计，
     * pieceArmorCapped 是按零件上限封顶以后的值；armor 是 layerArmor + pieceArmorCapped 再按部位总上限封顶，
     * 伤害和界面都用它。韧性同理，零件韧性在部位内按全身零件韧性上限封顶（pieceToughnessCapped）。durability 是这一部位耐久比例（0 到 1），
     * 取护甲最多的那一件；整甲占几个部位，这几个部位给的是同一条耐久。没有可损耗的物品时为空。
     */
    public record PartArmor(double layerArmor, double pieceArmor, double pieceArmorCapped,
                            double armor, double layerToughness, double pieceToughness,
                            double pieceToughnessCapped, double toughness, OptionalDouble durability) {}

    private static final class PartSums {
        private double layerArmor;
        private double pieceArmor;
        private double layerToughness;
        private double pieceToughness;
        private final Map<String, Double> armorById = new HashMap<>();
        private final Map<String, ItemStack> stackById = new HashMap<>();

        void add(WornGear.Worn item, ItemAttributeModifiers.Entry entry) {
            boolean piece = item.coverage().kind() == ArmorPart.Kind.PIECE;
            double amount = entry.modifier().amount();
            stackById.putIfAbsent(item.id(), item.stack());
            if (entry.attribute().equals(Attributes.ARMOR)) {
                armorById.merge(item.id(), amount, Double::sum);
                if (piece) {
                    pieceArmor += amount;
                } else {
                    layerArmor += amount;
                }
            } else if (piece) {
                pieceToughness += amount;
            } else {
                layerToughness += amount;
            }
        }

        PartArmor reading(ArmorPart part, ArmorLimits limits) {
            double cappedArmor = Math.min(pieceArmor, limits.pieceArmor(part));
            double cappedToughness = Math.min(pieceToughness, limits.pieceToughness());
            OptionalDouble durability = armorById.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(top -> stackById.get(top.getKey()))
                    .filter(ItemStack::isDamageableItem)
                    .map(stack -> OptionalDouble.of(Math.clamp(
                            1 - stack.getDamageValue() / (double) stack.getMaxDamage(), 0.0, 1.0)))
                    .orElse(OptionalDouble.empty());
            return new PartArmor(layerArmor, pieceArmor, cappedArmor,
                    Math.min(layerArmor + cappedArmor, limits.partArmor(part)),
                    layerToughness, pieceToughness, cappedToughness,
                    Math.min(layerToughness + cappedToughness, limits.partToughness()), durability);
        }
    }
}
