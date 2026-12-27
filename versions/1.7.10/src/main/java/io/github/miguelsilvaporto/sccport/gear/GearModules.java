package io.github.miguelsilvaporto.sccport.gear;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/**
 * Stellar Modules on gear NBT, adapted from Super Cool Calculator 1.7.3
 * (MIT, XxRonaldxX), GearModules.java. No window is built in this port; the
 * module item installs by sneak + right-click and removes by right-click.
 */
public final class GearModules {

    private GearModules() {}

    public static final int[] BUDGET = { 4, 8, 12, 16, 20, 26 };
    public static final int FE_CLARITY = 100;
    public static final int FE_DETOX = 150;
    public static final int FE_BREATH = 40;
    public static final int FE_STAR_SIGHT = 20;
    public static final int FE_VITALITY = 20;
    public static final int FE_REGEN = 60;
    public static final int FE_SPEED = 10;
    public static final int FE_JUMP = 20;
    public static final int FE_STEP = 5;
    public static final int FE_WATER_WALK = 2;
    public static final int FE_SHARP = 25;
    public static final int FE_ARMOR_BREAK = 50;
    public static final int FE_CRIT = 50;
    public static final int FE_EFFICIENCY = 10;
    public static final int FE_LIGHT = 200;
    public static final int FE_POWER = 20;
    public static final float VITALITY_HP = 4.0F;
    public static final double SPEED_BONUS = 0.15D;
    public static final double JUMP_BONUS = 0.1D;
    public static final double STEP_BONUS = 0.5D;
    public static final float SHARP_DAMAGE = 2.5F;
    public static final float ARMOR_BREAK = 0.25F;
    public static final float CRIT_CHANCE = 0.15F;
    public static final float POWER_BONUS = 0.2F;
    public static final int QUICK_DRAW_TICKS = 3;
    public static final int[] STAR_SIGHT_RANGE = { 0, 8, 16, 24 };

    public static final Map<StellarModule, Item> ITEMS = new EnumMap<StellarModule, Item>(StellarModule.class);

    public static Item item(StellarModule module) {
        return ITEMS.get(module);
    }

    public static StellarModule moduleOf(ItemStack stack) {
        if (stack != null && stack.getItem() instanceof StellarModuleItem) {
            return ((StellarModuleItem) stack.getItem()).module();
        }
        return null;
    }

