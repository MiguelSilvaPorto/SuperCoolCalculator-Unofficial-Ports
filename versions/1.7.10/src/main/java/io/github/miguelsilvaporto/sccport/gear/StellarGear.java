package io.github.miguelsilvaporto.sccport.gear;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import io.github.miguelsilvaporto.sccport.lang.TooltipLines;

/**
 * Stellar Gear values and item data adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), StellarGear.java and GearEnergy.java.
 *
 * <p>
 * 1.7.10 has no data components; energy and switches live in the stack's NBT and the
 * tier is the stack metadata (the gear items are never damageable).
 * </p>
 */
public final class StellarGear {

    private StellarGear() {}

    public static final String MODID = "scc_unofficial";
    public static final int MAX_TIER = 5;
    public static final String[] TIER_IDS = { "base", "red_dwarf", "yellow_star", "blue_giant", "neutron_star",
        "singularity" };
    public static final String[] LANG_TIER_IDS = { "basic", "red_dwarf", "yellow_star", "blue_giant", "neutron_star",
        "singularity" };
    public static final int[] CAPACITY = { 250000, 500000, 1000000, 2000000, 4000000, 8000000 };
    public static final int[] CHARGE_RATE = { 2000, 4000, 8000, 16000, 32000, 64000 };
    public static final float[] DRILL_SPEED = { 9.0F, 10.0F, 11.0F, 12.5F, 14.0F, 16.0F };
    public static final float[] BLADE_DAMAGE = { 8.0F, 10.0F, 13.0F, 17.0F, 22.0F, 30.0F };
    public static final int[] HULL = { 15, 30, 45, 60, 75, 100 };
    public static final int[] FE_HULL = { 250, 500, 1000, 2000, 4000, 8000 };
    public static final float RESONANCE_DAMAGE = 1.0F;
    public static final int FE_BLOCK = 100;
    public static final int FE_SMELT = 25;
    public static final int FE_NETWORK = 25;
    public static final int FE_VEIN = 150;
    public static final int VEIN_MAX = 64;
    public static final int FE_HIT = 100;
    public static final int FE_FLASH = 2000;
    public static final int FE_SICKLE = 1000;
    public static final int FE_GRAVITY = 4000;
    public static final int FE_TIMESTOP = 20000;
    public static final int CD_FLASH = 160;
    public static final int CD_SICKLE = 12;
    public static final int CD_GRAVITY = 120;
    public static final int CD_TIMESTOP = 1200;
    public static final int TIMESTOP_TICKS = 100;
    public static final int TIMESTOP_CHARGE = 20;
    public static final int[] BOW_DRAW = { 16, 15, 14, 13, 12, 11 };
    public static final double[] BOW_DAMAGE = { 2.0D, 2.2D, 2.4D, 2.6D, 2.8D, 3.1D };
    public static final int FE_ARROW = 100;
    public static final int FE_EMBER_SHOT = 25;
    public static final int FE_VOLLEY = 150;
    public static final int FE_BOLT = 500;
    public static final int FE_GRAVITY_ARROW = 2000;
    public static final int FE_SEEK = 200;
    public static final int CD_GRAVITY_ARROW = 120;
    public static final int[] EXO_DEFENSE = { 3, 8, 6, 3 };
    public static final float[] EXO_TOUGHNESS = { 3.0F, 3.5F, 4.0F, 4.5F, 5.0F, 5.5F };
    public static final float EXO_KNOCKBACK = 0.1F;
    public static final float HEAT_FIRE_FACTOR = 0.25F;
    public static final int FE_HEAT = 40;
    public static final int[] SOLAR_RATE = { 0, 0, 20, 25, 30, 40 };
    public static final int SHIELD_MAX = 3;
    public static final int SHIELD_RECHARGE = 400;
    public static final int FE_SHIELD = 2000;
    public static final int FE_CLING = 2;
    public static final int FE_FALL = 100;
    public static final double HORIZON_RANGE = 5.0D;
    public static final int FE_HORIZON = 500;
    public static final int FE_FLIGHT = 50;
    public static final int FE_WINGS_GLIDE = 10;
    public static final int[] FE_WINGS_BOOST = { 0, 60, 120, 200 };
    public static final double[] WINGS_BOOST_SPEED = { 0.0D, 0.9D, 1.3D, 1.7D };
    public static final double[] WINGS_BOOST_PULL = { 0.0D, 0.05D, 0.07D, 0.09D };
    public static final int MODE_WIDE = 1;
    public static final int MODE_DEEP = 2;
    public static final int MODE_FORTUNE = 4;
    public static final int MODE_HUGE = 8;
    public static final int MODE_BOW_ARC = 16;
    public static final int MODE_BOW_TARGET_SHIFT = 5;
    public static final int MODE_BOW_TARGET_MASK = 96;
    public static final int TARGET_HOSTILE = 0;
    public static final int TARGET_PASSIVE = 1;
    public static final int TARGET_ALL = 2;
    public static final int TARGET_OFF = 3;
    public static final int MODE_WINGS = 128;
    public static final int MODE_WINGS_ELYTRA = 256;
    public static final int MODE_WINGS_BOOST_SHIFT = 9;
    public static final int MODE_WINGS_BOOST_MASK = 1536;
    public static final int MODE_OMNI = 2048;
    public static final int ACT_TOGGLE = 0;
    public static final int ACT_SIZE = 40;
    public static final int ACT_DEPTH = 41;
    public static final int ACT_DROPS = 42;
    public static final int ACT_UNLINK = 43;
    public static final int ACT_BOW_FLIGHT = 44;
    public static final int ACT_BOW_TARGETS = 45;
    public static final int ACT_WINGS_MODE = 46;
    public static final int ACT_WINGS_BOOST = 47;
    /** 1.21.1 netherite harvest level; used as the Forge harvest level of the drill. */
    public static final int NETHERITE_HARVEST_LEVEL = 4;
    public static final String TAG = "SccGear";
    public static final String TAG_ENERGY = "energy";
    public static final String TAG_OFF = "off";
    public static final String TAG_MODE = "mode";
    public static final String TAG_RESONANCE = "resonance";
    public static final String TAG_SHIELD = "shield";
    public static final String TAG_MODULES = "modules";
    public static final String TAG_DESIGN = "design";

