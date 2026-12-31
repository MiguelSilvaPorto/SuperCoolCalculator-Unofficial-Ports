/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client keys, particle trails, orbiting satellites and absorption hearts,
 * adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/gear/OrbitLook.java,
 * client/gear/GadgetClient.java and client/gear/OrbitClient.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.orbit.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.gear.ExoEvents;
import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.orbit.OrbitClientData;
import io.github.miguelsilvaporto.sccport.orbit.OrbitFormationItem;
import io.github.miguelsilvaporto.sccport.orbit.OrbitMod;
import io.github.miguelsilvaporto.sccport.orbit.OrbitNetwork;
import io.github.miguelsilvaporto.sccport.orbit.OrbitRole;
import io.github.miguelsilvaporto.sccport.orbit.OrbitSync;
import io.github.miguelsilvaporto.sccport.sparks.SparkKind;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/** Client-side side of the orbit package. */
@SideOnly(Side.CLIENT)
public final class OrbitClientEvents {

    private static final int COMET_DUST_A = 10471679;
    private static final int COMET_DUST_B = 16777215;
    private static final int LINE_DUST = 12114175;
    private static final int HEART_EDGE = 0xFF4A1D00;
    private static final int HEART_FILL = 0xFFFFC83D;
    private static final int HEART_EMPTY = 0x66FFC83D;
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[OrbitRole.values().length];

    private static final Map<UUID, Float> STEP_BASE = new HashMap<UUID, Float>();

    static {
        for (OrbitRole role : OrbitRole.values()) {
            TEXTURES[role.ordinal()] = new ResourceLocation(
                OrbitMod.MODID,
                "textures/items/orbit_satellite_" + role.id + ".png");
        }
    }

    public OrbitClientEvents() {}

