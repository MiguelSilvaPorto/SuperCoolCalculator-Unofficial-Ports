package io.github.miguelsilvaporto.sccport.transfer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;

import io.github.miguelsilvaporto.sccport.SccPort;

/**
 * Audit of the Transfer Calculator window surface: every button/tab action constant, every
 * setting/filter flag shown or edited by the window, and every status/tooltip string must be
 * wired to production behavior. A setting that is only read by the window, by the network
 * message handling, or by NBT save/load - but never by transfer/order/energy logic - fails this
 * test.
 */
class TransferWindowCoverageTest {

    private static final String OURS = "io/github/miguelsilvaporto/sccport/";
    private static final String SETTINGS = OURS + "transfer/TransferSettings";
    private static final String FILTERS = OURS + "transfer/FilterList";
    private static final String ACTIONS = OURS + "transfer/TransferActionMessage";

    private static final class Reference {

        final String owner;
        final String member;
        final String method;
        final boolean field;

        Reference(String owner, String member, String method, boolean field) {
            this.owner = owner;
            this.member = member;
            this.method = method;
            this.field = field;
        }
    }

    private static final class Audit {

        final Set<String> settingsGetters = new TreeSet<String>();
        final Set<String> filterMethods = new TreeSet<String>();
        final List<Reference> filterFields = new ArrayList<Reference>();
        final Set<String> actionFieldsReferenced = new TreeSet<String>();
        final Set<Integer> actionSwitchKeys = new TreeSet<Integer>();
        final Set<String> screenStrings = new TreeSet<String>();
        final Map<String, MethodNode> actionMethods = new HashMap<String, MethodNode>();
    }

    @Test
    void everyWindowSettingIsReadByProductionLogicOutsideWindowMessageAndNbt() throws Exception {
        Audit audit = scanProduction();
        Map<String, List<String>> requiredSettingReads = new LinkedHashMap<String, List<String>>();
        requiredSettingReads.put("settings.mode", Arrays.asList("mode"));
        requiredSettingReads.put("settings.redstone", Arrays.asList("redstone"));
        requiredSettingReads.put("settings.importBlacklist", Arrays.asList("importBlacklist"));
        requiredSettingReads.put("settings.importList", Arrays.asList("importList"));
        requiredSettingReads.put("settings.exportList", Arrays.asList("exportList"));
        requiredSettingReads.put("settings.sides", Arrays.asList("sides"));
        requiredSettingReads.put("settings.craftExports", Arrays.asList("craftExports"));
        requiredSettingReads.put("settings.quiet/orderLoud", Arrays.asList("quiet", "orderLoud"));
        requiredSettingReads.put("settings.energyMode", Arrays.asList("energyMode"));

        List<String> missing = new ArrayList<String>();
        for (Map.Entry<String, List<String>> entry : requiredSettingReads.entrySet()) {
            boolean found = false;
            for (String getter : entry.getValue()) {
                if (audit.settingsGetters.contains(getter)) {
                    found = true;
                }
            }
            if (!found) {
                missing.add(entry.getKey());
            }
        }
        assertTrue(missing.isEmpty(), "settings never read by production logic outside window/message/NBT: " + missing);

        Map<String, List<String>> requiredFilterReads = new LinkedHashMap<String, List<String>>();
        requiredFilterReads.put("filter.icon", Arrays.asList("getFilter"));
        requiredFilterReads.put("filter.tag", Arrays.asList("getTag", "tags"));
        requiredFilterReads.put("filter.exact", Arrays.asList("isExact", "exact"));
        requiredFilterReads.put("filter.fluid", Arrays.asList("isFluid", "fluid"));
        requiredFilterReads.put("filter.deny", Arrays.asList("isDenied", "deny"));
        requiredFilterReads.put("filter.keep", Arrays.asList("getKeep", "keep"));
        List<String> missingFilters = new ArrayList<String>();
        for (Map.Entry<String, List<String>> entry : requiredFilterReads.entrySet()) {
            boolean found = false;
            for (String read : entry.getValue()) {
                if (audit.filterMethods.contains(read)) {
                    found = true;
                }
                for (Reference reference : audit.filterFields) {
                    if (reference.member.equals(read)) {
                        // Copying a filter list or writing diagnostics does not prove the
                        // transfer logic itself uses the flag.
                        if (!"loadEntry".equals(reference.method) && !"copyFrom".equals(reference.method)
                            && !"writeToNBT".equals(reference.method)) {
                            found = true;
                        }
                    }
                }
            }
            if (!found) {
                missingFilters.add(entry.getKey());
            }
        }
        assertTrue(
            missingFilters.isEmpty(),
            "filter flags never read by production logic outside window/message/NBT: " + missingFilters);
    }

