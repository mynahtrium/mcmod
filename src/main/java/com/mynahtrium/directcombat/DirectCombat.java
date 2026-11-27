package com.mynahtrium.directcombat;

import com.mojang.logging.LogUtils;
import com.mynahtrium.directcombat.config.DCClientConfig;
import com.mynahtrium.directcombat.config.DCConfig;
import com.mynahtrium.directcombat.config.Equipment;
import com.mynahtrium.directcombat.network.Network;
import com.mynahtrium.directcombat.registry.ModItems;
import com.mynahtrium.directcombat.registry.ModRecipes;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import org.slf4j.Logger;

@Mod(DirectCombat.MOD_ID)
public class DirectCombat {
    public static final String MOD_ID = "directcombat";
    public static final Logger LOGGER = LogUtils.getLogger();

    public DirectCombat(IEventBus modBus, ModContainer container) {
        ModItems.ITEMS.register(modBus);
        ModRecipes.SERIALIZERS.register(modBus);
        modBus.addListener(ModItems::addToCreativeTabs);
        modBus.addListener(Network::register);
        modBus.addListener(ModConfigEvent.Loading.class, Equipment::onConfig);
        modBus.addListener(ModConfigEvent.Reloading.class, Equipment::onConfig);
        container.registerConfig(ModConfig.Type.COMMON, DCConfig.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, DCClientConfig.SPEC);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
