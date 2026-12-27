/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Model geometry and texture mapping taken from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * x/assets/scc/models/block/{star_forge,harvester,star_forge_frame,focus_pylon,
 * sky_harvester,big_sky_harvester,huge_sky_harvester,harvester_mirror,harvester_mast}.json.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.client.star;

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
import io.github.miguelsilvaporto.sccport.block.BlockIcons;
import io.github.miguelsilvaporto.sccport.crafter.client.CrafterIcons;
import io.github.miguelsilvaporto.sccport.forge.ForgeBlockIcons;

/**
 * Bakes the original 1.7.3 block-model JSON once into primitive quad arrays and draws the
 * parts with the 1.7.10 block texture atlas. All arrays are allocated on first use (never per
 * frame); the icon snapshot is refreshed only when the resource reload replaces the icons.
 */
@SideOnly(Side.CLIENT)
public final class StarModel {

    private static final String ROOT = "/assets/scc_unofficial/models/star_parts/";
    private static final Map<String, Part> PARTS = new HashMap<String, Part>();

    private enum Tex {
        PLATE,
        TREAD,
        TRIM,
        PIPE,
        STEEL,
        JOINT,
        VENT,
        VENT_LIT,
        CONDUIT,
        CRUCIBLE,
        CRUCIBLE_LIT,
        CRYSTAL,
        CRYSTAL_LIT,
        RING,
        HAZARD,
        CORE,
        CORE_LIT,
        MIRROR,
        MIRROR_LIT,
        CABLE,
        CABLE_SOCKET,
        GRID
    }

    private static final IIcon[] ICONS = new IIcon[Tex.values().length];
    private static Object cachedPlate;
    private static Object cachedCable;
    private static Object cachedSocket;
    private static Object cachedGrid;

    private StarModel() {}

    public static void bindAtlas() {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(TextureMap.locationBlocksTexture);
    }

