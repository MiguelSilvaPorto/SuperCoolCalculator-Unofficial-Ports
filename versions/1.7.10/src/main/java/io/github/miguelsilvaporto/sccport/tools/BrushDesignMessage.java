/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client -> server Design Brush design selection.
 */
package io.github.miguelsilvaporto.sccport.tools;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import io.netty.buffer.ByteBuf;

/** Selects the design stored on the held brush. */
public final class BrushDesignMessage implements IMessage {

    private String design = "";
    private boolean valid;

    public BrushDesignMessage() {}

    public BrushDesignMessage(String design) {
        this.design = design == null ? "" : design;
        this.valid = DesignBrushItem.validId(this.design);
    }

    public String design() {
        return design;
    }

    public boolean isValid() {
        return valid;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        if (buf == null) {
            valid = false;
            return;
        }
        try {
            design = cpw.mods.fml.common.network.ByteBufUtils.readUTF8String(buf);
            if (design == null) {
                design = "";
            }
            valid = design.length() <= 32 && DesignBrushItem.validId(design);
        } catch (RuntimeException e) {
            design = "";
            valid = false;
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        cpw.mods.fml.common.network.ByteBufUtils.writeUTF8String(buf, design == null ? "" : design);
    }
}
