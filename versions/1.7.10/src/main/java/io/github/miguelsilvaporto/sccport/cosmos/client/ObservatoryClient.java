/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Client cache of the last Stellar Observatory report.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cosmos.client;

import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class ObservatoryClient {

    private static NBTTagCompound data;
    private static int x;
    private static int y;
    private static int z;
    private static int window;
    private static long receivedAt;

    private ObservatoryClient() {}

    static void receive(int px, int py, int pz, int win, NBTTagCompound tag) {
        x = px;
        y = py;
        z = pz;
        window = win;
        data = tag == null ? new NBTTagCompound() : tag;
        receivedAt = net.minecraft.client.Minecraft.getSystemTime();
    }

    static NBTTagCompound data(int px, int py, int pz, int win) {
        if (data == null || x != px || y != py || z != pz) {
            return null;
        }
        return data;
    }

    static long receivedAt() {
        return receivedAt;
    }
}
