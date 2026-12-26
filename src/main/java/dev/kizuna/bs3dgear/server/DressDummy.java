package dev.kizuna.bs3dgear.server;

import dev.kizuna.bs3dgear.api.GearDress;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec3;

/** 穿着一身行头的原版假人：看样子、摆铺面用；不带 AI，换上配套皮肤并藏掉皮肤第二层。 */
public final class DressDummy {
    private static final String[] OUTER_LAYERS = {"cape", "jacket", "left_sleeve", "right_sleeve", "left_pants_leg",
            "right_pants_leg", "hat"};
    private static final String TEXTURE_ROOT = "textures/";
    private static final String TEXTURE_END = ".png";

    private DressDummy() {}

    /** 穿不齐就不放进世界，照抛 {@link IllegalArgumentException}。 */
    public static Mannequin spawn(ServerLevel level, Vec3 position, float yaw, GearDress dress) {
        return spawn(level, position, yaw, dress, dress.skin());
    }

    /** 同上，但用它自己的皮肤：脸是它的，衣裳是整身的。face 为 null 时是原版默认皮肤。 */
    public static Mannequin spawn(ServerLevel level, Vec3 position, float yaw, GearDress dress, Identifier face) {
        Mannequin dummy = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
        var tag = new CompoundTag();
        var hidden = new ListTag();
        for (String layer : OUTER_LAYERS) {
            hidden.add(StringTag.valueOf(layer));
        }
        tag.put("hidden_layers", hidden);
        tag.putBoolean("hide_description", true);
        if (face != null) {
            var profile = new CompoundTag();
            profile.putString("texture", assetId(face).toString());
            tag.put("profile", profile);
        }
        dummy.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        dummy.snapTo(position.x, position.y, position.z, yaw, 0 /* pitch */);
        dummy.setYHeadRot(yaw);
        dummy.setYBodyRot(yaw);
        dress.wear(dummy);
        level.addFreshEntity(dummy);
        return dummy;
    }

    /** 假人的皮肤字段写资源名，不带 textures/ 和 .png。 */
    private static Identifier assetId(Identifier texture) {
        String path = texture.getPath();
        return texture.withPath(path.substring(TEXTURE_ROOT.length(), path.length() - TEXTURE_END.length()));
    }
}
