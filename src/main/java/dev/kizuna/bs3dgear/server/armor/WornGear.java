package dev.kizuna.bs3dgear.server.armor;

import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.protocol.StackCodec;
import dev.kizuna.backpack3d.server.PlayerStorage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 身上 BS3D 穿戴物的读取与回写；类型和部位取自服务端登记，物品数值取自真实栈。 */
public final class WornGear {
    private WornGear() {}

    public static List<Worn> read(ServerPlayer player) {
        // 每次都从存档解出新副本；改动只有经 write 回写才算数。
        var inventory = ((PlayerStorage) player).bs3d$getInventory();
        List<Worn> result = new ArrayList<>();
        for (var worn : inventory.getWornWearablesList()) {
            var stack = StackCodec.decode(worn.getStackNbt(), player.registryAccess());
            var type = WearableItems.definition(stack);
            if (type == null) {
                throw new IllegalStateException("身上有未登记的穿戴物：" + stack);
            }
            result.add(new Worn(worn.getId(), stack, ArmorPart.coverage(type)));
        }
        return result;
    }

    /**
     * 按实例 UUID 换掉身上穿戴物的栈；空栈表示这件已经碎了，从层上卸下并销毁。
     * 修订号加一，已打开的背包页面随之重发，属性经 BS3D 的变更通知重算。
     */
    public static void write(ServerPlayer player, Map<String, ItemStack> replacements) {
        if (replacements.isEmpty()) {
            return;
        }
        var storage = (PlayerStorage) player;
        var previous = storage.bs3d$getInventory();
        var next = previous.toBuilder()
                .setRevision(Math.addExact(previous.getRevision(), 1))
                .clearWornWearables();
        for (var worn : previous.getWornWearablesList()) {
            var replacement = replacements.get(worn.getId());
            if (replacement == null) {
                next.addWornWearables(worn);
            } else if (!replacement.isEmpty()) {
                var encoded = StackCodec.encode(replacement, player.registryAccess());
                next.addWornWearables(worn.toBuilder().setStackNbt(encoded));
            }
        }
        storage.bs3d$setInventory(next.build());
    }

    /** id 为 BS3D 实例 UUID；stack 是可改的副本。 */
    public record Worn(String id, ItemStack stack, ArmorPart.Coverage coverage) {}
}