    /** Client sets this to the Shift key; stays false on the server and in tests. */
    public static BooleanSupplier SHIFT = new BooleanSupplier() {

        @Override
        public boolean getAsBoolean() {
            return false;
        }
    };

    private static final int[] TIER_COLORS = { 9076622, 13781050, 15777324, 4161010, 14215926, 16756312 };

    public static NBTTagCompound tag(ItemStack stack, boolean create) {
        if (stack == null) {
            return null;
        }
        NBTTagCompound root = stack.getTagCompound();
        if (root == null) {
            if (!create) {
                return null;
            }
            root = new NBTTagCompound();
            stack.setTagCompound(root);
        }
        if (!root.hasKey(TAG, 10)) {
            if (!create) {
                return null;
            }
            root.setTag(TAG, new NBTTagCompound());
        }
        return root.getCompoundTag(TAG);
    }

    public static boolean isGear(ItemStack stack) {
        return stack != null && stack.getItem() instanceof StellarGearItem;
    }

    public static int tier(ItemStack stack) {
        if (stack == null) {
            return 0;
        }
        return Math.max(0, Math.min(MAX_TIER, stack.getItemDamage()));
    }

    public static void setTier(ItemStack stack, int tier) {
        if (stack == null) {
            return;
        }
        int clamped = Math.max(0, Math.min(MAX_TIER, tier));
        stack.setItemDamage(clamped);
        setEnergy(stack, energy(stack));
    }

    public static int capacity(ItemStack stack) {
        return CAPACITY[tier(stack)];
    }

    public static int energy(ItemStack stack) {
        if (stack == null) {
            return 0;
        }
        NBTTagCompound tag = tag(stack, false);
        int stored = tag == null ? 0 : tag.getInteger(TAG_ENERGY);
        return Math.max(0, Math.min(capacity(stack), stored));
    }

    public static void setEnergy(ItemStack stack, int value) {
        if (stack == null) {
            return;
        }
        int clamped = Math.max(0, Math.min(capacity(stack), value));
        tag(stack, true).setInteger(TAG_ENERGY, clamped);
    }

    public static boolean use(ItemStack stack, int cost, EntityPlayer player) {
        if (stack == null) {
            return false;
        }
        if (player != null && player.capabilities.isCreativeMode) {
            return true;
        }
        if (cost <= 0) {
            return true;
        }
        int actual = feCost(stack, cost);
        int stored = energy(stack);
        if (stored < actual) {
            return false;
        }
        setEnergy(stack, stored - actual);
        return true;
    }

