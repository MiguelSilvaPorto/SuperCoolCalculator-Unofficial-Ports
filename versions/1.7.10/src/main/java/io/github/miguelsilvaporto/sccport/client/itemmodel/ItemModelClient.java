/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client state of the original 1.7.3 item models: model reload, texture icons, GUI open
 * animation, wrench spin, drill spin/heat, blade ignite and bow pull selection.
 * Values and rules from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX):
 * client/SccClientEvents.java, client/SccClientSetup.java, client/gear/GearClient.java,
 * client/gear/GearLook.java, client/cosmos/CosmosClient.java, network/WrenchItem.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.itemmodel;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Mouse;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.gear.GearDesign;
import io.github.miguelsilvaporto.sccport.gear.StellarBladeItem;
import io.github.miguelsilvaporto.sccport.gear.StellarBowItem;
import io.github.miguelsilvaporto.sccport.gear.StellarGear;
import io.github.miguelsilvaporto.sccport.guide.client.GuideScreen;
import io.github.miguelsilvaporto.sccport.itemmodel.DrillSpinState;
import io.github.miguelsilvaporto.sccport.itemmodel.ItemModelCatalog;
import io.github.miguelsilvaporto.sccport.itemmodel.ItemModelRules;
import io.github.miguelsilvaporto.sccport.itemmodel.ModelLibrary;
import io.github.miguelsilvaporto.sccport.itemmodel.ModelNode;
import io.github.miguelsilvaporto.sccport.itemmodel.ModelPropertyValues;
import io.github.miguelsilvaporto.sccport.parts.ItemWrench;
import io.github.miguelsilvaporto.sccport.terminal.client.GuiCraftingTerminal;
import io.github.miguelsilvaporto.sccport.terminal.client.GuiTerminal;

/** Client-only registry, animation state and selection of the item model renderers. */
@SideOnly(Side.CLIENT)
public final class ItemModelClient {

    private static final ItemModelRenderer RENDERER = new ItemModelRenderer();
    private static final Map<Item, ItemModelCatalog.Entry> ITEM_ENTRIES = new IdentityHashMap<Item, ItemModelCatalog.Entry>();
    private static final Map<String, IIcon> ICONS = new HashMap<String, IIcon>();
    private static final Map<Integer, DrillSpinState> DRILL_SPINS = new HashMap<Integer, DrillSpinState>();
    private static final Map<Integer, Integer> BLADE_HELD = new HashMap<Integer, Integer>();
    private static final Map<Integer, Long> BLADE_IGNITE = new HashMap<Integer, Long>();
    private static final ModelPropertyValues PROPERTIES = new ModelPropertyValues();

    private static volatile ModelLibrary library;
    private static boolean registered;
    private static float flipPlain;
    private static float flipCrafting;
    private static float flipGuide;

    private ItemModelClient() {}

    public static synchronized void register(Item item, String rootPath) {
        if (item == null) {
            return;
        }
        ItemModelCatalog.Entry entry = ItemModelCatalog.byRootPath(rootPath);
        if (entry == null) {
            return;
        }
        ensureRegistered();
        ITEM_ENTRIES.put(item, entry);
        MinecraftForgeClient.registerItemRenderer(item, RENDERER);
    }

    private static void ensureRegistered() {
        if (registered) {
            return;
        }
        registered = true;
        MinecraftForge.EVENT_BUS.register(new StitchEvents());
        FMLCommonHandler.instance()
            .bus()
            .register(new TickEvents());
    }

    static ItemModelCatalog.Entry entryFor(Item item) {
        return item == null ? null : ITEM_ENTRIES.get(item);
    }

    static boolean handles(ItemStack stack, net.minecraftforge.client.IItemRenderer.ItemRenderType type) {
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        return ItemModelRenderer.handlesEntry(ITEM_ENTRIES.get(stack.getItem()), type);
    }

    static IIcon iconFor(String texture) {
        return ICONS.get(texture);
    }

    private static String iconName(String texture) {
        if (texture == null) {
            return null;
        }
        if (texture.startsWith("scc:item/")) {
            return SccPort.MODID + ":" + texture.substring("scc:item/".length());
        }
        int colon = texture.indexOf(':');
        if (colon > 0) {
            return SccPort.MODID + ":" + texture.substring(colon + 1);
        }
        return SccPort.MODID + ":" + texture;
    }

    private static void reloadModels(TextureMap map) {
        try {
            ModelLibrary loaded = new ModelLibrary(
                new ResourceModelResolver(
                    Minecraft.getMinecraft()
                        .getResourceManager()));
            library = loaded;
            ICONS.clear();
            for (String texture : loaded.textures()) {
                String name = iconName(texture);
                if (name != null) {
                    map.registerIcon(name);
                }
            }
        } catch (Throwable error) {
            SccPort.LOG.error("Could not load the original item models", error);
            library = null;
            ICONS.clear();
        }
    }

