package io.github.miguelsilvaporto.sccport.tools.client.design;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.data.AnimationMetadataSection;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.TextureStitchEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.miguelsilvaporto.sccport.SccPort;

/**
 * One empty place in the picture of all blocks, filled with painted textures when they are first needed. Painting all
 * of them in all designs beforehand, as the original does, would cost some twenty thousand textures here.
 */
@SideOnly(Side.CLIENT)
public final class DesignBoard extends TextureAtlasSprite {

    public static final String NAME = "scc_tools:design_board";
    private static final int SIZE = 512;
    private static final int CELL = 16;
    private static final int CELLS = SIZE / CELL;

    /** One painted texture, for a texture that looks the same in this design its width is 0. */
    static final class Picture {

        final DesignBoard board;
        int width;
        int height;
        int x;
        int y;
        float minU;
        float maxU;
        float minV;
        float maxV;
        private List<int[]> frames = Collections.emptyList();
        private int[] order;
        private int[] times;
        private int at;
        private int shownFor;

        Picture(DesignBoard board) {
            this.board = board;
        }
    }

    private static volatile DesignBoard now;
    private static boolean fullTold;

    private final boolean[][] used = new boolean[CELLS][CELLS];
    private final List<Picture> animated = new ArrayList<Picture>();
    private final Queue<Picture> fresh = new ConcurrentLinkedQueue<Picture>();
    private int levels;

    private DesignBoard() {
        super(NAME);
    }

    static DesignBoard now() {
        return now;
    }

    // ------------------------------------------------------------------ the empty place

    @Override
    public boolean hasCustomLoader(IResourceManager manager, ResourceLocation location) {
        return true;
    }

    @Override
    public boolean load(IResourceManager manager, ResourceLocation location) {
        setIconWidth(SIZE);
        setIconHeight(SIZE);
        return false; // false puts it among the others
    }

    @Override
    public void generateMipmaps(int count) {
        levels = count;
    }

    @Override
    public int[][] getFrameTextureData(int index) {
        int[][] empty = new int[levels + 1][];
        for (int level = 0; level <= levels; level++) {
            empty[level] = new int[(SIZE >> level) * (SIZE >> level)];
        }
        return empty;
    }

    @Override
    public int getFrameCount() {
        return 1;
    }

    @Override
    public boolean hasAnimationMetadata() {
        return false;
    }

    // ------------------------------------------------------------------ painting

    static Picture paint(TextureAtlasSprite texture, String design) {
        DesignBoard board = now;
        Picture picture = new Picture(board);
        if (board == null || "dark".equals(design)) {
            return picture;
        }
        try {
            board.fill(picture, texture, design);
        } catch (IOException | RuntimeException broken) {
            SccPort.LOG.warn("Could not paint {} in the design {}", texture.getIconName(), design, broken);
            picture.width = 0;
        }
        return picture;
    }

    private static BufferedImage image(IResource resource) throws IOException {
        try (InputStream in = resource.getInputStream()) {
            return ImageIO.read(in);
        }
    }

    private void fill(Picture picture, TextureAtlasSprite texture, String design) throws IOException {
        ResourceLocation name = new ResourceLocation(texture.getIconName());
        boolean classic = DesignPalette.CLASSIC.equals(design);
        IResource resource;
        try {
            resource = Minecraft.getMinecraft()
                .getResourceManager()
                .getResource(
                    new ResourceLocation(
                        name.getResourceDomain(),
                        "textures/" + (classic ? "blocks" : "blocks_light") + "/" + name.getResourcePath() + ".png"));
        } catch (IOException none) {
            return; // this texture is the same in every design
        }
        BufferedImage image = image(resource);
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
        if (classic) {
            pixels = ClassicDesign.recolor(pixels, width, name.getResourcePath());
            if (pixels == null) {
                return;
            }
        } else {
            DesignPalette.recolor(pixels, design);
        }
        AnimationMetadataSection animation = (AnimationMetadataSection) resource.getMetadata("animation");
        int frameHeight = animation == null ? height : width;
        if (width % CELL != 0 || frameHeight % CELL != 0 || width > SIZE || frameHeight > SIZE) {
            return;
        }
        List<int[]> frames = new ArrayList<int[]>();
        for (int top = 0; top + frameHeight <= height; top += frameHeight) {
            int[] frame = new int[width * frameHeight];
            System.arraycopy(pixels, top * width, frame, 0, frame.length);
            frames.add(frame);
        }
        if (animation != null) {
            order(picture, animation, frames.size());
        }
        synchronized (used) {
            int[] place = place(width / CELL, frameHeight / CELL);
            if (place == null) {
                if (!fullTold) {
                    fullTold = true;
                    SccPort.LOG.warn("No room for more painted textures; further ones keep their normal look");
                }
                return;
            }
            picture.x = place[0] * CELL;
            picture.y = place[1] * CELL;
        }
        picture.frames = frames;
        picture.width = width;
        picture.height = frameHeight;
        float unitU = (super.getMaxU() - super.getMinU()) / SIZE;
        float unitV = (super.getMaxV() - super.getMinV()) / SIZE;
        picture.minU = super.getMinU() + unitU * (picture.x + 0.01F);
        picture.maxU = super.getMinU() + unitU * (picture.x + width - 0.01F);
        picture.minV = super.getMinV() + unitV * (picture.y + 0.01F);
        picture.maxV = super.getMinV() + unitV * (picture.y + frameHeight - 0.01F);
        fresh.add(picture);
    }

