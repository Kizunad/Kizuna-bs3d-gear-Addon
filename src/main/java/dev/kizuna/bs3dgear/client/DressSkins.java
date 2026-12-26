package dev.kizuna.bs3dgear.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.kizuna.backpack3d.api.NpcAppearance;
import dev.kizuna.backpack3d.api.NpcEquipment;
import dev.kizuna.bs3dgear.api.GearDress;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 穿着整身行头的生物贴什么皮肤：脸、头发用它自己的，脖子以下用行头配套的那张，露出来的手脚照它自己的肤色重染，
 * 皮肤第二层只清掉被行头盖住的部分。同一张脸配同一身只合一次。
 */
public final class DressSkins {
    static final int SIZE = 64;
    private static final Logger LOG = LoggerFactory.getLogger("bs3d_gear/skins");
    private static final RenderStateDataKey<String> DRESS = RenderStateDataKey.create(() -> "bs3d_gear dress");
    /** 头占贴图最上面 16 行，左半是头，右半是头的第二层。单位为像素。 */
    private static final int HEAD_ROWS = 16;
    private static final int HAT_LEFT = 32;
    /** 脸的正面在 (8, 8)，边长 8。 */
    private static final int FACE = 8;
    /** 颜色占比和肤色差这么多以内、明暗在这个范围里，就当是露出来的皮肤。 */
    private static final float SKIN_CHROMA = 0.03f;
    private static final float SKIN_DARKEST = 0.5f;
    private static final float SKIN_LIGHTEST = 1.4f;
    private static final int OPAQUE = 0xff000000;
    private static final int CHANNEL = 0xff;
    private static final Map<Key, Identifier> MERGED = new HashMap<>();

    private DressSkins() {}

    /** 取渲染快照时记下这个生物穿的是哪一身；玩家照旧用自己的皮肤。 */
    public static void extract(LivingEntity entity, LivingEntityRenderState state) {
        NpcAppearance appearance = entity instanceof Player ? null : NpcEquipment.appearance(entity);
        state.setData(DRESS, appearance == null ? null : dressOf(appearance));
    }

    /** 这一帧该贴的皮肤；没穿整身或合不出来时就是它自己的。只在渲染线程调。 */
    public static Identifier texture(LivingEntityRenderState state, Identifier own) {
        String id = state.getData(DRESS);
        return id == null ? own : MERGED.computeIfAbsent(new Key(own, id), DressSkins::create);
    }

    /** 资源重载后贴图可能换了，全部重合。 */
    static void clear() {
        var textures = Minecraft.getInstance().getTextureManager();
        MERGED.forEach((key, merged) -> {
            if (!merged.equals(key.own())) {
                textures.release(merged);
            }
        });
        MERGED.clear();
    }

    private static String dressOf(NpcAppearance appearance) {
        Set<String> worn = new HashSet<>();
        appearance.models().forEach(model -> worn.add(model.getItemType()));
        for (String id : GearDress.ids()) {
            var dress = GearDress.get(id);
            if (dress.skin() != null && dress.items().stream().allMatch(item -> worn.contains(item.toString()))) {
                return id;
            }
        }
        return null;
    }

    private static Identifier create(Key key) {
        var dress = GearDress.get(key.dress());
        if (dress.skin().equals(key.own())) {
            return key.own();
        }
        try (var own = read(key.own()); var clothes = read(dress.skin())) {
            if (own.getWidth() != SIZE || own.getHeight() != SIZE) {
                return key.own();
            }
            int[] merged = merge(own.getPixels(), clothes.getPixels(), GearClient.coversHead(dress));
            var image = new NativeImage(SIZE, SIZE, false /* clear */);
            for (int index = 0; index < merged.length; index++) {
                image.setPixel(index % SIZE, index / SIZE, merged[index]);
            }
            var id = Identifier.fromNamespaceAndPath("bs3d_gear", "dress/" + key.dress() + "/"
                    + key.own().getNamespace() + "/" + key.own().getPath());
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, image));
            return id;
        } catch (IOException | RuntimeException failure) {
            // 联网皮肤、缺图这类读不出来的，照它自己的皮肤画，只记一次（结果会缓存）。
            LOG.warn("{} 穿 {} 的皮肤合不出来，用原来的", key.own(), key.dress(), failure);
            return key.own();
        }
    }

    private static NativeImage read(Identifier texture) throws IOException {
        try (var input = Minecraft.getInstance().getResourceManager().getResourceOrThrow(texture).open()) {
            return NativeImage.read(input);
        }
    }

    /** 两张 64×64 的 ARGB 皮肤合成一张。 */
    static int[] merge(int[] own, int[] clothes, boolean coversHead) {
        int[] result = clothes.clone();
        int[] ownTone = faceTone(own);
        int[] clothesTone = faceTone(clothes);
        for (int index = 0; index < result.length; index++) {
            int x = index % SIZE;
            if (index / SIZE < HEAD_ROWS) {
                result[index] = x >= HAT_LEFT && coversHead ? 0 : own[index];
            } else if (bare(clothes[index], clothesTone)) {
                result[index] = retint(clothes[index], clothesTone, ownTone);
            }
        }
        return result;
    }

    /** 脸正面各通道的中位数：眉眼、胡须、刘海都不到一半，不会带偏。 */
    private static int[] faceTone(int[] skin) {
        int[] tone = new int[3];
        for (int channel = 0; channel < tone.length; channel++) {
            int[] values = new int[FACE * FACE];
            for (int index = 0; index < values.length; index++) {
                int pixel = skin[(FACE + index / FACE) * SIZE + FACE + index % FACE];
                values[index] = channel(pixel, channel);
            }
            Arrays.sort(values);
            tone[channel] = Math.max(1, values[values.length / 2]);
        }
        return tone;
    }

    private static boolean bare(int pixel, int[] tone) {
        if ((pixel & OPAQUE) != OPAQUE) {
            return false;
        }
        float light = Math.max(1, channel(pixel, 0) + channel(pixel, 1) + channel(pixel, 2));
        float toneLight = tone[0] + tone[1] + tone[2];
        if (light < toneLight * SKIN_DARKEST || light > toneLight * SKIN_LIGHTEST) {
            return false;
        }
        for (int channel = 0; channel < tone.length; channel++) {
            if (Math.abs(channel(pixel, channel) / light - tone[channel] / toneLight) > SKIN_CHROMA) {
                return false;
            }
        }
        return true;
    }

    private static int retint(int pixel, int[] from, int[] to) {
        int result = pixel & OPAQUE;
        for (int channel = 0; channel < from.length; channel++) {
            int value = Math.min(CHANNEL, Math.round((float) channel(pixel, channel) * to[channel] / from[channel]));
            result |= value << shift(channel);
        }
        return result;
    }

    private static int channel(int pixel, int channel) {
        return pixel >> shift(channel) & CHANNEL;
    }

    private static int shift(int channel) {
        return (2 - channel) * Byte.SIZE;
    }

    private record Key(Identifier own, String dress) {}
}