    public static List<Entry> entries(ItemStack stack) {
        if (stack == null) {
            return Collections.emptyList();
        }
        NBTTagCompound tag = StellarGear.tag(stack, false);
        if (tag == null || !tag.hasKey(StellarGear.TAG_MODULES, 9)) {
            return Collections.emptyList();
        }
        NBTTagList list = tag.getTagList(StellarGear.TAG_MODULES, 10);
        List<Entry> result = new ArrayList<Entry>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            result.add(
                new Entry(
                    entry.getString("id"),
                    entry.getInteger("count"),
                    entry.hasKey("level", 3) ? entry.getInteger("level") : 1,
                    !entry.hasKey("on", 1) || entry.getBoolean("on")));
        }
        return result;
    }

    public static Entry entry(ItemStack stack, StellarModule module) {
        if (module == null) {
            return null;
        }
        for (Entry entry : entries(stack)) {
            if (entry.id.equals(module.id)) {
                return entry;
            }
        }
        return null;
    }

    public static List<StellarModule> installed(ItemStack stack) {
        List<StellarModule> result = new ArrayList<StellarModule>();
        for (Entry entry : entries(stack)) {
            StellarModule module = entry.module();
            if (module != null && entry.count > 0 && fits(stack, module)) {
                result.add(module);
            }
        }
        return result;
    }

    public static int count(ItemStack stack, StellarModule module) {
        Entry entry = entry(stack, module);
        return entry == null ? 0 : entry.count;
    }

    public static boolean fits(ItemStack stack, StellarModule module) {
        return StellarGear.isGear(stack) && module != null && module.fits(((StellarGearItem) stack.getItem()).kind());
    }

    public static boolean modular(ItemStack stack) {
        if (!StellarGear.isGear(stack)) {
            return false;
        }
        return ((StellarGearItem) stack.getItem()).kind() != GearEffect.Kind.SHIELD;
    }

    public static int slots(ItemStack stack) {
        return StellarGear.tier(stack) + 1;
    }

    public static int usedSlots(ItemStack stack) {
        return installed(stack).size();
    }

    public static int budget(ItemStack stack) {
        return BUDGET[StellarGear.tier(stack)];
    }

    private static int chosen(ItemStack stack, Entry entry) {
        StellarModule module = entry.module();
        if (module == null) {
            return 0;
        }
        return Math.max(0, Math.min(Math.min(entry.level, entry.count), module.cap(StellarGear.tier(stack))));
    }

    public static int load(ItemStack stack) {
        int total = 0;
        for (Entry entry : entries(stack)) {
            StellarModule module = entry.module();
            if (module != null && entry.on && fits(stack, module)) {
                total += chosen(stack, entry) * module.load;
            }
        }
        return total;
    }

    public static int setting(ItemStack stack, StellarModule module) {
        Entry entry = entry(stack, module);
        return entry == null ? 0 : chosen(stack, entry);
    }

    public static boolean on(ItemStack stack, StellarModule module) {
        Entry entry = entry(stack, module);
        return entry != null && entry.on;
    }

    public static int level(ItemStack stack, StellarModule module) {
        return level(stack, module, false);
    }

    public static int level(ItemStack stack, StellarModule module, boolean creative) {
        if (fits(stack, module) && (creative || StellarGear.energy(stack) > 0)) {
            Entry entry = entry(stack, module);
            return entry != null && entry.on ? chosen(stack, entry) : 0;
        }
        return 0;
    }

    public static int level(ItemStack stack, StellarModule module, EntityPlayer player) {
        return player != null && player.capabilities.isCreativeMode ? level(stack, module, true)
            : level(stack, module, false);
    }

    public static String installProblem(ItemStack stack, StellarModule module) {
        if (module == null || !fits(stack, module)) {
            return "scc.module.why.fits";
        }
        int have = count(stack, module);
        if (have <= 0 && usedSlots(stack) >= slots(stack)) {
            return "scc.module.why.slots";
        }
        if (have >= module.max()) {
            return "scc.module.why.max";
        }
        if (have >= module.cap(StellarGear.tier(stack))) {
            return "scc.module.why.tier";
        }
        return null;
    }

    public static boolean canInstall(ItemStack stack, StellarModule module) {
        return installProblem(stack, module) == null;
    }

    private static void write(ItemStack stack, List<Entry> list) {
        NBTTagCompound tag = StellarGear.tag(stack, true);
        if (list.isEmpty()) {
            tag.removeTag(StellarGear.TAG_MODULES);
            return;
        }
        NBTTagList nbt = new NBTTagList();
        for (Entry entry : list) {
            NBTTagCompound compound = new NBTTagCompound();
            compound.setString("id", entry.id);
            compound.setInteger("count", entry.count);
            compound.setInteger("level", entry.level);
            compound.setBoolean("on", entry.on);
            nbt.appendTag(compound);
        }
        tag.setTag(StellarGear.TAG_MODULES, nbt);
    }

    private static int indexOf(List<Entry> list, StellarModule module) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(module.id)) {
                return i;
            }
        }
        return -1;
    }

    public static boolean install(ItemStack stack, StellarModule module) {
        if (!canInstall(stack, module)) {
            return false;
        }
        List<Entry> list = new ArrayList<Entry>(entries(stack));
        int index = indexOf(list, module);
        int free = budget(stack) - load(stack);
        if (index < 0) {
            list.add(new Entry(module.id, 1, 1, free >= module.load));
        } else {
            Entry old = list.get(index);
            boolean canTurnOn = old.on && old.level >= old.count && free >= module.load;
            list.set(
                index,
                new Entry(
                    module.id,
                    old.count + 1,
                    canTurnOn ? old.count + 1 : Math.min(old.level, old.count),
                    old.on));
        }
        write(stack, list);
        return true;
    }

    public static boolean remove(ItemStack stack, StellarModule module) {
        List<Entry> list = new ArrayList<Entry>(entries(stack));
        int index = indexOf(list, module);
        if (index < 0) {
            return false;
        }
        Entry old = list.get(index);
        if (old.count <= 1) {
            list.remove(index);
        } else {
            list.set(index, new Entry(module.id, old.count - 1, Math.min(old.level, old.count - 1), old.on));
        }
        write(stack, list);
        return true;
    }

    public static boolean toggle(ItemStack stack, StellarModule module) {
        List<Entry> list = new ArrayList<Entry>(entries(stack));
        int index = indexOf(list, module);
        if (index < 0) {
            return false;
        }
        Entry old = list.get(index);
        if (!old.on) {
            int level = Math.max(1, chosen(stack, old));
            if (load(stack) + level * module.load > budget(stack)) {
                int fit = (budget(stack) - load(stack)) / module.load;
                if (fit < 1) {
                    return false;
                }
                level = fit;
            }
            list.set(index, new Entry(module.id, old.count, level, true));
        } else {
            list.set(index, new Entry(module.id, old.count, old.level, false));
        }
        write(stack, list);
        return true;
    }

    public static boolean setLevel(ItemStack stack, StellarModule module, int level) {
        List<Entry> list = new ArrayList<Entry>(entries(stack));
        int index = indexOf(list, module);
        if (index < 0) {
            return false;
        }
        Entry old = list.get(index);
        int cap = Math.min(old.count, module.cap(StellarGear.tier(stack)));
        int next = Math.max(1, Math.min(cap, level));
        if (next == chosen(stack, old)) {
            return false;
        }
        if (old.on) {
            int rest = load(stack) - chosen(stack, old) * module.load;
            if (rest + next * module.load > budget(stack)) {
                return false;
            }
        }
        list.set(index, new Entry(module.id, old.count, next, old.on));
        write(stack, list);
        return true;
    }

    public static int reachable(ItemStack stack, StellarModule module) {
        Entry entry = entry(stack, module);
        if (entry == null) {
            return 0;
        }
        int cap = Math.min(entry.count, module.cap(StellarGear.tier(stack)));
        if (!entry.on) {
            return cap;
        }
        int rest = load(stack) - chosen(stack, entry) * module.load;
        return Math.max(0, Math.min(cap, (budget(stack) - rest) / module.load));
    }

    public static boolean apply(ItemStack stack, int action, StellarModule module, int value) {
        if (!modular(stack) || module == null) {
            return false;
        }
        if (action == 3) {
            return toggle(stack, module);
        }
        if (action == 4) {
            return setLevel(stack, module, value);
        }
        return false;
    }

    public static int looting(ItemStack stack, int vanillaLevel, boolean bonus) {
        return Math.max(vanillaLevel, level(stack, StellarModule.LOOTING)) + (bonus ? 1 : 0);
    }

    /** Effective Fortune module level, respecting a virtual Silk Touch switch. */
    public static int moduleFortune(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof StellarDrillItem)) {
            return 0;
        }
        if (StellarGear.active(stack, GearEffect.SILK_FORTUNE) && StellarGear.energy(stack) > 0
            && !StellarGear.fortuneMode(stack)) {
            return 0;
        }
        return level(stack, StellarModule.FORTUNE);
    }

    public static final class Entry {

        public final String id;
        public final int count;
        public final int level;
        public final boolean on;

        public Entry(String id, int count, int level, boolean on) {
            this.id = id;
            this.count = count;
            this.level = level;
            this.on = on;
        }

        public StellarModule module() {
            return StellarModule.byId(id);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof Entry)) {
                return false;
            }
            Entry other = (Entry) obj;
            return count == other.count && level == other.level && on == other.on && id.equals(other.id);
        }

        @Override
        public int hashCode() {
            int result = id.hashCode();
            result = 31 * result + count;
            result = 31 * result + level;
            result = 31 * result + (on ? 1 : 0);
            return result;
        }
    }
}
