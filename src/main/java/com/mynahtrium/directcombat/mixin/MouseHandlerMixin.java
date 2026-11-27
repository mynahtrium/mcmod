package com.mynahtrium.directcombat.mixin;

import com.mynahtrium.directcombat.client.ClientCombat;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Routes mouse movement to the weapon/shield/bow while their buttons are held. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Redirect(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void directcombat$turn(LocalPlayer player, double yaw, double pitch) {
        ClientCombat.handleTurn(player, yaw, pitch);
    }
}
