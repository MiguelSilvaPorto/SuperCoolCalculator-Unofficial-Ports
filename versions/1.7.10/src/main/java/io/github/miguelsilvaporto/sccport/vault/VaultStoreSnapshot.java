package io.github.miguelsilvaporto.sccport.vault;

import net.minecraft.nbt.NBTTagCompound;

/** The contents of one vault at one moment, safe to write on another thread. */
interface VaultStoreSnapshot {

    NBTTagCompound toTag();

    long stored();
}
