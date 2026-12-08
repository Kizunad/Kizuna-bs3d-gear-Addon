package dev.kizuna.bs3dgear.mixin;

import dev.kizuna.backpack3d.item.ItemMetadata;
import java.util.Map;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 默认组件在物品组件绑定前生成，这时还不能构造 ItemStack，只能按物品读 BS3D 登记的字段。 */
@Mixin(value = ItemMetadata.class, remap = false)
public interface ItemMetadataAccessor {
    @Accessor("ITEMS")
    static Map<Item, ItemMetadata> gear$items() {
        throw new AssertionError("mixin 未应用");
    }
}
