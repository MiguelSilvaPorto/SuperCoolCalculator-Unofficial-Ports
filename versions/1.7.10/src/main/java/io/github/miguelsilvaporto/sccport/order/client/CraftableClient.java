package io.github.miguelsilvaporto.sccport.order.client;

import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.order.CraftableAssembler;
import io.github.miguelsilvaporto.sccport.order.CraftableCodec;
import io.github.miguelsilvaporto.sccport.order.CraftableIndex;
import io.github.miguelsilvaporto.sccport.order.OrderCraftableMessage;
import io.github.miguelsilvaporto.sccport.order.OrderWire;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Client side holder of the craftable item set sent once per server start and player. */
@SideOnly(Side.CLIENT)
public final class CraftableClient {

    private static final CraftableAssembler ASSEMBLER = new CraftableAssembler();
    private static CraftableIndex index = CraftableIndex.empty();
    private static List<ItemKey> keys = Collections.emptyList();
    private static int version;
    private static int revision;
    private static boolean received;

    private CraftableClient() {}

    /** Accepts one chunk; installs the decoded set when its last chunk arrived. */
    public static synchronized void accept(OrderCraftableMessage message) {
        if (message == null || !message.isValid()) {
            return;
        }
        int messageVersion = message.getVersion();
        byte[] joined = ASSEMBLER
            .accept(messageVersion, message.getChunkIndex(), message.getChunkCount(), message.getData());
        if (joined == null) {
            return;
        }
        if (received && messageVersion == version) {
            return;
        }
        try {
            CraftableIndex decoded = CraftableCodec.decode(joined, OrderWire.REGISTRY);
            index = decoded;
            keys = Collections.unmodifiableList(decoded.keys(OrderWire.REGISTRY));
            version = messageVersion;
            revision++;
            received = true;
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Ignoring invalid craftable item set", e);
        }
    }

    public static synchronized boolean isReceived() {
        return received;
    }

    public static synchronized int revision() {
        return revision;
    }

    public static synchronized int size() {
        return index.size();
    }

    public static synchronized boolean isCraftable(ItemKey key) {
        return index.isCraftable(key, OrderWire.REGISTRY);
    }

    public static boolean isCraftable(ItemStack stack) {
        return stack != null && isCraftable(ItemKey.of(stack));
    }

    /** All craftable keys for the terminal list, cached until a new set arrives. */
    public static synchronized List<ItemKey> keys() {
        return keys;
    }

    public static synchronized void clear() {
        ASSEMBLER.reset();
        index = CraftableIndex.empty();
        keys = Collections.emptyList();
        version = 0;
        revision++;
        received = false;
    }
}