    private static void bindIcons(TextureMap map) {
        ICONS.clear();
        ModelLibrary current = library;
        if (current == null) {
            return;
        }
        for (String texture : current.textures()) {
            String name = iconName(texture);
            if (name == null) {
                continue;
            }
            IIcon icon = map.getTextureExtry(name);
            if (icon != null) {
                ICONS.put(texture, icon);
            } else {
                SccPort.LOG.warn("Item model texture was not stitched: {}", name);
            }
        }
    }

    static int designColor(ItemStack stack) {
        if (stack == null) {
            return -1;
        }
        return GearDesign.color(stack);
    }

    /** Selects the model variant for this stack and render context; shared mutable property bag. */
    static ModelNode select(ItemStack stack, ItemModelCatalog.Entry entry, EntityLivingBase entity, World world,
        int context) {
        ModelLibrary current = library;
        if (current == null || entry == null || stack == null) {
            return null;
        }
        ModelNode root = current.root(entry.rootPath);
        if (root == null) {
            return null;
        }
        ModelPropertyValues properties = PROPERTIES;
        properties.tier = 0.0F;
        properties.designed = 0.0F;
        properties.spin = 0.0F;
        properties.ignite = 0.0F;
        properties.pulling = 0.0F;
        properties.pull = 0.0F;
        properties.open = 0.0F;
        switch (entry.kind) {
            case WIRELESS_TERMINAL:
                properties.open = openValue(entity, false);
                break;
            case WIRELESS_CRAFTING_TERMINAL:
                properties.open = openValue(entity, true);
                break;
            case WRENCH:
                properties.spin = wrenchSpinValue(world);
                break;
            case DRILL:
                properties.tier = StellarGear.tier(stack) / 10.0F;
                properties.designed = designedValue(stack);
                properties.spin = drillSpinValue(stack, entity);
                break;
            case BLADE:
                properties.tier = StellarGear.tier(stack) / 10.0F;
                properties.designed = designedValue(stack);
                properties.ignite = bladeIgniteValue(entity);
                break;
            case BOW:
                properties.tier = StellarGear.tier(stack) / 10.0F;
                properties.designed = designedValue(stack);
                properties.pulling = bowPullingValue(stack, entity);
                properties.pull = bowPullValue(stack, entity);
                break;
            case GUIDE:
                properties.open = guideOpenValue(entity);
                break;
            default:
                break;
        }
        return current.select(root, properties, context);
    }

    private static float designedValue(ItemStack stack) {
        return GearDesign.design(stack) != null ? 1.0F : 0.0F;
    }

    private static float openValue(EntityLivingBase entity, boolean crafting) {
        float fallback = crafting ? flipCrafting : flipPlain;
        Minecraft mc = Minecraft.getMinecraft();
        if (entity == null || mc == null || entity == mc.thePlayer) {
            return fallback;
        }
        return 0.0F;
    }

    private static float guideOpenValue(EntityLivingBase entity) {
        Minecraft mc = Minecraft.getMinecraft();
        if (entity == null || mc == null || entity == mc.thePlayer) {
            return flipGuide;
        }
        return 0.0F;
    }

    private static float wrenchSpinValue(World world) {
        if (world == null || ItemWrench.spinTick == Long.MIN_VALUE) {
            return 0.0F;
        }
        return ItemModelRules.wrenchSpin(world.getTotalWorldTime() - ItemWrench.spinTick);
    }

