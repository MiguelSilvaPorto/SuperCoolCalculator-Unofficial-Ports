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
    private boolean closed;

    public ContainerCraftingTerminal(EntityPlayer player, World world, int x, int y, int z, CraftingGridAccess access,
        boolean serverSide) {
        super(player, world, x, y, z, serverSide);
        if (!isServerSide()) {
            applyLayout(getColumns(), CraftingTerminalLayout.DEFAULT_ROWS);
        }
        this.access = serverSide ? access : null;
        this.finder = serverSide && world != null ? new VanillaCraftingRecipes(world) : null;
        this.craftListener = serverSide ? new PlayerCraftListener(player, world) : null;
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
        super.detectAndSendChanges();
        if (!isServerSide() || closed || access == null) {
            return;
        }
        CraftingGridState state = access.gridState();
        if (state == null) {
            return;
        }
        if (pendingShift != null) {
            if (!canInteractWith(terminalPlayer())) {
                cancelPendingShift();
            } else {
                long before = state.revision();
                pendingShift.step(System.nanoTime() + CraftingGridLogic.SHIFT_CRAFT_BUDGET_NANOS);
                if (pendingShift.isDone()) {
                    pendingShift = null;
                }
                deliverHomeless(drainPendingHomeless());
                if (state.revision() != before) {
                    ItemStore network = terminalWorld() == null ? null
                        : NetworkCache.view(terminalWorld(), getX(), getY(), getZ());
                    if (network instanceof NetworkView) {
                        onNetworkChanged((NetworkView) network);
                    }
                    markTerminalDirty();
                    sendGridSync(true);
                }
            }
        }
        if (state.revision() != lastSentRevision) {
            sendGridSync(true);
        }
    }

    private void cancelPendingShift() {
        if (pendingShift != null) {
            pendingShift.cancel();
            pendingShift = null;
        }
        deliverHomeless(drainPendingHomeless());
    }

    private List<ItemStack> drainPendingHomeless() {
        if (pendingHomeless.isEmpty()) {
            return new ArrayList<ItemStack>();
        }
        List<ItemStack> drained = new ArrayList<ItemStack>(pendingHomeless);
        pendingHomeless.clear();
        return drained;
    }

    private void deliverHomeless(List<ItemStack> stacks) {
        if (stacks == null || stacks.isEmpty() || terminalPlayer() == null) {
            return;
        }
        for (ItemStack stack : stacks) {
            if (stack == null || stack.getItem() == null || stack.stackSize <= 0) {
                continue;
            }
            if (!terminalPlayer().inventory.addItemStackToInventory(stack.copy())) {
                terminalPlayer().dropPlayerItemWithRandomChoice(stack.copy(), false);
            }
        }
    }

    /** True while a budgeted shift-crafting job still has crafts for later ticks. */
    public boolean hasPendingShiftCraft() {
        return pendingShift != null && !pendingShift.isDone();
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
        ItemStack[] grid = state.snapshotGrid();
        ItemStack result = finder == null ? null : finder.result(state.snapshotGrid());
        lastSentRevision = state.revision();
        CraftingTerminalNetwork
            .sendGridSync((EntityPlayerMP) terminalPlayer(), getX(), getY(), getZ(), state.revision(), grid, result);
    }

    public List<ItemStack> handleCraftingAction(int action, int slot, int button, boolean shift) {
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridState state = gridState();
        if (!isServerSide() || state == null) {
            return homeless;
        }
        World world = terminalWorld();
        ItemStore network = world == null ? null : NetworkCache.view(world, getX(), getY(), getZ());
        IInventory playerMain = getPlayerMainInventory();
        InventoryPlayer inventory = terminalPlayer().inventory;
        ItemStack cursor = inventory.getItemStack();
        if (action == CraftingActionMessage.ACTION_RESULT && shift) {
            if (pendingShift == null) {
                pendingHomeless.clear();
                pendingShift = CraftingGridLogic
                    .startShiftCraft(state, finder, playerMain, network, pendingHomeless, craftListener);
                pendingShift.step(System.nanoTime() + CraftingGridLogic.SHIFT_CRAFT_BUDGET_NANOS);
                if (pendingShift.isDone()) {
                    pendingShift = null;
                }
                homeless.addAll(drainPendingHomeless());
            }
        } else {
            cancelPendingShift();
            if (action == CraftingActionMessage.ACTION_GRID) {
                cursor = CraftingGridLogic.clickGridSlot(state, cursor, slot, button, shift, playerMain, network);
            } else if (action == CraftingActionMessage.ACTION_RESULT) {
                cursor = CraftingGridLogic
                    .clickResult(state, finder, cursor, false, playerMain, network, homeless, craftListener);
            } else if (action == CraftingActionMessage.ACTION_CLEAR) {
                CraftingGridLogic.clearToNetwork(state, network, playerMain, homeless);
            }
        }
        inventory.setItemStack(cursor);
        if (network instanceof NetworkView) {
            onNetworkChanged((NetworkView) network);
        }
        markTerminalDirty();
        sendGridSync(true);
        return homeless;
    }

    public List<ItemStack> handleRecipeTransfer(ItemStack[] targets) {
        List<ItemStack> homeless = new ArrayList<ItemStack>();
        CraftingGridState state = gridState();
        if (!isServerSide() || state == null) {
            return homeless;
        }
        cancelPendingShift();
        World world = terminalWorld();
        ItemStore network = world == null ? null : NetworkCache.view(world, getX(), getY(), getZ());
        IInventory playerMain = getPlayerMainInventory();
        CraftingGridLogic.applyRecipeTransfer(state, targets, network, playerMain, homeless);
        if (network instanceof NetworkView) {
            onNetworkChanged((NetworkView) network);
        }
        markTerminalDirty();
        sendGridSync(true);
        return homeless;
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        cancelPendingShift();
        deliverHomeless(drainPendingHomeless());
        super.onContainerClosed(player);
        closed = true;
        if (isServerSide() && access != null) {
            access.gridChanged();
        }
    }
}
