package dev.kizuna.bs3dgear.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.kizuna.backpack3d.client.VolumeModule;
import dev.kizuna.backpack3d.client.WornLayers;
import dev.kizuna.backpack3d.client.WornPreview;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol.Mount;
import dev.kizuna.inventoryui.client.ClientModule;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.joml.Matrix4f;

public final class GearClient implements ClientModInitializer {
    // 腰挂与腰带贴在脚底上 12–14 像素，属于 PA 骨盆段（12–16）；waist 骨枢轴在 16 像素，
    // 前倾时会把枢轴下方的挂点甩到身后。胸挂、背负贴在上身，跟胸骨。
    private static final String WAIST_MOUNT_BONE = "pelvis";
    private static final String TORSO_MOUNT_BONE = "chest";
    private static RigidBindings bindings;

    @Override
    public void onInitializeClient() {
        // PA 是硬依赖：骨骼帧一律从 PA 的 EntityFrame 取，实体没有帧时才回退原版部件。
        bindings = new RigidBindings(new PaPoseFrames());
        WornPreview.registerAttachmentTransform(GearClient::bindContainer);
        var module = FabricLoader.getInstance().getEntrypoints("kizuna_inventory_ui", ClientModule.class).stream()
                .filter(VolumeModule.class::isInstance)
                .map(VolumeModule.class::cast)
                .findFirst().orElseThrow();
        var renderer = new GearRenderer(bindings);
        PieceTooltip.register();
        WornLayers.register("bs3d_gear", (matrices, collector, light, state, model, worn) ->
                renderer.submit(matrices, worn.models(), new GearRenderer.Context(state, model, collector, light)));
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, parent, helper, context) -> {
            if (parent instanceof AvatarRenderer<?> avatar) {
                helper.register(new Layer(avatar, module, renderer));
            }
        });
    }

    public static RigidBindings bindings() {
        return bindings;
    }

    public static void bindContainer(PoseStack matrices, HumanoidRenderState state, Mount mount) {
        // BS3D 已应用原版 body；去掉它后接 PA 骨盆/胸增量，随后仍由原 BS3D 计算挂点与缩放。
        String bone = WAIST_MOUNT_BONE;
        if (mount == Mount.TORSO_FRONT || mount == Mount.TORSO_BACK) {
            bone = TORSO_MOUNT_BONE;
        }
        Matrix4f delta = bindings.boneDelta(state, bone);
        if (delta == null) {
            return;
        }
        // 玩家和生物各有自己的渲染器；这一帧的姿势已经摆在渲染器的模型上，按快照取回来就行。
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(state)
                instanceof LivingEntityRenderer<?, ?, ?> renderer)
                || !(renderer.getModel() instanceof HumanoidModel<?> model)) {
            return;
        }
        var body = new PoseStack();
        model.body.translateAndRotate(body);
        Matrix4f adjustment = new Matrix4f(body.last().pose()).invert().mul(delta);
        RigidBindings.apply(matrices, adjustment);
    }

    private static final class Layer extends RenderLayer<AvatarRenderState, PlayerModel> {
        private final VolumeModule module;
        private final GearRenderer renderer;

        Layer(RenderLayerParent<AvatarRenderState, PlayerModel> parent, VolumeModule module, GearRenderer renderer) {
            super(parent);
            this.module = module;
            this.renderer = renderer;
        }

        @Override
        public void submit(PoseStack matrices, SubmitNodeCollector collector, int light,
                AvatarRenderState state, float yRot, float xRot) {
            // UI 使用世界中同一玩家的快照；由 BS3D 核对实体 ID 和维度后给出公开外观。
            var worn = module.appearances().worn(state).models();
            renderer.submit(matrices, worn, new GearRenderer.Context(state, getParentModel(), collector, light));
        }
    }
}