    public static int feCost(ItemStack stack, int cost) {
        if (cost <= 0) {
            return cost;
        }
        int unbreaking = enchantLevel(stack, Enchantment.unbreaking);
        return unbreaking > 0 ? (cost + unbreaking) / (unbreaking + 1) : cost;
    }

    public static int enchantLevel(ItemStack stack, Enchantment enchantment) {
        if (stack == null || enchantment == null) {
            return 0;
        }
        return EnchantmentHelper.getEnchantmentLevel(enchantment.effectId, stack);
    }

    public static boolean hasEnergy(ItemStack stack, int cost) {
        return energy(stack) >= feCost(stack, cost);
    }

    public static boolean active(ItemStack stack, GearEffect effect) {
        if (!isGear(stack) || effect == null) {
            return false;
        }
        if (((StellarGearItem) stack.getItem()).kind() != effect.kind) {
            return false;
        }
        if (tier(stack) < effect.tier) {
            return false;
        }
        return (off(stack) & effect.bit()) == 0;
    }

    public static boolean unlocked(ItemStack stack, GearEffect effect) {
        return isGear(stack) && effect != null
            && ((StellarGearItem) stack.getItem()).kind() == effect.kind
            && tier(stack) >= effect.tier;
    }

    public static int off(ItemStack stack) {
        NBTTagCompound tag = tag(stack, false);
        return tag == null ? 0 : tag.getInteger(TAG_OFF);
    }

    public static void setOff(ItemStack stack, int mask) {
        tag(stack, true).setInteger(TAG_OFF, mask);
    }

    public static int mode(ItemStack stack) {
        NBTTagCompound tag = tag(stack, false);
        return tag == null ? 0 : tag.getInteger(TAG_MODE);
    }

    public static void setMode(ItemStack stack, int mode) {
        tag(stack, true).setInteger(TAG_MODE, mode);
    }

    public static boolean wide(ItemStack stack) {
        return tier(stack) >= GearEffect.WIDE.tier && (mode(stack) & MODE_WIDE) != 0;
    }

    public static boolean deep(ItemStack stack) {
        return tier(stack) >= GearEffect.WIDE.tier && (mode(stack) & MODE_DEEP) != 0;
    }

    public static int areaSize(ItemStack stack) {
        if (tier(stack) >= 5 && (mode(stack) & MODE_HUGE) != 0) {
            return 7;
        }
        return wide(stack) ? 5 : 3;
    }

    public static boolean fortuneMode(ItemStack stack) {
        return (mode(stack) & MODE_FORTUNE) != 0;
    }

    public static boolean bowStraight(ItemStack stack) {
        return (mode(stack) & MODE_BOW_ARC) == 0;
    }

    public static int bowTargets(ItemStack stack) {
        return (mode(stack) & MODE_BOW_TARGET_MASK) >> MODE_BOW_TARGET_SHIFT;
    }

    public static boolean hasWings(ItemStack stack) {
        return stack != null && stack.getItem() instanceof StellarExoItem
            && ((StellarExoItem) stack.getItem()).kind() == GearEffect.Kind.EXO_CHEST
            && (mode(stack) & MODE_WINGS) != 0;
    }

    public static void installOmni(ItemStack stack) {
        setMode(stack, mode(stack) | MODE_OMNI);
    }

    public static boolean hasOmni(ItemStack stack) {
        return stack != null && stack.getItem() instanceof StellarDrillItem && (mode(stack) & MODE_OMNI) != 0;
    }

    public static boolean wingsElytra(ItemStack stack) {
        return hasWings(stack) && (mode(stack) & MODE_WINGS_ELYTRA) != 0;
    }

    public static int wingsBoost(ItemStack stack) {
        return (((mode(stack) & MODE_WINGS_BOOST_MASK) >> MODE_WINGS_BOOST_SHIFT) + 2) & 3;
    }

