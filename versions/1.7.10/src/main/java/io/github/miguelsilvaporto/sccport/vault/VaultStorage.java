package io.github.miguelsilvaporto.sccport.vault;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import cpw.mods.fml.common.registry.GameRegistry;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.controller.BatteryPool;
import io.github.miguelsilvaporto.sccport.controller.ControllerHooks;
import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.storage.WorldStorageWorld;
import io.github.miguelsilvaporto.sccport.tier.StorageTier;
import io.github.miguelsilvaporto.sccport.window.WindowNumbers;

/**
 * Registration and shared helpers for the six-tier Item, Fluid and Energy Storage blocks.
 * Names, capacities and recipes follow Super Cool Calculator 1.7.3 (MIT, XxRonaldxX).
 */
public final class VaultStorage {

    /** Asset domain used by the vault blocks, window and language files. */
    public static final String ASSET_DOMAIN = "scc_vault";
    /** Compressed NBT must stay below the signed-short limit of 1.7.10 packets (32767). */
    public static final int MAX_DROP_COMPRESSED_BYTES = 28000;

    private static final BlockVaultStorage[][] BLOCKS = new BlockVaultStorage[VaultKind.values().length][StorageTier
        .values().length];
    private static final List<BlockVaultStorage> ALL;

    static {
        List<BlockVaultStorage> all = new ArrayList<BlockVaultStorage>();
        for (VaultKind kind : VaultKind.values()) {
            for (StorageTier tier : StorageTier.values()) {
                BlockVaultStorage block = new BlockVaultStorage(tier, kind);
                BLOCKS[kind.ordinal()][tier.ordinal()] = block;
                all.add(block);
            }
        }
        ALL = Collections.unmodifiableList(all);
    }

    private static volatile boolean registered;

    private VaultStorage() {}

    public static BlockVaultStorage block(VaultKind kind, StorageTier tier) {
        if (kind == null || tier == null) {
            return null;
        }
        return BLOCKS[kind.ordinal()][tier.ordinal()];
    }

    public static List<BlockVaultStorage> blocks() {
        return ALL;
    }

    /** The item of the Basic block of a kind, used by the recipe table. */
    public static Item baseItem(VaultKind kind) {
        return Item.getItemFromBlock(block(kind, StorageTier.BASIC));
    }

    /** Registers all blocks, items, tile entities and the controller battery provider once. */
    public static synchronized void register(CreativeTabs tab) {
        if (registered) {
            return;
        }
        registered = true;
        for (BlockVaultStorage block : ALL) {
            if (tab != null) {
                block.setCreativeTab(tab);
            }
            String name = block.storageTier()
                .blockName(
                    block.vaultKind()
                        .family());
            GameRegistry.registerBlock(block, ItemVaultStorage.class, name);
        }
        GameRegistry.registerTileEntity(TileEntityItemVault.class, SccPort.MODID + ":vault_item_storage");
        GameRegistry.registerTileEntity(TileEntityFluidVault.class, SccPort.MODID + ":vault_fluid_storage");
        GameRegistry.registerTileEntity(RfEnergyBridge.tileClass(), SccPort.MODID + ":vault_energy_storage");
        ControllerHooks.setBatteryProvider(new Batteries());
    }

    /** On every server tick; looks only whether something waits to be written. */
    public static void tickServer() {
        VaultContentWriter.tick();
        VaultContentCleaner.tick();
    }

    /** Looks once for files of vaults that are long gone. */
    public static void serverStarted(World world) {
        VaultContentCleaner.start(VaultContentFiles.directory(world));
    }

