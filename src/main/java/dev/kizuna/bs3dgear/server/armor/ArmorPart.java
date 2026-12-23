package dev.kizuna.bs3dgear.server.armor;

import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.item.WearableLayers;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;

/**
 * 身体五个部位：头、身、臂、腿、脚各有一个甲层，外观层按所在位置归入其中一个部位。
 * 衣裳（cloth_body、cloth_legs）是穿在甲里面的零件，能和同部位的甲同穿。
 * 臂甲没有原版槽，附魔按身甲的原版槽（胸）判断。
 */
public enum ArmorPart {
    HEAD(WearableLayers.ARMOR_HEAD, EquipmentSlot.HEAD, Set.of("head", "eyes", "face")),
    BODY(WearableLayers.ARMOR_BODY, EquipmentSlot.CHEST, Set.of("neck", "cape", "cloth_body")),
    ARMS(WearableLayers.ARMOR_ARMS, EquipmentSlot.CHEST, Set.of(WearableLayers.LEFT_SHOULDER, "right_shoulder",
            "left_wrist", "right_wrist")),
    LEGS(WearableLayers.ARMOR_LEGS, EquipmentSlot.LEGS, Set.of("left_leg", "right_leg", "cloth_legs")),
    FEET(WearableLayers.ARMOR_FEET, EquipmentSlot.FEET, Set.of("left_foot", "right_foot"));

    private final String armorLayer;
    private final EquipmentSlot slot;
    private final Set<String> appearanceLayers;

    ArmorPart(String armorLayer, EquipmentSlot slot, Set<String> appearanceLayers) {
        this.armorLayer = armorLayer;
        this.slot = slot;
        this.appearanceLayers = appearanceLayers;
    }

    /** 附魔判断用的原版槽；臂借身甲的胸槽。 */
    public EquipmentSlot slot() {
        return slot;
    }

    /** 原版按槽分组的属性修饰（head、chest、legs、feet）写的是哪个甲层部位；臂没有对应槽组，臂甲写 armor 槽组。 */
    public static Optional<ArmorPart> ofSlotGroup(EquipmentSlotGroup group) {
        return switch (group) {
            case HEAD -> Optional.of(HEAD);
            case CHEST -> Optional.of(BODY);
            case LEGS -> Optional.of(LEGS);
            case FEET -> Optional.of(FEET);
            default -> Optional.empty();
        };
    }

    public static Optional<ArmorPart> ofLayer(String layer) {
        for (ArmorPart part : values()) {
            if (layer.equals(part.armorLayer) || part.appearanceLayers.contains(layer)) {
                return Optional.of(part);
            }
        }
        return Optional.empty();
    }

    /** 穿戴物按声明的层分类：占任一甲层即为甲，只占外观层即为零件。 */
    public static Coverage coverage(WearableItems.Definition type) {
        var armorParts = EnumSet.noneOf(ArmorPart.class);
        var pieceParts = EnumSet.noneOf(ArmorPart.class);
        for (var binding : type.slots()) {
            String layer = binding.getLayer();
            for (ArmorPart part : values()) {
                if (layer.equals(part.armorLayer)) {
                    armorParts.add(part);
                } else if (part.appearanceLayers.contains(layer)) {
                    pieceParts.add(part);
                }
            }
        }
        if (!armorParts.isEmpty()) {
            return new Coverage(Kind.ARMOR, armorParts);
        }
        return new Coverage(Kind.PIECE, pieceParts);
    }

    public enum Kind {
        ARMOR,
        PIECE
    }

    /** parts 为甲覆盖的甲层部位，或零件所在的部位；附魔按这些部位对应的原版装备槽判断是否生效。 */
    public record Coverage(Kind kind, Set<ArmorPart> parts) {
        public Coverage {
            parts = Set.copyOf(parts);
        }
    }
}
