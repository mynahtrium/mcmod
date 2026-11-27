package com.mynahtrium.directcombat.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mynahtrium.directcombat.client.ClientCombat;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves the first-person items with the arms in the combat box. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "renderArmWithItem",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER, ordinal = 0))
    private void directcombat$moveArm(AbstractClientPlayer player, float partialTicks, float pitch, InteractionHand hand,
                                      float swingProgress, ItemStack stack, float equippedProgress, PoseStack poseStack,
                                      MultiBufferSource buffer, int combinedLight, CallbackInfo ci) {
        ClientCombat.applyHandTransform(player, hand, stack, poseStack);
    }
}