    private static float drillSpinValue(ItemStack stack, EntityLivingBase entity) {
        if (entity == null || entity.getHeldItem() != stack) {
            return 0.0F;
        }
        int id = entity.getEntityId();
        DrillSpinState state = DRILL_SPINS.get(Integer.valueOf(id));
        if (state == null) {
            state = new DrillSpinState();
            DRILL_SPINS.put(Integer.valueOf(id), state);
        }
        boolean active;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && entity == mc.thePlayer) {
            active = isPlayerMining(mc);
        } else {
            active = entity.isSwingInProgress;
        }
        return state.property(System.currentTimeMillis(), active);
    }

    private static boolean isPlayerMining(Minecraft mc) {
        if (mc.thePlayer == null || mc.objectMouseOver == null) {
            return false;
        }
        if (mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return false;
        }
        try {
            return Mouse.isButtonDown(0);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static float bladeIgniteValue(EntityLivingBase entity) {
        if (entity == null) {
            return 0.0F;
        }
        Long stamp = BLADE_IGNITE.get(Integer.valueOf(entity.getEntityId()));
        if (stamp == null) {
            return 0.0F;
        }
        return ItemModelRules.igniteStage(System.currentTimeMillis() - stamp.longValue());
    }

    private static boolean bowUsing(ItemStack stack, EntityLivingBase entity) {
        if (!(entity instanceof EntityPlayer) || stack == null) {
            return false;
        }
        EntityPlayer player = (EntityPlayer) entity;
        return player.isUsingItem() && player.getItemInUse() == stack;
    }

    private static float bowPullingValue(ItemStack stack, EntityLivingBase entity) {
        return bowUsing(stack, entity) ? 1.0F : 0.0F;
    }

    private static float bowPullValue(ItemStack stack, EntityLivingBase entity) {
        if (!bowUsing(stack, entity)) {
            return 0.0F;
        }
        EntityPlayer player = (EntityPlayer) entity;
        int used = stack.getMaxItemUseDuration() - player.getItemInUseCount();
        return ItemModelRules.bowPull(used, StellarBowItem.drawTicks(stack));
    }

    private static int heldBladeKey(EntityPlayer player) {
        ItemStack stack = player.getCurrentEquippedItem();
        if (stack == null || !(stack.getItem() instanceof StellarBladeItem)) {
            return -1;
        }
        int tier = StellarGear.tier(stack);
        if (tier == 0) {
            return -1;
        }
        return player.inventory.currentItem * 8 + tier;
    }

    private static void tickClient() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        GuiScreen screen = mc.currentScreen;
        boolean craftingOpen = screen instanceof GuiCraftingTerminal;
        boolean plainOpen = screen instanceof GuiTerminal && !(screen instanceof GuiCraftingTerminal);
        flipCrafting = ItemModelRules.easeOpen(flipCrafting, craftingOpen);
        flipPlain = ItemModelRules.easeOpen(flipPlain, plainOpen);
        flipGuide = ItemModelRules.easeOpen(flipGuide, screen instanceof GuideScreen);

        if (mc.theWorld == null || mc.thePlayer == null) {
            DRILL_SPINS.clear();
            BLADE_HELD.clear();
            BLADE_IGNITE.clear();
            return;
        }
        long now = System.currentTimeMillis();
        World world = mc.theWorld;
        List players = world.playerEntities;
        for (int i = 0; i < players.size(); i++) {
            Object value = players.get(i);
            if (!(value instanceof EntityPlayer)) {
                continue;
            }
            EntityPlayer player = (EntityPlayer) value;
            int id = player.getEntityId();
            int key = heldBladeKey(player);
            Integer previous = BLADE_HELD.put(Integer.valueOf(id), Integer.valueOf(key));
            if (key >= 0 && (previous == null || previous.intValue() != key)) {
                BLADE_IGNITE.put(Integer.valueOf(id), Long.valueOf(now));
            }
            if (key < 0) {
                BLADE_IGNITE.remove(Integer.valueOf(id));
            }
        }
        prune(DRILL_SPINS, world);
        prune(BLADE_HELD, world);
        Iterator<Map.Entry<Integer, Long>> igniteIterator = BLADE_IGNITE.entrySet()
            .iterator();
        while (igniteIterator.hasNext()) {
            Map.Entry<Integer, Long> entry = igniteIterator.next();
            if (world.getEntityByID(
                entry.getKey()
                    .intValue())
                == null) {
                igniteIterator.remove();
            }
        }
    }

    private static void prune(Map<Integer, ?> map, World world) {
        if (map.isEmpty()) {
            return;
        }
        Iterator<Integer> iterator = map.keySet()
            .iterator();
        while (iterator.hasNext()) {
            Entity entity = world.getEntityByID(
                iterator.next()
                    .intValue());
            if (entity == null) {
                iterator.remove();
            }
        }
    }

    @SideOnly(Side.CLIENT)
    public static final class StitchEvents {

        @SubscribeEvent
        public void onTextureStitchPre(TextureStitchEvent.Pre event) {
            if (event != null && event.map != null && event.map.getTextureType() == 1) {
                reloadModels(event.map);
            }
        }

        @SubscribeEvent
        public void onTextureStitchPost(TextureStitchEvent.Post event) {
            if (event != null && event.map != null && event.map.getTextureType() == 1) {
                bindIcons(event.map);
            }
        }
    }

    @SideOnly(Side.CLIENT)
    public static final class TickEvents {

        @SubscribeEvent
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event != null && event.phase == TickEvent.Phase.END) {
                tickClient();
            }
        }
    }
}
