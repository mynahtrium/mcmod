package com.mynahtrium.directcombat.item;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;

/**
 * A shield split in half by an axe. It still blocks, but over a smaller area, and every block
 * pushes the holder back a little. In exchange it is light: the shield arm moves faster and the
 * holder walks faster while blocking.
 */
public class BrokenShieldItem extends ShieldItem {
    public BrokenShieldItem(Properties properties) {
        super(properties);
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        // Vanilla appends the banner base color; the broken shield keeps one name.
        return this.getDescriptionId();
    }
}
