package com.mynahtrium.directcombat.registry;

import com.mynahtrium.directcombat.DirectCombat;
import com.mynahtrium.directcombat.item.BrokenShieldItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DirectCombat.MOD_ID);

    /** Half of a shield left over after an axe split it. Lighter and faster, but covers less. */
    public static final DeferredItem<BrokenShieldItem> BROKEN_SHIELD = ITEMS.register("broken_shield",
            () -> new BrokenShieldItem(new Item.Properties()
                    .durability(168)
                    .component(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY)));

    /** The piece that broke off. Craft it back onto a broken shield to restore it. */
    public static final DeferredItem<Item> SHIELD_FRAGMENT = ITEMS.registerSimpleItem("shield_fragment",
            new Item.Properties().stacksTo(16));

    private ModItems() {}

    public static void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(BROKEN_SHIELD);
            event.accept(SHIELD_FRAGMENT);
        }
    }
}
