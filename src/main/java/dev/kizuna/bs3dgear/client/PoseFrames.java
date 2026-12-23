package dev.kizuna.bs3dgear.client;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.joml.Matrix4f;

/** 取骨骼帧的接口：运行时由 PA 实现，单测可换成固定帧。 */
interface PoseFrames {
    Matrix4f boneDelta(HumanoidRenderState state, String bone);

    boolean firstPerson(HumanoidRenderState state);
}
