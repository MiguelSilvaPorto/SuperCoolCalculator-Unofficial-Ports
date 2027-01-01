/*
 * Part of Super Cool Calculator (Unofficial Port).
 * JSON block-model baker for the cradle parts, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX) x/assets/scc/models/block/{stellar_cradle,confinement_coil}.json and
 * models/block/cradle/*.json, following the port's StarModel approach.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.cradle;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.util.IIcon;

import org.lwjgl.opengl.GL11;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.assembly.AssemblyMath;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlockIcons;

/**
 * Bakes the original cradle block models once into quad arrays. Faces with {@code neoforge_data}
 * become the fullbright pass, exactly like the glow overlays of the original blockstates.
 */
@SideOnly(Side.CLIENT)
public final class CradleModel {

    private static final String ROOT = "/assets/scc_unofficial/models/star_parts/";
    private static final Map<String, Part> PARTS = new HashMap<String, Part>();

    private CradleModel() {}

    public static void bindAtlas() {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(TextureMap.locationBlocksTexture);
    }

    /** Draws a baked model with the current matrix, splitting normal and fullbright quads. */
    public static void draw(String name, int tintRgb, int brightness, float alpha, boolean tintAll) {
        Part part = part(name);
        ensureIcons(part);
        Tessellator tessellator = Tessellator.instance;
        if (part.hasNormal) {
            tessellator.startDrawingQuads();
            tessellator.setBrightness(brightness);
            emit(tessellator, part, false, tintRgb, alpha, tintAll);
            tessellator.draw();
        }
        if (part.hasFullbright) {
            tessellator.startDrawingQuads();
            tessellator.setBrightness(0xF000F0);
            emit(tessellator, part, true, tintRgb, alpha, tintAll);
            tessellator.draw();
        }
    }

