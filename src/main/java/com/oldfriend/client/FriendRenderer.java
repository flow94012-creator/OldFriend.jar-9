package com.oldfriend.client;

import com.oldfriend.OldFriendMod;
import com.oldfriend.entity.FriendEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class FriendRenderer extends HumanoidMobRenderer<FriendEntity, FriendModel> {
    private static final ResourceLocation TEX = new ResourceLocation(OldFriendMod.MODID, "textures/entity/friend.png");
    private static final ResourceLocation SHADOW = new ResourceLocation(OldFriendMod.MODID, "textures/entity/shadow.png");

    public FriendRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new FriendModel(ctx.bakeLayer(ModelLayers.PLAYER)), 0.5F);
    }

    /** The shadow (variant 1) is drawn at full brightness and has no ground shadow: only two white eyes hang in the dark. */
    @Override
    public void render(FriendEntity e, float yaw, float partialTicks, PoseStack ps, MultiBufferSource buf, int light) {
        boolean shadow = e.getVariant() == 1;
        this.shadowRadius = shadow ? 0.0F : 0.5F;
        super.render(e, yaw, partialTicks, ps, buf, shadow ? 15728880 : light);
    }

    @Override
    public ResourceLocation getTextureLocation(FriendEntity e) { return e.getVariant() == 1 ? SHADOW : TEX; }
}