    /** The line for operators in {@code /scc status}. */
    public static IChatComponent status(World world) {
        File directory = VaultContentFiles.directory(world);
        long[] files = VaultContentCleaner.count(directory);
        IChatComponent status = new ChatComponentTranslation(
            "scc.vault.status",
            io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(
                Long.valueOf(files[0]),
                Long.valueOf(files[1]),
                Integer.valueOf(VaultContentWriter.size()),
                Long.valueOf(VaultContentWriter.failures()),
                Long.valueOf(files[2]),
                Long.valueOf(files[3])));
        List<VaultContentCleaner.Kept> kept = VaultContentCleaner.kept(directory);
        if (!kept.isEmpty()) {
            status.appendSibling(new ChatComponentText("\n"));
            status.appendSibling(
                new ChatComponentTranslation(
                    "scc.vault.kept.header",
                    io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(kept.size())));
            for (VaultContentCleaner.Kept file : kept) {
                status.appendSibling(new ChatComponentText("\n"));
                status.appendSibling(
                    new ChatComponentTranslation(
                        "scc.vault.kept.file",
                        file.name,
                        io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(file.ageDays),
                        io.github.miguelsilvaporto.sccport.lang.ChatNumbers.number(file.sizeKb)));
            }
        }
        return status;
    }

    /** The worlds are saved: writes what is left and forgets everything about their folder. */
    public static void serverStopped() {
        VaultContentCleaner.stop();
        VaultContentWriter.finish();
        VaultContentClaims.clear();
    }

    public static TileEntityEnergyVault newEnergyTile(StorageTier tier) {
        return RfEnergyBridge.newTile(tier);
    }

    // ---------------------------------------------------------------------------------------
    // Drop / item helpers
    // ---------------------------------------------------------------------------------------

    /**
     * Drops the block item carrying the contents (like the original's dropped shulker-like
     * storage item). If the compressed NBT would exceed a 1.7.10 packet's short length, the
     * contents are split over several block items so nothing is lost and no packet overflows.
     */
    public static List<ItemStack> dropStacks(BlockVaultStorage block, TileEntityVaultStorage tile) {
        List<ItemStack> result = new ArrayList<ItemStack>();
        if (block == null || tile == null || tile.emptyStore()) {
            if (block != null) {
                result.add(new ItemStack(block, 1, 0));
            }
            return result;
        }
        long before = tile.storedAmount();
        List<NBTTagCompound> parts = new ArrayList<NBTTagCompound>();
        NBTTagCompound reference = tile.referenceForDrop();
        if (reference != null) {
            result.add(withStoreReference(block, reference));
            checkDropAmount(tile, block, before, result);
            return result;
        }
        // Small contents, or no file can be written: the items carry everything themselves.
        parts.addAll(tile.splitStore(MAX_DROP_COMPRESSED_BYTES));
        if (parts.isEmpty()) {
            result.add(new ItemStack(block, 1, 0));
            checkDropAmount(tile, block, before, result);
            return result;
        }
        for (NBTTagCompound store : parts) {
            result.add(withStore(block, store));
        }
        checkDropAmount(tile, block, before, result);
        return result;
    }

    /** A vault that moved into its dropped item must keep every stored unit; a difference is a fault. */
    private static void checkDropAmount(TileEntityVaultStorage tile, BlockVaultStorage block, long before,
        List<ItemStack> result) {
        long after = 0L;
        for (ItemStack stack : result) {
            long amount = storedInItem(stack);
            if (amount > 0L) {
                after = amount > Long.MAX_VALUE - after ? Long.MAX_VALUE : after + amount;
            }
        }
        if (before != after) {
            SccLog.fault(
                Part.VAULT,
                "VaultStorage.dropStacks",
                "Vault moved to an item changed count: before=" + before
                    + " after="
                    + after
                    + " items="
                    + result.size(),
                null,
                SccLog.Context.at(tile.getWorldObj(), tile.xCoord, tile.yCoord, tile.zCoord)
                    .block(String.valueOf(block)));
        }
    }

