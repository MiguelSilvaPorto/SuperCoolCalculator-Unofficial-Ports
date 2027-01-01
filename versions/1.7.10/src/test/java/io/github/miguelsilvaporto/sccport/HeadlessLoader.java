package io.github.miguelsilvaporto.sccport;

import java.lang.reflect.Field;

import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;

import cpw.mods.fml.common.FMLCommonHandler;
import sun.misc.Unsafe;

/**
 * Plain JUnit has no LaunchClassLoader, so Loader cannot be constructed; FML needs its instance. Done before the first
 * test, because a class that failed to load once stays broken for all tests after it.
 */
public final class HeadlessLoader implements LauncherSessionListener {

    @Override
    public void launcherSessionOpened(LauncherSession session) {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            Class<?> loader = Class.forName("cpw.mods.fml.common.Loader");
            Field instance = loader.getDeclaredField("instance");
            instance.setAccessible(true);
            if (instance.get(null) == null) {
                instance.set(null, ((Unsafe) field.get(null)).allocateInstance(loader));
                try {
                    FMLCommonHandler.instance();
                } finally {
                    // FMLCommonHandler keeps its own event bus; leave Loader as the suite found it.
                    instance.set(null, null);
                }
            }
        } catch (Throwable ignored) {
            // Leave FML untouched; tests that need it report the original failure.
        }
    }
}
