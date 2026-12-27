/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Common/client sided proxy of the Logic Calculator package. The server proxy does nothing;
 * the client proxy in logic/client registers the renderer and routes payloads to the editor.
 */
package io.github.miguelsilvaporto.sccport.logic;

/** Server (and common) proxy of the Logic Calculator package. */
public class LogicCommonProxy {

    public void preInit() {}

    public void receivePayload(int x, int y, int z, int mode, String text, String extra) {}
}