    /** Applies the {@code BlockEntityTag.store} of a dropped item to a freshly placed vault tile. */
    public static boolean applyItemStore(ItemStack stack, TileEntityVaultStorage tile) {
        if (stack == null || tile == null || stack.stackTagCompound == null) {
            return false;
        }
        NBTTagCompound root = stack.stackTagCompound;
        if (!root.hasKey("BlockEntityTag")) {
            return false;
        }
        NBTTagCompound blockTag = root.getCompoundTag("BlockEntityTag");
        if (blockTag.hasKey("storeId", 8) || blockTag.hasKey("storeDamaged", 1)) {
            boolean applied = tile.applyStoreReference(blockTag);
            if (applied) {
                tile.afterStoreLoaded();
            }
            return applied;
        }
        if (!blockTag.hasKey("store")) {
            return false;
        }
        tile.loadStoreFrom(blockTag.getCompoundTag("store"));
        tile.afterStoreLoaded();
        return true;
    }

    public static ItemStack withStore(Block block, NBTTagCompound store) {
        ItemStack stack = new ItemStack(block, 1, 0);
        if (store != null) {
            NBTTagCompound blockEntityTag = new NBTTagCompound();
            blockEntityTag.setTag("store", store.copy());
            NBTTagCompound root = new NBTTagCompound();
            root.setTag("BlockEntityTag", blockEntityTag);
            stack.stackTagCompound = root;
        }
        return stack;
    }

    /** Dropped item for an external store: it follows the file id instead of copying the huge NBT. */
    static ItemStack withStoreReference(Block block, NBTTagCompound blockEntityTag) {
        ItemStack stack = new ItemStack(block, 1, 0);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("BlockEntityTag", blockEntityTag);
        stack.stackTagCompound = root;
        return stack;
    }

    /** Total contents shown on an item tooltip, or 0 when the item has no saved store. */
    public static long storedInItem(ItemStack stack) {
        if (stack == null || stack.stackTagCompound == null) {
            return 0L;
        }
        NBTTagCompound root = stack.stackTagCompound;
        if (!root.hasKey("BlockEntityTag")) {
            return 0L;
        }
        NBTTagCompound blockTag = root.getCompoundTag("BlockEntityTag");
        if (blockTag.hasKey("storeId", 8)) {
            return Math.max(0L, blockTag.getLong("storeUsed"));
        }
        if (!blockTag.hasKey("store")) {
            return 0L;
        }
        NBTTagCompound store = blockTag.getCompoundTag("store");
        if (store.hasKey("entries")) {
            return VaultItemStore.storedInTag(store);
        }
        if (store.hasKey("tanks")) {
            long total = 0L;
            net.minecraft.nbt.NBTTagList list = store.getTagList("tanks", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound row = list.getCompoundTagAt(i);
                long amount = row.getInteger("Amount");
                if (amount > 0L) {
                    total = amount > Long.MAX_VALUE - total ? Long.MAX_VALUE : total + amount;
                }
            }
            return total;
        }
        if (store.hasKey("fe")) {
            return Math.max(0L, store.getLong("fe"));
        }
        return 0L;
    }

    public static String unitText(VaultKind kind, long amount) {
        String formatted = String.format(Locale.ROOT, "%,d", Long.valueOf(Math.max(0L, amount)));
        return formattedUnitText(kind, formatted);
    }

    /** Same texts with the thousands separator of the language chosen in the game. */
    public static String unitText(VaultKind kind, long amount, String languageCode) {
        String formatted = WindowNumbers.grouped(Math.max(0L, amount), languageCode);
        return formattedUnitText(kind, formatted);
    }

    private static String formattedUnitText(VaultKind kind, String formatted) {
        switch (kind) {
            case ITEM:
                return net.minecraft.util.StatCollector
                    .translateToLocalFormatted("scc.gui.connector.fill.items", formatted);
            case FLUID:
                return net.minecraft.util.StatCollector
                    .translateToLocalFormatted("scc.gui.connector.fill.mb", formatted);
            default:
                return net.minecraft.util.StatCollector
                    .translateToLocalFormatted("scc.gui.connector.fill.fe", formatted);
        }
    }

    // ---------------------------------------------------------------------------------------
    // Controller battery provider: network energy storages are batteries, never machines
    // ---------------------------------------------------------------------------------------

    public static final class Batteries implements ControllerHooks.BatteryProvider {

        private static final Map<NetworkView, Map<Scope, List<BatteryPool.Entry>>> CACHE = Collections
            .synchronizedMap(new WeakHashMap<NetworkView, Map<Scope, List<BatteryPool.Entry>>>());