    private static void order(Picture picture, AnimationMetadataSection animation, int frames) {
        int count = animation.getFrameCount() > 0 ? animation.getFrameCount() : frames;
        picture.order = new int[count];
        picture.times = new int[count];
        for (int i = 0; i < count; i++) {
            boolean listed = animation.getFrameCount() > 0;
            picture.order[i] = Math.min(frames - 1, listed ? animation.getFrameIndex(i) : i);
            picture.times[i] = Math.max(1, listed ? animation.getFrameTimeSingle(i) : animation.getFrameTime());
        }
    }

    private int[] place(int wide, int high) {
        for (int y = 0; y + high <= CELLS; y += high) {
            for (int x = 0; x + wide <= CELLS; x += wide) {
                if (take(x, y, wide, high, false)) {
                    take(x, y, wide, high, true);
                    return new int[] { x, y };
                }
            }
        }
        return null;
    }

    private boolean take(int left, int top, int wide, int high, boolean mark) {
        for (int y = top; y < top + high; y++) {
            for (int x = left; x < left + wide; x++) {
                if (mark) {
                    used[y][x] = true;
                } else if (used[y][x]) {
                    return false;
                }
            }
        }
        return true;
    }

    private void show(Picture picture, int frame) {
        int[][] data = new int[levels + 1][];
        data[0] = picture.frames.get(frame);
        if (levels > 0) {
            data = TextureUtil.generateMipmapData(levels, picture.width, data);
        }
        TextureUtil.uploadTextureMipmap(
            data,
            picture.width,
            picture.height,
            getOriginX() + picture.x,
            getOriginY() + picture.y,
            false,
            false);
    }

    /** Nothing may be sent to the graphics card while a chunk is being drawn, so it is done between two pictures. */
    private void work(boolean tick) {
        if (fresh.isEmpty() && (!tick || animated.isEmpty())) {
            return;
        }
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(TextureMap.locationBlocksTexture);
        for (Picture picture = fresh.poll(); picture != null; picture = fresh.poll()) {
            show(picture, picture.order == null ? 0 : picture.order[0]);
            if (picture.order != null && picture.order.length > 1) {
                animated.add(picture);
            } else {
                picture.frames = Collections.emptyList();
            }
        }
        if (!tick) {
            return;
        }
        for (Picture picture : animated) {
            if (++picture.shownFor < picture.times[picture.at]) {
                continue;
            }
            int before = picture.order[picture.at];
            picture.shownFor = 0;
            picture.at = (picture.at + 1) % picture.order.length;
            if (picture.order[picture.at] != before) {
                show(picture, picture.order[picture.at]);
            }
        }
    }

    public static final class Events {

        @SubscribeEvent
        public void stitch(TextureStitchEvent.Pre event) {
            if (event.map.getTextureType() == 0) {
                DesignBoard board = new DesignBoard();
                fullTold = false;
                now = event.map.setTextureEntry(NAME, board) ? board : null;
            }
        }

        @SubscribeEvent
        public void frame(TickEvent.RenderTickEvent event) {
            DesignBoard board = now;
            if (board != null && event.phase == TickEvent.Phase.START) {
                board.work(false);
            }
        }

        @SubscribeEvent
        public void tick(TickEvent.ClientTickEvent event) {
            DesignBoard board = now;
            if (board != null && event.phase == TickEvent.Phase.END && Minecraft.getMinecraft().theWorld != null) {
                board.work(true);
            }
        }
    }
}
