package io.github.miguelsilvaporto.sccport.client.gear;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.gear.GearDesign;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;

/**
 * Renders the Star Wings layer on the back of players, following Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), client/gear/StarWingsClient.java. It only shows the wings when
 * StellarGear.wingsElytra(chest) is true, at z + 0.125 (same as the vanilla cape/elytra layer),
 * with the base wing texture and the full-bright glow texture.
 */
@SideOnly(Side.CLIENT)
public final class StarWingsRenderer {

    static final ResourceLocation TEXTURE = new ResourceLocation(StellarGear.MODID, "textures/entity/star_wings.png");
    static final ResourceLocation GLOW = new ResourceLocation(StellarGear.MODID, "textures/entity/star_wings_glow.png");
    private static final float FULL_BRIGHT = 240.0F;
    private static final FloatBuffer GL_COLOR = ByteBuffer.allocateDirect(64)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer();

    private final StarWingsModel model = new StarWingsModel();
    private final WeakHashMap<EntityPlayer, float[]> smoothing = new WeakHashMap<EntityPlayer, float[]>();
    private final float[] scratch = new float[4];

    private StarWingsRenderer() {}

    public static void init() {
        MinecraftForge.EVENT_BUS.register(new StarWingsRenderer());
    }

    static boolean shouldRender(ItemStack chest) {
        return StellarGear.wingsElytra(chest);
    }

    static int tintColor(ItemStack chest) {
        return GearDesign.color(chest);
    }

    static boolean glidingState(boolean onGround, boolean flying) {
        return !onGround && !flying;
    }

    @SubscribeEvent
    public void onRenderPlayer(RenderPlayerEvent.Specials.Post event) {
        EntityPlayer player = event.entityPlayer;
        if (player == null || player.inventory == null || player.inventory.armorInventory == null) {
            return;
        }
        ItemStack chest = player.inventory.armorInventory[2];
        if (player.isInvisible() || !shouldRender(chest)) {
            smoothing.remove(player);
            return;
        }
        render(player, chest);
    }

    private void render(EntityPlayer player, ItemStack chest) {
        boolean flying = player.capabilities != null && player.capabilities.isFlying;
        boolean gliding = glidingState(player.onGround, flying);
        StarWingsModel.computeAngles(
            gliding,
            flying,
            player.isSneaking(),
            player.motionX,
            player.motionY,
            player.motionZ,
            scratch);
        float[] current = smoothing.get(player);
        if (current == null) {
            current = new float[] { scratch[0], scratch[1], scratch[2] };
            smoothing.put(player, current);
        } else {
            current[0] = StarWingsModel.smooth(current[0], scratch[0]);
            current[1] = StarWingsModel.smooth(current[1], scratch[1]);
            current[2] = StarWingsModel.smooth(current[2], scratch[2]);
        }
        model.setAngles(current[0], current[1], current[2], scratch[3]);
        int color = tintColor(chest);
        float red = 1.0F;
        float green = 1.0F;
        float blue = 1.0F;
        if (color >= 0) {
            red = ((color >> 16) & 255) / 255.0F;
            green = ((color >> 8) & 255) / 255.0F;
            blue = (color & 255) / 255.0F;
        }
        GL_COLOR.clear();
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, GL_COLOR);
        float oldR = GL_COLOR.get(0);
        float oldG = GL_COLOR.get(1);
        float oldB = GL_COLOR.get(2);
        float oldA = GL_COLOR.get(3);
        float oldLightX = OpenGlHelper.lastBrightnessX;
        float oldLightY = OpenGlHelper.lastBrightnessY;
        int oldTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        Minecraft minecraft = Minecraft.getMinecraft();
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0.0F, 0.0F, 0.125F);
            minecraft.getTextureManager()
                .bindTexture(TEXTURE);
            GL11.glColor4f(red, green, blue, 1.0F);
            model.render(0.0625F);
            minecraft.getTextureManager()
                .bindTexture(GLOW);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, FULL_BRIGHT, FULL_BRIGHT);
            GL11.glColor4f(red, green, blue, 1.0F);
            model.render(0.0625F);
        } finally {
            GL11.glPopMatrix();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldLightX, oldLightY);
            GL11.glColor4f(oldR, oldG, oldB, oldA);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, oldTexture);
        }
    }
}
