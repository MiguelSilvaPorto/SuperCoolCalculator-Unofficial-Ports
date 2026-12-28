package io.github.miguelsilvaporto.sccport.client.gear;

import net.minecraft.entity.player.EntityPlayer;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Height of a player's eyes on the client. posY is the height of the eyes for the own player and
 * of the feet for all others, so only the lower edge of the bounding box is safe to start from.
 */
@SideOnly(Side.CLIENT)
final class ClientEyes {

    /** EntityPlayerMP.getDefaultEyeHeight: what the server adds to the feet when it aims. */
    static final double SERVER_EYE_HEIGHT = 1.62D;

    private ClientEyes() {}

    /** Where the camera of this player is, lowered while sneaking. */
    static double y(EntityPlayer player) {
        return player.yOffset > 1.0F ? player.posY : player.boundingBox.minY + SERVER_EYE_HEIGHT;
    }

    /** The height from which the server works out the face that was hit. */
    static double serverY(EntityPlayer player) {
        return player.boundingBox.minY + SERVER_EYE_HEIGHT;
    }
}
