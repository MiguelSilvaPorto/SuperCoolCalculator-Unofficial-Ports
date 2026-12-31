package io.github.miguelsilvaporto.sccport.craft;

import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Names the material carried by a concrete tool stack. */
public final class ToolMaterials {

    private ToolMaterials() {}

    /** Material named by the tool's NBT, or null when the tool does not name one. */
    public static String materialName(ItemKey tool) {
        if (tool == null) {
            return null;
        }
        try {
            return ToolLogic.materialName(tool.toStack(1));
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
