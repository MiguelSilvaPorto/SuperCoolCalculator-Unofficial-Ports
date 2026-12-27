package io.github.miguelsilvaporto.sccport.controller;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/** Saves and loads {@link ControllerConfig} as a plain properties file. */
public final class ControllerConfigFile {

    private ControllerConfigFile() {}

    public static ControllerConfig load(File file) {
        if (file == null || !file.isFile()) {
            return new ControllerConfig();
        }
        Properties properties = new Properties();
        InputStream input = null;
        try {
            input = new FileInputStream(file);
            properties.load(input);
        } catch (IOException ignored) {
            return new ControllerConfig();
        } finally {
            close(input);
        }
        return ControllerConfig.load(properties);
    }

    public static void save(File file, ControllerConfig config) {
        if (file == null || config == null) {
            return;
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            return;
        }
        Properties properties = new Properties();
        config.save(properties);
        OutputStream output = null;
        try {
            output = new FileOutputStream(file);
            properties.store(output, "Super Cool Calculator controller settings");
        } catch (IOException ignored) {
            // A broken config directory must never crash the server.
        } finally {
            close(output);
        }
    }

    private static void close(java.io.Closeable closeable) {
        if (closeable != null) {
            try {
                closeable.close();
            } catch (IOException ignored) {
                // ignore
            }
        }
    }
}
