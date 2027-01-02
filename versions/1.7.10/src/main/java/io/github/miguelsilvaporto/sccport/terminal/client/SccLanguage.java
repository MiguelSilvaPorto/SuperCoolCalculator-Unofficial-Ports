package io.github.miguelsilvaporto.sccport.terminal.client;

import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.resources.Locale;
import net.minecraft.util.StringTranslate;

import cpw.mods.fml.relauncher.ReflectionHelper;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;
import io.github.miguelsilvaporto.sccport.terminal.SccLanguageTexts;

/**
 * Lays the chosen language of this mod over the texts of the game. Listens for reloads after the game's own language,
 * so a change of the game language keeps the choice.
 */
@SideOnly(Side.CLIENT)
public final class SccLanguage implements IResourceManagerReloadListener {

    public static void init() {
        IResourceManager resources = Minecraft.getMinecraft()
            .getResourceManager();
        if (resources instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) resources).registerReloadListener(new SccLanguage());
        }
    }

    /** After the choice was changed: first the game's texts again, then ours over them. */
    public static void changed() {
        Minecraft mc = Minecraft.getMinecraft();
        mc.getLanguageManager()
            .onResourceManagerReload(mc.getResourceManager());
        apply();
    }

    @Override
    public void onResourceManagerReload(IResourceManager resources) {
        apply();
    }

    private static void apply() {
        String code = TerminalClientConfig.get()
            .getSccLanguage();
        if ("game".equals(code)) {
            return;
        }
        try {
            Map<String, String> texts = SccLanguageTexts.load(code);
            Locale locale = ReflectionHelper.getPrivateValue(I18n.class, null, "field_135054_a", "i18nLocale");
            Map<String, String> client = ReflectionHelper.getPrivateValue(Locale.class, locale, "field_135032_a");
            client.putAll(texts);
            StringTranslate common = ReflectionHelper
                .getPrivateValue(StringTranslate.class, null, "field_74817_a", "instance");
            Map<String, String> shared = ReflectionHelper
                .getPrivateValue(StringTranslate.class, common, "field_74816_c", "languageList");
            shared.putAll(texts);
        } catch (RuntimeException e) {
            SccPort.LOG.warn("Could not switch the language of the mod to {}", code, e);
        }
    }
}
