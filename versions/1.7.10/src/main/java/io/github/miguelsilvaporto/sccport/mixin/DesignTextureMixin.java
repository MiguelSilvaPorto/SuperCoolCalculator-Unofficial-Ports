package io.github.miguelsilvaporto.sccport.mixin;

import java.util.Map;

import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.IIcon;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import io.github.miguelsilvaporto.sccport.tools.client.design.DesignSprite;

/** The block textures of this mod can be painted with the Design Brush. */
@Mixin(TextureMap.class)
public abstract class DesignTextureMixin {

    @Shadow
    @Final
    private int textureType;
    @Shadow
    @Final
    private Map<String, Object> mapRegisteredSprites;

    @Inject(method = "registerIcon", at = @At("HEAD"))
    private void scc$paintable(String name, CallbackInfoReturnable<IIcon> result) {
        if (textureType == 0 && DesignSprite.wanted(name) && !mapRegisteredSprites.containsKey(name)) {
            mapRegisteredSprites.put(name, new DesignSprite(name));
        }
    }
}
