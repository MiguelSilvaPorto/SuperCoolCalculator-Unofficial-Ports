package io.github.miguelsilvaporto.sccport.tag.client;

import java.util.HashMap;
import java.util.Map;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.tag.NetworkTags;

/** Client-side cache of network tags by anchor position. */
@SideOnly(Side.CLIENT)
public final class TagClientState {

    private static final Map<String, NetworkTags> BY_POS = new HashMap<String, NetworkTags>();

    private TagClientState() {}

    public static void put(int x, int y, int z, NetworkTags tags) {
        BY_POS.put(key(x, y, z), tags == null ? new NetworkTags() : tags);
    }

    public static NetworkTags get(int x, int y, int z) {
        NetworkTags tags = BY_POS.get(key(x, y, z));
        return tags == null ? new NetworkTags() : tags;
    }

    private static String key(int x, int y, int z) {
        return x + ":" + y + ":" + z;
    }
}
