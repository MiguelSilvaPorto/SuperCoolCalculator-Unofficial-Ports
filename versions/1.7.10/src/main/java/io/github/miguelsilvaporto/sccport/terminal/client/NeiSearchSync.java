package io.github.miguelsilvaporto.sccport.terminal.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Optional Not Enough Items adapter. Only {@link NeiSearch} refers to this class, by name,
 * after checking that NEI is installed.
 */
@SideOnly(Side.CLIENT)
public final class NeiSearchSync {

    private NeiSearchSync() {}

    public static String text() throws Exception {
        Object widget = Class.forName("codechicken.nei.LayoutManager")
            .getField("searchField")
            .get(null);
        return widget == null ? null
            : (String) widget.getClass()
                .getMethod("text")
                .invoke(widget);
    }

    public static void apply(String query) throws Exception {
        try {
            Class<?> layout = Class.forName("codechicken.nei.LayoutManager");
            Field searchField = layout.getField("searchField");
            Object widget = searchField.get(null);
            if (widget != null) {
                Method setText = widget.getClass()
                    .getMethod("setText", String.class);
                setText.invoke(widget, query);
                return;
            }
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Fall back to the config entry used by NEI's item list.
        }
        Class<?> config = Class.forName("codechicken.nei.NEIClientConfig");
        config.getMethod("setSearchExpression", String.class)
            .invoke(null, query);
        Class<?> itemList = Class.forName("codechicken.nei.ItemList");
        itemList.getMethod("updateFilter")
            .invoke(null);
    }
}
