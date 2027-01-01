/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Container rules of the Crafting Terminal adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), network/CraftingTerminalMenu.java and TerminalMenu.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.terminal;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.load.WorkLoad;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.storage.ItemStore;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingActionMessage;
import io.github.miguelsilvaporto.sccport.terminal.network.CraftingTerminalNetwork;
import io.github.miguelsilvaporto.sccport.wireless.WirelessCraftingGridAccess;

/** Server side container of a Crafting Terminal block, panel or wireless crafting terminal. */
public class ContainerCraftingTerminal extends ContainerTerminal {

    private final CraftingGridAccess access;
    private final CraftingGridLogic.RecipeFinder finder;
    private final CraftingGridLogic.CraftListener craftListener;
    private ShiftCraftSession pendingShift;
    private final List<ItemStack> pendingHomeless = new ArrayList<ItemStack>();
    private long lastSentRevision = Long.MIN_VALUE;
    private long lastShiftTick = Long.MIN_VALUE;
    private boolean gridSyncWanted;
    private boolean closed;

    public ContainerCraftingTerminal(EntityPlayer player, World world, int x, int y, int z, CraftingGridAccess access,
        boolean serverSide) {
        this(
            player,
            world,
            x,
            y,
            z,
            access,
            serverSide,
            serverSide && world != null ? new VanillaCraftingRecipes(world) : null,
            serverSide ? new PlayerCraftListener(player, world) : null);
    }

    ContainerCraftingTerminal(EntityPlayer player, World world, int x, int y, int z, CraftingGridAccess access,
        boolean serverSide, CraftingGridLogic.RecipeFinder finder, CraftingGridLogic.CraftListener craftListener) {
        super(player, world, x, y, z, serverSide);
        if (!isServerSide()) {
            applyLayout(getColumns(), CraftingTerminalLayout.DEFAULT_ROWS);
        }
        this.access = serverSide ? access : null;
        this.finder = serverSide ? finder : null;
        this.craftListener = serverSide ? craftListener : null;
        if (this.finder instanceof VanillaCraftingRecipes) {
            ((VanillaCraftingRecipes) this.finder).choose(() -> {
                CraftingGridState state = gridState();
                return state == null ? null : state.choice();
            });
        }
    }

    /** Factory for the standalone Crafting Terminal block. */
    public static ContainerCraftingTerminal forBlock(EntityPlayer player, World world, int x, int y, int z,
        boolean serverSide) {
        CraftingGridAccess access = serverSide ? CraftingGridAccesses.block(world, x, y, z) : null;
        return new ContainerCraftingTerminal(player, world, x, y, z, access, serverSide);
    }

    /** Factory for a wall crafting panel; {@code side >= 0} is a panel hosted on that cable side. */
    public static ContainerCraftingTerminal forPanel(EntityPlayer player, World world, int x, int y, int z, int side,
        boolean serverSide) {
        CraftingGridAccess access = serverSide ? CraftingGridAccesses.panel(world, x, y, z, side) : null;
        return new ContainerCraftingTerminal(player, world, x, y, z, access, serverSide);
    }

    /** Factory for the wireless crafting terminal; the grid lives in the linked item's NBT. */
    public static ContainerCraftingTerminal forWireless(EntityPlayer player, World world, int x, int y, int z,
        boolean serverSide) {
        CraftingGridAccess access = serverSide && player != null ? new WirelessCraftingGridAccess(player, x, y, z)
            : null;
        return new ContainerCraftingTerminal(player, world, x, y, z, access, serverSide);
    }

    @Override
    protected int[] readLayout(EntityPlayer player) {
        return TerminalPlayerData.readCraftingLayout(layoutTag(player));
    }

    @Override
    protected void writeLayout(EntityPlayer player) {
        TerminalPlayerData.writeCraftingLayout(layoutTag(player), getColumns(), getRows());
    }

    @Override
    protected int windowHeightFor(int rowCount) {
        return CraftingTerminalLayout.windowHeight(rowCount);
    }

    @Override
    protected int playerMainYFor(int rowCount) {
        return CraftingTerminalLayout.playerMainY(rowCount);
    }

    @Override
    protected int playerHotbarYFor(int rowCount) {
        return CraftingTerminalLayout.playerHotbarY(rowCount);
    }

    public boolean matches(int px, int py, int pz) {
        return getX() == px && getY() == py && getZ() == pz;
    }

