/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Module HUD, module effects and quick menu key adapted from Super Cool Calculator 1.7.3 by
 * XxRonaldxX (MIT), client/gear/ModuleHud.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.world.WorldEvent;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.client.ItemLight;
import io.github.miguelsilvaporto.sccport.client.StarFx;
import io.github.miguelsilvaporto.sccport.client.sparks.SparkClient;
import io.github.miguelsilvaporto.sccport.gear.GearModules;
import io.github.miguelsilvaporto.sccport.gear.GearScreens;
import io.github.miguelsilvaporto.sccport.gear.StellarExoItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.terminal.TerminalPreferences;
import io.github.miguelsilvaporto.sccport.terminal.client.TerminalClientConfig;

/**
 * The module strip drawn under the chat, the speed/jump/glint effects of modules and the
 * quick menu key (unbound by default). It only lists modules of worn armour and the held tool
 * and does nothing when the setting is off or no module is active.
 */
@SideOnly(Side.CLIENT)
public final class ModuleHud {

    public static final KeyBinding MODULE_MENU = new KeyBinding(
        "key.scc.module_menu",
        Keyboard.KEY_NONE,
        "key.categories.scc");
    /** Original WHERE {2,3,4,5,0,1}; 1.7.10 has no offhand, so slot 1 is omitted. */
    public static final int[] WHERE = { 2, 3, 4, 5, 0 };

    private static final Map<Integer, Boolean> GROUND = new HashMap<Integer, Boolean>();
    private static boolean keyRegistered;

    public ModuleHud() {}

    public static void registerKey() {
        if (!keyRegistered) {
            keyRegistered = true;
            ClientRegistry.registerKeyBinding(MODULE_MENU);
        }
    }

    public static void clear() {
        GROUND.clear();
    }

    /** Original ModuleHud.active: active modules of the worn armour and held gear. */
    public static List<Active> active(EntityPlayer player, boolean includeOff) {
        List<Active> result = new ArrayList<Active>();
        if (player == null) {
            return result;
        }
        boolean creative = player.capabilities != null && player.capabilities.isCreativeMode;
        for (int i = 0; i < WHERE.length; i++) {
            int where = WHERE[i];
            ItemStack stack = GearScreens.stack(player, where);
            if (stack == null || !GearModules.modular(stack)) {
                continue;
            }
            if (where < 2 && stack.getItem() instanceof StellarExoItem) {
                continue;
            }
            boolean powered = StellarGear.energy(stack) > 0 || creative;
            List<StellarModule> modules = GearModules.installed(stack);
            for (int m = 0; m < modules.size(); m++) {
                StellarModule module = modules.get(m);
                boolean on = GearModules.on(stack, module);
                if (on || includeOff) {
                    result.add(new Active(where, stack, module, GearModules.setting(stack, module), powered && on));
                }
            }
        }
        return result;
    }

    public static final class Active {

        public final int where;
        public final ItemStack gear;
        public final StellarModule module;
        public final int level;
        public final boolean powered;

        Active(int where, ItemStack gear, StellarModule module, int level, boolean powered) {
            this.where = where;
            this.gear = gear;
            this.module = module;
            this.level = level;
            this.powered = powered;
        }
    }

