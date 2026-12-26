package dev.kizuna.bs3dgear.api;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.kizuna.backpack3d.api.NpcEquipment;
import dev.kizuna.backpack3d.item.WearableItems;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 「人 → 一身行头」表：给镇民、剧情人物这类用玩家身体模型的生物一次穿齐。
 *
 * @param title 中文名，只给指令和日志看
 * @param items 物品 ID，按穿的先后
 * @param skin 配套皮肤的贴图路径，没有时为 null；换不换皮肤由画这个生物的一方决定
 */
public record GearDress(String title, List<Identifier> items, Identifier skin) {
    private static final String TABLE = "/bs3d/gear/dress.json";
    private static final Map<String, GearDress> DRESSES = load();

    public GearDress {
        items = List.copyOf(items);
    }

    /** 全部人物 ID，例如 inn_waiter。 */
    public static Set<String> ids() {
        return DRESSES.keySet();
    }

    /** 没有这个人时抛 {@link IllegalArgumentException}。 */
    public static GearDress get(String id) {
        GearDress dress = DRESSES.get(id);
        if (dress == null) {
            throw new IllegalArgumentException("没有这个人的行头：" + id);
        }
        return dress;
    }

    /** 这一身的实物，每件一个。 */
    public List<ItemStack> stacks() {
        return items.stream().map(WearableItems::create).toList();
    }

    /**
     * 给生物穿齐这一身。身上原来的东西留着；有一件穿不上（层被占、和原版盔甲冲突）就抛
     * {@link IllegalArgumentException}，并恢复成穿之前的样子。只在服务端调，玩家不走这里。
     */
    public void wear(LivingEntity npc) {
        List<NpcEquipment.Piece> before = NpcEquipment.worn(npc);
        try {
            stacks().forEach(stack -> NpcEquipment.wear(npc, stack));
        } catch (IllegalArgumentException refused) {
            NpcEquipment.clear(npc);
            before.forEach(piece -> restore(npc, piece));
            throw refused;
        }
    }

    private static void restore(LivingEntity npc, NpcEquipment.Piece piece) {
        // 没有层的是容器，要挂回原来的位置。
        if (piece.layers().isEmpty()) {
            NpcEquipment.wear(npc, piece.stack(), piece.mount());
        } else {
            NpcEquipment.wear(npc, piece.stack());
        }
    }

    private static Map<String, GearDress> load() {
        try (var input = GearDress.class.getResourceAsStream(TABLE)) {
            if (input == null) {
                throw new IllegalStateException("缺少行头表 " + TABLE);
            }
            Map<String, Entry> entries = new Gson().fromJson(new InputStreamReader(input, StandardCharsets.UTF_8),
                    new TypeToken<Map<String, Entry>>() {}.getType());
            Map<String, GearDress> result = new TreeMap<>();
            entries.forEach((id, entry) -> result.put(id, entry.dress()));
            return result;
        } catch (IOException failure) {
            throw new UncheckedIOException("读不出行头表", failure);
        }
    }

    /** 表里的一行，字段名和 JSON 一样。 */
    private record Entry(String title, List<String> items, String skin) {
        GearDress dress() {
            return new GearDress(title, items.stream().map(Identifier::parse).toList(),
                    skin == null ? null : Identifier.parse(skin));
        }
    }
}
