package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.function.BooleanSupplier;

import cpw.mods.fml.client.registry.RenderingRegistry;
import io.github.miguelsilvaporto.sccport.gear.StarArrowEntity;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/** Client-only renderer and Shift tooltip hook for Stellar Gear. */
public final class GearClient {

    private GearClient() {}

    public static void init() {
        RenderingRegistry.registerEntityRenderingHandler(StarArrowEntity.class, new StarArrowRenderer());
        StellarGear.SHIFT = new BooleanSupplier() {

            @Override
            public boolean getAsBoolean() {
                try {
                    return org.lwjgl.input.Keyboard.isKeyDown(org.lwjgl.input.Keyboard.KEY_LSHIFT)
                        || org.lwjgl.input.Keyboard.isKeyDown(org.lwjgl.input.Keyboard.KEY_RSHIFT);
                } catch (Throwable ignored) {
                    return false;
                }
            }
        };
    }
}