    public static boolean settingOn() {
        try {
            return TerminalClientConfig.get()
                .isModuleHud();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean fxOn() {
        try {
            return TerminalClientConfig.get()
                .isModuleFx();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String position() {
        try {
            TerminalPreferences preferences = TerminalClientConfig.get();
            return preferences.getModuleHudPos();
        } catch (Throwable ignored) {
            return "bottom_right";
        }
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Pre event) {
        // Before the chat, as the original layer: chat lines stay readable above the strip.
        if (event == null || event.type != RenderGameOverlayEvent.ElementType.CHAT) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null
            || mc.theWorld == null
            || mc.gameSettings == null
            || mc.gameSettings.hideGUI
            || !settingOn()
            || mc.currentScreen instanceof ModuleQuickScreen) {
            return;
        }
        List<Active> entries = active(mc.thePlayer, false);
        if (entries.isEmpty()) {
            return;
        }
        int width = event.resolution.getScaledWidth();
        int height = event.resolution.getScaledHeight();
        ModuleHudRules.Layout layout = ModuleHudRules.layout(entries.size(), width, height, position());
        RenderItem itemRenderer = RenderItem.getInstance();
        if (itemRenderer == null || mc.fontRenderer == null) {
            return;
        }
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushMatrix();
        float oldLightX = OpenGlHelper.lastBrightnessX;
        float oldLightY = OpenGlHelper.lastBrightnessY;
        int oldTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            Gui.drawRect(layout.x, layout.y, layout.x + layout.width, layout.y + layout.height, ModuleHudRules.HUD_BG);
            Gui.drawRect(layout.x, layout.y, layout.x + layout.width, layout.y + 1, ModuleHudRules.HUD_TOP_LINE);
            for (int i = 0; i < entries.size(); i++) {
                Active active = entries.get(i);
                int cx = layout.cellX(i);
                int cy = layout.cellY(i);
                Gui.drawRect(
                    cx,
                    cy + ModuleHudRules.CELL_H - 2,
                    cx + ModuleHudRules.CELL_W - 1,
                    cy + ModuleHudRules.CELL_H - 1,
                    StarFx.argb(
                        active.powered ? active.module.color() : ModuleHudRules.UNDERLINE_OFF_RGB,
                        active.powered ? ModuleHudRules.UNDERLINE_POWERED_ALPHA : ModuleHudRules.UNDERLINE_OFF_ALPHA));
            }
            ItemLight.gui();
            for (int i = 0; i < entries.size(); i++) {
                Active active = entries.get(i);
                int cx = layout.cellX(i);
                int cy = layout.cellY(i);
                ItemStack icon = new ItemStack(GearModules.item(active.module));
                if (icon.getItem() == null) {
                    continue;
                }
                GL11.glPushMatrix();
                GL11.glTranslatef(cx + 1.0F, cy + 2.0F, 0.0F);
                GL11.glScalef(ModuleHudRules.ICON_SCALE, ModuleHudRules.ICON_SCALE, ModuleHudRules.ICON_SCALE);
                itemRenderer.renderItemIntoGUI(mc.fontRenderer, mc.getTextureManager(), icon, 0, 0);
                GL11.glPopMatrix();
            }
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            for (int i = 0; i < entries.size(); i++) {
                Active active = entries.get(i);
                int cx = layout.cellX(i);
                int cy = layout.cellY(i);
                if (!active.powered) {
                    Gui.drawRect(
                        cx,
                        cy + 1,
                        cx + ModuleHudRules.CELL_W - 1,
                        cy + ModuleHudRules.CELL_H - 2,
                        ModuleHudRules.OFF_OVERLAY);
                }
                String roman = StellarModule.roman(active.level);
                GL11.glPushMatrix();
                GL11.glTranslatef(
                    cx + ModuleHudRules.CELL_W - 1 - mc.fontRenderer.getStringWidth(roman) * 0.5F,
                    cy + ModuleHudRules.CELL_H - 7,
                    200.0F);
                GL11.glScalef(0.5F, 0.5F, 1.0F);
                mc.fontRenderer.drawString(
                    roman,
                    0,
                    0,
                    active.powered ? ModuleHudRules.ROMAN_POWERED : ModuleHudRules.ROMAN_OFF,
                    true);
                GL11.glPopMatrix();
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldLightX, oldLightY);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, oldTexture);
        }
    }

    public static void tick(Minecraft mc) {
        if (mc == null) {
            GROUND.clear();
            return;
        }
        if (mc.thePlayer != null && mc.theWorld != null) {
            GearKeys.tick(mc);
            while (MODULE_MENU.isPressed()) {
                if (mc.currentScreen == null) {
                    ModuleQuickScreen.open();
                }
            }
        }
        if (mc.theWorld == null || mc.thePlayer == null || mc.isGamePaused() || !fxOn()) {
            if (mc.theWorld == null) {
                GROUND.clear();
            }
            return;
        }
        if (GROUND.size() > 64) {
            GROUND.clear();
        }
        World world = mc.theWorld;
        Entity view = mc.renderViewEntity != null ? mc.renderViewEntity : mc.thePlayer;
        double camX = view.posX;
        double camY = view.posY + view.getEyeHeight();
        double camZ = view.posZ;
        List<?> players = world.playerEntities;
        for (int p = 0; p < players.size(); p++) {
            Object value = players.get(p);
            if (!(value instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) value;
            if (player.isInvisible()) {
                continue;
            }
            double dx = player.posX - camX;
            double dy = player.boundingBox.minY - camY;
            double dz = player.posZ - camZ;
            if (dx * dx + dy * dy + dz * dz > 1024.0D) {
                continue;
            }
            boolean firstPerson = player == view && mc.gameSettings != null && mc.gameSettings.thirdPersonView == 0;
            int speedLevel = armorLevel(player, 1, StellarModule.SPEED);
            if (speedLevel > 0 && player.isSprinting()
                && player.ridingEntity == null
                && (!firstPerson || player.ticksExisted % 3 == 0)) {
                speedTrail(world, player, speedLevel);
            }
            Boolean wasOnGround = GROUND.put(Integer.valueOf(player.getEntityId()), Boolean.valueOf(player.onGround));
            int jumpLevel = armorLevel(player, 1, StellarModule.JUMP);
            if (Boolean.TRUE.equals(wasOnGround) && !player.onGround
                && player.motionY > ModuleHudRules.JUMP_MIN_VELOCITY
                && jumpLevel > 0) {
                jumpRing(world, player);
            }
            if (!firstPerson && world.rand.nextInt(ModuleHudRules.GLINT_CHANCE) == 0) {
                glint(world, player);
            }
        }
    }

    private static int armorLevel(EntityPlayer player, int armorIndex, StellarModule module) {
        if (player.inventory == null || player.inventory.armorInventory == null
            || armorIndex < 0
            || armorIndex >= player.inventory.armorInventory.length) {
            return 0;
        }
        ItemStack stack = player.inventory.armorInventory[armorIndex];
        if (stack == null) {
            return 0;
        }
        return GearModules.level(stack, module, player);
    }

    private static void speedTrail(World world, EntityPlayer player, int level) {
        double vx = -player.motionX;
        double vz = -player.motionZ;
        double lengthSq = vx * vx + vz * vz;
        double dirX;
        double dirZ;
        if (lengthSq < 1.0E-6D) {
            dirX = 0.0D;
            dirZ = 0.0D;
        } else {
            double scale = ModuleHudRules.SPEED_TRAIL_PUSH / Math.sqrt(lengthSq);
            dirX = vx * scale;
            dirZ = vz * scale;
        }
        int count = ModuleHudRules.speedTrailCount(level);
        for (int i = 0; i < count; i++) {
            double ox = (world.rand.nextDouble() - 0.5D) * 0.5D;
            double oy = 0.1D + world.rand.nextDouble() * 0.25D;
            double oz = (world.rand.nextDouble() - 0.5D) * 0.5D;
            SparkClient.dust(
                world,
                player.posX + dirX + ox,
                player.boundingBox.minY + oy,
                player.posZ + dirZ + oz,
                0.0D,
                0.0D,
                0.0D,
                i == 0 ? 0xFFFFFF : StellarModule.SPEED.color(),
                ModuleHudRules.SPEED_TRAIL_DUST_SIZE);
        }
    }

    private static void jumpRing(World world, EntityPlayer player) {
        for (int i = 0; i < ModuleHudRules.JUMP_RING_COUNT; i++) {
            double angle = i * Math.PI * 2.0D / ModuleHudRules.JUMP_RING_COUNT;
            double cx = Math.cos(angle);
            double sz = Math.sin(angle);
            SparkClient.dust(
                world,
                player.posX + cx * ModuleHudRules.JUMP_RING_RADIUS,
                player.boundingBox.minY + ModuleHudRules.JUMP_RING_Y,
                player.posZ + sz * ModuleHudRules.JUMP_RING_RADIUS,
                cx * ModuleHudRules.JUMP_RING_SPEED,
                0.0D,
                sz * ModuleHudRules.JUMP_RING_SPEED,
                StellarModule.JUMP.color(),
                ModuleHudRules.JUMP_RING_DUST_SIZE);
        }
    }

    private static void glint(World world, EntityPlayer player) {
        int pick = world.rand.nextInt(ModuleHudRules.GLINT_ARMOR_INDEX.length);
        if (player.inventory == null || player.inventory.armorInventory == null) {
            return;
        }
        int armorIndex = ModuleHudRules.GLINT_ARMOR_INDEX[pick];
        if (armorIndex < 0 || armorIndex >= player.inventory.armorInventory.length) {
            return;
        }
        ItemStack stack = player.inventory.armorInventory[armorIndex];
        if (stack == null || !GearModules.modular(stack) || StellarGear.energy(stack) <= 0) {
            return;
        }
        List<StellarModule> active = new ArrayList<StellarModule>();
        for (StellarModule module : GearModules.installed(stack)) {
            if (GearModules.on(stack, module)) {
                active.add(module);
            }
        }
        if (active.isEmpty()) {
            return;
        }
        StellarModule module = active.get(world.rand.nextInt(active.size()));
        double height = ModuleHudRules.glintHeight(pick, player.height);
        SparkClient.dust(
            world,
            player.posX + (world.rand.nextDouble() - 0.5D) * 0.6D,
            player.boundingBox.minY + height,
            player.posZ + (world.rand.nextDouble() - 0.5D) * 0.6D,
            0.0D,
            0.01D,
            0.0D,
            module.color(),
            ModuleHudRules.GLINT_DUST_SIZE);
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event != null && event.world != null && event.world.isRemote) {
            clear();
        }
    }
}
