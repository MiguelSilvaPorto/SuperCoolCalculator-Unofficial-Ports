package io.github.miguelsilvaporto.sccport.distributor;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;

import cpw.mods.fml.common.registry.GameRegistry;

/** Module items of the Stellar Distributor. */
public final class DistributorItems {

    public static final DistributorModuleItem FE_MODULE = new DistributorModuleItem(DistributorModuleItem.Kind.FE);
    public static final DistributorModuleItem SOURCE_MODULE = new DistributorModuleItem(
        DistributorModuleItem.Kind.SOURCE);
    public static final DistributorModuleItem CHARGING_MODULE = new DistributorModuleItem(
        DistributorModuleItem.Kind.CHARGING);

    private static final Map<String, DistributorModuleItem> BY_NAME;
    private static final List<Item> ALL;

    static {
        Map<String, DistributorModuleItem> map = new LinkedHashMap<String, DistributorModuleItem>();
        map.put("fe_module", FE_MODULE);
        map.put("source_module", SOURCE_MODULE);
        map.put("charging_module", CHARGING_MODULE);
        BY_NAME = Collections.unmodifiableMap(map);
        ALL = Collections.unmodifiableList(Arrays.<Item>asList(FE_MODULE, SOURCE_MODULE, CHARGING_MODULE));
    }

    private DistributorItems() {}

    public static List<Item> all() {
        return ALL;
    }

    public static Map<String, DistributorModuleItem> byName() {
        return BY_NAME;
    }

    public static void register(CreativeTabs tab) {
        for (Map.Entry<String, DistributorModuleItem> entry : BY_NAME.entrySet()) {
            GameRegistry.registerItem(entry.getValue(), entry.getKey());
            // The Source Module has no use and no recipe: Ars Nouveau does not exist in 1.7.10.
            if (entry.getValue() != SOURCE_MODULE) {
                entry.getValue()
                    .setCreativeTab(tab);
            }
        }
    }
}