    /** Draws a baked part with the current OpenGL matrix. Starts and finishes its own batches. */
    public static void draw(String name, int tintRgb, int brightness, float alpha, boolean tintAll) {
        ensureIcons();
        Part part = part(name);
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
     * Draws a part of an assembled structure as the original does (entityCutoutNoCull): every face gets the light of
     * its direction, and the picture stays sharp from afar. Expects the game's own two lights, which are set while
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
        // The matrix may be scaled; the light must not get weaker or stronger by it.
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

    /** Emits a part into an already running Tessellator (ISBRH world/inventory renderers). */
    public static void emitWorld(Tessellator tessellator, String name, int tintRgb, int brightness, double ox,
        double oy, double oz, boolean shaded) {
        emitWorldRotated(tessellator, name, tintRgb, brightness, ox, oy, oz, shaded, 0);
    }

    /** Same as emitWorld, rotating the 0..1 block geometry around its vertical centre by 90 degree quarters. */
    public static void emitWorldRotated(Tessellator tessellator, String name, int tintRgb, int brightness, double ox,
        double oy, double oz, boolean shaded, int quarters) {
        ensureIcons();
        Part part = part(name);
        int rotation = quarters & 3;
        for (int q = 0; q < part.quads; q++) {
            tessellator.setBrightness(part.fullbright[q] ? 0xF000F0 : brightness);
            IIcon icon = ICONS[part.tex[q]];
            if (icon == null) {
                continue;
            }
            float nx = part.normal[q * 3];
            float ny = part.normal[q * 3 + 1];
            float nz = part.normal[q * 3 + 2];
            if (rotation == 1) {
                nx = nz;
                nz = -part.normal[q * 3];
            } else if (rotation == 2) {
                nx = -nx;
                nz = -nz;
            } else if (rotation == 3) {
                nx = -nz;
                nz = part.normal[q * 3];
            }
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
                double rx;
                double rz;
                if (rotation == 1) {
                    rx = vz;
                    rz = 1.0D - vx;
                } else if (rotation == 2) {
                    rx = 1.0D - vx;
                    rz = 1.0D - vz;
                } else if (rotation == 3) {
                    rx = 1.0D - vz;
                    rz = vx;
                } else {
                    rx = vx;
                    rz = vz;
                }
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
            IIcon icon = ICONS[part.tex[q]];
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

    private static void ensureIcons() {
        if (ForgeBlockIcons.forgePlate == cachedPlate && BlockIcons.cable == cachedCable
            && ForgeBlockIcons.forgeCableSocket == cachedSocket
            && CrafterIcons.GRID == cachedGrid) {
            return;
        }
        cachedPlate = ForgeBlockIcons.forgePlate;
        cachedCable = BlockIcons.cable;
        cachedSocket = ForgeBlockIcons.forgeCableSocket;
        cachedGrid = CrafterIcons.GRID;
        ICONS[Tex.PLATE.ordinal()] = ForgeBlockIcons.forgePlate;
        ICONS[Tex.TREAD.ordinal()] = ForgeBlockIcons.forgeTread;
        ICONS[Tex.TRIM.ordinal()] = ForgeBlockIcons.forgeTrim;
        ICONS[Tex.PIPE.ordinal()] = ForgeBlockIcons.forgePipe;
        ICONS[Tex.STEEL.ordinal()] = ForgeBlockIcons.forgeSteel;
        ICONS[Tex.JOINT.ordinal()] = ForgeBlockIcons.forgeJoint;
        ICONS[Tex.VENT.ordinal()] = ForgeBlockIcons.forgeVent;
        ICONS[Tex.VENT_LIT.ordinal()] = ForgeBlockIcons.forgeVentLit;
        ICONS[Tex.CONDUIT.ordinal()] = ForgeBlockIcons.forgeConduit;
        ICONS[Tex.CRUCIBLE.ordinal()] = ForgeBlockIcons.forgeCrucible;
        ICONS[Tex.CRUCIBLE_LIT.ordinal()] = ForgeBlockIcons.forgeCrucibleLit;
        ICONS[Tex.CRYSTAL.ordinal()] = ForgeBlockIcons.forgeCrystal;
        ICONS[Tex.CRYSTAL_LIT.ordinal()] = ForgeBlockIcons.forgeCrystalLit;
        ICONS[Tex.RING.ordinal()] = ForgeBlockIcons.forgeRing;
        ICONS[Tex.HAZARD.ordinal()] = ForgeBlockIcons.forgeHazard;
        ICONS[Tex.CORE.ordinal()] = ForgeBlockIcons.forgeCore;
        ICONS[Tex.CORE_LIT.ordinal()] = ForgeBlockIcons.forgeCoreLit;
        ICONS[Tex.MIRROR.ordinal()] = ForgeBlockIcons.forgeMirror;
        ICONS[Tex.MIRROR_LIT.ordinal()] = ForgeBlockIcons.forgeMirrorLit;
        ICONS[Tex.CABLE.ordinal()] = BlockIcons.cable;
        ICONS[Tex.CABLE_SOCKET.ordinal()] = ForgeBlockIcons.forgeCableSocket;
        ICONS[Tex.GRID.ordinal()] = CrafterIcons.GRID;
    }

    private static Tex resolveTexture(String key, Map<String, String> textures) {
        String resource = key != null && key.startsWith("#") ? textures.get(key.substring(1)) : key;
        if (resource == null) {
            return Tex.PLATE;
        }
        int slash = resource.indexOf("star_forge/");
        if (slash >= 0) {
            String name = resource.substring(slash + "star_forge/".length());
            if ("plate".equals(name)) {
                return Tex.PLATE;
            }
            if ("tread".equals(name)) {
                return Tex.TREAD;
            }
            if ("trim".equals(name)) {
                return Tex.TRIM;
            }
            if ("pipe".equals(name)) {
                return Tex.PIPE;
            }
            if ("steel".equals(name)) {
                return Tex.STEEL;
            }
            if ("joint".equals(name)) {
                return Tex.JOINT;
            }
            if ("vent".equals(name)) {
                return Tex.VENT;
            }
            if ("vent_c".equals(name)) {
                return Tex.VENT_LIT;
            }
            if ("conduit".equals(name)) {
                return Tex.CONDUIT;
            }
            if ("crucible".equals(name)) {
                return Tex.CRUCIBLE;
            }
            if ("crucible_c".equals(name)) {
                return Tex.CRUCIBLE_LIT;
            }
            if ("crystal".equals(name)) {
                return Tex.CRYSTAL;
            }
            if ("crystal_c".equals(name)) {
                return Tex.CRYSTAL_LIT;
            }
            if ("ring".equals(name)) {
                return Tex.RING;
            }
            if ("hazard".equals(name)) {
                return Tex.HAZARD;
            }
            if ("core".equals(name)) {
                return Tex.CORE;
            }
            if ("core_c".equals(name)) {
                return Tex.CORE_LIT;
            }
            if ("mirror".equals(name)) {
                return Tex.MIRROR;
            }
            if ("mirror_c".equals(name)) {
                return Tex.MIRROR_LIT;
            }
            return Tex.PLATE;
        }
        if (resource.endsWith("cable_socket")) {
            return Tex.CABLE_SOCKET;
        }
        if (resource.endsWith("/cable") || resource.equals("cable")) {
            return Tex.CABLE;
        }
        if (resource.contains("calculation_crafter") && resource.endsWith("_top")) {
            return Tex.GRID;
        }
        return Tex.PLATE;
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
        return StarModel.class.getResourceAsStream(ROOT + name + ".json");
    }

    private static Part bake(String name) {
        InputStream stream = open(name);
        if (stream == null) {
            throw new IllegalStateException("missing star part model " + ROOT + name + ".json");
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
            throw new IllegalStateException("bad star part model " + name, error);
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
                    Tex tex = resolveTexture(textureKey, textures);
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
                    quad.tex = (byte) tex.ordinal();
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
        byte tex;
        boolean tinted;
        boolean fullbright;
        float[] normal;
    }

    private static final class Part {

        final int quads;
        final float[] xyz;
        final float[] uv;
        final byte[] tex;
        final boolean[] tinted;
        final boolean[] fullbright;
        final float[] normal;
        boolean hasNormal;
        boolean hasFullbright;

        Part(int quads) {
            this.quads = quads;
            this.xyz = new float[quads * 12];
            this.uv = new float[quads * 8];
            this.tex = new byte[quads];
            this.tinted = new boolean[quads];
            this.fullbright = new boolean[quads];
            this.normal = new float[quads * 3];
        }
    }
}
