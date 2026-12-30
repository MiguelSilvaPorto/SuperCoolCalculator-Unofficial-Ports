/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Wormhole gate/remote window container adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeGateMenu.java and WormholeRemote.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.container.SccContainer;

/** Window container of the Wormhole Gate and Wormhole Remote (no slots, no item movement). */
public class ContainerWormholeGate extends SccContainer {

    private final World world;
    private final int x;
    private final int y;
    private final int z;
    private final boolean remote;
    private List<WormholeDestination> targets = Collections.emptyList();
    private long stored;
    private int cooldown;
    private String label = "";
    private int revision;
    private boolean sent;

    public ContainerWormholeGate(World world, int x, int y, int z, boolean remote) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.remote = remote;
    }

    public World world() {
        return world;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    public boolean remote() {
        return remote;
    }

    public List<WormholeDestination> targets() {
        return targets;
    }

    public long stored() {
        return stored;
    }

    public int cooldown() {
        return cooldown;
    }

    public String label() {
        return label;
    }

    public int revision() {
        return revision;
    }

    /** Client side: applies a server window snapshot. */
    public void applyWindow(WormholeWindowMessage message) {
        if (message == null) {
            return;
        }
        this.label = message.label();
        this.stored = message.stored();
        this.cooldown = message.cooldown();
        this.targets = message.targets();
        this.revision++;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        if (player == null) {
            return false;
        }
        if (remote) {
            ItemStack held = WormholeRemote.held(player);
            return held != null && held.getItem() instanceof ItemWormholeRemote;
        }
        if (world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (!(tile instanceof TileEntityWormholeGate)) {
            return false;
        }
        return player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return null;
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (world == null || world.isRemote || sent || crafters == null || crafters.isEmpty()) {
            return;
        }
        EntityPlayerMP first = null;
        for (Object each : crafters) {
            if (each instanceof EntityPlayerMP) {
                first = (EntityPlayerMP) each;
                break;
            }
        }
        if (first == null) {
            return;
        }
        String nextLabel;
        int remoteCooldown = 0;
        if (!remote) {
            if (!world.blockExists(x, y, z)) {
                return;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            if (!(tile instanceof TileEntityWormholeGate)) {
                return;
            }
            TileEntityWormholeGate gate = (TileEntityWormholeGate) tile;
            gate.refresh();
            targets = WormholeTravel.destinationsForGate(gate);
            WormholeNetworks.Visit visit = WormholeNetworks.visit(world, x, y, z);
            stored = WormholePower.spendable(visit);
            nextLabel = gate.label();
        } else {
            WormholeRemote.WindowData data = WormholeRemote.windowData(first);
            if (data == null) {
                targets = Collections.emptyList();
                stored = 0L;
            } else {
                targets = data.targets();
                stored = data.stored();
            }
            nextLabel = "";
            remoteCooldown = WormholeTravel.remoteCooldownLeft(first);
        }
        label = nextLabel;
        for (Object each : crafters) {
            if (!(each instanceof EntityPlayerMP)) {
                continue;
            }
            EntityPlayerMP player = (EntityPlayerMP) each;
            int cooldownNow = remote ? remoteCooldown : WormholeTravel.cooldownLeft(player);
            cooldown = cooldownNow;
            WormholeWindowMessage message = new WormholeWindowMessage(
                windowId,
                remote,
                x,
                y,
                z,
                label,
                stored,
                cooldownNow,
                new ArrayList<WormholeDestination>(targets));
            WormholeNetwork.sendWindow(player, message);
        }
        sent = true;
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        if (!(player instanceof EntityPlayerMP) || world == null || world.isRemote) {
            return false;
        }
        if (id < 0 || id >= targets.size()) {
            return false;
        }
        WormholeDestination target = targets.get(id);
        EntityPlayerMP serverPlayer = (EntityPlayerMP) player;
        if (remote) {
            return WormholeRemote.openPortal(serverPlayer, target.dimension(), target.x(), target.y(), target.z());
        }
        int gateDim = world.provider == null ? 0 : world.provider.dimensionId;
        return WormholeTravel
            .jump(serverPlayer, gateDim, x, y, z, target.dimension(), target.x(), target.y(), target.z());
    }
}