    /** Applies a switch/mode action, mirroring StellarGear.apply in 1.7.3. */
    public static boolean apply(ItemStack stack, int action) {
        if (!isGear(stack)) {
            return false;
        }
        if (action >= 0 && action < 32) {
            GearEffect effect = GearEffect.byOrdinal(action);
            if (effect != null && effect.toggleable && unlocked(stack, effect)) {
                setOff(stack, off(stack) ^ effect.bit());
                return true;
            }
            return false;
        }
        if (stack.getItem() instanceof StellarBowItem) {
            if (action == ACT_BOW_FLIGHT) {
                setMode(stack, mode(stack) ^ MODE_BOW_ARC);
                return true;
            }
            if (action == ACT_BOW_TARGETS) {
                if (tier(stack) < GearEffect.PLASMA_BOLT.tier) {
                    return false;
                }
                int targets = (bowTargets(stack) + 1) & 3;
                setMode(stack, (mode(stack) & ~MODE_BOW_TARGET_MASK) | (targets << MODE_BOW_TARGET_SHIFT));
                return true;
            }
        }
        if (action == ACT_UNLINK) {
            return GearLink.unlink(stack);
        }
        if (hasWings(stack)) {
            if (action == ACT_WINGS_MODE) {
                setMode(stack, mode(stack) ^ MODE_WINGS_ELYTRA);
                return true;
            }
            if (action == ACT_WINGS_BOOST) {
                int boost = (wingsBoost(stack) + 1) & 3;
                setMode(stack, (mode(stack) & ~MODE_WINGS_BOOST_MASK) | (((boost + 2) & 3) << MODE_WINGS_BOOST_SHIFT));
                return true;
            }
        }
        if (!(stack.getItem() instanceof StellarDrillItem)) {
            return false;
        }
        switch (action) {
            case ACT_SIZE: {
                if (tier(stack) < GearEffect.WIDE.tier) {
                    return false;
                }
                int next = areaSize(stack) == 3 ? 5 : (areaSize(stack) == 5 && tier(stack) >= 5 ? 7 : 3);
                int m = mode(stack) & ~(MODE_WIDE | MODE_HUGE);
                if (next >= 5) {
                    m |= MODE_WIDE;
                }
                if (next == 7) {
                    m |= MODE_HUGE;
                }
                setMode(stack, m);
                return true;
            }
            case ACT_DEPTH:
                if (tier(stack) < GearEffect.WIDE.tier) {
                    return false;
                }
                setMode(stack, mode(stack) ^ MODE_DEEP);
                return true;
            case ACT_DROPS:
                if (tier(stack) < GearEffect.SILK_FORTUNE.tier) {
                    return false;
                }
                setMode(stack, mode(stack) ^ MODE_FORTUNE);
                return true;
            default:
                return false;
        }
    }

    public static int resonance(ItemStack stack) {
        NBTTagCompound tag = tag(stack, false);
        return tag == null ? 0 : Math.max(0, tag.getInteger(TAG_RESONANCE));
    }

    public static void setResonance(ItemStack stack, int value) {
        tag(stack, true).setInteger(TAG_RESONANCE, Math.max(0, value));
    }

    public static float bladeDamage(ItemStack stack) {
        return BLADE_DAMAGE[tier(stack)] + resonance(stack) * RESONANCE_DAMAGE;
    }

    public static int shield(ItemStack stack) {
        NBTTagCompound tag = tag(stack, false);
        int value = tag == null ? 0 : tag.getInteger(TAG_SHIELD);
        return Math.max(0, Math.min(SHIELD_MAX, value));
    }

    public static void setShield(ItemStack stack, int value) {
        tag(stack, true).setInteger(TAG_SHIELD, Math.max(0, Math.min(SHIELD_MAX, value)));
    }

    public static String fe(long value) {
        if (value >= 1000000L) {
            return trim(value / 1000000.0D) + "M";
        }
        if (value >= 1000L) {
            return trim(value / 1000.0D) + "k";
        }
        return Long.toString(value);
    }

