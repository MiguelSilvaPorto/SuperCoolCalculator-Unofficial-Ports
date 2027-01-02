/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Loader of the original 1.7.3 item models (MIT, XxRonaldxX), x/assets/scc/models/item:
 * parents, texture variables, elements with uv/rotation/rescale/shade, composite children,
 * separate transforms, display transforms and overrides. Parsed once per resource load.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.itemmodel;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Baked model library of the port items that use the original item models. */
public final class ModelLibrary {

    private static final String COMPOSITE_LOADER = "neoforge:composite";
    private static final String SEPARATE_LOADER = "neoforge:separate_transforms";
    private static final String GENERATED_PARENT = "minecraft:item/generated";
    private static final String HANDHELD_PARENT = "minecraft:item/handheld";

    private static final String[] FACE_NAMES = { "down", "up", "north", "south", "west", "east" };
    private static final int[][][] FACE_CORNERS = {
        // down, up, north, south, west, east (FaceInfo order of Minecraft)
        { { 0, 0, 1 }, { 0, 0, 0 }, { 1, 0, 0 }, { 1, 0, 1 } }, { { 0, 1, 0 }, { 0, 1, 1 }, { 1, 1, 1 }, { 1, 1, 0 } },
        { { 1, 1, 0 }, { 1, 0, 0 }, { 0, 0, 0 }, { 0, 1, 0 } }, { { 0, 1, 1 }, { 0, 0, 1 }, { 1, 0, 1 }, { 1, 1, 1 } },
        { { 0, 1, 0 }, { 0, 0, 0 }, { 0, 0, 1 }, { 0, 1, 1 } },
        { { 1, 1, 1 }, { 1, 0, 1 }, { 1, 0, 0 }, { 1, 1, 0 } } };
    private static final float[][] FACE_NORMALS = { { 0.0F, -1.0F, 0.0F }, { 0.0F, 1.0F, 0.0F }, { 0.0F, 0.0F, -1.0F },
        { 0.0F, 0.0F, 1.0F }, { -1.0F, 0.0F, 0.0F }, { 1.0F, 0.0F, 0.0F } };
    private static final float[] FACE_SHADE = { 0.5F, 1.0F, 0.8F, 0.8F, 0.6F, 0.6F };
    private static final float RESCALE_22_5 = (float) (1.0D / Math.cos(Math.toRadians(22.5D)) - 1.0D);
    private static final float RESCALE_45 = (float) (1.0D / Math.cos(Math.toRadians(45.0D)) - 1.0D);

    private final ModelResolver resolver;
    private final Map<String, ModelNode> roots = new LinkedHashMap<String, ModelNode>();
    private final Map<String, ModelNode> builtByPath = new HashMap<String, ModelNode>();
    private final Map<String, ModelNode> nodesByPath = new LinkedHashMap<String, ModelNode>();
    private final Map<String, JsonObject> rawByPath = new HashMap<String, JsonObject>();
    private final Set<String> building = new HashSet<String>();

    public ModelLibrary(ModelResolver resolver) {
        this(resolver, catalogRootPaths());
    }

    /** Builds only the named roots; used by tests with synthetic models. */
    public ModelLibrary(ModelResolver resolver, Collection<String> rootPaths) {
        if (resolver == null) {
            throw new IllegalArgumentException("resolver");
        }
        this.resolver = resolver;
        for (String rootPath : rootPaths) {
            ModelNode root = loadPath(normalizeRef(rootPath));
            roots.put(rootPath, root);
        }
    }

    private static Collection<String> catalogRootPaths() {
        String[] paths = new String[ItemModelCatalog.ALL.length];
        for (int i = 0; i < paths.length; i++) {
            paths[i] = ItemModelCatalog.ALL[i].rootPath;
        }
        return Arrays.asList(paths);
    }

    /** Every model path loaded by this library, without the {@code .json} suffix. */
    public Collection<String> loadedPaths() {
        return Collections.unmodifiableCollection(nodesByPath.keySet());
    }

    public ModelNode root(String path) {
        return roots.get(path);
    }

    public Collection<ModelNode> allNodes() {
        Map<ModelNode, Boolean> seen = new LinkedHashMap<ModelNode, Boolean>();
        for (ModelNode root : roots.values()) {
            for (ModelNode node : root.allNodes()) {
                seen.put(node, Boolean.TRUE);
            }
        }
        return Collections.unmodifiableCollection(seen.keySet());
    }

