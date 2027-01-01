package com.oldfriend.client;

import com.oldfriend.entity.FriendEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

/** The player-like model. When the friend hugs, both arms are stretched forward. */
public class FriendModel extends HumanoidModel<FriendEntity> {
    public FriendModel(ModelPart root) { super(root); }

    @Override
    public void setupAnim(FriendEntity e, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        super.setupAnim(e, limbSwing, limbSwingAmount, age, yaw, pitch);
        if (e.isHugging()) {
            this.rightArm.xRot = -1.45F; this.leftArm.xRot = -1.45F;
            this.rightArm.yRot = -0.45F; this.leftArm.yRot = 0.45F;
            this.head.xRot = 0.25F;
        }
    }
}
