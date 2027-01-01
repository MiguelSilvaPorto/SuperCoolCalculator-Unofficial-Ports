package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.function.BooleanSupplier;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.AttackEntityEvent;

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
import io.github.miguelsilvaporto.sccport.gear.StellarBowItem;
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
        StarShieldRenderer.init();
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
        GearClient client = new GearClient();
        FMLCommonHandler.instance()
            .bus()
            .register(client);
        MinecraftForge.EVENT_BUS.register(client);
        MinecraftForge.EVENT_BUS.register(new ExoClient());
        GravityClient.init();
        MinecraftForge.EVENT_BUS.register(new StarSightClient());
        MinecraftForge.EVENT_BUS.register(new HammerPreview());
        MinecraftForge.EVENT_BUS.register(new ModuleHud());
        ModuleHud.registerKey();
        GearKeys.register();
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        GearLook.onAttack(event);
    }

    /** Original GearClient.onFov: the Stellar Bow tightens the field of view while drawn. */
    @SubscribeEvent
    public void onFov(FOVUpdateEvent event) {
        if (event == null || event.entity == null || !event.entity.isUsingItem()) {
            return;
        }
        ItemStack stack = event.entity.getItemInUse();
        if (stack == null || !(stack.getItem() instanceof StellarBowItem)) {
            return;
        }
        int used = stack.getMaxItemUseDuration() - event.entity.getItemInUseCount();
        float reduction = GearLookMath.bowFovReduction(used, StellarBowItem.drawTicks(stack));
        event.newfov *= 1.0F - reduction;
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
            ModuleHud.clear();
            return;
        }
        GearLook.tickClient(minecraft);
        GearChargeWarning.tick(minecraft);
        ExoFx.tick(minecraft);
        ModuleHud.tick(minecraft);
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
