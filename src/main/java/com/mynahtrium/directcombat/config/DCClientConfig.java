package com.mynahtrium.directcombat.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Per-player feel settings. */
public final class DCClientConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.DoubleValue ARM_SENSITIVITY;
    public static final ModConfigSpec.DoubleValue DRAW_SENSITIVITY;
    public static final ModConfigSpec.BooleanValue AUTO_STANCE;
    public static final ModConfigSpec.DoubleValue BOX_SCALE;
    public static final ModConfigSpec.BooleanValue SHOW_TELEGRAPHS;
    public static final ModConfigSpec.BooleanValue PARRY_FLASH;

    static {
        ARM_SENSITIVITY = B.comment("How far the weapon/shield moves per unit of mouse movement.").defineInRange("armSensitivity", 1.0, 0.05, 10.0);
        DRAW_SENSITIVITY = B.comment("How quickly pulling the mouse back draws a bow.").defineInRange("drawSensitivity", 1.0, 0.05, 10.0);
        AUTO_STANCE = B.comment("Enter combat stance automatically while holding a sword, axe, trident, mace or bow.",
                "Otherwise only the stance key toggles it.").define("autoStance", true);
        BOX_SCALE = B.comment("Size of the on-screen combat area, as a fraction of the smaller screen side.").defineInRange("boxScale", 0.28, 0.05, 0.5);
        SHOW_TELEGRAPHS = B.comment("Show where an attacking mob's next strike will land.").define("showTelegraphs", true);
        PARRY_FLASH = B.comment("Flash the screen white on a perfect parry nearby.").define("parryFlash", true);
    }

    public static final ModConfigSpec SPEC = B.build();

    private DCClientConfig() {}
}