    public static String trim(double value) {
        String s = String.format(Locale.ROOT, "%.2f", value);
        while (s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    public static String tierId(int tier) {
        return TIER_IDS[Math.max(0, Math.min(MAX_TIER, tier))];
    }

    public static String tierName(int tier) {
        return StatCollector.translateToLocal("scc.gear.tier." + langTierId(tier));
    }

    public static String langTierId(int tier) {
        return LANG_TIER_IDS[Math.max(0, Math.min(MAX_TIER, tier))];
    }

    public static int tierColor(int tier) {
        return TIER_COLORS[Math.max(0, Math.min(MAX_TIER, tier))];
    }

    public static EnumChatFormatting tierFormat(int tier) {
        switch (Math.max(0, Math.min(MAX_TIER, tier))) {
            case 1:
                return EnumChatFormatting.RED;
            case 2:
                return EnumChatFormatting.YELLOW;
            case 3:
                return EnumChatFormatting.BLUE;
            case 4:
                return EnumChatFormatting.GRAY;
            case 5:
                return EnumChatFormatting.LIGHT_PURPLE;
            default:
                return EnumChatFormatting.GOLD;
        }
    }

    public static void tooltip(ItemStack stack, GearEffect.Kind kind, List<String> lines) {
        int tier = tier(stack);
        TooltipLines.add(
            lines,
            tierFormat(tier) + StatCollector.translateToLocalFormatted("scc.gear.tip.tier", tierName(tier)));
        TooltipLines.add(
            lines,
            (energy(stack) > 0 ? EnumChatFormatting.AQUA : EnumChatFormatting.RED) + StatCollector
                .translateToLocalFormatted("scc.gear.tip.energy", fe(energy(stack)), fe(capacity(stack))));
        if (energy(stack) <= 0) {
            TooltipLines.add(lines, EnumChatFormatting.RED + StatCollector.translateToLocal("scc.gear.tip.empty"));
        }
        for (GearEffect effect : GearEffect.of(kind)) {
            boolean unlocked = tier >= effect.tier;
            boolean on = unlocked && (!effect.toggleable || active(stack, effect));
            StringBuilder line = new StringBuilder();
            line.append(unlocked ? (on ? "\u25c6 " : "\u25c7 ") : "\u00b7 ");
            line.append(effect.title());
            line.append(' ');
            if (!unlocked) {
                line.append(StatCollector.translateToLocalFormatted("scc.gear.tip.locked", tierName(effect.tier)));
            } else if (effect.toggleable) {
                line.append(StatCollector.translateToLocal(on ? "scc.gear.tip.on" : "scc.gear.tip.off"));
            }
            TooltipLines.add(
                lines,
                (unlocked ? (on ? EnumChatFormatting.GOLD : EnumChatFormatting.GRAY) : EnumChatFormatting.DARK_GRAY)
                    + line.toString());
            if (unlocked && SHIFT.getAsBoolean()) {
                TooltipLines.add(lines, "    " + EnumChatFormatting.DARK_GRAY + effect.description());
            }
        }
        if (kind.exo()) {
            TooltipLines.add(
                lines,
                (energy(stack) > 0 ? EnumChatFormatting.AQUA : EnumChatFormatting.DARK_GRAY)
                    + StatCollector.translateToLocalFormatted("scc.gear.tip.hull", HULL[tier], fe(FE_HULL[tier])));
        }
        if (kind == GearEffect.Kind.BLADE && resonance(stack) > 0) {
            TooltipLines.add(
                lines,
                EnumChatFormatting.LIGHT_PURPLE + StatCollector.translateToLocalFormatted(
                    "scc.gear.tip.resonance",
                    resonance(stack),
                    trim(resonance(stack) * RESONANCE_DAMAGE)));
        }
        if (GearModules.modular(stack)) {
            TooltipLines.add(
                lines,
                EnumChatFormatting.DARK_AQUA + StatCollector.translateToLocalFormatted(
                    "scc.module.tip.gear",
                    GearModules.usedSlots(stack),
                    GearModules.slots(stack),
                    GearModules.load(stack),
                    GearModules.budget(stack)));
            for (StellarModule module : GearModules.installed(stack)) {
                boolean on = GearModules.on(stack, module);
                int setting = GearModules.setting(stack, module);
                TooltipLines.add(
                    lines,
                    tierFormat(module.forgeTier) + (on ? "  \u25a3 " : "  \u25a2 ")
                        + module.title()
                        + " "
                        + StellarModule.roman(setting)
                        + EnumChatFormatting.DARK_GRAY
                        + " \u00b7 "
                        + (on ? EnumChatFormatting.GRAY : EnumChatFormatting.DARK_GRAY)
                        + ModuleInfo.effect(module, setting, stack));
            }
            int upkeep = ModuleInfo.upkeep(stack);
            if (upkeep > 0) {
                TooltipLines.add(
                    lines,
                    EnumChatFormatting.DARK_AQUA
                        + StatCollector.translateToLocalFormatted("scc.module.tip.upkeep", fe(upkeep)));
            }
        }
        if (kind == GearEffect.Kind.EXO_CHEST && tier >= GearEffect.PLASMA_SHIELD.tier) {
            TooltipLines.add(
                lines,
                EnumChatFormatting.AQUA
                    + StatCollector.translateToLocalFormatted("scc.gear.tip.shield", shield(stack), SHIELD_MAX));
        }
        if (kind == GearEffect.Kind.EXO_CHEST && hasWings(stack)) {
            TooltipLines.add(
                lines,
                EnumChatFormatting.LIGHT_PURPLE + StatCollector.translateToLocalFormatted(
                    "scc.gear.tip.wings",
                    StatCollector.translateToLocal(
                        wingsElytra(stack) ? "scc.gear.ui.wings.elytra" : "scc.gear.ui.wings.creative"),
                    StatCollector.translateToLocal("scc.gear.ui.wings.boost." + wingsBoost(stack))));
        } else if (kind == GearEffect.Kind.EXO_CHEST && tier >= 5) {
            TooltipLines
                .add(lines, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gear.tip.wings.how"));
        }
        if (kind.exo()) {
            TooltipLines.add(
                lines,
                (tier >= 5 ? EnumChatFormatting.LIGHT_PURPLE : EnumChatFormatting.DARK_GRAY)
                    + StatCollector.translateToLocal("scc.gear.tip.setbonus"));
        }
        if (kind == GearEffect.Kind.DRILL && tier >= GearEffect.HAMMER.tier) {
            TooltipLines.add(
                lines,
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                    "scc.gear.tip.area",
                    areaSize(stack) + "\u00d7" + areaSize(stack),
                    deep(stack) ? 3 : 1));
        }
        if (kind == GearEffect.Kind.DRILL && tier >= GearEffect.SILK_FORTUNE.tier) {
            String text;
            if (fortuneMode(stack)) {
                int level = Math.max(
                    Math.max(3, GearModules.level(stack, StellarModule.FORTUNE)),
                    enchantLevel(stack, Enchantment.fortune));
                text = StatCollector.translateToLocalFormatted(
                    "scc.gear.tip.fortune",
                    StatCollector.translateToLocal("enchantment.level." + level));
            } else {
                text = StatCollector.translateToLocal("scc.gear.tip.silk");
            }
            TooltipLines.add(lines, EnumChatFormatting.GRAY + text);
        }
        if (kind == GearEffect.Kind.DRILL && hasOmni(stack)) {
            TooltipLines
                .add(lines, EnumChatFormatting.LIGHT_PURPLE + StatCollector.translateToLocal("scc.gear.tip.omni"));
        } else if (kind == GearEffect.Kind.DRILL && SHIFT.getAsBoolean()) {
            TooltipLines
                .add(lines, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gear.tip.omni.how"));
        }
        GearLink.Link link = GearLink.link(stack);
        if (link != null) {
            TooltipLines.add(
                lines,
                EnumChatFormatting.DARK_AQUA
                    + StatCollector.translateToLocalFormatted("scc.gear.tip.linked", link.x, link.y, link.z));
        }
        String design = GearDesign.design(stack);
        if (design != null) {
            TooltipLines.add(
                lines,
                EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                    "scc.gear.tip.design",
                    StatCollector.translateToLocal("scc.design." + design)));
        }
        if (!SHIFT.getAsBoolean()) {
            TooltipLines
                .add(lines, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal("scc.gear.tip.shift"));
        }
        String useKey;
        switch (kind) {
            case DRILL:
                useKey = "scc.gear.tip.use.drill";
                break;
            case BLADE:
                useKey = "scc.gear.tip.use.blade";
                break;
            case BOW:
                useKey = "scc.gear.tip.use.bow";
                break;
            case SHIELD:
                useKey = "scc.gear.tip.use.shield";
                break;
            default:
                useKey = "scc.gear.tip.use.exo";
                break;
        }
        TooltipLines.add(lines, EnumChatFormatting.DARK_GRAY + StatCollector.translateToLocal(useKey));
    }

    /** Adds one empty and one full stack for each tier 0..5. */
    public static void addTieredCreativeStacks(Item item, List<ItemStack> list) {
        for (int tier = 0; tier <= MAX_TIER; tier++) {
            ItemStack empty = new ItemStack(item, 1, tier);
            setTier(empty, tier);
            setEnergy(empty, 0);
            list.add(empty);
            ItemStack full = new ItemStack(item, 1, tier);
            setTier(full, tier);
            setEnergy(full, CAPACITY[tier]);
            list.add(full);
        }
    }
}