        private static final class Scope {

            private final Object worldKey;
            private final int dimension;

            Scope(Object worldKey, int dimension) {
                this.worldKey = worldKey;
                this.dimension = dimension;
            }

            @Override
            public boolean equals(Object obj) {
                if (!(obj instanceof Scope)) {
                    return false;
                }
                Scope other = (Scope) obj;
                return dimension == other.dimension && Objects.equals(worldKey, other.worldKey);
            }

            @Override
            public int hashCode() {
                return System.identityHashCode(worldKey) * 31 + dimension;
            }
        }

        @Override
        public List<BatteryPool.Entry> batteries(World world, NetworkView view) {
            if (world == null || view == null) {
                return Collections.emptyList();
            }
            int dimension = world.provider == null ? 0 : world.provider.dimensionId;
            return batteries(new WorldStorageWorld(world), view, dimension);
        }

        /** Testable form over the port's narrow {@link StorageWorld} seam. */
        public List<BatteryPool.Entry> batteries(StorageWorld world, NetworkView view, int dimension) {
            if (world == null || view == null) {
                return Collections.emptyList();
            }
            Scope scope = new Scope(world.worldKey(), dimension);
            synchronized (CACHE) {
                Map<Scope, List<BatteryPool.Entry>> forView = CACHE.get(view);
                if (forView != null) {
                    List<BatteryPool.Entry> cached = forView.get(scope);
                    if (cached != null) {
                        return cached;
                    }
                }
            }
            List<BatteryPool.Entry> entries = new ArrayList<BatteryPool.Entry>();
            for (NetworkView.Site site : view.sites()) {
                int x = site.x();
                int y = site.y();
                int z = site.z();
                if (!world.isLoaded(x, y, z)) {
                    continue;
                }
                TileEntity tile;
                try {
                    tile = world.getTileEntity(x, y, z);
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.VAULT,
                        "Vault block entity could not be read",
                        ignored);
                    tile = null;
                }
                if (!(tile instanceof TileEntityEnergyVault)) {
                    continue;
                }
                TileEntityEnergyVault energy = (TileEntityEnergyVault) tile;
                String typeKey = "scc_vault:" + energy.kind()
                    .family()
                    + "_"
                    + energy.tier()
                        .id();
                String blockKey = dimension + ":" + x + "," + y + "," + z;
                entries.add(new BatteryPool.Entry(new BatteryEndpoint(energy, blockKey), blockKey, typeKey));
            }
            List<BatteryPool.Entry> result = Collections.unmodifiableList(entries);
            synchronized (CACHE) {
                Map<Scope, List<BatteryPool.Entry>> forView = CACHE.get(view);
                if (forView == null) {
                    forView = new HashMap<Scope, List<BatteryPool.Entry>>();
                    CACHE.put(view, forView);
                }
                List<BatteryPool.Entry> existing = forView.get(scope);
                if (existing != null) {
                    return existing;
                }
                forView.put(scope, result);
            }
            return result;
        }
    }

    /** One energy vault as a controller battery; network flow gates taking/giving. */
    public static final class BatteryEndpoint implements EnergyEndpoint {

        private final TileEntityEnergyVault tile;
        private final String id;

        BatteryEndpoint(TileEntityEnergyVault tile, String id) {
            this.tile = tile;
            this.id = id;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public Kind kind() {
            return Kind.BATTERY;
        }

        @Override
        public long stored() {
            return tile.storedExact();
        }

        @Override
        public long capacity() {
            return tile.capacityExact();
        }

        @Override
        public long insert(long amount, boolean simulate) {
            if (!tile.state()
                .flow()
                .writes()) {
                return 0L;
            }
            return tile.giveEnergy(amount, simulate);
        }

        @Override
        public long extract(long amount, boolean simulate) {
            if (!tile.state()
                .flow()
                .reads()) {
                return 0L;
            }
            return tile.takeEnergy(amount, simulate);
        }
    }

}
