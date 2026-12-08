package dev.kizuna.bs3dgear.server.armor;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.bs3dgear.mixin.ItemMetadataAccessor;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * 穿戴物在 BS3D 清单的 {@code optional_fields} 里用 {@code bs3d_gear:components} 登记原版物品组件，
 * JSON 写法与原版物品组件相同，启动时成为物品的默认组件。
 */
public final class GearComponents {
    public static final Identifier FIELD = Identifier.fromNamespaceAndPath("bs3d_gear", "components");
    private static final Set<DataComponentType<?>> ALLOWED = Set.of(
            DataComponents.ATTRIBUTE_MODIFIERS, DataComponents.MAX_DAMAGE,
            DataComponents.REPAIRABLE, DataComponents.ENCHANTABLE);

    private GearComponents() {}

    public static void register() {
        DefaultItemComponentEvents.MODIFY.register(context -> {
            for (var entry : WearableItems.types().entrySet()) {
                Item item = entry.getKey();
                var type = entry.getValue();
                var metadata = ItemMetadataAccessor.gear$items().get(item);
                if (metadata == null) {
                    continue;
                }
                var field = metadata.optional(FIELD);
                if (field.isEmpty()) {
                    continue;
                }
                var coverage = ArmorPart.coverage(type);
                var json = field.get();
                context.modify(item, (builder, registries, target) ->
                        builder.addAll(decode(json, registries, coverage, type.id())));
            }
        });
    }

    public static DataComponentMap decode(JsonObject json, HolderLookup.Provider registries,
                                   ArmorPart.Coverage coverage, Identifier id) {
        // 清单错误在启动时整体拒绝；只收护甲需要的四种组件，免得别的组件绕过 BS3D 层互斥。
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        var components = DataComponentMap.CODEC.parse(ops, json)
                .getOrThrow(message -> new IllegalArgumentException(id + " 的 " + FIELD + " 无效：" + message));
        for (var type : components.keySet()) {
            if (!ALLOWED.contains(type)) {
                throw new IllegalArgumentException(id + " 的 " + FIELD + " 不支持组件 "
                        + BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type));
            }
        }
        validateModifiers(components.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY),
                coverage, id);
        if (!components.has(DataComponents.MAX_DAMAGE)) {
            return components;
        }
        // 原版只认同时带耐久上限和已损耗值的物品可磨损，照原版耐久物品的默认值补上损耗 0。
        return DataComponentMap.builder().addAll(components).set(DataComponents.DAMAGE, 0).build();
    }

    private static void validateModifiers(ItemAttributeModifiers modifiers, ArmorPart.Coverage coverage,
                                          Identifier id) {
        // 只收三种加法属性。护甲、韧性要落到部位：只占一个部位的写 armor 槽组；占几个部位的整甲
        // 按 head、chest、legs、feet 槽组逐部位写，且只能写它占着的部位。击退抗性只算全身，写 armor 槽组。
        for (var entry : modifiers.modifiers()) {
            var attribute = entry.attribute();
            boolean knockback = attribute.equals(Attributes.KNOCKBACK_RESISTANCE);
            boolean supported = attribute.equals(Attributes.ARMOR) || attribute.equals(Attributes.ARMOR_TOUGHNESS)
                    || knockback;
            if (!supported || entry.modifier().operation() != AttributeModifier.Operation.ADD_VALUE) {
                throw new IllegalArgumentException(id + " 只能登记护甲、韧性、击退抗性加值");
            }
            if (coverage.kind() == ArmorPart.Kind.PIECE && coverage.parts().size() != 1) {
                throw new IllegalArgumentException(id + " 是零件，带防御时外观层必须同属一个部位");
            }
            if (coverage.kind() == ArmorPart.Kind.PIECE && knockback) {
                throw new IllegalArgumentException(id + " 是零件，零件不给击退抗性");
            }
            if (entry.slot() == EquipmentSlotGroup.ARMOR) {
                if (!knockback && coverage.parts().size() != 1) {
                    throw new IllegalArgumentException(id + " 占几个部位，护甲、韧性要按 head、chest、legs、feet 分部位写");
                }
                continue;
            }
            var part = ArmorPart.ofSlotGroup(entry.slot());
            if (knockback || coverage.kind() != ArmorPart.Kind.ARMOR || part.isEmpty()
                    || !coverage.parts().contains(part.get())) {
                throw new IllegalArgumentException(id + " 的 " + entry.slot().getSerializedName()
                        + " 槽组不是它占着的甲层部位");
            }
        }
    }

    /** 护甲、韧性修饰算在哪个部位；击退抗性和别的属性不算部位，返回空。 */
    static Optional<ArmorPart> partOf(ItemAttributeModifiers.Entry entry, ArmorPart.Coverage coverage) {
        var attribute = entry.attribute();
        if (!attribute.equals(Attributes.ARMOR) && !attribute.equals(Attributes.ARMOR_TOUGHNESS)
                || entry.modifier().operation() != AttributeModifier.Operation.ADD_VALUE) {
            return Optional.empty();
        }
        if (entry.slot() == EquipmentSlotGroup.ARMOR) {
            return Optional.of(coverage.parts().iterator().next());
        }
        return ArmorPart.ofSlotGroup(entry.slot());
    }
}
