package io.github.miguelsilvaporto.sccport.lang;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.gear.GearEffect;
import io.github.miguelsilvaporto.sccport.gear.StellarModule;
import io.github.miguelsilvaporto.sccport.processing.ProcessingEngine;
import io.github.miguelsilvaporto.sccport.sky.QuarryCardItem;
import io.github.miguelsilvaporto.sccport.sky.SkyObject;
import io.github.miguelsilvaporto.sccport.storage.ConnectorState;
import io.github.miguelsilvaporto.sccport.terminal.TerminalCategory;
import io.github.miguelsilvaporto.sccport.terminal.TerminalSearch;
import io.github.miguelsilvaporto.sccport.tier.SccTier;

/**
 * Whole-mod translation guard: every language pair, encoding, key parity, placeholders, key use
 * in Java, duplicate-key consistency and Portuguese leftovers.
 */
class TranslationTest {

    private static final String[] EXPECTED_DOMAINS = { "scc_breaking/lang", "scc_cradle/lang", "scc_crafters/lang",
        "scc_deco/lang", "scc_forge/lang", "scc_gravity/lang", "scc_guide/lang", "scc_logic/lang", "scc_orbit/lang",
        "scc_order/lang", "scc_parts/lang", "scc_processing/lang", "scc_sky/lang", "scc_terminals/lang",
        "scc_tools/lang", "scc_transfer/lang", "scc_unofficial/lang", "scc_unofficial/gear_lang",
        "scc_unofficial/terminal_fluid/lang", "scc_vault/lang", "scc_window/lang", "scc_wormhole/lang" };

