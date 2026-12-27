package io.github.miguelsilvaporto.sccport;

import io.github.miguelsilvaporto.sccport.gear.Gear;

/** Common side of the proxy split. */
public class CommonProxy {

    public void preInit() {
        Gear.init();
    }
}