    /**
     * Draws a part of an assembled cradle as the original does (entityCutoutNoCull): every face
     * gets the light of its direction. Expects the game's own two lights, which are set while
     * tile entities are drawn; they have the directions and strengths of the original's.
     */
    public static void drawLit(String name, int tintRgb, int brightness) {
        bindAtlas();
        TextureUtil.func_152777_a(false, false, 1.0F);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_LIGHT0);
        GL11.glEnable(GL11.GL_LIGHT1);
        GL11.glEnable(GL11.GL_COLOR_MATERIAL);
        GL11.glColorMaterial(GL11.GL_FRONT_AND_BACK, GL11.GL_AMBIENT_AND_DIFFUSE);
        GL11.glEnable(GL11.GL_NORMALIZE);
        try {
            draw(name, tintRgb, brightness, 1.0F, false);
        } finally {
            GL11.glDisable(GL11.GL_NORMALIZE);
            GL11.glDisable(GL11.GL_COLOR_MATERIAL);
            GL11.glDisable(GL11.GL_LIGHTING);
            bindAtlas();
            TextureUtil.func_147945_b();
        }
    }

    /** Emits a part into a running Tessellator (ISBRH world and inventory renderers). */
    public static void emitWorld(Tessellator tessellator, String name, int tintRgb, int brightness, double ox,
        double oy, double oz, boolean shaded) {
        emitWorldRotated(tessellator, name, tintRgb, brightness, ox, oy, oz, shaded, 0);
    }

    /**
     * Same as {@link #emitWorld}, rotating the 0..1 geometry around its centre by 90 degree
     * quarters clockwise around Y (the blockstate {@code y} value divided by 90).
     */
    public static void emitWorldRotated(Tessellator tessellator, String name, int tintRgb, int brightness, double ox,
        double oy, double oz, boolean shaded, int quarters) {
        Part part = part(name);
        ensureIcons(part);
        int rotation = quarters & 3;
        for (int q = 0; q < part.quads; q++) {
            tessellator.setBrightness(part.fullbright[q] ? 0xF000F0 : brightness);
            IIcon icon = part.icons[q];
            if (icon == null) {
                continue;
            }
            float nx = (float) CradleDeckRules.rotateNormalX(part.normal[q * 3], part.normal[q * 3 + 2], rotation);
            float ny = part.normal[q * 3 + 1];
            float nz = (float) CradleDeckRules.rotateNormalZ(part.normal[q * 3], part.normal[q * 3 + 2], rotation);
            tessellator.setNormal(nx, ny, nz);
            int rgb = part.tinted[q] ? tintRgb : 0xFFFFFF;
            float shade = 1.0F;
            if (shaded) {
                if (ny > 0.5F) {
                    shade = 1.0F;
                } else if (ny < -0.5F) {
                    shade = 0.5F;
                } else if (Math.abs(nz) > 0.5F) {
                    shade = 0.8F;
                } else {
                    shade = 0.6F;
                }
            }
            float red = ((rgb >> 16 & 0xFF) / 255.0F) * shade;
            float green = ((rgb >> 8 & 0xFF) / 255.0F) * shade;
            float blue = ((rgb & 0xFF) / 255.0F) * shade;
            for (int corner = 0; corner < 4; corner++) {
                int index = q * 4 + corner;
                float vx = part.xyz[index * 3];
                float vz = part.xyz[index * 3 + 2];
                double rx = CradleDeckRules.rotateX(vx, vz, rotation);
                double rz = CradleDeckRules.rotateZ(vx, vz, rotation);
                tessellator.setColorOpaque_F(red, green, blue);
                tessellator.addVertexWithUV(
                    rx + ox,
                    part.xyz[index * 3 + 1] + oy,
                    rz + oz,
                    icon.getInterpolatedU(part.uv[index * 2]),
                    icon.getInterpolatedV(part.uv[index * 2 + 1]));
            }
        }
    }

    private static void emit(Tessellator tessellator, Part part, boolean fullbrightPass, int tintRgb, float alpha,
        boolean tintAll) {
        for (int q = 0; q < part.quads; q++) {
            if (part.fullbright[q] != fullbrightPass) {
                continue;
            }
            IIcon icon = part.icons[q];
            if (icon == null) {
                continue;
            }
            tessellator.setNormal(part.normal[q * 3], part.normal[q * 3 + 1], part.normal[q * 3 + 2]);
            int rgb = (tintAll || part.tinted[q]) ? tintRgb : 0xFFFFFF;
            float red = (rgb >> 16 & 0xFF) / 255.0F;
            float green = (rgb >> 8 & 0xFF) / 255.0F;
            float blue = (rgb & 0xFF) / 255.0F;
            for (int corner = 0; corner < 4; corner++) {
                int index = q * 4 + corner;
                tessellator.setColorRGBA_F(red, green, blue, alpha);
                tessellator.addVertexWithUV(
                    part.xyz[index * 3],
                    part.xyz[index * 3 + 1],
                    part.xyz[index * 3 + 2],
                    icon.getInterpolatedU(part.uv[index * 2]),
                    icon.getInterpolatedV(part.uv[index * 2 + 1]));
            }
        }
    }

    private static IIcon iconFor(String resource) {
        if (resource == null) {
            return null;
        }
        int slash = resource.indexOf("star_forge/");
        if (slash >= 0) {
            String name = resource.substring(slash + "star_forge/".length());
            if ("plate".equals(name)) {
                return ForgeBlockIcons.forgePlate;
            }
            if ("tread".equals(name)) {
                return ForgeBlockIcons.forgeTread;
            }
            if ("trim".equals(name)) {
                return ForgeBlockIcons.forgeTrim;
            }
            if ("pipe".equals(name)) {
                return ForgeBlockIcons.forgePipe;
            }
            if ("steel".equals(name)) {
                return ForgeBlockIcons.forgeSteel;
            }
            if ("joint".equals(name)) {
                return ForgeBlockIcons.forgeJoint;
            }
            if ("vent".equals(name)) {
                return ForgeBlockIcons.forgeVent;
            }
            if ("vent_c".equals(name)) {
                return ForgeBlockIcons.forgeVentLit;
            }
            if ("conduit".equals(name)) {
                return ForgeBlockIcons.forgeConduit;
            }
            if ("crucible".equals(name)) {
                return ForgeBlockIcons.forgeCrucible;
            }
            if ("crucible_c".equals(name)) {
                return ForgeBlockIcons.forgeCrucibleLit;
            }
            if ("crystal".equals(name)) {
                return ForgeBlockIcons.forgeCrystal;
            }
            if ("crystal_c".equals(name)) {
                return ForgeBlockIcons.forgeCrystalLit;
            }
            if ("ring".equals(name)) {
                return ForgeBlockIcons.forgeRing;
            }
            if ("hazard".equals(name)) {
                return ForgeBlockIcons.forgeHazard;
            }
            if ("core".equals(name)) {
                return ForgeBlockIcons.forgeCore;
            }
            if ("core_c".equals(name)) {
                return ForgeBlockIcons.forgeCoreLit;
            }
            if ("mirror".equals(name)) {
                return ForgeBlockIcons.forgeMirror;
            }
            if ("mirror_c".equals(name)) {
                return ForgeBlockIcons.forgeMirrorLit;
            }
            return ForgeBlockIcons.forgePlate;
        }
        int stellar = resource.indexOf("stellar_cradle/");
        if (stellar >= 0) {
            return CradleBlockIcons.get(resource.substring(stellar));
        }
        int cradle = resource.indexOf("cradle/");
        if (cradle >= 0) {
            return CradleBlockIcons.get(resource.substring(cradle));
        }
        return null;
    }

    /** Resolves the atlas icons once per resource reload instead of per quad per frame. */
    private static void ensureIcons(Part part) {
        if (part.icons != null && part.iconGeneration == CradleBlockIcons.generation) {
            return;
        }
        part.icons = new IIcon[part.quads];
        for (int q = 0; q < part.quads; q++) {
            part.icons[q] = iconFor(part.tex[q]);
        }
        part.iconGeneration = CradleBlockIcons.generation;
    }

    private static Part part(String name) {
        Part existing = PARTS.get(name);
        if (existing != null) {
            return existing;
        }
        Part loaded = bake(name);
        PARTS.put(name, loaded);
        return loaded;
    }

    private static InputStream open(String name) {
        return CradleModel.class.getResourceAsStream(ROOT + name + ".json");
    }

    private static Part bake(String name) {
        InputStream stream = open(name);
        if (stream == null) {
            throw new IllegalStateException("missing cradle part model " + ROOT + name + ".json");
        }
        JsonObject root;
        try {
            InputStreamReader reader = new InputStreamReader(stream, "UTF-8");
            try {
                root = new JsonParser().parse(reader)
                    .getAsJsonObject();
            } finally {
                reader.close();
            }
        } catch (Throwable error) {
            throw new IllegalStateException("bad cradle part model " + name, error);
        }
        Map<String, String> textures = new HashMap<String, String>();
        JsonObject textureObject = root.getAsJsonObject("textures");
        if (textureObject != null) {
            for (Map.Entry<String, JsonElement> entry : textureObject.entrySet()) {
                textures.put(
                    entry.getKey(),
                    entry.getValue()
                        .getAsString());
            }
        }
        ArrayList<Quad> quads = new ArrayList<Quad>();
        JsonArray elements = root.getAsJsonArray("elements");
        if (elements != null) {
            for (int elementIndex = 0; elementIndex < elements.size(); elementIndex++) {
                JsonObject element = elements.get(elementIndex)
                    .getAsJsonObject();
                double[] from = coordinate(element.getAsJsonArray("from"));
                double[] to = coordinate(element.getAsJsonArray("to"));
                boolean rotated = element.has("rotation");
                String axis = "y";
                double angle = 0.0D;
                double[] origin = { 8.0D, 8.0D, 8.0D };
                if (rotated) {
                    JsonObject rotation = element.getAsJsonObject("rotation");
                    axis = rotation.get("axis")
                        .getAsString();
                    angle = rotation.get("angle")
                        .getAsDouble();
                    if (rotation.has("origin")) {
                        origin = coordinate(rotation.getAsJsonArray("origin"));
                    }
                }
                JsonObject faces = element.getAsJsonObject("faces");
                if (faces == null) {
                    continue;
                }
                for (Map.Entry<String, JsonElement> faceEntry : faces.entrySet()) {
                    int direction = direction(faceEntry.getKey());
                    if (direction < 0) {
                        continue;
                    }
                    JsonObject face = faceEntry.getValue()
                        .getAsJsonObject();
                    String textureKey = face.has("texture") ? face.get("texture")
                        .getAsString() : "#plate";
                    String resource = textureKey.startsWith("#") ? textures.get(textureKey.substring(1)) : textureKey;
                    if (resource == null) {
                        resource = "scc:block/star_forge/plate";
                    }
                    double u1 = 0.0D;
                    double v1 = 0.0D;
                    double u2 = 16.0D;
                    double v2 = 16.0D;
                    if (face.has("uv")) {
                        JsonArray uv = face.getAsJsonArray("uv");
                        if (uv.size() >= 4) {
                            u1 = uv.get(0)
                                .getAsDouble();
                            v1 = uv.get(1)
                                .getAsDouble();
                            u2 = uv.get(2)
                                .getAsDouble();
                            v2 = uv.get(3)
                                .getAsDouble();
                        }
                    } else {
                        double[] defaultUv = defaultUv(direction, from, to);
                        u1 = defaultUv[0];
                        v1 = defaultUv[1];
                        u2 = defaultUv[2];
                        v2 = defaultUv[3];
                    }
                    double[] corners = cornerPoints(direction, from, to);
                    double[] normal = faceNormal(direction);
                    if (rotated) {
                        for (int c = 0; c < 4; c++) {
                            rotate(corners, c * 3, axis, Math.toRadians(angle), origin[0], origin[1], origin[2]);
                        }
                        rotate(normal, 0, axis, Math.toRadians(angle), 0.0D, 0.0D, 0.0D);
                    }
                    Quad quad = new Quad();
                    quad.positions = new float[12];
                    for (int c = 0; c < 12; c++) {
                        quad.positions[c] = (float) (corners[c] / 16.0D);
                    }
                    quad.uv = new float[] { (float) u1, (float) v1, (float) u1, (float) v2, (float) u2, (float) v2,
                        (float) u2, (float) v1 };
                    quad.tex = resource;
                    quad.normal = new float[] { (float) normal[0], (float) normal[1], (float) normal[2] };
                    quad.tinted = face.has("tintindex");
                    quad.fullbright = face.has("neoforge_data");
                    quads.add(quad);
                }
            }
        }
        Part result = new Part(quads.size());
        for (int q = 0; q < quads.size(); q++) {
            Quad quad = quads.get(q);
            System.arraycopy(quad.positions, 0, result.xyz, q * 12, 12);
            System.arraycopy(quad.uv, 0, result.uv, q * 8, 8);
            result.tex[q] = quad.tex;
            result.tinted[q] = quad.tinted;
            result.fullbright[q] = quad.fullbright;
            result.hasNormal |= !quad.fullbright;
            result.hasFullbright |= quad.fullbright;
            System.arraycopy(quad.normal, 0, result.normal, q * 3, 3);
        }
        return result;
    }

    private static double[] coordinate(JsonArray array) {
        return new double[] { array.get(0)
            .getAsDouble(),
            array.get(1)
                .getAsDouble(),
            array.get(2)
                .getAsDouble() };
    }

    private static int direction(String name) {
        if ("down".equals(name)) {
            return 0;
        }
        if ("up".equals(name)) {
            return 1;
        }
        if ("north".equals(name)) {
            return 2;
        }
        if ("south".equals(name)) {
            return 3;
        }
        if ("west".equals(name)) {
            return 4;
        }
        if ("east".equals(name)) {
            return 5;
        }
        return -1;
    }

    private static double[] cornerPoints(int direction, double[] from, double[] to) {
        double x1 = from[0];
        double y1 = from[1];
        double z1 = from[2];
        double x2 = to[0];
        double y2 = to[1];
        double z2 = to[2];
        switch (direction) {
            case 0:
                return new double[] { x1, y1, z2, x1, y1, z1, x2, y1, z1, x2, y1, z2 };
            case 1:
                return new double[] { x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1 };
            case 2:
                return new double[] { x2, y2, z1, x2, y1, z1, x1, y1, z1, x1, y2, z1 };
            case 3:
                return new double[] { x1, y2, z2, x1, y1, z2, x2, y1, z2, x2, y2, z2 };
            case 4:
                return new double[] { x1, y2, z1, x1, y1, z1, x1, y1, z2, x1, y2, z2 };
            default:
                return new double[] { x2, y2, z2, x2, y1, z2, x2, y1, z1, x2, y2, z1 };
        }
    }

    private static double[] defaultUv(int direction, double[] from, double[] to) {
        double x1 = from[0] / 16.0D;
        double y1 = from[1] / 16.0D;
        double z1 = from[2] / 16.0D;
        double x2 = to[0] / 16.0D;
        double y2 = to[1] / 16.0D;
        double z2 = to[2] / 16.0D;
        switch (direction) {
            case 0:
                return new double[] { x1 * 16.0D, (1.0D - z2) * 16.0D, x2 * 16.0D, (1.0D - z1) * 16.0D };
            case 1:
                return new double[] { x1 * 16.0D, z1 * 16.0D, x2 * 16.0D, z2 * 16.0D };
            case 2:
                return new double[] { (1.0D - x2) * 16.0D, (1.0D - y2) * 16.0D, (1.0D - x1) * 16.0D,
                    (1.0D - y1) * 16.0D };
            case 3:
                return new double[] { x1 * 16.0D, (1.0D - y2) * 16.0D, x2 * 16.0D, (1.0D - y1) * 16.0D };
            case 4:
                return new double[] { z1 * 16.0D, (1.0D - y2) * 16.0D, z2 * 16.0D, (1.0D - y1) * 16.0D };
            default:
                return new double[] { (1.0D - z2) * 16.0D, (1.0D - y2) * 16.0D, (1.0D - z1) * 16.0D,
                    (1.0D - y1) * 16.0D };
        }
    }

    private static double[] faceNormal(int direction) {
        switch (direction) {
            case 0:
                return new double[] { 0.0D, -1.0D, 0.0D };
            case 1:
                return new double[] { 0.0D, 1.0D, 0.0D };
            case 2:
                return new double[] { 0.0D, 0.0D, -1.0D };
            case 3:
                return new double[] { 0.0D, 0.0D, 1.0D };
            case 4:
                return new double[] { -1.0D, 0.0D, 0.0D };
            default:
                return new double[] { 1.0D, 0.0D, 0.0D };
        }
    }

    private static void rotate(double[] points, int offset, String axis, double radians, double ox, double oy,
        double oz) {
        double[] out = new double[3];
        double x = points[offset] - ox;
        double y = points[offset + 1] - oy;
        double z = points[offset + 2] - oz;
        if ("x".equals(axis)) {
            AssemblyMath.rotateX(x, y, z, radians, out);
        } else if ("y".equals(axis)) {
            AssemblyMath.rotateY(x, y, z, radians, out);
        } else {
            AssemblyMath.rotateZ(x, y, z, radians, out);
        }
        points[offset] = out[0] + ox;
        points[offset + 1] = out[1] + oy;
        points[offset + 2] = out[2] + oz;
    }

    private static final class Quad {

        float[] positions;
        float[] uv;
        String tex;
        boolean tinted;
        boolean fullbright;
        float[] normal;
    }

    private static final class Part {

        final int quads;
        final float[] xyz;
        final float[] uv;
        final String[] tex;
        final boolean[] tinted;
        final boolean[] fullbright;
        final float[] normal;
        IIcon[] icons;
        int iconGeneration = -1;
        boolean hasNormal;
        boolean hasFullbright;

        Part(int quads) {
            this.quads = quads;
            this.xyz = new float[quads * 12];
            this.uv = new float[quads * 8];
            this.tex = new String[quads];
            this.tinted = new boolean[quads];
            this.fullbright = new boolean[quads];
            this.normal = new float[quads * 3];
        }
    }
}
