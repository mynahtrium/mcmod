package com.mynahtrium.directcombat.mixin;

import com.mynahtrium.directcombat.item.BrokenShieldItem;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** A broken shield is light: blocking with it barely slows you down. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @ModifyConstant(method = "aiStep", constant = @Constant(floatValue = 0.2F))
    private float directcombat$brokenShieldSpeed(float original) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        return self.isUsingItem() && self.getUseItem().getItem() instanceof BrokenShieldItem ? 0.6F : original;
    }
}