    public CraftingGridState gridState() {
        return access == null ? null : access.gridState();
    }

    /** True when this container belongs to a Wireless Crafting Terminal item. */
    public boolean wirelessCrafting() {
        return access instanceof WirelessCraftingGridAccess;
    }

    @Override
    public boolean canInteractWith(EntityPlayer p) {
        if (!isServerSide()) {
            return true;
        }
        if (p == null || p != terminalPlayer() || terminalWorld() == null || terminalWorld().isRemote) {
            return false;
        }
        if (!(access instanceof WirelessCraftingGridAccess) && !terminalWorld().blockExists(getX(), getY(), getZ())) {
            return false;
        }
        if (access == null || access.gridState() == null) {
            return false;
        }
        return access.playerCanUse(p);
    }

    @Override
    protected void markTerminalDirty() {
        if (isServerSide() && access != null) {
            access.gridChanged();
        }
    }

    @Override
    public void detectAndSendChanges() {
        if (isServerSide() && !closed && pendingShift != null) {
            continueShiftCraft();
        }
        super.detectAndSendChanges();
        if (!isServerSide() || closed || access == null) {
            return;
        }
        CraftingGridState state = access.gridState();
        if (state != null && (gridSyncWanted || state.revision() != lastSentRevision)) {
            sendGridSync(true);
        }
    }

    /** The rest of a shift click that did not fit into the time of one tick. */
    private void continueShiftCraft() {
        try {
            if (canInteractWith(terminalPlayer())) {
                stepShiftCraft();
            } else {
                cancelPendingShift();
            }
        } catch (RuntimeException e) {
            cancelPendingShift();
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.fault(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL,
                "A shift click in a crafting terminal was stopped by an error",
                e);
        }
        deliverHomeless();
    }

    private void stepShiftCraft() {
        World world = terminalWorld();
        CraftingGridState state = gridState();
        if (world == null || state == null || !pendingShift.worksOn(state)) {
            cancelPendingShift();
            return;
        }
        ShiftCraftSession session = pendingShift;
        NetworkView network = NetworkCache.view(world, getX(), getY(), getZ());
        if (!SccSecurity.may(terminalPlayer(), network, SccSecurity.Right.TAKE)) {
            cancelPendingShift();
            return;
        }
        lastShiftTick = world.getTotalWorldTime();
        boolean crafted;
        long start = System.nanoTime();
        try {
            crafted = session.step(network, start + WorkLoad.slice(WorkLoad.Kind.CRAFTING));
        } finally {
            markTerminalDirty();
            WorkLoad.spent(
                WorkLoad.Kind.CRAFTING,
                network,
                world.provider == null ? 0 : world.provider.dimensionId,
                getX(),
                getY(),
                getZ(),
                System.nanoTime() - start);
        }
        if (session.isDone()) {
            pendingShift = null;
        }
        if (crafted) {
            gridSyncWanted = true;
            networkTouched();
        }
    }

    private void cancelPendingShift() {
        if (pendingShift != null) {
            pendingShift.cancel();
            pendingShift = null;
        }
    }

    /** Gives the player what found no place in inventory, network and grid; it falls down at worst. */
    private void deliverHomeless() {
        if (pendingHomeless.isEmpty()) {
            return;
        }
        List<ItemStack> stacks = new ArrayList<ItemStack>(pendingHomeless);
        pendingHomeless.clear();
        for (ItemStack stack : stacks) {
            CraftingDrops.giveOrDrop(terminalPlayer(), stack);
        }
    }

    /** True while a shift click still has crafts for later ticks. */
    public boolean hasPendingShiftCraft() {
        return pendingShift != null;
    }

    /** The grid goes out once with the next tick, no matter how many clicks ask for it. */
    public void requestGridSync() {
        gridSyncWanted = true;
    }

    public void sendGridSync(boolean force) {
        if (!isServerSide() || terminalWorld() == null
            || terminalWorld().isRemote
            || !(terminalPlayer() instanceof EntityPlayerMP)) {
            return;
        }
        CraftingGridState state = gridState();
        if (state == null) {
            return;
        }
        if (!force && state.revision() == lastSentRevision) {
            return;
        }
        gridSyncWanted = false;
        ItemStack[] grid = state.snapshotGrid();
        ItemStack result = finder == null ? null : finder.result(state.snapshotGrid());
        lastSentRevision = state.revision();
        List<ItemStack> choices = finder == null ? java.util.Collections.<ItemStack>emptyList()
            : finder.choices(state.snapshotGrid());
        CraftingTerminalNetwork.sendGridSync(
            (EntityPlayerMP) terminalPlayer(),
            getX(),
            getY(),
            getZ(),
            state.revision(),
            grid,
            result,
            choices);
    }

