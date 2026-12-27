/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Translation lookup passed to the pure window layouts.
 */
package io.github.miguelsilvaporto.sccport.window;

/** Returns a game text for a language key with optional arguments. */
public interface TextSource {

    String text(String key, Object... args);
}
