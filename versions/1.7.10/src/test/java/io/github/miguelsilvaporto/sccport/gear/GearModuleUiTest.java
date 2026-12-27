package io.github.miguelsilvaporto.sccport.gear;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Module item/gear tooltips show every original value and gate the hints on Shift. */
class GearModuleUiTest {

    @BeforeAll
    static void lang() {
        GearLang.register();
    }

    private static String join(List<String> lines) {
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            text.append(line)
                .append('\n');
        }
        return text.toString();
    }

    private static ItemStack drill(int tier) {
        ItemStack stack = new ItemStack(new StellarDrillItem(), 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[tier]);
        return stack;
    }

    private static ItemStack blade(int tier) {
        ItemStack stack = new ItemStack(new StellarBladeItem(), 1, tier);
        StellarGear.setTier(stack, tier);
        StellarGear.setEnergy(stack, StellarGear.CAPACITY[tier]);
        return stack;
    }

    @Test
    void moduleItemTooltipShowsDescriptionFitsMaxLoadLevelsAndShiftHints() {
        BooleanSupplier old = StellarGear.SHIFT;
        try {
            StellarGear.SHIFT = new BooleanSupplier() {

                @Override
                public boolean getAsBoolean() {
                    return false;
                }
            };
            for (StellarModule module : StellarModule.values()) {
                StellarModuleItem item = new StellarModuleItem(module);
                ItemStack stack = new ItemStack(item, 1, 0);
                List<String> lines = new ArrayList<String>();
                item.addInformation(stack, null, lines, false);
                String text = join(lines);
                assertTrue(text.contains("scc.module.tip.fits"), module.id + " fits line");
                assertTrue(text.contains("scc.module.tip.max"), module.id + " max line");
                assertTrue(text.contains("scc.module.tip.load"), module.id + " load line");
                for (int level = 1; level <= module.max(); level++) {
                    assertTrue(text.contains(ModuleInfo.effect(module, level, null)), module.id + " effect " + level);
                    assertTrue(text.contains(ModuleInfo.costText(module, level)), module.id + " cost " + level);
                }
                assertTrue(text.contains("scc.gear.tip.shift"), module.id + " shift hint");
                assertFalse(text.contains("scc.module.tip.how"), module.id + " how hidden without Shift");
            }

            StellarGear.SHIFT = new BooleanSupplier() {

                @Override
                public boolean getAsBoolean() {
                    return true;
                }
            };
            StellarModuleItem item = new StellarModuleItem(StellarModule.CRITICAL);
            List<String> lines = new ArrayList<String>();
            item.addInformation(new ItemStack(item), null, lines, false);
            String text = join(lines);
            assertTrue(text.contains("scc.module.tip.stack"));
            assertTrue(text.contains("scc.module.tip.how"));
            assertFalse(text.contains("scc.gear.tip.shift"));
        } finally {
            StellarGear.SHIFT = old;
        }
    }

    @Test
    void gearTooltipListsInstalledModulesSlotsLoadAndUpkeep() {
        ItemStack tool = drill(5);
        assertTrue(GearModules.install(tool, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(tool, StellarModule.EFFICIENCY));
        assertTrue(GearModules.install(tool, StellarModule.LIGHT));
        List<String> lines = new ArrayList<String>();
        StellarGear.tooltip(tool, GearEffect.Kind.DRILL, lines);
        String text = join(lines);
        assertTrue(text.contains("scc.module.tip.gear"), text);
        assertTrue(text.contains(StellarModule.EFFICIENCY.title()), text);
        assertTrue(text.contains(ModuleInfo.effect(StellarModule.EFFICIENCY, 2, tool)), text);
        assertTrue(text.contains(StellarModule.LIGHT.title()), text);

        ItemStack chest = new ItemStack(new StellarExoItem(GearEffect.Kind.EXO_CHEST), 1, 5);
        StellarGear.setTier(chest, 5);
        StellarGear.setEnergy(chest, StellarGear.CAPACITY[5]);
        assertTrue(GearModules.install(chest, StellarModule.VITALITY));
        lines.clear();
        StellarGear.tooltip(chest, GearEffect.Kind.EXO_CHEST, lines);
        assertTrue(join(lines).contains("scc.module.tip.upkeep"), join(lines));

        assertTrue(GearModules.toggle(tool, StellarModule.LIGHT));
        lines.clear();
        StellarGear.tooltip(tool, GearEffect.Kind.DRILL, lines);
        String offText = join(lines);
        assertTrue(offText.contains("\u25a2 " + StellarModule.LIGHT.title()), offText);
        assertTrue(offText.contains("\u25a3 " + StellarModule.EFFICIENCY.title()), offText);

        ItemStack bladeTool = blade(5);
        assertTrue(GearModules.install(bladeTool, StellarModule.SHARPNESS));
        assertTrue(GearModules.install(bladeTool, StellarModule.LOOTING));
        lines.clear();
        StellarGear.tooltip(bladeTool, GearEffect.Kind.BLADE, lines);
        String bladeText = join(lines);
        assertTrue(bladeText.contains(StellarModule.SHARPNESS.title()), bladeText);
        assertTrue(bladeText.contains(StellarModule.LOOTING.title()), bladeText);
    }

}
