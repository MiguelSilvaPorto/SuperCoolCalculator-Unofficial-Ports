/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Compact recipe information sent from the server to the Recipe route editor, adapted from
 * Super Cool Calculator 1.7.3 (MIT, XxRonaldxX), client/screen/LogicEditorScreen.java
 * (SccRecipe / recipe cards) and calc/RecipeBook.java. 1.7.10 uses CraftRecipe / ItemKey.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.miguelsilvaporto.sccport.craft.CraftRecipe;
import io.github.miguelsilvaporto.sccport.craft.Ingredient;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

/** Encoding of known recipes for the route editor; lines of tab-separated fields. */
public final class LogicRouteInfo {

    private static final int MAX_RECIPES = 64;
    private static final int MAX_LINE = 2048;

    private LogicRouteInfo() {}

    /** One known recipe as shown in the route editor. */
    public static final class Recipe {

        private final String id;
        private final LogicItemKey output;
        private final int outputCount;
        private final String category;
        private final List<LogicItemKey> inputs;
        private final List<Integer> counts;

        public Recipe(String id, LogicItemKey output, int outputCount, String category, List<LogicItemKey> inputs,
            List<Integer> counts) {
            this.id = id == null ? "" : id;
            this.output = output;
            this.outputCount = Math.max(1, Math.min(4096, outputCount));
            this.category = category == null ? "" : category;
            this.inputs = inputs == null ? new ArrayList<LogicItemKey>() : new ArrayList<LogicItemKey>(inputs);
            this.counts = counts == null ? new ArrayList<Integer>() : new ArrayList<Integer>(counts);
        }

        public String id() {
            return id;
        }

        public LogicItemKey output() {
            return output;
        }

        public int outputCount() {
            return outputCount;
        }

        public String category() {
            return category;
        }

        public List<LogicItemKey> inputs() {
            return Collections.unmodifiableList(inputs);
        }

        public List<Integer> counts() {
            return Collections.unmodifiableList(counts);
        }

        public boolean uses(LogicItemKey key) {
            if (key == null) {
                return true;
            }
            if (key.equals(output)) {
                return true;
            }
            for (LogicItemKey input : inputs) {
                if (key.equals(input)) {
                    return true;
                }
            }
            return false;
        }

        public String encode() {
            StringBuilder out = new StringBuilder();
            out.append(clean(id))
                .append('\t')
                .append(output == null ? "" : output.encode())
                .append('\t')
                .append(outputCount)
                .append('\t')
                .append(clean(category));
            for (int i = 0; i < inputs.size() && i < counts.size(); i++) {
                LogicItemKey input = inputs.get(i);
                Integer count = counts.get(i);
                if (input == null || count == null) {
                    continue;
                }
                out.append('\t')
                    .append(clean(input.encode()))
                    .append('=')
                    .append(Math.max(1, Math.min(4096, count.intValue())));
            }
            return out.toString();
        }

        public static Recipe decode(String line) {
            if (line == null || line.isEmpty() || line.length() > MAX_LINE) {
                return null;
            }
            String[] fields = line.split("\t", -1);
            if (fields.length < 4) {
                return null;
            }
            try {
                String id = unescape(fields[0]);
                LogicItemKey output = LogicItemKey.decode(fields[1]);
                int count = Integer.parseInt(fields[2]);
                String category = unescape(fields[3]);
                Map<String, Integer> grouped = new LinkedHashMap<String, Integer>();
                Map<String, LogicItemKey> keys = new LinkedHashMap<String, LogicItemKey>();
                for (int i = 4; i < fields.length; i++) {
                    int eq = fields[i].lastIndexOf('=');
                    if (eq <= 0) {
                        continue;
                    }
                    LogicItemKey input = LogicItemKey.decode(fields[i].substring(0, eq));
                    int amount;
                    try {
                        amount = Integer.parseInt(fields[i].substring(eq + 1));
                    } catch (NumberFormatException exception) {
                        continue;
                    }
                    if (input == null || amount <= 0) {
                        continue;
                    }
                    String key = input.encode();
                    Integer current = grouped.get(key);
                    int total = Math.min(4096, (current == null ? 0 : current.intValue()) + Math.min(4096, amount));
                    grouped.put(key, Integer.valueOf(total));
                    keys.put(key, input);
                }
                List<LogicItemKey> inputs = new ArrayList<LogicItemKey>();
                List<Integer> counts = new ArrayList<Integer>();
                for (Map.Entry<String, Integer> entry : grouped.entrySet()) {
                    inputs.add(keys.get(entry.getKey()));
                    counts.add(entry.getValue());
                }
                if (output == null || id.isEmpty()) {
                    return null;
                }
                return new Recipe(id, output, count, category, inputs, counts);
            } catch (RuntimeException exception) {
                return null;
            }
        }
    }

