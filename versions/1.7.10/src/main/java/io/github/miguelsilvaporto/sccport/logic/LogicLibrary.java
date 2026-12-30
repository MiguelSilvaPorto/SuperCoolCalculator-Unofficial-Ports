/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Saved plans and editor preferences, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), client/LogicLibrary.java. Files are read and written only inside
 * config/scc/logic_plans; names are sanitized and paths checked against the folder.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class LogicLibrary {

    private static final String EXT = ".txt";
    private static final long MAX_FILE_BYTES = 196608L;
    private static final int MAX_FILES = 500;
    public static boolean paletteOpen = true;
    public static boolean inspectorOpen = true;
    public static boolean inspectorAuto = true;
    private static boolean prefsLoaded;
    private static File configDirectory = new File("config");

    private LogicLibrary() {}

    /** Set once by the mod on preInit so the folder follows the game's config directory. */
    public static synchronized void setConfigDirectory(File directory) {
        configDirectory = directory == null ? new File("config") : directory;
        prefsLoaded = false;
    }

    public static synchronized File configDirectory() {
        return configDirectory;
    }

    public static File dir() {
        File folder = new File(new File(configDirectory, "scc"), "logic_plans");
        if (!folder.isDirectory()) {
            folder.mkdirs();
        }
        return folder;
    }

    public static final class Entry {

        private final String name;
        private final File file;
        private final String description;
        private final int nodes;
        private final long modified;
        private final String text;
        private final String error;

        Entry(String name, File file, String description, int nodes, long modified, String text, String error) {
            this.name = name == null ? "" : name;
            this.file = file;
            this.description = description == null ? "" : description;
            this.nodes = Math.max(0, nodes);
            this.modified = modified;
            this.text = text;
            this.error = error;
        }

        public String name() {
            return name;
        }

        public File file() {
            return file;
        }

        public String description() {
            return description;
        }

        public int nodes() {
            return nodes;
        }

        public long modified() {
            return modified;
        }

        public String text() {
            return text;
        }

        public String error() {
            return error;
        }
    }

    public static List<Entry> list() {
        List<Entry> result = new ArrayList<Entry>();
        File folder = dir();
        File[] files = folder.listFiles();
        if (files == null) {
            return result;
        }
        for (File file : files) {
            if (result.size() >= MAX_FILES) {
                break;
            }
            if (file == null || !file.isFile()) {
                continue;
            }
            if (!file.getName()
                .toLowerCase(Locale.ROOT)
                .endsWith(EXT)) {
                continue;
            }
            if (!inside(file)) {
                continue;
            }
            result.add(read(file));
        }
        Collections.sort(result, new Comparator<Entry>() {

            @Override
            public int compare(Entry a, Entry b) {
                int byTime = Long.compare(b.modified(), a.modified());
                return byTime != 0 ? byTime
                    : a.name()
                        .compareToIgnoreCase(b.name());
            }
        });
        return result;
    }

    public static Entry read(File file) {
        String fileName = file == null ? "" : file.getName();
        String name = fileName.toLowerCase(Locale.ROOT)
            .endsWith(EXT) ? fileName.substring(0, fileName.length() - EXT.length()) : fileName;
        long modified = file == null ? 0L : file.lastModified();
        if (file == null || !inside(file)) {
            return new Entry(name, file, "", 0, modified, null, "read");
        }
        try {
            if (file.length() > MAX_FILE_BYTES) {
                return new Entry(name, file, "", 0, modified, null, "toolarge");
            }
            String text = readText(file);
            String description = "";
            for (String line : text.split("\n")) {
                String trimmed = line.trim();
                if (!trimmed.startsWith("#")) {
                    continue;
                }
                String rest = trimmed.substring(1)
                    .trim();
                if (rest.regionMatches(true, 0, "name:", 0, 5)) {
                    name = rest.substring(5)
                        .trim();
                } else if (rest.regionMatches(true, 0, "description:", 0, 12)) {
                    description = rest.substring(12)
                        .trim();
                }
            }
            LogicPlan.Unpacked unpacked = LogicPlan.unpack(text);
            if (unpacked.error() != null) {
                return new Entry(name, file, description, 0, modified, null, unpacked.error());
            }
            LogicPlan plan = LogicPlan.decode(unpacked.text());
            return plan == null ? new Entry(name, file, description, 0, modified, null, "format")
                : new Entry(name, file, description, plan.nodes.size(), modified, unpacked.text(), null);
        } catch (RuntimeException exception) {
            return new Entry(name, file, "", 0, modified, null, "read");
        }
    }

    private static String readText(File file) {
        StringBuilder out = new StringBuilder();
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
            char[] buffer = new char[4096];
            int read;
            while ((read = reader.read(buffer)) >= 0) {
                out.append(buffer, 0, read);
                if (out.length() > MAX_FILE_BYTES * 2L) {
                    break;
                }
            }
        } catch (IOException ignored) {
            return "";
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException ignored) {
                    // ignore
                }
            }
        }
        return out.toString();
    }

    public static String fileName(String name) {
        StringBuilder out = new StringBuilder();
        if (name != null) {
            for (char ch : name.trim()
                .toCharArray()) {
                if (!Character.isLetterOrDigit(ch) && ch != ' ' && ch != '-' && ch != '_' && ch != '.') {
                    out.append('_');
                } else {
                    out.append(ch);
                }
                if (out.length() >= 48) {
                    break;
                }
            }
        }
        String result = out.toString()
            .trim();
        while (result.startsWith(".")) {
            result = result.substring(1);
        }
        result = result.replace("..", "_");
        while (result.startsWith(".")) {
            result = result.substring(1);
        }
        return result.isEmpty() ? "plan" : result;
    }

    public static boolean exists(String name) {
        return fileFor(name).isFile();
    }

    private static File fileFor(String name) {
        File folder = dir();
        File file = new File(folder, fileName(name) + EXT);
        try {
            File canonicalFolder = folder.getCanonicalFile();
            File canonicalFile = file.getCanonicalFile();
            if (!canonicalFolder.equals(canonicalFile.getParentFile())) {
                return new File(folder, "plan" + EXT);
            }
            return canonicalFile;
        } catch (IOException exception) {
            return new File(folder, "plan" + EXT);
        }
    }

    private static boolean inside(File file) {
        if (file == null) {
            return false;
        }
        try {
            File folder = dir().getCanonicalFile();
            File canonical = file.getCanonicalFile();
            return folder.equals(canonical.getParentFile());
        } catch (IOException exception) {
            return false;
        }
    }

    public static String save(String name, String description, LogicPlan plan) {
        if (name == null || name.trim()
            .isEmpty() || plan == null) {
            return "noname";
        }
        File file = fileFor(name);
        StringBuilder out = new StringBuilder();
        out.append("# SCC Logic Calculator plan - load it in the editor: Library\n");
        out.append("# name: ")
            .append(oneLine(name))
            .append('\n');
        if (description != null && !description.trim()
            .isEmpty()) {
            out.append("# description: ")
                .append(oneLine(description))
                .append('\n');
        }
        out.append("# nodes: ")
            .append(plan.nodes.size())
            .append(", links: ")
            .append(plan.links.size())
            .append('\n');
        out.append(plan.encode());
        Writer writer = null;
        try {
            File folder = dir();
            if (!folder.isDirectory()) {
                folder.mkdirs();
            }
            writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8);
            writer.write(out.toString());
            writer.flush();
            return null;
        } catch (IOException exception) {
            return "write";
        } finally {
            if (writer != null) {
                try {
                    writer.close();
                } catch (IOException ignored) {
                    // ignore
                }
            }
        }
    }

    private static String oneLine(String text) {
        return text.replace('\n', ' ')
            .replace('\r', ' ')
            .trim();
    }

    public static boolean delete(Entry entry) {
        if (entry == null || entry.file() == null) {
            return false;
        }
        File file = entry.file();
        if (!inside(file) || !file.getName()
            .toLowerCase(Locale.ROOT)
            .endsWith(EXT)) {
            return false;
        }
        if (!file.equals(
            fileFor(
                entry.file()
                    .getName()
                    .substring(
                        0,
                        entry.file()
                            .getName()
                            .length() - EXT.length())))) {
            return false;
        }
        return deleted(file);
    }

    /** Windows refuses for a moment while a virus scanner still reads a new file. */
    private static boolean deleted(File file) {
        for (int attempt = 0; attempt < 5; attempt++) {
            if (file.delete() || !file.exists()) {
                return true;
            }
            try {
                Thread.sleep(20L);
            } catch (InterruptedException stopped) {
                Thread.currentThread()
                    .interrupt();
                return false;
            }
        }
        return false;
    }

    private static File prefsFile() {
        return new File(new File(configDirectory, "scc"), "logic_editor.txt");
    }

    public static void loadPrefs() {
        if (prefsLoaded) {
            return;
        }
        prefsLoaded = true;
        File file = prefsFile();
        if (!file.isFile()) {
            return;
        }
        BufferedReader reader = null;
        try {
            reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("=", 2);
                if (parts.length != 2) {
                    continue;
                }
                boolean value = "true".equals(parts[1].trim());
                String key = parts[0].trim();
                if ("palette".equals(key)) {
                    paletteOpen = value;
                } else if ("inspector".equals(key)) {
                    inspectorOpen = value;
                } else if ("inspectorAuto".equals(key)) {
                    inspectorAuto = value;
                }
            }
        } catch (IOException ignored) {
            // Preferences are optional.
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException ignored) {
                    // ignore
                }
            }
        }
    }

    public static void savePrefs() {
        File file = prefsFile();
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory()) {
            parent.mkdirs();
        }
        Writer writer = null;
        try {
            writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8);
            writer.write(
                "palette=" + paletteOpen + "\ninspector=" + inspectorOpen + "\ninspectorAuto=" + inspectorAuto + "\n");
            writer.flush();
        } catch (IOException ignored) {
            // Preferences are optional.
        } finally {
            if (writer != null) {
                try {
                    writer.close();
                } catch (IOException ignored) {
                    // ignore
                }
            }
        }
    }
}