    /** Every concrete texture reference used by any catalog model, including overrides and views. */
    public Set<String> textures() {
        Set<String> out = new TreeSet<String>();
        for (ModelNode root : roots.values()) {
            root.collectTextures(out);
        }
        return out;
    }

    /** Resolves the override chain and the display-context view of a selected model. */
    public ModelNode select(ModelNode root, ModelPropertyValues values, int context) {
        if (root == null) {
            return null;
        }
        ModelNode current = root;
        for (int depth = 0; depth < 16; depth++) {
            ModelNode next = current;
            for (ModelOverride override : current.overrides) {
                if (values.matches(override.predicates)) {
                    next = override.target;
                }
            }
            if (next == current) {
                break;
            }
            current = next;
        }
        return current.resolveView(context);
    }

    private ModelNode loadPath(String path) {
        ModelNode existing = builtByPath.get(path);
        if (existing != null) {
            return existing;
        }
        if (!building.add(path)) {
            throw new IllegalStateException("model parent/override cycle at " + path);
        }
        try {
            JsonObject json = rawByPath.get(path);
            if (json == null) {
                try {
                    json = resolver.load(path);
                } catch (IOException e) {
                    throw new IllegalStateException("missing model " + path, e);
                }
                if (json == null) {
                    throw new IllegalStateException("missing model " + path);
                }
                rawByPath.put(path, json);
            }
            ModelNode node = buildObject(path, json, null, null);
            builtByPath.put(path, node);
            nodesByPath.put(path, node);
            return node;
        } finally {
            building.remove(path);
        }
    }

    private ModelNode buildInline(String label, JsonObject json, Map<String, String> fallbackRaw,
        Boolean fallbackFrontGui) {
        if (json == null) {
            throw new IllegalStateException("empty inline model " + label);
        }
        return buildObject(label, json, fallbackRaw, fallbackFrontGui);
    }

    private ModelNode buildObject(String label, JsonObject json, Map<String, String> fallbackRaw,
        Boolean fallbackFrontGui) {
        String loader = json.has("loader") && !json.get("loader")
            .isJsonNull() ? json.get("loader")
                .getAsString() : null;
        if (SEPARATE_LOADER.equals(loader)) {
            return buildSeparate(label, json, fallbackRaw, fallbackFrontGui);
        }
        if (COMPOSITE_LOADER.equals(loader)) {
            return buildComposite(label, json, fallbackRaw, fallbackFrontGui);
        }

        String parentRef = json.has("parent") && !json.get("parent")
            .isJsonNull() ? json.get("parent")
                .getAsString() : null;
        boolean generated = GENERATED_PARENT.equals(parentRef) || HANDHELD_PARENT.equals(parentRef);
        ModelNode parentNode = null;
        if (parentRef != null && !generated) {
            String parentPath = normalizeRef(parentRef);
            if (isPureParent(json)) {
                return loadPath(parentPath);
            }
            parentNode = loadPath(parentPath);
        }

        Map<String, String> rawTextures = new LinkedHashMap<String, String>();
        if (fallbackRaw != null) {
            rawTextures.putAll(fallbackRaw);
        }
        if (parentNode != null && parentNode.rawTextures != null) {
            rawTextures.putAll(parentNode.rawTextures);
        }
        Map<String, String> ownRaw = readTextures(json);
        rawTextures.putAll(ownRaw);
        Map<String, String> concrete = resolveTextures(rawTextures);

        if (generated) {
            ModelNode node = buildGenerated(label, concrete);
            node.rawTextures = rawTextures;
            return node;
        }

        boolean frontGui;
        if (json.has("gui_light") && !json.get("gui_light")
            .isJsonNull()) {
            frontGui = "front".equals(
                json.get("gui_light")
                    .getAsString());
        } else if (parentNode != null) {
            frontGui = parentNode.frontGui;
        } else if (fallbackFrontGui != null) {
            frontGui = fallbackFrontGui.booleanValue();
        } else {
            frontGui = false;
        }

        Map<String, DisplayTransform> display;
        if (json.has("display") && json.get("display")
            .isJsonObject()) {
            display = parseDisplay(json.getAsJsonObject("display"));
        } else if (parentNode != null) {
            display = parentNode.display;
        } else {
            display = Collections.emptyMap();
        }

        List<ModelOverride> overrides;
        if (json.has("overrides") && json.get("overrides")
            .isJsonArray()) {
            overrides = parseOverrides(json.getAsJsonArray("overrides"));
        } else if (parentNode != null) {
            overrides = parentNode.overrides;
        } else {
            overrides = Collections.emptyList();
        }

        JsonArray rawElementsEntry = null;
        boolean hasOwnElements = json.has("elements") && json.get("elements")
            .isJsonArray();
        if (hasOwnElements) {
            rawElementsEntry = json.getAsJsonArray("elements");
        } else if (parentNode != null && parentNode.rawElements != null) {
            rawElementsEntry = parentNode.rawElements;
        }

        boolean translucent = "minecraft:translucent".equals(
            json.has("render_type") && !json.get("render_type")
                .isJsonNull() ? json.get("render_type")
                    .getAsString() : null);
        List<ModelBatch> batches;
        if (hasOwnElements || rawElementsEntry != null) {
            batches = buildBatches(rawElementsEntry, concrete, translucent);
        } else if (parentNode != null && !parentNode.batches.isEmpty()) {
            batches = parentNode.batches;
        } else {
            batches = Collections.emptyList();
        }

        ModelNode node = ModelNode.regular(label, batches, display, frontGui, false, overrides);
        node.rawTextures = rawTextures;
        node.rawElements = rawElementsEntry;
        return node;
    }

