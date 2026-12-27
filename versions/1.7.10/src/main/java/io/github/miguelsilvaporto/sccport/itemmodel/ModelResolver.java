/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reads model JSON files (resource pack in the game, classpath in tests).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

import java.io.IOException;

import com.google.gson.JsonObject;

/** Source of model JSON objects; paths are relative to {@code models/} without {@code .json}. */
public abstract class ModelResolver {

    /** Loads a model such as {@code item/gear3d/blade_base}; throws when it does not exist. */
    public abstract JsonObject load(String path) throws IOException;
}
