package dev.kizuna.bs3dgear.client;

import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.bs3dgear.server.armor.ArmorPart;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/** 带护甲的零件提示同部位护甲有上限，多穿的不再加防御。 */
final class PieceTooltip {
    private static final String KEY = "tooltip.bs3d_gear.piece_cap";

    private PieceTooltip() {}

    static void register() {
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            var type = WearableItems.definition(stack);
            if (type == null || ArmorPart.coverage(type).kind() != ArmorPart.Kind.PIECE) {
                return;
            }
            var modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            boolean armored = modifiers.modifiers().stream()
                    .anyMatch(entry -> entry.attribute().equals(Attributes.ARMOR));
            if (armored) {
                lines.add(Component.translatable(KEY).withStyle(ChatFormatting.GRAY));
            }
        });
    }
}