    private ModelNode buildSeparate(String label, JsonObject json, Map<String, String> fallbackRaw,
        Boolean fallbackFrontGui) {
        Map<String, String> topRaw = new LinkedHashMap<String, String>();
        if (fallbackRaw != null) {
            topRaw.putAll(fallbackRaw);
        }
        topRaw.putAll(readTextures(json));
        Boolean topFront;
        if (json.has("gui_light") && !json.get("gui_light")
            .isJsonNull()) {
            topFront = Boolean.valueOf(
                "front".equals(
                    json.get("gui_light")
                        .getAsString()));
        } else {
            topFront = fallbackFrontGui;
        }

        JsonObject baseJson = json.has("base") ? asModelObject(json.get("base")) : null;
        ModelNode base = baseJson == null ? null : buildInline(label + "#base", baseJson, topRaw, topFront);
        Map<String, ModelNode> perspectives = new LinkedHashMap<String, ModelNode>();
        if (json.has("perspectives") && json.get("perspectives")
            .isJsonObject()) {
            JsonObject persp = json.getAsJsonObject("perspectives");
            for (Map.Entry<String, JsonElement> entry : persp.entrySet()) {
                JsonObject value = asModelObject(entry.getValue());
                if (value != null) {
                    perspectives
                        .put(entry.getKey(), buildInline(label + "#" + entry.getKey(), value, topRaw, topFront));
                }
            }
        }
        List<ModelOverride> overrides = inputOverrides(json);
        ModelNode node = ModelNode.separateTransforms(label, base, perspectives, overrides);
        node.rawTextures = topRaw;
        return node;
    }