    public static void clear() {
        STEP_BASE.clear();
        OrbitClientData.reset();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.theWorld == null || minecraft.thePlayer == null) {
            STEP_BASE.clear();
            return;
        }
        if (minecraft.currentScreen == null) {
            while (OrbitClientProxy.TOGGLE != null && OrbitClientProxy.TOGGLE.isPressed()) {
                OrbitNetwork.sendToggle();
            }
            while (OrbitClientProxy.SETTINGS != null && OrbitClientProxy.SETTINGS.isPressed()) {
                minecraft.displayGuiScreen(new OrbitSettingsScreen());
            }
        }
        updateStep(minecraft.thePlayer);
        if (!minecraft.isGamePaused()) {
            tickVisuals(minecraft);
        }
    }

    private static void updateStep(EntityPlayer player) {
        boolean active = false;
        if (player.inventory != null && player.inventory.mainInventory != null) {
            for (ItemStack stack : player.inventory.mainInventory) {
                if (stack == null || !(stack.getItem() instanceof OrbitFormationItem)
                    || !OrbitFormationItem.on(stack)) {
                    continue;
                }
                float[] power = OrbitRole.power(OrbitFormationItem.ring(stack));
                if (power[OrbitRole.COMET.ordinal()] <= 0.0F) {
                    continue;
                }
                boolean creative = player.capabilities != null && player.capabilities.isCreativeMode;
                ItemStack chest = ExoEvents.worn(player, GearEffect.Kind.EXO_CHEST);
                active = creative || StellarGear.energy(stack) > 0 || chest != null && StellarGear.energy(chest) > 0;
                break;
            }
        }
        UUID id = player.getUniqueID();
        if (active) {
            if (id != null && !STEP_BASE.containsKey(id)) {
                STEP_BASE.put(id, Float.valueOf(player.stepHeight));
            }
            if (player.stepHeight < 1.0F) {
                player.stepHeight = 1.0F;
            }
        } else if (id != null) {
            Float base = STEP_BASE.remove(id);
            if (base != null) {
                player.stepHeight = base.floatValue();
            } else if (player.stepHeight == 1.0F) {
                player.stepHeight = 0.5F;
            }
        }
    }

    private static void tickVisuals(Minecraft minecraft) {
        if (OrbitSync.CLIENT.isEmpty() || minecraft.theWorld.playerEntities == null) {
            return;
        }
        TerminalPreferences preferences = TerminalClientConfig.get();
        Random random = minecraft.theWorld.rand;
        EntityLivingBase view = minecraft.renderViewEntity != null ? minecraft.renderViewEntity : minecraft.thePlayer;
        double cx = view.posX;
        double cy = view.posY + view.getEyeHeight();
        double cz = view.posZ;
        String style = preferences.getOrbitStyle();
        boolean constellation = "constellation".equals(style);
        for (Object each : new ArrayList<Object>(minecraft.theWorld.playerEntities)) {
            if (!(each instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) each;
            Integer packed = OrbitSync.CLIENT.get(Integer.valueOf(player.getEntityId()));
            if (packed == null || packed.intValue() == 0 || player.isInvisible() || player.isDead) {
                continue;
            }
            double dx = player.posX - cx;
            double dy = player.posY - cy;
            double dz = player.posZ - cz;
            if (dx * dx + dy * dy + dz * dz > 1024.0D) {
                continue;
            }
            int size = OrbitSync.size(packed.intValue());
            boolean comet = false;
            for (int i = 0; i < size; i++) {
                if (OrbitSync.role(packed.intValue(), i) == OrbitRole.COMET.ordinal()) {
                    comet = true;
                    break;
                }
            }
            if (comet && player.isSprinting() && !player.isRiding()) {
                cometTrail(minecraft, random, player, view);
            }
            if (!(preferences.isOrbitTrail() || constellation) || !OrbitLook.visible(player)) {
                continue;
            }
            float time = player.ticksExisted;
            List<double[]> positions = new ArrayList<double[]>();
            List<Integer> colors = new ArrayList<Integer>();
            for (int i = 0; i < size; i++) {
                OrbitRole role = OrbitRole.byId(OrbitSync.role(packed.intValue(), i));
                if (role == null) {
                    continue;
                }
                double[] offset = OrbitLook.offset(player, i, size, time);
                positions
                    .add(new double[] { player.posX + offset[0], player.posY + offset[1], player.posZ + offset[2] });
                colors.add(Integer.valueOf(role.color));
            }
            for (int i = 0; i < positions.size(); i++) {
                double[] position = positions.get(i);
                if (preferences.isOrbitTrail() && random.nextInt(2) == 0) {
                    SparkClient.dust(
                        minecraft.theWorld,
                        position[0],
                        position[1],
                        position[2],
                        0.0D,
                        0.0D,
                        0.0D,
                        colors.get(i)
                            .intValue(),
                        0.35F);
                }
                if (constellation && positions.size() > 1) {
                    double[] next = positions.get((i + 1) % positions.size());
                    double t = random.nextDouble();
                    SparkClient.dust(
                        minecraft.theWorld,
                        position[0] + (next[0] - position[0]) * t,
                        position[1] + (next[1] - position[1]) * t,
                        position[2] + (next[2] - position[2]) * t,
                        0.0D,
                        0.0D,
                        0.0D,
                        random.nextInt(3) == 0 ? 0xFFFFFF : LINE_DUST,
                        0.25F);
                }
            }
        }
    }

    private static void cometTrail(Minecraft minecraft, Random random, EntityPlayer player, EntityLivingBase view) {
        boolean firstPerson = player == view && minecraft.gameSettings != null
            && minecraft.gameSettings.thirdPersonView == 0;
        int count = firstPerson ? 1 : 3;
        double vx = -player.motionX;
        double vz = -player.motionZ;
        double horizontal = Math.sqrt(vx * vx + vz * vz);
        double dirX = 0.0D;
        double dirZ = 0.0D;
        if (horizontal > 1.0E-4D) {
            dirX = vx / horizontal * 0.4D;
            dirZ = vz / horizontal * 0.4D;
        }
        double baseX = player.posX + dirX;
        double baseZ = player.posZ + dirZ;
        for (int i = 0; i < count; i++) {
            double ox = (random.nextDouble() - 0.5D) * 0.4D;
            double oy = 0.2D + random.nextDouble() * 0.8D;
            double oz = (random.nextDouble() - 0.5D) * 0.4D;
            SparkClient.dust(
                minecraft.theWorld,
                baseX + ox,
                player.posY + oy,
                baseZ + oz,
                0.0D,
                0.0D,
                0.0D,
                random.nextInt(3) == 0 ? COMET_DUST_A : COMET_DUST_B,
                0.6F);
        }
        if (!firstPerson && random.nextInt(3) == 0) {
            SparkClient.spawn(
                minecraft.theWorld,
                SparkKind.END_ROD,
                baseX,
                player.posY + 0.6D,
                baseZ,
                dirX * 0.125D,
                0.01D,
                dirZ * 0.125D,
                0xFFFFFF,
                0.25F);
        }
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (!OrbitClientData.visualsEnabled || event == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.theWorld == null
            || minecraft.thePlayer == null
            || minecraft.renderViewEntity == null
            || minecraft.theWorld.playerEntities == null
            || OrbitSync.CLIENT.isEmpty()) {
            return;
        }
        EntityLivingBase view = minecraft.renderViewEntity;
        float partial = event.partialTicks;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial + view.getEyeHeight();
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
        float yaw = net.minecraft.client.renderer.entity.RenderManager.instance.playerViewY;
        float pitch = net.minecraft.client.renderer.entity.RenderManager.instance.playerViewX;
        boolean drawing = false;
        float savedLightX = OpenGlHelper.lastBrightnessX;
        float savedLightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            for (Object each : new ArrayList<Object>(minecraft.theWorld.playerEntities)) {
                if (!(each instanceof EntityPlayer)) {
                    continue;
                }
                EntityPlayer player = (EntityPlayer) each;
                Integer packed = OrbitSync.CLIENT.get(Integer.valueOf(player.getEntityId()));
                if (packed == null || packed.intValue() == 0
                    || player.isInvisible()
                    || player.isDead
                    || !OrbitLook.visible(player)) {
                    continue;
                }
                double px = player.lastTickPosX + (player.posX - player.lastTickPosX) * partial;
                double py = player.lastTickPosY + (player.posY - player.lastTickPosY) * partial;
                double pz = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partial;
                double dx = px - camX;
                double dy = py - camY;
                double dz = pz - camZ;
                if (dx * dx + dy * dy + dz * dz > 1024.0D) {
                    continue;
                }
                int size = OrbitSync.size(packed.intValue());
                float time = player.ticksExisted + partial;
                for (int i = 0; i < size; i++) {
                    OrbitRole role = OrbitRole.byId(OrbitSync.role(packed.intValue(), i));
                    if (role == null) {
                        continue;
                    }
                    double[] offset = OrbitLook.offset(player, i, size, time);
                    double sx = px + offset[0] - camX;
                    double sy = py + offset[1] - camY;
                    double sz = pz + offset[2] - camZ;
                    if (!drawing) {
                        drawing = true;
                        GL11.glDisable(GL11.GL_LIGHTING);
                        GL11.glDisable(GL11.GL_CULL_FACE);
                        GL11.glEnable(GL11.GL_BLEND);
                        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                        GL11.glDisable(GL11.GL_ALPHA_TEST);
                        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
                    }
                    float half = OrbitLook.scale(i, time) * 0.5F;
                    minecraft.renderEngine.bindTexture(TEXTURES[role.ordinal()]);
                    GL11.glPushMatrix();
                    GL11.glTranslated(sx, sy, sz);
                    GL11.glRotatef(180.0F - yaw, 0.0F, 1.0F, 0.0F);
                    GL11.glRotatef(-pitch, 1.0F, 0.0F, 0.0F);
                    Tessellator tessellator = Tessellator.instance;
                    tessellator.setBrightness(0xF000F0);
                    tessellator.setColorOpaque_F(1.0F, 1.0F, 1.0F);
                    tessellator.startDrawingQuads();
                    tessellator.addVertexWithUV(-half, -half, 0.0D, 0.0D, 1.0D);
                    tessellator.addVertexWithUV(half, -half, 0.0D, 1.0D, 1.0D);
                    tessellator.addVertexWithUV(half, half, 0.0D, 1.0D, 0.0D);
                    tessellator.addVertexWithUV(-half, half, 0.0D, 0.0D, 0.0D);
                    tessellator.draw();
                    GL11.glPopMatrix();
                }
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, savedLightX, savedLightY);
        }
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event == null || event.type != RenderGameOverlayEvent.ElementType.HEALTH) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null
            || minecraft.gameSettings == null
            || minecraft.gameSettings.hideGUI) {
            return;
        }
        if (OrbitClientData.wardEntity < 0 || OrbitClientData.wardEntity != minecraft.thePlayer.getEntityId()
            || OrbitClientData.wardCap <= 0.0F
            || OrbitClientData.wardAmount <= 0.0F) {
            return;
        }
        int width = event.resolution.getScaledWidth();
        int height = event.resolution.getScaledHeight();
        int slots = Math.min(4, (int) Math.ceil(OrbitClientData.wardCap / 2.0F));
        for (int i = 0; i < slots; i++) {
            float fill = OrbitClientData.wardAmount - i * 2.0F;
            int color = fill >= 2.0F ? HEART_FILL : (fill > 0.5F ? HEART_EMPTY : 0);
            if (color != 0) {
                heart(width / 2 - 91 + i * 8, height - 49, color);
            }
        }
    }

    /** 9x8 golden heart with a dark rim; alignment matches the health bar. */
    private static void heart(int x, int y, int color) {
        String[] rows = { " ##  ## ", "########", "########", "########", " ###### ", "  ####  ", "   ##   " };
        for (int row = 0; row < rows.length; row++) {
            String line = rows[row];
            for (int column = 0; column < line.length(); column++) {
                if (line.charAt(column) != '#') {
                    continue;
                }
                Gui.drawRect(x + column, y + row, x + column + 1, y + row + 1, color);
            }
        }
        Gui.drawRect(x, y, x + 9, y + 1, HEART_EDGE);
        Gui.drawRect(x, y + 7, x + 9, y + 8, HEART_EDGE);
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        clear();
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event != null && event.world != null && event.world.isRemote) {
            clear();
        }
    }
}
