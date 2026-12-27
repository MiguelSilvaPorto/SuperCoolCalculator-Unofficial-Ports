package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.function.BooleanSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.GearNetwork;
import io.github.miguelsilvaporto.sccport.gear.GearScreens;
import io.github.miguelsilvaporto.sccport.gear.PlasmaSickleEntity;
import io.github.miguelsilvaporto.sccport.gear.StarArrowEntity;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/** Client-only renderers, settings screen hook and Shift tooltip hook for Stellar Gear. */
public final class GearClient {

    private boolean attackWasDown;

    private GearClient() {}

    public static void init() {
        RenderingRegistry.registerEntityRenderingHandler(StarArrowEntity.class, new StarArrowRenderer());
        RenderingRegistry.registerEntityRenderingHandler(PlasmaSickleEntity.class, new PlasmaSickleRenderer());
        io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient
            .register(io.github.miguelsilvaporto.sccport.gear.Gear.DRILL, "item/stellar_drill");
        io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient
            .register(io.github.miguelsilvaporto.sccport.gear.Gear.BLADE, "item/stellar_blade");
        io.github.miguelsilvaporto.sccport.client.itemmodel.ItemModelClient
            .register(io.github.miguelsilvaporto.sccport.gear.Gear.BOW, "item/stellar_bow");
        StarWingsRenderer.init();
        StellarGear.SHIFT = new BooleanSupplier() {

            @Override
            public boolean getAsBoolean() {
                try {
                    return Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
                } catch (Throwable ignored) {
                    return false;
                }
            }
        };
        GearScreens.OPEN_TOOL = new java.util.function.IntConsumer() {

            @Override
            public void accept(int where) {
                StellarGearScreen.open(where);
            }
        };
        FMLCommonHandler.instance()
            .bus()
            .register(new GearClient());
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            GearLook.stopAll();
            GearChargeWarning.clear();
            return;
        }
        GearLook.tickClient(minecraft);
        GearChargeWarning.tick(minecraft);
        if (minecraft.thePlayer == null || minecraft.theWorld == null || minecraft.currentScreen != null) {
            attackWasDown = false;
            return;
        }
        boolean down = Mouse.isButtonDown(0);
        if (down && !attackWasDown) {
            MovingObjectPosition hit = minecraft.objectMouseOver;
            boolean air = hit == null || hit.typeOfHit == MovingObjectPosition.MovingObjectType.MISS;
            EntityPlayer player = minecraft.thePlayer;
            ItemStack stack = player.getCurrentEquippedItem();
            if (air && stack != null
                && stack.getItem() instanceof StellarBladeItem
                && StellarGear.active(stack, GearEffect.PLASMA_ARC)
                && StellarGear.energy(stack) >= StellarGear.FE_SICKLE) {
                GearNetwork.sendSwing();
            }
        }
        attackWasDown = down;
    }
}