    private ModelNode buildComposite(String label, JsonObject json, Map<String, String> fallbackRaw,
        Boolean fallbackFrontGui) {
        String parentRef = json.has("parent") && !json.get("parent")
            .isJsonNull() ? json.get("parent")
                .getAsString() : null;
        ModelNode parentNode = null;
        if (parentRef != null && !parentRef.startsWith("minecraft:")) {
            parentNode = loadPath(normalizeRef(parentRef));
        }

        Map<String, String> rawTextures = new LinkedHashMap<String, String>();
        if (fallbackRaw != null) {
            rawTextures.putAll(fallbackRaw);
        }
        if (parentNode != null && parentNode.rawTextures != null) {
            rawTextures.putAll(parentNode.rawTextures);
        }
        rawTextures.putAll(readTextures(json));
        Map<String, String> concrete = resolveTextures(rawTextures);

        boolean frontGui;
        if (json.has("gui_light") && !json.get("gui_light")
            .isJsonNull()) {
            frontGui = "front".equals(
                json.get("gui_light")
                    .getAsString());
        } else if (parentNode != null) {
            frontGui = parentNode.frontGui;
        } else if (fallbackFrontGui != null) {
            frontGui = fallbackFrontGui.booleanValue();
        } else {
            frontGui = false;
        }

        Map<String, DisplayTransform> display;
        if (json.has("display") && json.get("display")
            .isJsonObject()) {
            display = parseDisplay(json.getAsJsonObject("display"));
        } else if (parentNode != null) {
            display = parentNode.display;
        } else {
            display = Collections.emptyMap();
        }

        List<ModelOverride> overrides = inputOverrides(json);
        if (overrides.isEmpty() && parentNode != null) {
            overrides = parentNode.overrides;
        }

        List<ModelBatch> batches = new ArrayList<ModelBatch>();
        JsonObject children = json.has("children") && json.get("children")
            .isJsonObject() ? json.getAsJsonObject("children") : null;
        if (children != null) {
            List<String> order = null;
            if (json.has("item_render_order") && json.get("item_render_order")
                .isJsonArray()) {
                order = new ArrayList<String>();
                for (JsonElement e : json.getAsJsonArray("item_render_order")) {
                    order.add(e.getAsString());
                }
                // Append any child not named in item_render_order (none in the original).
                for (Map.Entry<String, JsonElement> childEntry : children.entrySet()) {
                    if (!order.contains(childEntry.getKey())) {
                        order.add(childEntry.getKey());
                    }
                }
            } else {
                order = new ArrayList<String>();
                for (Map.Entry<String, JsonElement> childEntry : children.entrySet()) {
                    order.add(childEntry.getKey());
                }
            }
            for (String childName : order) {
                if (!children.has(childName)) {
                    continue;
                }
                JsonObject childJson = asModelObject(children.get(childName));
                if (childJson == null) {
                    continue;
                }
                ModelNode child = buildInline(label + "#" + childName, childJson, concrete, null);
                batches.addAll(child.batches);
            }
        }

        ModelNode node = ModelNode.regular(label, batches, display, frontGui, false, overrides);
        node.rawTextures = rawTextures;
        return node;
    }

    /**
     * Where a flat item is held. Newer versions give these numbers to every flat model through its parent, which does
     * not exist here; without them the picture stands a full block large right before the eye.
     */
    private static final Map<String, DisplayTransform> FLAT_DISPLAY = flatDisplay();

    private static Map<String, DisplayTransform> flatDisplay() {
        return parseDisplay(
            new com.google.gson.JsonParser()
                .parse(
                    "{\"ground\":{\"rotation\":[0,0,0],\"translation\":[0,2,0],\"scale\":[0.5,0.5,0.5]},"
                        + "\"fixed\":{\"rotation\":[0,180,0],\"translation\":[0,0,0],\"scale\":[1,1,1]},"
                        + "\"thirdperson_righthand\":{\"rotation\":[0,0,0],\"translation\":[0,3,1],"
                        + "\"scale\":[0.55,0.55,0.55]},"
                        + "\"firstperson_righthand\":{\"rotation\":[0,-90,25],\"translation\":[1.13,3.2,1.13],"
                        + "\"scale\":[0.68,0.68,0.68]}}")
                .getAsJsonObject());
    }

    private ModelNode buildGenerated(String label, Map<String, String> concrete) {
        List<ModelBatch> batches = new ArrayList<ModelBatch>();
        for (int layer = 0; layer < 16; layer++) {
            String texture = concrete.get("layer" + layer);
            if (texture == null) {
                break;
            }
            if (texture.startsWith("#")) {
                throw new IllegalStateException("unresolved generated layer " + layer + " in " + label);
            }
            float[] positions = new float[] { 0.0F, 1.0F, 0.5F, 0.0F, 0.0F, 0.5F, 1.0F, 0.0F, 0.5F, 1.0F, 1.0F, 0.5F };
            float[] normals = new float[] { 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 1.0F };
            float[] uvs = new float[] { 0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F, 1.0F, 0.0F };
            batches.add(new ModelBatch(texture, layer, false, false, 1.0F, false, positions, normals, uvs));
        }
        return ModelNode.regular(label, batches, FLAT_DISPLAY, true, true, Collections.<ModelOverride>emptyList());
    }

