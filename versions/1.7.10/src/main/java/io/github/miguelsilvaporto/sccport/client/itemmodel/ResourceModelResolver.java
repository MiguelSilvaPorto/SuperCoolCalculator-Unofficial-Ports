/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Reads the copied original item model JSON files through the Minecraft resource manager,
 * so resource packs and resource reloads are respected.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.itemmodel;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.itemmodel.ModelResolver;

@SideOnly(Side.CLIENT)
final class ResourceModelResolver extends ModelResolver {

    private final IResourceManager manager;

    ResourceModelResolver(IResourceManager manager) {
        this.manager = manager;
    }

    @Override
    public com.google.gson.JsonObject load(String path) throws IOException {
        IResource resource = manager.getResource(new ResourceLocation(SccPort.MODID, "models/" + path + ".json"));
        InputStream in = resource.getInputStream();
        try {
            Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
            JsonElement element = new JsonParser().parse(reader);
            if (element == null || !element.isJsonObject()) {
                throw new IOException("item model is not a JSON object: " + path);
            }
            return element.getAsJsonObject();
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
                // nothing useful to do while closing the resource stream
            }
        }
    }
}
