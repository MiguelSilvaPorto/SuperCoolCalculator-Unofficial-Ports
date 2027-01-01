package io.github.miguelsilvaporto.sccport.tag;

import java.io.IOException;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.diagnostics.SccLog;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.github.miguelsilvaporto.sccport.terminal.ContainerTerminal;
import io.netty.buffer.ByteBuf;

/** Asks for the tags of a network, or replaces them all. Travels in {@link TagParts}. */
public final class TagActionMessage implements IMessage {

    private int x;
    private int y;
    private int z;
    private int expectedVersion;
    /** Null when the tags are only asked for. */
    private NetworkTags tags;
    private boolean valid = true;

    public TagActionMessage() {}

    private TagActionMessage(int x, int y, int z, NetworkTags tags, int expectedVersion) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.tags = tags;
        this.expectedVersion = expectedVersion;
    }

    public static TagActionMessage refresh(int x, int y, int z) {
        return new TagActionMessage(x, y, z, null, 0);
    }

    /** @param expectedVersion the version that was changed; another one on the server is not overwritten */
    public static TagActionMessage setAll(int x, int y, int z, NetworkTags tags, int expectedVersion) {
        return new TagActionMessage(x, y, z, tags == null ? new NetworkTags() : tags, expectedVersion);
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            expectedVersion = buf.readInt();
            if (buf.readBoolean()) {
                tags = NetworkTags.readFrom(buf);
            }
        } catch (IOException | RuntimeException e) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(expectedVersion);
        buf.writeBoolean(tags != null);
        if (tags != null) {
            tags.writeTo(buf);
        }
    }

    public int expectedVersion() {
        return expectedVersion;
    }

    public NetworkTags tags() {
        return tags;
    }

    public boolean isValid() {
        return valid;
    }

    /** Server side: does what the player may do and gives the tags that count now; null for no answer. */
    static TagViewMessage handle(TagActionMessage message, EntityPlayerMP player) {
        if (!message.valid || player == null || player.worldObj == null) {
            return null;
        }
        World world = player.worldObj;
        int x = message.x;
        int y = message.y;
        int z = message.z;
        try {
            boolean near = player.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= 64.0D;
            // A wireless terminal shows a network from far away; its tags may be read, not changed.
            boolean shown = player.openContainer instanceof ContainerTerminal
                && player.openContainer.canInteractWith(player)
                && ((ContainerTerminal) player.openContainer).getX() == x
                && ((ContainerTerminal) player.openContainer).getY() == y
                && ((ContainerTerminal) player.openContainer).getZ() == z;
            if (!world.blockExists(x, y, z) || !near && (!shown || message.tags != null)) {
                return null;
            }
            TileEntity tile = world.getTileEntity(x, y, z);
            TileEntityCalculatorController controller = tile instanceof TileEntityCalculatorController
                ? (TileEntityCalculatorController) tile
                : SccSecurity.controllerAt(world, x, y, z);
            if (controller == null) {
                if (message.tags == null) {
                    return new TagViewMessage(x, y, z, new NetworkTags());
                }
                SccSecurity.warn(player, "scc.msg.security.nocontroller");
                return null;
            }
            NetworkTags now = controller.networkTags();
            if (message.tags == null) {
                return new TagViewMessage(x, y, z, now);
            }
            // Security Terminal decides who may change them.
            if (!SccSecurity.mayManage(player, controller)) {
                SccSecurity.warn(player, "scc.msg.security.notowner");
                return new TagViewMessage(x, y, z, now, true);
            }
            if (message.expectedVersion != now.getVersion()) {
                return new TagViewMessage(x, y, z, now, true);
            }
            controller.setNetworkTags(message.tags);
            controller.markDirty();
            return new TagViewMessage(x, y, z, controller.networkTags());
        } catch (RuntimeException e) {
            SccLog.warning(SccLog.Part.NETWORK, "Tag action failed", e);
            return null;
        }
    }
}