    private static JsonObject asModelObject(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (element.isJsonObject()) {
            return element.getAsJsonObject();
        }
        if (element.isJsonPrimitive()) {
            JsonObject wrapper = new JsonObject();
            wrapper.addProperty("parent", element.getAsString());
            return wrapper;
        }
        return null;
    }

    private static boolean isPureParent(JsonObject json) {
        if (!json.has("parent") || json.entrySet()
            .size() != 1) {
            return false;
        }
        String parent = json.get("parent")
            .getAsString();
        return parent != null && !parent.startsWith("minecraft:");
    }

    private static String normalizeRef(String ref) {
        if (ref == null) {
            return null;
        }
        int colon = ref.indexOf(':');
        if (colon >= 0) {
            return ref.substring(colon + 1);
        }
        if (ref.startsWith("item/")) {
            return ref;
        }
        return "item/" + ref;
    }

    private static Map<String, String> readTextures(JsonObject json) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        if (json.has("textures") && json.get("textures")
            .isJsonObject()) {
            JsonObject textures = json.getAsJsonObject("textures");
            for (Map.Entry<String, JsonElement> entry : textures.entrySet()) {
                JsonElement value = entry.getValue();
                if (value != null && value.isJsonPrimitive()) {
                    out.put(entry.getKey(), value.getAsString());
                }
            }
        }
        return out;
    }

    private static Map<String, String> resolveTextures(Map<String, String> raw) {
        Map<String, String> concrete = new LinkedHashMap<String, String>();
        for (String key : raw.keySet()) {
            concrete.put(key, resolveTexture(key, raw, 0));
        }
        return concrete;
    }

    private static String resolveTexture(String key, Map<String, String> raw, int depth) {
        if (depth > 16) {
            throw new IllegalStateException("texture variable cycle at #" + key);
        }
        String value = raw.get(key);
        if (value == null) {
            throw new IllegalStateException("unknown texture variable #" + key);
        }
        if (value.startsWith("#")) {
            return resolveTexture(value.substring(1), raw, depth + 1);
        }
        return value;
    }

    private static Map<String, DisplayTransform> parseDisplay(JsonObject display) {
        Map<String, DisplayTransform> out = new LinkedHashMap<String, DisplayTransform>();
        for (Map.Entry<String, JsonElement> entry : display.entrySet()) {
            JsonElement value = entry.getValue();
            if (value != null && value.isJsonObject()) {
                out.put(entry.getKey(), DisplayTransform.parse(value.getAsJsonObject()));
            }
        }
        return Collections.unmodifiableMap(out);
    }

    private List<ModelOverride> inputOverrides(JsonObject json) {
        if (json.has("overrides") && json.get("overrides")
            .isJsonArray()) {
            return parseOverrides(json.getAsJsonArray("overrides"));
        }
        return Collections.emptyList();
    }

    private List<ModelOverride> parseOverrides(JsonArray array) {
        List<ModelOverride> out = new ArrayList<ModelOverride>();
        for (JsonElement element : array) {
            if (element == null || !element.isJsonObject()) {
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            Map<String, Float> predicates = new LinkedHashMap<String, Float>();
            if (entry.has("predicate") && entry.get("predicate")
                .isJsonObject()) {
                for (Map.Entry<String, JsonElement> p : entry.getAsJsonObject("predicate")
                    .entrySet()) {
                    JsonElement value = p.getValue();
                    if (value != null && value.isJsonPrimitive()) {
                        predicates.put(p.getKey(), Float.valueOf(value.getAsFloat()));
                    }
                }
            }
            if (!entry.has("model")) {
                continue;
            }
            String modelRef = entry.get("model")
                .getAsString();
            ModelNode target = loadPath(normalizeRef(modelRef));
            out.add(new ModelOverride(predicates, target));
        }
        return out;
    }

    private List<ModelBatch> buildBatches(JsonArray elements, Map<String, String> concrete, boolean translucent) {
        Map<String, BatchBuilder> batches = new LinkedHashMap<String, BatchBuilder>();
        if (elements == null) {
            return Collections.emptyList();
        }
        for (JsonElement elementElement : elements) {
            if (elementElement == null || !elementElement.isJsonObject()) {
                continue;
            }
            JsonObject element = elementElement.getAsJsonObject();
            float[] from = readVector3(element.get("from"), 0.0F);
            float[] to = readVector3(element.get("to"), 16.0F);
            for (int i = 0; i < 3; i++) {
                from[i] /= 16.0F;
                to[i] /= 16.0F;
            }

            float[] origin = null;
            float[] rotation = null;
            float[] scale = null;
            if (element.has("rotation") && element.get("rotation")
                .isJsonObject()) {
                JsonObject rot = element.getAsJsonObject("rotation");
                origin = readVector3(rot.get("origin"), 8.0F);
                float[] originNorm = new float[] { origin[0] / 16.0F, origin[1] / 16.0F, origin[2] / 16.0F };
                origin = originNorm;
                String axisName = rot.has("axis") ? rot.get("axis")
                    .getAsString() : "y";
                int axis = "x".equalsIgnoreCase(axisName) ? 0 : ("z".equalsIgnoreCase(axisName) ? 2 : 1);
                float angle = rot.has("angle") ? rot.get("angle")
                    .getAsFloat() : 0.0F;
                rotation = ModelMath.rotationAxis(axis, angle);
                scale = new float[] { 1.0F, 1.0F, 1.0F };
                boolean rescale = rot.has("rescale") && rot.get("rescale")
                    .getAsBoolean();
                if (rescale) {
                    float factor = Math.abs(angle) == 22.5F ? RESCALE_22_5 : RESCALE_45;
                    for (int i = 0; i < 3; i++) {
                        if (i != axis) {
                            scale[i] = 1.0F + factor;
                        }
                    }
                }
            }

            boolean shade = !element.has("shade") || element.get("shade")
                .getAsBoolean();
            boolean emissive = false;
            if (element.has("neoforge_data") && element.get("neoforge_data")
                .isJsonObject()) {
                JsonObject data = element.getAsJsonObject("neoforge_data");
                int blockLight = data.has("block_light") ? data.get("block_light")
                    .getAsInt() : 0;
                int skyLight = data.has("sky_light") ? data.get("sky_light")
                    .getAsInt() : 0;
                emissive = blockLight >= 15 || skyLight >= 15;
            }

            if (!element.has("faces") || !element.get("faces")
                .isJsonObject()) {
                continue;
            }
            JsonObject faces = element.getAsJsonObject("faces");
            for (int faceIndex = 0; faceIndex < FACE_NAMES.length; faceIndex++) {
                String faceName = FACE_NAMES[faceIndex];
                if (!faces.has(faceName) || !faces.get(faceName)
                    .isJsonObject()) {
                    continue;
                }
                JsonObject face = faces.getAsJsonObject(faceName);
                String textureValue = face.has("texture") ? face.get("texture")
                    .getAsString() : "";
                String texture;
                if (textureValue.startsWith("#")) {
                    texture = concrete.get(textureValue.substring(1));
                    if (texture == null) {
                        throw new IllegalStateException("unresolved texture " + textureValue);
                    }
                } else {
                    texture = textureValue;
                }
                int tintIndex = face.has("tintindex") ? face.get("tintindex")
                    .getAsInt() : -1;
                int uvRotation = face.has("rotation") ? face.get("rotation")
                    .getAsInt() : 0;
                int rotQuarter = ((uvRotation % 360) + 360) % 360 / 90;
                float[] uv = readVector4(face.get("uv"), 0.0F);
                int shiftedBase = rotQuarter % 4;

                float shadeFactor = shade ? FACE_SHADE[faceIndex] : 1.0F;
                String key = texture + '\u0001'
                    + tintIndex
                    + '\u0001'
                    + (emissive ? '1' : '0')
                    + '\u0001'
                    + (translucent ? '1' : '0')
                    + '\u0001'
                    + (shade ? '1' : '0')
                    + '\u0001'
                    + Float.floatToIntBits(shadeFactor);
                BatchBuilder builder = batches.get(key);
                if (builder == null) {
                    builder = new BatchBuilder(texture, tintIndex, emissive, translucent, shadeFactor, shade);
                    batches.put(key, builder);
                }

                int[][] corners = FACE_CORNERS[faceIndex];
                float[] normal = FACE_NORMALS[faceIndex];
                for (int vertex = 0; vertex < 4; vertex++) {
                    int[] corner = corners[vertex];
                    float[] p = new float[] { corner[0] == 0 ? from[0] : to[0], corner[1] == 0 ? from[1] : to[1],
                        corner[2] == 0 ? from[2] : to[2] };
                    float[] n = new float[] { normal[0], normal[1], normal[2] };
                    if (rotation != null) {
                        float[] rel = new float[] { p[0] - origin[0], p[1] - origin[1], p[2] - origin[2] };
                        ModelMath.transformPoint(rotation, rel[0], rel[1], rel[2], rel);
                        p[0] = rel[0] * scale[0] + origin[0];
                        p[1] = rel[1] * scale[1] + origin[1];
                        p[2] = rel[2] * scale[2] + origin[2];
                        ModelMath.transformDirection(rotation, n[0], n[1], n[2], n);
                        n[0] /= scale[0];
                        n[1] /= scale[1];
                        n[2] /= scale[2];
                        ModelMath.normalize(n);
                    }
                    int shifted = (vertex + shiftedBase) % 4;
                    float u = shifted == 0 || shifted == 1 ? uv[0] : uv[2];
                    float v = shifted == 0 || shifted == 3 ? uv[1] : uv[3];
                    builder.add(p[0], p[1], p[2], n[0], n[1], n[2], u / 16.0F, v / 16.0F);
                }
            }
        }
        if (batches.isEmpty()) {
            return Collections.emptyList();
        }
        List<ModelBatch> out = new ArrayList<ModelBatch>(batches.size());
        for (BatchBuilder builder : batches.values()) {
            out.add(builder.build());
        }
        return Collections.unmodifiableList(out);
    }

    private static float[] readVector3(JsonElement element, float fallback) {
        float[] out = new float[] { fallback, fallback, fallback };
        if (element == null || !element.isJsonArray()) {
            return out;
        }
        JsonArray array = element.getAsJsonArray();
        for (int i = 0; i < 3 && i < array.size(); i++) {
            out[i] = array.get(i)
                .getAsFloat();
        }
        return out;
    }

    private static float[] readVector4(JsonElement element, float fallback) {
        float[] out = new float[] { fallback, fallback, fallback, fallback };
        if (element == null || !element.isJsonArray()) {
            return out;
        }
        JsonArray array = element.getAsJsonArray();
        for (int i = 0; i < 4 && i < array.size(); i++) {
            out[i] = array.get(i)
                .getAsFloat();
        }
        return out;
    }

    private static final class BatchBuilder {

        final String texture;
        final int tintIndex;
        final boolean emissive;
        final boolean translucent;
        final float shadeFactor;
        final boolean shaded;
        float[] positions = new float[48];
        float[] normals = new float[48];
        float[] uvs = new float[32];
        int vertices;

        BatchBuilder(String texture, int tintIndex, boolean emissive, boolean translucent, float shadeFactor,
            boolean shaded) {
            this.texture = texture;
            this.tintIndex = tintIndex;
            this.emissive = emissive;
            this.translucent = translucent;
            this.shadeFactor = shadeFactor;
            this.shaded = shaded;
        }

        void add(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
            int p = vertices * 3;
            int t = vertices * 2;
            if (p + 3 > positions.length) {
                positions = grow(positions, p + 3);
                normals = grow(normals, p + 3);
            }
            if (t + 2 > uvs.length) {
                uvs = grow(uvs, t + 2);
            }
            positions[p] = x;
            positions[p + 1] = y;
            positions[p + 2] = z;
            normals[p] = nx;
            normals[p + 1] = ny;
            normals[p + 2] = nz;
            uvs[t] = u;
            uvs[t + 1] = v;
            vertices++;
        }

        ModelBatch build() {
            float[] p = new float[vertices * 3];
            float[] n = new float[vertices * 3];
            float[] uv = new float[vertices * 2];
            System.arraycopy(positions, 0, p, 0, p.length);
            System.arraycopy(normals, 0, n, 0, n.length);
            System.arraycopy(uvs, 0, uv, 0, uv.length);
            return new ModelBatch(texture, tintIndex, emissive, translucent, shadeFactor, shaded, p, n, uv);
        }

        private static float[] grow(float[] array, int needed) {
            int size = array.length;
            while (size < needed) {
                size *= 2;
            }
            float[] copy = new float[size];
            System.arraycopy(array, 0, copy, 0, array.length);
            return copy;
        }
    }
}