    public List<ItemStack> handleCraftingAction(int action, int slot, int button, boolean shift) {
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridState state = gridState();
        World world = terminalWorld();
        if (!isServerSide() || closed || world == null || state == null) {
            return homeless;
        }
        if (action == CraftingActionMessage.ACTION_RESULT && shift) {
            // One shift click at a time and one step in a tick: more clicks are dropped, not kept.
            if (pendingShift == null && lastShiftTick != world.getTotalWorldTime()) {
                pendingShift = CraftingGridLogic
                    .startShiftCraft(state, finder, getPlayerMainInventory(), pendingHomeless, craftListener);
                try {
                    stepShiftCraft();
                } catch (RuntimeException e) {
                    cancelPendingShift();
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.fault(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.TERMINAL,
                        "A shift click in a crafting terminal was stopped by an error",
                        e);
                }
                homeless.addAll(pendingHomeless);
                pendingHomeless.clear();
            }
            gridSyncWanted = true;
            return homeless;
        }
        cancelPendingShift();
        if (action == CraftingActionMessage.ACTION_CHOICE) {
            pickNext(state, button == 1 ? -1 : 1);
            markTerminalDirty();
            gridSyncWanted = true;
            return homeless;
        }
        ItemStore network = NetworkCache.view(world, getX(), getY(), getZ());
        IInventory playerMain = getPlayerMainInventory();
        InventoryPlayer inventory = terminalPlayer().inventory;
        ItemStack cursor = inventory.getItemStack();
        if (action == CraftingActionMessage.ACTION_GRID) {
            cursor = CraftingGridLogic.clickGridSlot(state, cursor, slot, button, shift, playerMain, network);
        } else if (action == CraftingActionMessage.ACTION_RESULT) {
            cursor = CraftingGridLogic
                .clickResult(state, finder, cursor, false, playerMain, network, homeless, craftListener);
        } else if (action == CraftingActionMessage.ACTION_SPREAD) {
            cursor = CraftingGridLogic.spread(state, cursor, slot, button);
        } else if (action == CraftingActionMessage.ACTION_CLEAR) {
            CraftingGridLogic.clearToNetwork(state, network, playerMain, homeless);
        }
        inventory.setItemStack(cursor);
        networkTouched();
        markTerminalDirty();
        gridSyncWanted = true;
        return homeless;
    }

    /** The next or the last one of the results that this grid can give. */
    private void pickNext(CraftingGridState state, int step) {
        List<ItemStack> choices = finder == null ? java.util.Collections.<ItemStack>emptyList()
            : finder.choices(state.snapshotGrid());
        if (choices.size() < 2) {
            return;
        }
        int now = Math.max(0, indexOf(choices, finder.result(state.snapshotGrid())));
        state.setChoice(choices.get(Math.floorMod(now + step, choices.size())));
    }

    /** Place of this result among the choices, or -1. */
    public static int indexOf(List<ItemStack> choices, ItemStack result) {
        for (int i = 0; i < choices.size(); i++) {
            if (ItemStack.areItemStacksEqual(choices.get(i), result)) {
                return i;
            }
        }
        return -1;
    }

    public List<ItemStack> handleRecipeTransfer(ItemStack[] targets) {
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridState state = gridState();
        World world = terminalWorld();
        if (!isServerSide() || closed || world == null || state == null) {
            return homeless;
        }
        cancelPendingShift();
        CraftingGridLogic.applyRecipeTransfer(
            state,
            targets,
            NetworkCache.view(world, getX(), getY(), getZ()),
            getPlayerMainInventory(),
            homeless);
        networkTouched();
        markTerminalDirty();
        gridSyncWanted = true;
        return homeless;
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        cancelPendingShift();
        if (isServerSide()) {
            deliverHomeless();
        }
        super.onContainerClosed(player);
        closed = true;
        if (isServerSide() && access != null) {
            access.gridChanged();
        }
    }
}