    /** Builds a route recipe row from a port recipe, or null when it cannot be shown. */
    public static Recipe of(CraftRecipe recipe) {
        if (recipe == null || recipe.getId() == null
            || recipe.getId()
                .isEmpty()) {
            return null;
        }
        ItemKey key = recipe.getOutputKey();
        LogicItemKey output = LogicItemKey.ofItem(key);
        if (output == null || !output.isItem()) {
            return null;
        }
        Map<String, Integer> grouped = new LinkedHashMap<String, Integer>();
        Map<String, LogicItemKey> keys = new LinkedHashMap<String, LogicItemKey>();
        List<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients != null) {
            for (Ingredient ingredient : ingredients) {
                if (ingredient == null) {
                    continue;
                }
                List<net.minecraft.item.ItemStack> accepted = ingredient.getAccepted();
                if (accepted == null || accepted.isEmpty()) {
                    continue;
                }
                LogicItemKey input = LogicItemKey.ofStack(accepted.get(0));
                if (input == null || !input.isItem()) {
                    continue;
                }
                String encoded = input.encode();
                Integer current = grouped.get(encoded);
                int total = Math.min(4096, (current == null ? 0 : current.intValue()) + 1);
                grouped.put(encoded, Integer.valueOf(total));
                keys.put(encoded, input);
            }
        }
        List<LogicItemKey> inputs = new ArrayList<LogicItemKey>();
        List<Integer> counts = new ArrayList<Integer>();
        for (Map.Entry<String, Integer> entry : grouped.entrySet()) {
            inputs.add(keys.get(entry.getKey()));
            counts.add(entry.getValue());
        }
        String category = recipe.getMachineType() == null ? "" : recipe.getMachineType();
        return new Recipe(recipe.getId(), output, recipe.getOutputCount(), category, inputs, counts);
    }

    public static String encodeList(List<Recipe> recipes) {
        StringBuilder out = new StringBuilder();
        if (recipes == null) {
            return "";
        }
        int count = 0;
        for (Recipe recipe : recipes) {
            if (recipe == null) {
                continue;
            }
            if (count++ >= MAX_RECIPES) {
                break;
            }
            String line = recipe.encode();
            if (line.length() > MAX_LINE) {
                continue;
            }
            if (out.length() > 0) {
                out.append('\n');
            }
            out.append(line);
        }
        return out.toString();
    }

    public static List<Recipe> decodeList(String text) {
        List<Recipe> result = new ArrayList<Recipe>();
        if (text == null || text.isEmpty()) {
            return result;
        }
        for (String line : text.split("\n")) {
            if (result.size() >= MAX_RECIPES) {
                break;
            }
            Recipe recipe = Recipe.decode(line);
            if (recipe != null) {
                result.add(recipe);
            }
        }
        return result;
    }

    private static String clean(String text) {
        if (text == null) {
            return "";
        }
        return text.replace('\t', ' ')
            .replace('\n', ' ')
            .replace('\r', ' ');
    }

    private static String unescape(String text) {
        return text == null ? "" : text.trim();
    }
}
