package io.github.miguelsilvaporto.sccport.tag;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.relauncher.Side;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.security.SccSecurity;
import io.netty.buffer.ByteBuf;

/** Client-to-server tag actions. Server checks security/ownership before mutating. */
public final class TagActionMessage implements IMessage {

    public static final int ACTION_REFRESH = 0;
    public static final int ACTION_SET_ALL = 1;
    public static final int ACTION_IMPORT = 2;
    public static final int ACTION_RESET_DEFAULT = 3;

    public static final int MAX_BYTES = 262144;
    public static final int MAX_TEXT = 65536;

    private int x;
    private int y;
    private int z;
    private int action;
    private NBTTagCompound payload;
    private String text = "";
    private int expectedVersion = -1;
    private boolean valid = true;

    public TagActionMessage() {}

    public TagActionMessage(int x, int y, int z, int action, NBTTagCompound payload, String text) {
        this(x, y, z, action, payload, text, -1);
    }

    public TagActionMessage(int x, int y, int z, int action, NBTTagCompound payload, String text, int expectedVersion) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.action = action;
        this.payload = payload;
        this.text = text == null ? "" : text;
        this.expectedVersion = expectedVersion;
    }

    public static TagActionMessage refresh(int x, int y, int z) {
        return new TagActionMessage(x, y, z, ACTION_REFRESH, null, "");
    }

    public static TagActionMessage setAll(int x, int y, int z, NetworkTags tags) {
        return setAll(x, y, z, tags, tags == null ? 0 : tags.getVersion());
    }

    public static TagActionMessage setAll(int x, int y, int z, NetworkTags tags, int expectedVersion) {
        return new TagActionMessage(
            x,
            y,
            z,
            ACTION_SET_ALL,
            tags == null ? new NetworkTags().write() : tags.write(),
            "",
            expectedVersion);
    }

    public static TagActionMessage importText(int x, int y, int z, String text) {
        return importText(x, y, z, text, -1);
    }

    public static TagActionMessage importText(int x, int y, int z, String text, int expectedVersion) {
        return new TagActionMessage(x, y, z, ACTION_IMPORT, null, text, expectedVersion);
    }

    public static TagActionMessage resetDefault(int x, int y, int z) {
        return new TagActionMessage(x, y, z, ACTION_RESET_DEFAULT, null, "");
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf == null || buf.readableBytes() < 16 || buf.readableBytes() > MAX_BYTES) {
                valid = false;
                return;
            }
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            action = buf.readInt();
            boolean hasPayload = buf.readBoolean();
            if (hasPayload) {
                payload = ByteBufUtils.readTag(buf);
            }
            text = ByteBufUtils.readUTF8String(buf);
            if (text == null) {
                text = "";
            }
            if (buf.readableBytes() >= 4) {
                expectedVersion = buf.readInt();
            }
            if (text.length() > MAX_TEXT || action < ACTION_REFRESH
                || action > ACTION_RESET_DEFAULT
                || buf.readableBytes() != 0) {
                valid = false;
                return;
            }
            if (payload != null && !isPayloadWithinLimits(payload, 0)) {
                valid = false;
            }
        } catch (RuntimeException e) {
            valid = false;
        }
    }

    private static boolean isPayloadWithinLimits(NBTTagCompound tag, int depth) {
        if (tag == null) {
            return true;
        }
        if (depth > 8) {
            return false;
        }
        // Walk only the fields we understand; reject oversized strings/lists.
        if (tag.hasKey("tags", 9)) {
            net.minecraft.nbt.NBTTagList list = tag.getTagList("tags", 10);
            if (list.tagCount() > NetworkTags.MAX_TAGS) {
                return false;
            }
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound t = list.getCompoundTagAt(i);
                if (!isTagWithinLimits(t, depth + 1)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isTagWithinLimits(NBTTagCompound tag, int depth) {
        if (tag == null || depth > 8) {
            return false;
        }
        String name = tag.hasKey("name") ? tag.getString("name") : "";
        if (name != null && name.length() > 64) {
            return false;
        }
        if (tag.hasKey("entries", 9)) {
            net.minecraft.nbt.NBTTagList list = tag.getTagList("entries", 10);
            if (list.tagCount() > NetworkTags.MAX_ENTRIES_PER_TAG) {
                return false;
            }
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound e = list.getCompoundTagAt(i);
                if (e.hasKey("value")) {
                    String v = e.getString("value");
                    if (v != null && v.length() > 256) {
                        return false;
                    }
                }
                // item payload is an NBT item stack; limit by presence of known keys only
                if (e.hasKey("item", 10)) {
                    NBTTagCompound item = e.getCompoundTag("item");
                    if (item == null) {
                        return false;
                    }
                    // Basic sanity: NBT item stacks should not be enormous. Count keys roughly.
                    if (item.func_150296_c()
                        .size() > 32) {
                        return false;
                    }
                }
            }
        }
        // icon
        if (tag.hasKey("icon", 10)) {
            NBTTagCompound icon = tag.getCompoundTag("icon");
            if (icon != null && icon.func_150296_c()
                .size() > 32) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeInt(action);
        buf.writeBoolean(payload != null);
        if (payload != null) {
            ByteBufUtils.writeTag(buf, payload);
        }
        ByteBufUtils.writeUTF8String(buf, text == null ? "" : text);
        buf.writeInt(expectedVersion);
    }

    public int expectedVersion() {
        return expectedVersion;
    }

    public boolean isValid() {
        return valid;
    }

    public static final class Handler implements IMessageHandler<TagActionMessage, IMessage> {

        @Override
        public IMessage onMessage(TagActionMessage message, MessageContext ctx) {
            try {
                if (message == null || !message.valid || ctx == null || ctx.side != Side.SERVER) {
                    return null;
                }
                EntityPlayerMP player = ctx.getServerHandler().playerEntity;
                if (player == null) {
                    return null;
                }
                World world = player.worldObj;
                if (world == null) {
                    return null;
                }
                if (!world.blockExists(message.x, message.y, message.z)
                    || player.getDistanceSq(message.x + 0.5D, message.y + 0.5D, message.z + 0.5D) > 64.0D) {
                    return null;
                }
                TileEntity tile = world.getTileEntity(message.x, message.y, message.z);
                TileEntityCalculatorController controller = null;
                if (tile instanceof TileEntityCalculatorController) {
                    controller = (TileEntityCalculatorController) tile;
                } else {
                    controller = SccSecurity.controllerAt(world, message.x, message.y, message.z);
                }
                if (controller == null) {
                    SccSecurity.warn(player, "scc.msg.security.nocontroller");
                    return null;
                }
                if (message.action == ACTION_REFRESH) {
                    return new TagViewMessage(message.x, message.y, message.z, controller.networkTags());
                }
                // Security Terminal decides who may change them.
                if (!SccSecurity.mayManage(player, controller)) {
                    SccSecurity.warn(player, "scc.msg.security.notowner");
                    return new TagViewMessage(message.x, message.y, message.z, controller.networkTags());
                }
                int currentVersion = controller.networkTags() == null ? 0
                    : controller.networkTags()
                        .getVersion();
                if (message.expectedVersion() >= 0 && message.expectedVersion() != currentVersion) {
                    // Concurrent change: answer with the new state, do not wipe it.
                    return new TagViewMessage(message.x, message.y, message.z, controller.networkTags());
                }
                boolean changed = false;
                switch (message.action) {
                    case ACTION_SET_ALL:
                        NetworkTags next = NetworkTags.read(message.payload);
                        sanitize(next);
                        controller.setNetworkTags(next);
                        changed = true;
                        break;
                    case ACTION_IMPORT:
                        NetworkTags imported = NetworkTags.fromImportText(message.text);
                        sanitize(imported);
                        controller.setNetworkTags(imported);
                        changed = true;
                        break;
                    case ACTION_RESET_DEFAULT:
                        controller.setNetworkTags(NetworkTags.defaultSet());
                        changed = true;
                        break;
                    case ACTION_REFRESH:
                    default:
                        break;
                }
                if (changed) {
                    controller.markDirty();
                    try {
                        world.markBlockForUpdate(message.x, message.y, message.z);
                    } catch (Throwable ignored) {
                        // View sync below is the important one.
                    }
                }
                return new TagViewMessage(message.x, message.y, message.z, controller.networkTags());
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Tag action failed",
                    ignored);
                return null;
            }
        }

        private static void sanitize(NetworkTags tags) {
            if (tags == null) {
                return;
            }
            // Enforce limits and normalize names/values.
            java.util.List<NetworkTag> cleaned = new java.util.ArrayList<NetworkTag>();
            java.util.List<NetworkTag> src = new java.util.ArrayList<NetworkTag>(tags.getTags());
            for (int i = 0; i < src.size() && cleaned.size() < NetworkTags.MAX_TAGS; i++) {
                NetworkTag t = src.get(i);
                if (t == null) {
                    continue;
                }
                String name = t.getName();
                if (name == null) {
                    name = "";
                }
                name = name.trim();
                if (name.length() > 64) {
                    name = name.substring(0, 64);
                }
                NetworkTag copy = new NetworkTag(name, t.getIcon(), t.getColor(), t.getRule());
                java.util.List<TagEntry> entries = t.getEntries();
                for (int j = 0; j < entries.size() && copy.getEntries()
                    .size() < NetworkTags.MAX_ENTRIES_PER_TAG; j++) {
                    TagEntry e = entries.get(j);
                    if (e == null) {
                        continue;
                    }
                    String value = e.getValue();
                    if (value != null && value.length() > 256) {
                        value = value.substring(0, 256);
                    }
                    // Rebuild through factory to normalize.
                    TagEntry safe = null;
                    switch (e.getType()) {
                        case ITEM:
                            safe = e.getItem() == null ? null : TagEntry.item(e.isInclude(), e.getItem());
                            break;
                        case MOD:
                            safe = TagEntry.mod(e.isInclude(), value);
                            break;
                        case OREDICT:
                            safe = TagEntry.oreDict(e.isInclude(), value);
                            break;
                        case SEARCH:
                            safe = TagEntry.search(e.isInclude(), value);
                            break;
                        default:
                            break;
                    }
                    if (safe != null) {
                        copy.addEntry(safe);
                    }
                }
                cleaned.add(copy);
            }
            tags.setAll(cleaned);
        }
    }
}