    private static final Pattern KEY_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]+$");
    private static final Pattern FORMAT_PATTERN = Pattern.compile("%(?:\\d+\\$)?[sdif]|%%");
    private static final Pattern JAVA_STRING = Pattern.compile("\"((?:\\\\.|[^\"\\\\])*)\"");

    /** Keys where English and Portuguese are identical on purpose (proper names, units, symbols, codes). */
    private static final Map<String, String> ALLOWED_EQUAL = new LinkedHashMap<String, String>();

    static {
        ALLOWED_EQUAL.put("container.scc_interface", "proper name Interface");
        ALLOWED_EQUAL.put("tile.scc_interface.name", "proper name Interface");
        ALLOWED_EQUAL.put("itemGroup.scc_unofficial", "name of the mod");
        ALLOWED_EQUAL.put("scc.help.details", "symbolic expression");
        ALLOWED_EQUAL.put("item.interface.name", "proper name Interface");
        ALLOWED_EQUAL.put("scc.gui.interface.title", "proper name Interface");
        ALLOWED_EQUAL.put("item.chronon.name", "proper name Chronon");
        ALLOWED_EQUAL.put("achievement.scc.root", "name of the mod");
        ALLOWED_EQUAL.put("scc.gui.tags.title", "players say Tag");
        ALLOWED_EQUAL.put("scc.gui.tags.editor", "players say Tag");
        ALLOWED_EQUAL.put("achievement.scc.supernova", "Supernova is the same word in Portuguese");
        ALLOWED_EQUAL.put("scc.design.jade", "proper gem name Jade");
        ALLOWED_EQUAL.put("scc.gui.forge.event.supernova", "event sound Supernova");
        ALLOWED_EQUAL.put("subtitles.scc.forge_supernova", "event sound Supernova");
        ALLOWED_EQUAL.put("scc.gui.redstone.title", "Redstone is the material name");
        ALLOWED_EQUAL.put("scc_processing.gui.lock.redstone", "Redstone is the material name");
        ALLOWED_EQUAL.put("scc_processing.gui.flow.tpl.redstone", "Redstone is the material name");
        ALLOWED_EQUAL.put("scc.sort.mod", "UI technical term Mod");
        ALLOWED_EQUAL.put("scc.gui.terminal.filter.mod", "UI technical term Mod");
        ALLOWED_EQUAL.put("scc.gui.terminal.filter.mod.one", "UI technical term Mod");
        ALLOWED_EQUAL.put("scc.sort.id", "UI technical term ID");
        ALLOWED_EQUAL.put("scc.gui.amount.math.invalid", "symbolic expression");
        ALLOWED_EQUAL.put("scc.gui.amount.math.result", "symbolic expression");
        ALLOWED_EQUAL.put("scc.gui.order.preview.line", "symbolic format");
        ALLOWED_EQUAL.put("scc.gui.order.preview.tool.made", "symbolic format");
        ALLOWED_EQUAL.put("scc.gui.order.preview.tool.cost", "symbolic format");
        ALLOWED_EQUAL.put("scc.gui.tree.tool.material", "Material is the same word in Portuguese");
        ALLOWED_EQUAL.put("scc.gear.msg.toggled", "symbolic format");
        ALLOWED_EQUAL.put("scc.orbit.combo.tag", "UI technical term combo");
        ALLOWED_EQUAL.put("scc.settings.orbitSize.normal", "size name Normal");
        ALLOWED_EQUAL.put("scc.gear.tip.locked", "symbolic format");
        ALLOWED_EQUAL.put("scc.gui.chart.bar", "unit format");
        ALLOWED_EQUAL.put("scc.gui.connector.fill.fe", "unit format");
        ALLOWED_EQUAL.put("scc.gui.connector.fill.mb", "unit format");
        ALLOWED_EQUAL.put("scc.gui.connector.unknown", "fallback symbol ?");
        ALLOWED_EQUAL.put("scc.gui.transfer.energy", "unit FE");
        ALLOWED_EQUAL.put("scc.module.cost.sec", "unit format");
        ALLOWED_EQUAL.put("scc.module.ui.level", "symbolic format");
        ALLOWED_EQUAL.put("scc.monitor.rate.down", "unit format");
        ALLOWED_EQUAL.put("scc.monitor.rate.up", "unit format");
        ALLOWED_EQUAL.put("scc_processing.gui.progress", "symbolic format");
        ALLOWED_EQUAL.put("scc.tier.short.singularity", "layout abbreviation from original");
        ALLOWED_EQUAL.put("scc_processing.gui.routing.all_auto", "layout button Auto");
        ALLOWED_EQUAL.put("scc_processing.gui.routing.short.auto", "layout code AUT");
        ALLOWED_EQUAL.put("scc_processing.gui.routing.short.both", "layout code BTH");
        ALLOWED_EQUAL.put("scc_processing.gui.routing.short.fuel", "layout code FUL");
        ALLOWED_EQUAL.put("scc_processing.gui.routing.short.in", "layout code IN");
        ALLOWED_EQUAL.put("scc_processing.gui.routing.short.off", "layout code OFF");
        ALLOWED_EQUAL.put("scc_processing.gui.routing.short.out", "layout code OUT");
        ALLOWED_EQUAL.put("key.categories.scc", "name of the mod");
        ALLOWED_EQUAL.put("scc.gui.breaking.rate", "unit format");
        ALLOWED_EQUAL.put("scc.gui.breaking.rate.od", "unit format");
        ALLOWED_EQUAL.put("scc.gui.breaking.overdrive", "original term Overdrive");
        ALLOWED_EQUAL.put("scc.guide.cell.fe", "unit FE");
        ALLOWED_EQUAL.put("scc.guide.cell.fe_t", "unit FE/t");
        ALLOWED_EQUAL.put("scc.guide.cell.base", "table header Base");
        ALLOWED_EQUAL.put("scc.guide.cell.ticks", "Minecraft technical term Ticks");
        ALLOWED_EQUAL.put("scc.constellation.kind.terminal", "technical term Terminal");
        ALLOWED_EQUAL.put("scc.guide.storage.interface", "proper name Interface");
        ALLOWED_EQUAL.put("key.categories.scc", "abbreviation of the mod name");
        ALLOWED_EQUAL.put("scc.gui.pick", "short picker field label Item...");
        ALLOWED_EQUAL.put("scc.logic.btn.help", "symbol ?");
        ALLOWED_EQUAL.put("scc.logic.param.item", "short label Item");
        ALLOWED_EQUAL.put("scc.logic.player.online", "original term Online");
        ALLOWED_EQUAL.put("scc.logic.port.a", "port letter A");
        ALLOWED_EQUAL.put("scc.logic.port.b", "port letter B");
        ALLOWED_EQUAL.put("scc.logic.style.chat", "original term Chat");
        ALLOWED_EQUAL.put("scc.logic.sum.player.online", "symbolic format");
        ALLOWED_EQUAL.put("scc.msg.logic.message", "symbolic format");
        ALLOWED_EQUAL.put("scc.gui.wormhole.cost", "unit format %s FE");
        ALLOWED_EQUAL.put("scc.chat.number", "symbolic format");
        ALLOWED_EQUAL.put("scc.chat.one_decimal", "symbolic format");
        ALLOWED_EQUAL.put("scc.gui.cradle.hm", "unit format");
        ALLOWED_EQUAL.put("scc.gui.cradle.m", "unit format");
        ALLOWED_EQUAL.put("scc.gui.cradle.rate", "unit format");
        ALLOWED_EQUAL.put("scc.gui.cradle.rate.stars", "unit format");
        ALLOWED_EQUAL.put("scc.gui.cradle.s", "unit format");
        ALLOWED_EQUAL.put("scc.gui.cradle.stage.pulsar", "original term Pulsar");
        ALLOWED_EQUAL.put("scc.gui.cradle.stage.supernova", "original term Supernova");
        ALLOWED_EQUAL.put("scc.jade.sky_sensor.mode_star", "symbolic format");
        ALLOWED_EQUAL.put("scc.starlog.pulsar", "proper name Pulsar");
        ALLOWED_EQUAL.put("scc.obs.holo.top", "symbolic hologram format");
        ALLOWED_EQUAL.put("scc.obs.map.t.3", "technical term Terminal");
        ALLOWED_EQUAL.put("scc.gui.blueprint.craft.none", "symbol for no recipe");
        ALLOWED_EQUAL.put("scc.gui.blueprint.gadget", "Building Gadgets technical term Gadget");
        ALLOWED_EQUAL.put("scc.gui.blueprint.kind.litematica", "proper name Litematica");
        ALLOWED_EQUAL.put("scc.gui.blueprint.kind.structure", "proper name NBT");
        ALLOWED_EQUAL.put("scc.gui.blueprint.kind.worldedit", "proper name Schem");
        ALLOWED_EQUAL.put("scc.gui.orderlist.col.item", "short column label Item");
        ALLOWED_EQUAL.put("scc.msg.wireless.toggled", "symbolic format %s: %s");
        ALLOWED_EQUAL.put("scc.gui.machinetier.row", "symbolic format %s -> %s");
        ALLOWED_EQUAL.put("scc.calc.copy.title", "symbolic format");
    }

    /** Canonical Brazilian Portuguese names that must not drift back to older port names. */
    private static final Map<String, String> CANONICAL_NAMES = new LinkedHashMap<String, String>();

    static {
        CANONICAL_NAMES.put("tile.calculation_crafter.name", "Calculador de Fabricação (Básico)");
        CANONICAL_NAMES.put("tile.big_calculation_crafter.name", "Calculador de Fabricação Grande (Básico)");
        CANONICAL_NAMES.put("tile.huge_calculation_crafter.name", "Calculador de Fabricação Enorme (Básico)");
        CANONICAL_NAMES.put("tile.crafter_lattice.name", "Rede Crafter");
        CANONICAL_NAMES.put("tile.crafter_spire.name", "Pilar Crafter");
        CANONICAL_NAMES.put("tile.processing_calculator.name", "Calculadora de Processamento (Básico)");
        CANONICAL_NAMES.put("tile.wall_processing_calculator.name", "Painel Calculadora de Processamento (Básico)");
        CANONICAL_NAMES.put("tile.sky_harvester.name", "Colheitadeira Celeste");
        CANONICAL_NAMES.put("tile.star_quarry.name", "Pedreira Estelar (Básico)");
        CANONICAL_NAMES.put("tile.star_forge.name", "Forja Estelar");
        CANONICAL_NAMES.put("tile.star_anvil.name", "Bigorna Estelar");
        CANONICAL_NAMES.put("tile.focus_pylon.name", "Pilar de Foco");
        CANONICAL_NAMES.put("tile.calculator_controller.name", "Controlador de Rede");
        CANONICAL_NAMES.put("item.pattern_module.name", "Módulo de Padrão Personalizado");
        CANONICAL_NAMES.put("item.routing_module.name", "Módulo de Roteamento");
        CANONICAL_NAMES.put("item.supply_module.name", "Módulo de Abastecimento");
        CANONICAL_NAMES.put("item.forge_overclock.name", "Acelerador da Forja");
        CANONICAL_NAMES.put("item.forge_regulator.name", "Regulador da Forja");
        CANONICAL_NAMES.put("item.star_chart.name", "Carta Celeste");
        CANONICAL_NAMES.put("item.quarry_survey_tool.name", "Ferramenta de Medição da Pedreira");
        CANONICAL_NAMES.put("item.chronon.name", "Chronon");
        CANONICAL_NAMES.put("scc.gui.chart.title", "Carta Celeste");
        CANONICAL_NAMES.put("scc.gui.harvester.title", "Colheitadeira Celeste");
        CANONICAL_NAMES.put("tile.stellar_cradle.name", "Berço Estelar");
        CANONICAL_NAMES.put("tile.confinement_coil.name", "Bobina de Contenção");
        CANONICAL_NAMES.put("tile.cradle_deck.name", "Deck do Berço");
        CANONICAL_NAMES.put("tile.cradle_obelisk.name", "Obelisco do Berço");
        CANONICAL_NAMES.put("tile.mini_sun.name", "Mini-Sol");
        CANONICAL_NAMES.put("scc.gui.cradle.title", "Berço Estelar");
    }

    private static final String[] FORBIDDEN_LEFTOVERS = { "Processing Calculator", "Stellar Gear",
        "Just Transformation Calculator", "Sky Harvester", "Star Quarry", "Star Forge", "Calculation Crafter",
        "Carta Estelar", "Ferramenta de Levantamento", "Malha da Calculadora", "Pináculo da Calculadora",
        "Colheitadeira do Céu", "Módulo de Suprimento", "Suprimento Personalizado", "Calculadora de Fabricação",
        "buffer", "Buffer" };

    @Test
    void allLanguagePairsExistInAutoLoadedOrKnownLoaderFolders() throws Exception {
        Path assets = moduleRoot().resolve("src/main/resources/assets");
        Map<String, LanguagePair> pairs = loadPairs(assets);
        for (String expected : EXPECTED_DOMAINS) {
            assertTrue(pairs.containsKey(expected), "missing language pair " + expected);
        }
        for (String dir : pairs.keySet()) {
            boolean autoLoaded = dir.endsWith("/lang") || "lang".equals(dir);
            boolean gearLoader = "scc_unofficial/gear_lang".equals(dir);
            assertTrue(
                autoLoaded || gearLoader,
                "language folder is neither under lang/ nor loaded by GearLang: " + dir);
        }
    }

    @Test
    void filesAreUtf8WithoutBomAndHaveWellFormedUniqueKeys() throws Exception {
        Path assets = moduleRoot().resolve("src/main/resources/assets");
        Map<String, LanguagePair> pairs = loadPairs(assets);
        for (LanguagePair pair : pairs.values()) {
            checkFile(pair.english);
            checkFile(pair.portuguese);
        }
    }

    @Test
    void everyTextOfBothLanguagesFormatsWithoutFormatError() throws Exception {
        Map<String, LanguagePair> pairs = loadPairs(moduleRoot().resolve("src/main/resources/assets"));
        List<String> broken = new ArrayList<String>();
        for (Map.Entry<String, LanguagePair> entry : pairs.entrySet()) {
            checkFormats(broken, entry.getKey() + "/en_US", entry.getValue().english.values);
            checkFormats(broken, entry.getKey() + "/pt_BR", entry.getValue().portuguese.values);
        }
        assertTrue(
            broken.isEmpty(),
            "language texts that produce 'Format error' when formatted with fitting arguments: " + broken);
    }

    private static void checkFormats(List<String> broken, String where, Map<String, String> values) {
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String text = entry.getValue();
            String formatted;
            try {
                formatted = String.format(Locale.ROOT, text, formatArguments(text));
            } catch (java.util.IllegalFormatException e) {
                formatted = "Format error: " + text;
            }
            if (formatted.startsWith("Format error:")) {
                broken.add(where + " " + entry.getKey() + " = " + text);
            }
        }
    }

    private static Object[] formatArguments(String text) {
        List<Object> sequential = new ArrayList<Object>();
        Map<Integer, Object> positional = new java.util.TreeMap<Integer, Object>();
        int maxIndex = 0;
        int next = 0;
        Matcher matcher = FORMAT_PATTERN.matcher(text);
        while (matcher.find()) {
            String spec = matcher.group();
            if ("%%".equals(spec)) {
                continue;
            }
            Matcher position = Pattern.compile("^%(\\d+)\\$")
                .matcher(spec);
            boolean isPositional = position.find();
            int index = isPositional ? Integer.parseInt(position.group(1)) - 1 : next++;
            maxIndex = Math.max(maxIndex, index + 1);
            String conversion = spec.substring(spec.length() - 1);
            Object value;
            if ("d".equals(conversion) || "i".equals(conversion)) {
                value = Integer.valueOf(1);
            } else if ("f".equals(conversion)) {
                value = Double.valueOf(1.0D);
            } else {
                value = "1";
            }
            if (isPositional) {
                positional.put(Integer.valueOf(index), value);
            } else {
                sequential.add(value);
            }
        }
        int sequentialAt = 0;
        Object[] args = new Object[maxIndex];
        for (int i = 0; i < args.length; i++) {
            Object positioned = positional.get(Integer.valueOf(i));
            if (positioned != null) {
                args[i] = positioned;
            } else if (sequentialAt < sequential.size()) {
                args[i] = sequential.get(sequentialAt++);
            } else {
                args[i] = "1";
            }
        }
        return args;
    }

    @Test
    void englishAndPortugueseHaveSameKeysInBothDirectionsAndSamePlaceholders() throws Exception {
        Map<String, LanguagePair> pairs = loadPairs(moduleRoot().resolve("src/main/resources/assets"));
        for (Map.Entry<String, LanguagePair> entry : pairs.entrySet()) {
            LanguagePair pair = entry.getValue();
            Set<String> english = pair.english.values.keySet();
            Set<String> portuguese = pair.portuguese.values.keySet();
            Set<String> missingPt = new LinkedHashSet<String>(english);
            missingPt.removeAll(portuguese);
            Set<String> missingEn = new LinkedHashSet<String>(portuguese);
            missingEn.removeAll(english);
            assertTrue(missingPt.isEmpty(), entry.getKey() + " missing pt_BR keys: " + missingPt);
            assertTrue(missingEn.isEmpty(), entry.getKey() + " missing en_US keys: " + missingEn);
            for (String key : english) {
                String en = pair.english.values.get(key);
                String pt = pair.portuguese.values.get(key);
                assertEquals(
                    placeholders(en),
                    placeholders(pt),
                    entry.getKey() + " placeholder mismatch for " + key + "\n  en: " + en + "\n  pt: " + pt);
            }
        }
    }

    @Test
    void duplicateKeysAcrossFilesNeverDisagreeWithinALanguage() throws Exception {
        Map<String, LanguagePair> pairs = loadPairs(moduleRoot().resolve("src/main/resources/assets"));
        Map<String, String> enValues = new HashMap<String, String>();
        Map<String, String> enWhere = new HashMap<String, String>();
        Map<String, String> ptValues = new HashMap<String, String>();
        Map<String, String> ptWhere = new HashMap<String, String>();
        for (Map.Entry<String, LanguagePair> entry : pairs.entrySet()) {
            for (Map.Entry<String, String> keyValue : entry.getValue().english.values.entrySet()) {
                checkDuplicate(
                    entry.getKey() + "/en_US.lang",
                    keyValue.getKey(),
                    keyValue.getValue(),
                    enValues,
                    enWhere);
            }
            for (Map.Entry<String, String> keyValue : entry.getValue().portuguese.values.entrySet()) {
                checkDuplicate(
                    entry.getKey() + "/pt_BR.lang",
                    keyValue.getKey(),
                    keyValue.getValue(),
                    ptValues,
                    ptWhere);
            }
        }
    }

    @Test
    void portugueseHasNoEnglishLeftoversAndUsesTheChosenNames() throws Exception {
        Map<String, LanguagePair> pairs = loadPairs(moduleRoot().resolve("src/main/resources/assets"));
        Map<String, String> en = merged(pairs, true);
        Map<String, String> pt = merged(pairs, false);
        List<String> unexpectedEquals = new ArrayList<String>();
        for (Map.Entry<String, String> entry : pt.entrySet()) {
            String key = entry.getKey();
            String ptValue = entry.getValue();
            String enValue = en.get(key);
            assertFalse(
                ptValue.trim()
                    .isEmpty(),
                "empty pt_BR value for " + key);
            if (ptValue.equals(enValue)) {
                String reason = ALLOWED_EQUAL.get(key);
                if (reason == null || reason.trim()
                    .isEmpty()) {
                    unexpectedEquals.add(key + " = " + ptValue);
                }
            }
            for (String leftover : FORBIDDEN_LEFTOVERS) {
                assertFalse(
                    ptValue.contains(leftover),
                    "Portuguese value still contains English/legacy text '" + leftover
                        + "' at "
                        + key
                        + ": "
                        + ptValue);
            }
        }
        assertTrue(
            unexpectedEquals.isEmpty(),
            "pt_BR values still equal English and need translation or a documented exception: " + unexpectedEquals);
        for (Map.Entry<String, String> allowed : ALLOWED_EQUAL.entrySet()) {
            String key = allowed.getKey();
            assertTrue(en.containsKey(key) && pt.containsKey(key), "stale allow-list key " + key);
            assertEquals(en.get(key), pt.get(key), "allow-list key no longer equal: " + key);
        }
        for (Map.Entry<String, String> canonical : CANONICAL_NAMES.entrySet()) {
            String key = canonical.getKey();
            assertTrue(en.containsKey(key), "missing canonical key " + key);
            assertEquals(canonical.getValue(), pt.get(key), "wrong Portuguese name for " + key);
        }
    }

    @Test
    void everyKeyReferencedInJavaExistsInBothLanguagesAndDynamicPrefixesAreBacked() throws Exception {
        Path assets = moduleRoot().resolve("src/main/resources/assets");
        Path javaRoot = moduleRoot().resolve("src/main/java");
        assertTrue(Files.isDirectory(javaRoot), "Java source folder not found: " + javaRoot);
        Map<String, String> en = merged(loadPairs(assets), true);
        Map<String, String> pt = merged(loadPairs(assets), false);
        Set<String> missingEn = new LinkedHashSet<String>();
        Set<String> missingPt = new LinkedHashSet<String>();
        Set<String> unknownDynamic = new LinkedHashSet<String>();
        Set<String> vanillaKeys = new LinkedHashSet<String>(Arrays.asList("container.chestDouble", "gui.button.click"));
        Set<String> dynamicPrefixes = new LinkedHashSet<String>();
        List<Path> javaFiles = new ArrayList<Path>();
        try (Stream<Path> walk = Files.walk(javaRoot)) {
            walk.filter(
                path -> path.toString()
                    .endsWith(".java"))
                .forEach(javaFiles::add);
        }
        Collections.sort(javaFiles);
        for (Path file : javaFiles) {
            String source = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            Matcher matcher = JAVA_STRING.matcher(source);
            while (matcher.find()) {
                String raw = matcher.group(1);
                String candidate = unescapeJava(raw);
                if ("gui.recipe".equals(candidate) || "gui.usage".equals(candidate)) {
                    continue; // names of NEI's key bindings, not texts
                }
                if (!looksLikeKey(candidate) || vanillaKeys.contains(candidate)) {
                    continue;
                }
                if (candidate.endsWith(".") || candidate.endsWith("_")
                    || "scc.".equals(candidate)
                    || "scc_".equals(candidate)) {
                    dynamicPrefixes.add(candidate);
                    boolean anyEn = hasPrefix(en.keySet(), candidate);
                    boolean anyPt = hasPrefix(pt.keySet(), candidate);
                    if (!anyEn || !anyPt) {
                        unknownDynamic.add(candidate + " (" + file.getFileName() + ")");
                    }
                    continue;
                }
                if (!en.containsKey(candidate)) {
                    missingEn.add(candidate + " (" + file.getFileName() + ")");
                }
                if (!pt.containsKey(candidate)) {
                    missingPt.add(candidate + " (" + file.getFileName() + ")");
                }
            }
        }
        assertTrue(missingEn.isEmpty(), "Java key literals missing from en_US.lang: " + missingEn);
        assertTrue(missingPt.isEmpty(), "Java key literals missing from pt_BR.lang: " + missingPt);
        assertTrue(unknownDynamic.isEmpty(), "dynamic key prefixes without any language key: " + unknownDynamic);
        assertTrue(
            dynamicPrefixes.contains("scc.tier.") && dynamicPrefixes.contains("scc_processing.state."),
            "source scan did not find the expected dynamic prefixes");
    }

    @Test
    void generatedDynamicKeyFamiliesCoverAllRuntimeValues() throws Exception {
        Map<String, LanguagePair> pairs = loadPairs(moduleRoot().resolve("src/main/resources/assets"));
        Map<String, String> en = merged(pairs, true);
        Map<String, String> pt = merged(pairs, false);
        List<String> missing = new ArrayList<String>();
        for (SccTier tier : SccTier.values()) {
            require(missing, en, pt, "scc.tier." + tier.id());
            require(missing, en, pt, "scc.tier.short." + tier.id());
            require(missing, en, pt, "scc.gear.tier." + tier.id());
            if (tier != SccTier.BASIC) {
                require(missing, en, pt, "item.star_core_" + tier.id() + ".name");
            }
        }
        for (SkyObject object : SkyObject.values()) {
            require(missing, en, pt, "scc.sky." + object.id());
            require(missing, en, pt, "scc.gui.harvester.hint." + object.id());
        }
        requireFamily(missing, en, pt, "scc.gui.harvester.bonus.", "conjunction");
        for (QuarryCardItem.Kind kind : QuarryCardItem.Kind.values()) {
            require(missing, en, pt, "scc.tip.quarry_card." + kind.id);
        }
        for (TerminalCategory category : TerminalCategory.values()) {
            require(missing, en, pt, "scc.gui.terminal.category." + category.id());
        }
        for (TerminalSearch.SortMode mode : TerminalSearch.SortMode.values()) {
            require(missing, en, pt, mode.labelKey());
        }
        for (StellarModule module : StellarModule.values()) {
            require(missing, en, pt, "scc.module." + module.id);
            require(missing, en, pt, "scc.module." + module.id + ".desc");
            if (en.containsKey("scc.module." + module.id + ".effect")) {
                require(missing, en, pt, "scc.module." + module.id + ".effect");
            }
        }
        for (GearEffect effect : GearEffect.values()) {
            require(missing, en, pt, "scc.gear.effect." + effect.id);
            require(missing, en, pt, "scc.gear.effect." + effect.id + ".desc");
        }
        for (GearEffect.Kind kind : GearEffect.Kind.values()) {
            require(missing, en, pt, "scc.gear.core." + kind.key());
        }
        for (ConnectorState.Flow flow : ConnectorState.Flow.values()) {
            require(missing, en, pt, "scc.gui.connector.flow." + flow.id());
        }
        for (ProcessingEngine.Status status : ProcessingEngine.Status.values()) {
            require(
                missing,
                en,
                pt,
                "scc_processing.state." + status.name()
                    .toLowerCase(Locale.ROOT));
        }
        require(missing, en, pt, "scc.power.group.cables");
        require(missing, en, pt, "scc.power.group.storage");
        require(missing, en, pt, "scc.power.group.machines");
        require(missing, en, pt, "scc.power.group.other");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.upgrade.group.",
            "advanced",
            "breaking",
            "crafter",
            "custom",
            "distributor",
            "fluid_storage",
            "item_storage",
            "other",
            "other_storage",
            "processing",
            "transfer");
        requireFamily(
            missing,
            en,
            pt,
            "scc.job.status.",
            "empty",
            "failed",
            "missing",
            "nomatch",
            "recipe",
            "start",
            "storagefull",
            "waiting");
        requireFamily(missing, en, pt, "scc.gui.forge.event.", "collapse", "supernova");
        for (String slot : new String[] { "matter", "output", "overclock", "regulator", "work" }) {
            require(missing, en, pt, "scc.gui.forge.slot." + slot);
            require(missing, en, pt, "scc.gui.forge.slot." + slot + ".tip");
        }
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.forge.state.",
            "blocked",
            "charging",
            "full",
            "idle",
            "incomplete",
            "nomatter",
            "nonetwork",
            "nopower",
            "nopylon");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.harvester.bonus.",
            "conjunction",
            "neutron_star",
            "singularity",
            "yellow_star");
        for (int i = 0; i < 8; i++) {
            require(missing, en, pt, "scc.gui.harvester.moon." + i);
        }
        require(missing, en, pt, "scc.gui.harvester.moon.tip");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.harvester.state.",
            "blind",
            "full",
            "harvesting",
            "incomplete",
            "lowpower",
            "nodim",
            "nolens",
            "nonetwork",
            "nopower",
            "nosky",
            "photonoff",
            "photons",
            "powerfull",
            "rain");
        for (int i = 0; i < 4; i++) {
            require(missing, en, pt, "scc.gear.ui.bow.targets." + i);
            require(missing, en, pt, "scc.gear.ui.wings.boost." + i);
        }
        require(missing, en, pt, "scc.gear.ui.bow.targets.tip");
        require(missing, en, pt, "scc.gear.ui.wings.boost.tip");
        requireFamily(
            missing,
            en,
            pt,
            "scc.module.part.",
            "blade",
            "boots",
            "bow",
            "chestplate",
            "drill",
            "helmet",
            "leggings");
        requireFamily(
            missing,
            en,
            pt,
            "scc.module.cost.",
            "arrow",
            "block",
            "breath",
            "crit",
            "cure",
            "free",
            "heal",
            "hit",
            "jump",
            "light",
            "sec",
            "water");
        requireFamily(missing, en, pt, "scc.gui.connector.flow.", "both", "export", "import", "tip", "title");
        requireFamily(missing, en, pt, "scc.gui.constructor.mode.", "drop", "place", "tip", "title");
        requireFamily(missing, en, pt, "scc.gui.constructor.order.", "first", "random", "round", "tip", "title");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.destructor.status.",
            "filtered",
            "full",
            "idle",
            "idle.facing",
            "inventory",
            "offline",
            "own",
            "protected",
            "redstone",
            "spent",
            "tool",
            "unbreakable",
            "working");
        requireFamily(missing, en, pt, "scc.gui.monitor.status.", "busy", "cold", "idle", "nomachine");
        for (int i = 0; i < 6; i++) {
            require(missing, en, pt, "scc.gui.quarry.f." + i);
            require(missing, en, pt, "scc.gui.quarry.f." + i + ".tip");
        }
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.quarry.st.",
            "done",
            "donefilled",
            "filling",
            "full",
            "idle",
            "nofill",
            "nopower",
            "orbital",
            "paused",
            "redstone",
            "unloaded",
            "working");
        requireFamily(missing, en, pt, "scc.gui.redstone.state.", "0", "1", "2");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.requester.state.",
            "jobfailed",
            "low",
            "missing",
            "noplanner",
            "norecipe",
            "noterminal",
            "off",
            "ok",
            "order",
            "wait");
        requireFamily(missing, en, pt, "scc.gui.sides.tab.", "0", "1", "2", "nomek", "tip");
        requireFamily(missing, en, pt, "scc.gui.transfer.mode.", "0", "1", "2", "tip", "title");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.transfer.state.",
            "idle",
            "noenergy",
            "noenergyin",
            "nomatch",
            "nostorage",
            "notarget",
            "offline",
            "ordering",
            "protected",
            "redstone",
            "storagefull",
            "targetfull",
            "working");
        requireFamily(missing, en, pt, "scc.sort.", "amount", "id", "mod", "name", "recent", "tip");
        requireFamily(missing, en, pt, "scc.msg.upgrade.net.halt.", "failed", "missing", "nocraft", "noplanner");
        requireFamily(missing, en, pt, "scc_processing.gui.lock.", "empty", "off", "redstone", "result", "tip");
        requireFamily(
            missing,
            en,
            pt,
            "scc_processing.tip.",
            "pattern_module",
            "processing_calculator",
            "routing_module",
            "supply_module",
            "wall_processing_calculator");
        requireFamily(
            missing,
            en,
            pt,
            "scc.tip.quarry_card.",
            "cost",
            "orbital_cost",
            "filter.empty",
            "filter.black",
            "filter.white");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.cradle.stage.",
            "black_hole",
            "blue_giant",
            "collapse",
            "empty",
            "igniting",
            "pulsar",
            "red_dwarf",
            "supernova",
            "yellow_star");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.cradle.about.",
            "black_hole",
            "blue_giant",
            "collapse",
            "empty",
            "igniting",
            "pulsar",
            "red_dwarf",
            "supernova",
            "yellow_star");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.cradle.next.",
            "black_hole",
            "blue_giant",
            "collapse",
            "empty",
            "igniting",
            "pulsar",
            "red_dwarf",
            "supernova",
            "yellow_star");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.cradle.state.",
            "barrier",
            "blocked",
            "blocked.great",
            "burning",
            "collapse",
            "feeding",
            "hungry",
            "igniting",
            "incomplete",
            "incomplete.great",
            "incomplete.overlap",
            "nofilter",
            "nopower",
            "noseed",
            "pulsing",
            "supernova");
        requireFamily(
            missing,
            en,
            pt,
            "scc.gui.cradle.keep.short.",
            "barrier",
            "missing",
            "offline",
            "ordered",
            "pulled",
            "ready");
        requireFamily(missing, en, pt, "scc.gui.cradle.food.", "busy", "full", "idle", "missing", "ordered", "stocked");
        for (String slot : new String[] { "matter", "output", "seed" }) {
            require(missing, en, pt, "scc.gui.cradle.slot." + slot);
            require(missing, en, pt, "scc.gui.cradle.slot." + slot + ".tip");
        }
        assertTrue(missing.isEmpty(), "generated dynamic keys missing from languages: " + missing);
    }

    @Test
    void localizedEncodingKeepsLegacyTextAndRoundTripsArguments() {
        assertFalse(Localized.isKey("power = off"));
        assertFalse(Localized.isKey(null));
        assertEquals("plain", Localized.keyOf("plain"));
        String encoded = Localized.key("scc.test.msg", Integer.valueOf(7), "iron");
        assertTrue(Localized.isKey(encoded));
        assertEquals("scc.test.msg", Localized.keyOf(encoded));
        assertEquals(Arrays.asList("7", "iron"), Arrays.asList(Localized.argsOf(encoded)));
    }

    private static final class LangFile {

        final Path path;
        final Map<String, String> values = new LinkedHashMap<String, String>();

        LangFile(Path path) {
            this.path = path;
        }
    }

    private static final class LanguagePair {

        final LangFile english;
        final LangFile portuguese;

        LanguagePair(LangFile english, LangFile portuguese) {
            this.english = english;
            this.portuguese = portuguese;
        }
    }

    private static Path moduleRoot() {
        Path direct = Paths.get("")
            .toAbsolutePath();
        if (Files.isDirectory(direct.resolve("src/main/resources/assets"))) {
            return direct;
        }
        Path nested = direct.resolve("versions/1.7.10");
        if (Files.isDirectory(nested.resolve("src/main/resources/assets"))) {
            return nested;
        }
        throw new IllegalStateException("Cannot find module root from " + direct);
    }

    private static Map<String, LanguagePair> loadPairs(Path assets) throws IOException {
        Map<String, LanguagePair> pairs = new LinkedHashMap<String, LanguagePair>();
        List<Path> dirs = new ArrayList<Path>();
        try (Stream<Path> walk = Files.walk(assets)) {
            walk.filter(Files::isDirectory)
                .forEach(dirs::add);
        }
        Collections.sort(dirs);
        for (Path dir : dirs) {
            Path en = dir.resolve("en_US.lang");
            Path pt = dir.resolve("pt_BR.lang");
            if (!Files.exists(en) && !Files.exists(pt)) {
                continue;
            }
            String domain = assets.relativize(dir)
                .toString()
                .replace('\\', '/');
            assertTrue(Files.exists(en), "missing en_US.lang in " + domain);
            assertTrue(Files.exists(pt), "missing pt_BR.lang in " + domain);
            LangFile english = parse(en);
            LangFile portuguese = parse(pt);
            pairs.put(domain, new LanguagePair(english, portuguese));
        }
        return pairs;
    }

    private static LangFile parse(Path file) throws IOException {
        byte[] raw = Files.readAllBytes(file);
        LangFile parsed = new LangFile(file);
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(raw))
                .toString();
        } catch (CharacterCodingException e) {
            throw new AssertionError("not valid UTF-8: " + file, e);
        }
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int lineNumber = i + 1;
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            assertFalse(
                line.trim()
                    .isEmpty(),
                "blank padded line " + lineNumber + " in " + file);
            assertEquals(line.trim(), line, "leading/trailing whitespace at " + file + ":" + lineNumber);
            int eq = line.indexOf('=');
            assertTrue(eq > 0, "malformed line without key=value at " + file + ":" + lineNumber);
            String key = line.substring(0, eq);
            String value = line.substring(eq + 1);
            assertTrue(
                KEY_PATTERN.matcher(key)
                    .matches(),
                "bad key '" + key + "' at " + file + ":" + lineNumber);
            assertFalse(
                value.trim()
                    .isEmpty(),
                "empty value for " + key + " at " + file + ":" + lineNumber);
            assertFalse(parsed.values.containsKey(key), "duplicate key " + key + " in " + file + ":" + lineNumber);
            parsed.values.put(key, value);
        }
        return parsed;
    }

    private static void checkFile(LangFile file) throws IOException {
        byte[] raw = Files.readAllBytes(file.path);
        assertFalse(
            raw.length >= 3 && (raw[0] & 0xff) == 0xef && (raw[1] & 0xff) == 0xbb && (raw[2] & 0xff) == 0xbf,
            "UTF-8 BOM in " + file.path);
        for (int i = 0; i < raw.length; i++) {
            assertFalse(raw[i] == '\r', "CR/CRLF line ending in " + file.path);
        }
        assertFalse(file.values.isEmpty(), "no keys parsed from " + file.path);
    }

    private static List<String> placeholders(String text) {
        List<String> found = new ArrayList<String>();
        Matcher matcher = FORMAT_PATTERN.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group());
        }
        return found;
    }

    private static void checkDuplicate(String where, String key, String value, Map<String, String> values,
        Map<String, String> origins) {
        String previous = values.get(key);
        if (previous == null) {
            values.put(key, value);
            origins.put(key, where);
            return;
        }
        assertEquals(previous, value, "conflicting duplicate key " + key + " in " + where + " and " + origins.get(key));
    }

    private static Map<String, String> merged(Map<String, LanguagePair> pairs, boolean english) {
        Map<String, String> values = new LinkedHashMap<String, String>();
        for (LanguagePair pair : pairs.values()) {
            values.putAll(english ? pair.english.values : pair.portuguese.values);
        }
        return values;
    }

    private static boolean looksLikeKey(String candidate) {
        if (candidate == null || candidate.isEmpty() || !candidate.contains(".")) {
            return false;
        }
        if (!(candidate.startsWith("scc.") || candidate.startsWith("scc_processing.")
            || candidate.startsWith("scc_order.")
            || candidate.startsWith("scc_parts.")
            || candidate.startsWith("block.")
            || candidate.startsWith("tile.")
            || candidate.startsWith("item.")
            || candidate.startsWith("container.")
            || candidate.startsWith("gui.")
            || candidate.startsWith("subtitles.")
            || candidate.startsWith("itemGroup."))) {
            return false;
        }
        return KEY_PATTERN.matcher(candidate)
            .matches();
    }

    private static String unescapeJava(String raw) {
        if (raw.indexOf('\\') < 0) {
            return raw;
        }
        return raw.replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\n", "\n")
            .replace("\\t", "\t");
    }

    private static boolean hasPrefix(Set<String> keys, String prefix) {
        for (String key : keys) {
            if (key.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static void require(List<String> missing, Map<String, String> en, Map<String, String> pt, String key) {
        if (!en.containsKey(key) || !pt.containsKey(key)) {
            missing.add(key);
        }
    }

    private static void requireFamily(List<String> missing, Map<String, String> en, Map<String, String> pt,
        String prefix, String... suffixes) {
        for (String suffix : suffixes) {
            require(missing, en, pt, prefix + suffix);
        }
    }
}