    @Test
    void everyWindowActionConstantIsShownByTheScreenAndHandledByTheMessage() throws Exception {
        Audit audit = scanProduction();
        String screen = readSource("client/TransferCalculatorScreen.java");
        String messageSource = readSource("transfer/TransferActionMessage.java");
        Map<String, Integer> actions = actionConstants();
        assertEquals(
            new TreeSet<Integer>(Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16)),
            new TreeSet<Integer>(actions.values()),
            "action constant numbering changed; cover every constant explicitly");
        List<String> missingInScreen = new ArrayList<String>();
        List<String> missingInHandler = new ArrayList<String>();
        for (Map.Entry<String, Integer> entry : actions.entrySet()) {
            if (!screen.contains("TransferActionMessage." + entry.getKey())) {
                missingInScreen.add(entry.getKey());
            }
            boolean handled = audit.actionFieldsReferenced.contains(entry.getKey())
                || audit.actionSwitchKeys.contains(entry.getValue());
            if ("SET_PAGE".equals(entry.getKey())) {
                handled = messageSource.contains("message.action == SET_PAGE");
            }
            if (!handled) {
                missingInHandler.add(entry.getKey());
            }
        }
        assertTrue(missingInScreen.isEmpty(), "screen buttons/tabs never send: " + missingInScreen);
        assertTrue(missingInHandler.isEmpty(), "server message never handles: " + missingInHandler);
    }

    @Test
    void everyFilterFieldAndTooltipKeyIsDisplayedByTheWindowAndPresentInBothLanguages() throws Exception {
        String screen = readSource("client/TransferCalculatorScreen.java");
        List<String> missingFilterGetters = new ArrayList<String>();
        for (String getter : Arrays.asList("getFilter", "getTag", "isExact", "isFluid", "isDenied", "getKeep")) {
            if (!screen.contains("." + getter + "(")) {
                missingFilterGetters.add(getter);
            }
        }
        assertTrue(missingFilterGetters.isEmpty(), "filter state never shown by the window: " + missingFilterGetters);
        assertTrue(screen.contains("scc.gui.transfer.filter.fluid"), "fluid filter text not shown");
        assertTrue(screen.contains("scc.gui.transfer.filter.item"), "item filter text not shown");
        assertTrue(screen.contains("scc.gui.transfer.filter.switch"), "container/contents switch tooltip not shown");
        assertTrue(screen.contains("TransferActionMessage.TOGGLE_FLUID"), "fluid switch action not wired");

        Map<String, String> english = loadLang("/assets/scc_transfer/lang/en_US.lang");
        Map<String, String> portuguese = loadLang("/assets/scc_transfer/lang/pt_BR.lang");
        // Every literal tr("...") key in the screen must exist in both languages.
        Matcher matcher = Pattern.compile("tr\\(\"([^\"]+)\"\\)")
            .matcher(screen);
        List<String> missing = new ArrayList<String>();
        int literals = 0;
        while (matcher.find()) {
            String key = matcher.group(1);
            if (key.endsWith(".")) {
                continue;
            }
            literals++;
            if (!english.containsKey(key) || !portuguese.containsKey(key)) {
                missing.add(key);
            }
        }
        assertTrue(literals > 30, "screen tr() literals were not found (" + literals + ")");
        assertTrue(missing.isEmpty(), "screen text keys missing from languages: " + missing);

        // Dynamic keys built by concatenation in the screen.
        for (int mode = 0; mode < 3; mode++) {
            assertLangHasBoth(english, portuguese, "scc.gui.transfer.mode." + mode);
        }
        for (int kind = 0; kind < 2; kind++) {
            assertLangHasBoth(english, portuguese, "scc.gui.sides.tab." + kind);
        }
        for (int redstone = 0; redstone < 3; redstone++) {
            assertLangHasBoth(english, portuguese, "scc.gui.redstone.state." + redstone);
        }
        for (String status : producedStatuses()) {
            assertLangHasBoth(english, portuguese, "scc.gui.transfer.state." + status);
        }
        for (String key : Arrays.asList(
            "scc.gui.transfer.filter.fluid",
            "scc.gui.transfer.filter.item",
            "scc.gui.transfer.filter.switch",
            "tile.wall_transfer_calculator.name",
            "tile.wall_transfer_calculator_red_dwarf.name",
            "tile.wall_transfer_calculator_yellow_star.name",
            "tile.wall_transfer_calculator_blue_giant.name",
            "tile.wall_transfer_calculator_neutron_star.name",
            "tile.wall_transfer_calculator_singularity.name",
            "scc.tip.wall_transfer_calculator")) {
            assertLangHasBoth(english, portuguese, key);
        }
    }

    @Test
    void chemicalsAndGasUiIsHiddenBecauseThePortCannotMoveThem() throws Exception {
        String screen = readSource("client/TransferCalculatorScreen.java");
        assertFalse(screen.contains("SideModes.CHEMICALS"), "chemical side UI must stay hidden");
        assertTrue(
            screen.contains("for (int kind = 0; kind < 2; kind++)"),
            "only Item and Fluid side tabs may be built (Chemicals hidden)");
        assertFalse(
            screen.toLowerCase()
                .contains(".chemical\""),
            "no chemical filter tooltip may be shown");
    }

    private static void assertLangHasBoth(Map<String, String> english, Map<String, String> portuguese, String key) {
        assertNotNull(english.get(key), "missing en_US " + key);
        assertNotNull(portuguese.get(key), "missing pt_BR " + key);
        assertFalse(
            english.get(key)
                .trim()
                .isEmpty(),
            "empty en_US " + key);
    }

    private static List<String> producedStatuses() throws Exception {
        // Status names are string literals assigned in the worker and fluid engine. Read them
        // from the bytecode of the production classes rather than trusting the screen's list.
        Set<String> candidates = new HashSet<String>(
            Arrays.asList(
                "working",
                "idle",
                "notarget",
                "nostorage",
                "redstone",
                "storagefull",
                "targetfull",
                "offline",
                "ordering",
                "noenergy",
                "noenergyin"));
        Set<String> found = new TreeSet<String>();
        for (String className : Arrays.asList(OURS + "transfer/TransferWorker", OURS + "transfer/TransferFluids")) {
            ClassNode node = readClass(className);
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode instruction : method.instructions.toArray()) {
                    if (instruction instanceof LdcInsnNode && ((LdcInsnNode) instruction).cst instanceof String) {
                        String value = (String) ((LdcInsnNode) instruction).cst;
                        if (candidates.contains(value)) {
                            found.add(value);
                        }
                    }
                }
            }
        }
        assertFalse(found.isEmpty(), "no status literal found in the worker/fluids");
        return new ArrayList<String>(found);
    }

    private static Map<String, Integer> actionConstants() {
        Map<String, Integer> actions = new LinkedHashMap<String, Integer>();
        for (Field field : TransferActionMessage.class.getFields()) {
            int modifiers = field.getModifiers();
            if (Modifier.isStatic(modifiers) && Modifier.isFinal(modifiers) && field.getType() == int.class) {
                try {
                    actions.put(field.getName(), Integer.valueOf(field.getInt(null)));
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            }
        }
        return actions;
    }

    private static Audit scanProduction() throws IOException, URISyntaxException {
        Audit audit = new Audit();
        Path classes = Paths.get(
            SccPort.class.getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
        List<Path> files;
        try (Stream<Path> all = Files.walk(classes.resolve(OURS))) {
            files = all.filter(
                file -> file.toString()
                    .endsWith(".class"))
                .collect(Collectors.toList());
        }
        for (Path file : files) {
            String internal = OURS + classes.resolve(OURS)
                .relativize(file)
                .toString()
                .replace('\\', '/')
                .replaceAll("\\.class$", "");
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, 0);
            if (excluded(internal)) {
                if (ACTIONS.equals(internal)) {
                    collectActionEvidence(node, audit);
                }
                continue;
            }
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode instruction : method.instructions.toArray()) {
                    if (instruction instanceof MethodInsnNode) {
                        MethodInsnNode call = (MethodInsnNode) instruction;
                        if (SETTINGS.equals(call.owner)) {
                            audit.settingsGetters.add(call.name);
                        } else if (FILTERS.equals(call.owner) && !isFilterAccessor(call.name)) {
                            audit.filterMethods.add(call.name);
                        } else if (FILTERS.equals(call.owner) && isFilterGetter(call.name)) {
                            audit.filterMethods.add(call.name);
                        }
                        if (ACTIONS.equals(call.owner)) {
                            audit.actionFieldsReferenced.add(call.name);
                        }
                    } else if (instruction instanceof FieldInsnNode) {
                        FieldInsnNode field = (FieldInsnNode) instruction;
                        if (field.getOpcode() == Opcodes.GETFIELD && FILTERS.equals(field.owner)) {
                            if (!(FILTERS.equals(node.name) && isFilterGetterMethod(method.name))) {
                                audit.filterFields.add(new Reference(field.owner, field.name, method.name, true));
                            }
                        }
                        if (ACTIONS.equals(field.owner)) {
                            audit.actionFieldsReferenced.add(field.name);
                        }
                    } else if (instruction instanceof LookupSwitchInsnNode) {
                        LookupSwitchInsnNode swap = (LookupSwitchInsnNode) instruction;
                        if (ACTIONS.equals(node.name) && "applyTo".equals(method.name)) {
                            for (Integer key : swap.keys) {
                                audit.actionSwitchKeys.add(key);
                            }
                        }
                    } else if (instruction instanceof LdcInsnNode) {
                        // Collected separately for status discovery; nothing here.
                    }
                }
            }
        }
        return audit;
    }

    private static void collectActionEvidence(ClassNode node, Audit audit) {
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (instruction instanceof LookupSwitchInsnNode && "applyTo".equals(method.name)) {
                    LookupSwitchInsnNode swap = (LookupSwitchInsnNode) instruction;
                    for (Integer key : swap.keys) {
                        audit.actionSwitchKeys.add(key);
                    }
                } else if (instruction instanceof TableSwitchInsnNode && "applyTo".equals(method.name)) {
                    TableSwitchInsnNode table = (TableSwitchInsnNode) instruction;
                    for (int key = table.min; key <= table.max; key++) {
                        audit.actionSwitchKeys.add(Integer.valueOf(key));
                    }
                } else if (instruction instanceof FieldInsnNode) {
                    FieldInsnNode field = (FieldInsnNode) instruction;
                    if (ACTIONS.equals(field.owner)) {
                        audit.actionFieldsReferenced.add(field.name);
                    }
                } else if (instruction instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) instruction;
                    if (ACTIONS.equals(call.owner)) {
                        audit.actionFieldsReferenced.add(call.name);
                    }
                }
            }
        }
    }

    private static boolean excluded(String internal) {
        return internal.startsWith(OURS + "client/") || internal.equals(SETTINGS)
            || internal.equals(OURS + "transfer/TransferActionMessage")
            || internal.equals(OURS + "transfer/TransferSyncMessage")
            || internal.equals(OURS + "transfer/TransferClientState")
            || internal.equals(OURS + "transfer/TransferCalculatorMenu")
            || internal.equals(OURS + "transfer/TransferCalculatorNetwork");
    }

    private static boolean isFilterGetter(String name) {
        return Arrays.asList("getFilter", "getTag", "isExact", "isFluid", "isDenied", "getKeep")
            .contains(name);
    }

    private static boolean isFilterAccessor(String name) {
        return name.startsWith("get") || name.startsWith("is")
            || name.startsWith("set")
            || name.startsWith("toggle")
            || name.equals("clear")
            || name.equals("copyFrom");
    }

    private static boolean isFilterGetterMethod(String method) {
        return isFilterGetter(method);
    }

    private static ClassNode readClass(String internal) throws IOException {
        ClassNode node = new ClassNode();
        try (java.io.InputStream in = SccPort.class.getClassLoader()
            .getResourceAsStream(internal + ".class")) {
            assertNotNull(in, "missing compiled class " + internal);
            new ClassReader(in).accept(node, 0);
        }
        return node;
    }

    private static String readSource(String relative) throws IOException {
        Path path = Paths.get("src", "main", "java")
            .resolve(OURS)
            .resolve(relative);
        if (!Files.exists(path)) {
            throw new AssertionError(
                "source not found from " + Paths.get("")
                    .toAbsolutePath() + ": " + path);
        }
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    private static Map<String, String> loadLang(String resource) throws IOException {
        Map<String, String> values = new HashMap<String, String>();
        try (java.io.InputStream stream = TransferWindowCoverageTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, "missing resource " + resource);
            byte[] bytes = new byte[8192];
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            int read;
            while ((read = stream.read(bytes)) >= 0) {
                out.write(bytes, 0, read);
            }
            String text = new String(out.toByteArray(), StandardCharsets.UTF_8);
            for (String line : text.replace("\r\n", "\n")
                .split("\n")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int equals = trimmed.indexOf('=');
                if (equals > 0) {
                    values.put(trimmed.substring(0, equals), trimmed.substring(equals + 1));
                }
            }
        }
        return values;
    }
}
