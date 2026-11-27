package com.mynahtrium.directcombat.client;

import com.mynahtrium.directcombat.combat.WeaponProfile;
import com.mynahtrium.directcombat.mixin.IllagerModelAccessor;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * Vanilla only poses a raised shield for players. Mob models (zombie arms, illager arms, ...) set
 * their own arm poses, so after the model has animated we put the shield arm into the same
 * blocking pose players use.
 */
public final class MobGuardPose {
    private static final float BLOCK_PITCH = -0.9424779F;
    private static final float BLOCK_YAW = 30f * Mth.DEG_TO_RAD;

    private MobGuardPose() {}

    public static void apply(EntityModel<?> model, LivingEntity entity) {
        if (!(entity instanceof Mob) || !entity.isUsingItem() || !WeaponProfile.isShield(entity.getUseItem())) return;
        HumanoidArm side = entity.getUsedItemHand() == InteractionHand.MAIN_HAND ? entity.getMainArm() : entity.getMainArm().getOpposite();
        boolean right = side == HumanoidArm.RIGHT;

        ModelPart arm;
        ModelPart head;
        if (model instanceof HumanoidModel<?> humanoid) {
            arm = right ? humanoid.rightArm : humanoid.leftArm;
            head = humanoid.head;
        } else if (model instanceof IllagerModel<?> illager) {
            IllagerModelAccessor parts = (IllagerModelAccessor) illager;
            arm = right ? parts.directcombat$rightArm() : parts.directcombat$leftArm();
            head = illager.getHead();
            if (!arm.visible) return; // arms crossed: not fighting
        } else {
            return;
        }

        arm.xRot = BLOCK_PITCH + Mth.clamp(head.xRot, (float) (-Math.PI * 4.0 / 9.0), 0.43633232F);
        arm.yRot = (right ? -BLOCK_YAW : BLOCK_YAW) + Mth.clamp(head.yRot, (float) (-Math.PI / 6), (float) (Math.PI / 6));
        arm.zRot = 0f;
    }
}
