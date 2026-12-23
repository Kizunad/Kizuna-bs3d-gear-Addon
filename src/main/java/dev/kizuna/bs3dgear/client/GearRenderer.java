package dev.kizuna.bs3dgear.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kizuna.backpack3d.client.ModelAsset;
import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol.WornModel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/** 世界、UI 和验证预览共用刚性分段绘制；权威穿戴状态仍来自 BS3D。 */
public final class GearRenderer {
    private final RigidBindings bindings;
    private final Map<String, WearableItems.Definition> types = new LinkedHashMap<>();

    public GearRenderer(RigidBindings bindings) {
        this.bindings = bindings;
        for (var type : WearableItems.types().values()) {
            types.put(type.id().toString(), type);
        }
    }

    /** 别的附属登记的穿戴物（比如医疗的夹板、绷带）也由这里画；晚于本渲染器登记的类型第一次见到时补进来。 */
    private WearableItems.Definition type(String id) {
        var type = types.get(id);
        if (type == null) {
            for (var candidate : WearableItems.types().values()) {
                if (candidate.id().toString().equals(id)) {
                    types.put(id, candidate);
                    return candidate;
                }
            }
        }
        return type;
    }

    public void submit(PoseStack base, List<WornModel> worn, Context context) {
        // 身份和维度在调用方核对；不从本地手持栈推断其他玩家装备。
        HumanoidRenderState state = context.state();
        if (state.isInvisible || state instanceof AvatarRenderState avatar && avatar.isSpectator) {
            return;
        }
        for (WornModel entry : worn) {
            WearableItems.Definition type = type(entry.getItemType());
            if (type == null || !entry.hasWearableSlot()) {
                continue;
            }
            var slot = entry.getWearableSlot();
            if (!type.slots().contains(slot) || bindings.hidesHead(state) && slot.getBone().equals("head")) {
                continue;
            }
            WearModels.Loaded model = WearModels.find(type);
            if (model != null) {
                submitSegment(base, model.segments().get(slot.getSegment()), slot, context);
            }
        }
    }

    private void submitSegment(PoseStack base, ModelAsset segment,
            dev.kizuna.backpack3d.protocol.pb.VolumeProtocol.WearableSlot slot, Context context) {
        // 每帧重新取资源；F3+T 替换资产后不会继续引用旧段或贴图。
        var matrices = ModelAsset.copy(base);
        var state = context.state();
        var transform = bindings.transform(state, context.model(), WearRig.bone(slot.getBone()));
        RigidBindings.apply(matrices, transform);
        var offset = slot.getOffset();
        float units = WearRig.PIXELS_PER_BLOCK;
        matrices.translate(offset.getX() * units, offset.getY() * units, offset.getZ() * units);
        int overlay = LivingEntityRenderer.getOverlayCoords(state, 0);
        segment.render(matrices, context.collector(), 0, null, context.light(), overlay);
    }

    public record Context(HumanoidRenderState state, HumanoidModel<?> model, SubmitNodeCollector collector,
            int light) {}
}
