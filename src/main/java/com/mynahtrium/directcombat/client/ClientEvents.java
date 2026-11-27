package com.mynahtrium.directcombat.client;

import com.mynahtrium.directcombat.DirectCombat;
import com.mynahtrium.directcombat.registry.ModItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

public final class ClientEvents {
    private ClientEvents() {}

    @EventBusSubscriber(modid = DirectCombat.MOD_ID, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> ItemProperties.register(ModItems.BROKEN_SHIELD.get(), ResourceLocation.withDefaultNamespace("blocking"),
                    (stack, level, entity, seed) -> entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1f : 0f));
        }

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(ClientCombat.STANCE_KEY);
        }

        @SubscribeEvent
        public static void onRegisterGui(RegisterGuiLayersEvent event) {
            event.registerAbove(VanillaGuiLayers.CROSSHAIR, DirectCombat.id("combat_hud"), CombatHud::render);
            event.registerAboveAll(DirectCombat.id("parry_flash"), ParryEffects::render);
        }
    }

    @EventBusSubscriber(modid = DirectCombat.MOD_ID, value = Dist.CLIENT)
    public static final class GameBus {
        @SubscribeEvent
        public static void onTick(ClientTickEvent.Pre event) {
            ClientCombat.onClientTick();
        }

        @SubscribeEvent
        public static void onTickEnd(ClientTickEvent.Post event) {
            ParryEffects.onClientTickEnd();
        }

        /** Time stopped by a perfect parry: nearby entities hold still on this client too. */
        @SubscribeEvent
        public static void onEntityTick(EntityTickEvent.Pre event) {
            if (event.getEntity().level().isClientSide && ParryEffects.frozen(event.getEntity())) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onFrame(RenderFrameEvent.Pre event) {
            ClientCombat.onFrame(event.getPartialTick().getGameTimeDeltaPartialTick(true));
        }

        /** In stance the left button belongs to the weapon: no vanilla attack, no block breaking. */
        @SubscribeEvent
        public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
            if (event.isAttack() && ClientCombat.inStance()) {
                event.setSwingHand(false);
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onGuiLayer(RenderGuiLayerEvent.Pre event) {
            if (event.getName().equals(VanillaGuiLayers.CROSSHAIR) && CombatHud.shouldReplaceCrosshair()) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void onFov(ViewportEvent.ComputeFov event) {
            if (event.usedConfiguredFov()) CombatView.fov = event.getFOV();
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientCombat.reset();
            ClientPacketHandlers.clear();
        }
    }
}
