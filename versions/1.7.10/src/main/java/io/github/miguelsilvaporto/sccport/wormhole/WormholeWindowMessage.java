/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Window snapshot adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/WormholeViewPayload.java and WormholeViewRequestPayload.java.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.wormhole;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Server-to-client snapshot of a Wormhole Gate or Wormhole Remote window. */
public final class WormholeWindowMessage implements IMessage {

    public static final int MAX_DESTINATIONS = 128;
    public static final int MAX_LABEL_BYTES = 192;

    private int windowId;
    private boolean remote;
    private int x;
    private int y;
    private int z;
    private String label = "";
    private long stored;
    private int cooldown;
    private List<WormholeDestination> targets = Collections.emptyList();
    private boolean valid = true;

    public WormholeWindowMessage() {}

    public WormholeWindowMessage(int windowId, boolean remote, int x, int y, int z, String label, long stored,
        int cooldown, List<WormholeDestination> targets) {
        this.windowId = windowId;
        this.remote = remote;
        this.x = x;
        this.y = y;
        this.z = z;
        this.label = label == null ? "" : label;
        this.stored = stored;
        this.cooldown = cooldown;
        this.targets = targets == null ? Collections.<WormholeDestination>emptyList()
            : Collections.unmodifiableList(new ArrayList<WormholeDestination>(targets));
    }

    public int windowId() {
        return windowId;
    }

    public boolean remote() {
        return remote;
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

    public String label() {
        return label;
    }

    public long stored() {
        return stored;
    }

    public int cooldown() {
        return cooldown;
    }

    public List<WormholeDestination> targets() {
        return targets;
    }

    public boolean isValid() {
        return valid;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        try {
            if (buf.readableBytes() < 31) {
                valid = false;
                return;
            }
            windowId = buf.readInt();
            remote = buf.readBoolean();
            x = buf.readInt();
            y = buf.readInt();
            z = buf.readInt();
            stored = buf.readLong();
            cooldown = buf.readInt();
            label = readString(buf, MAX_LABEL_BYTES);
            if (label == null) {
                valid = false;
                return;
            }
            int count = buf.readInt();
            if (count < 0 || count > MAX_DESTINATIONS) {
                valid = false;
                return;
            }
            List<WormholeDestination> list = new ArrayList<WormholeDestination>(count);
            for (int i = 0; i < count; i++) {
                int dimension = buf.readInt();
                int tx = buf.readInt();
                int ty = buf.readInt();
                int tz = buf.readInt();
                String targetLabel = readString(buf, MAX_LABEL_BYTES);
                if (targetLabel == null) {
                    valid = false;
                    return;
                }
                long cost = buf.readLong();
                int distance = buf.readInt();
                list.add(new WormholeDestination(dimension, tx, ty, tz, targetLabel, cost, distance));
            }
            targets = Collections.unmodifiableList(list);
        } catch (RuntimeException bad) {
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(windowId);
        buf.writeBoolean(remote);
        buf.writeInt(x);
        buf.writeInt(y);
        buf.writeInt(z);
        buf.writeLong(stored);
        buf.writeInt(cooldown);
        writeString(buf, label, MAX_LABEL_BYTES);
        int count = Math.min(targets.size(), MAX_DESTINATIONS);
        buf.writeInt(count);
        for (int i = 0; i < count; i++) {
            WormholeDestination target = targets.get(i);
            buf.writeInt(target.dimension());
            buf.writeInt(target.x());
            buf.writeInt(target.y());
            buf.writeInt(target.z());
            writeString(buf, target.label(), MAX_LABEL_BYTES);
            buf.writeLong(target.cost());
            buf.writeInt(target.distance());
        }
    }

    private static void writeString(ByteBuf buf, String text, int maxBytes) {
        byte[] bytes = (text == null ? "" : text).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maxBytes) {
            byte[] cut = new byte[maxBytes];
            System.arraycopy(bytes, 0, cut, 0, maxBytes);
            bytes = cut;
        }
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }

    private static String readString(ByteBuf buf, int maxBytes) {
        if (buf.readableBytes() < 4) {
            return null;
        }
        int length = buf.readInt();
        if (length < 0 || length > maxBytes || buf.readableBytes() < length) {
            return null;
        }
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    public static final class Handler implements IMessageHandler<WormholeWindowMessage, IMessage> {

        @Override
        public IMessage onMessage(WormholeWindowMessage message, MessageContext ctx) {
            if (message == null || !message.valid) {
                return null;
            }
            WormholeMod.proxy.handleWindow(message);
            return null;
        }
    }
}
