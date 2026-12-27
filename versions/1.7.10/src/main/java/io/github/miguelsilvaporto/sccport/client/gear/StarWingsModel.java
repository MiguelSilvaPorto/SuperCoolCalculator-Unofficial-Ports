package io.github.miguelsilvaporto.sccport.client.gear;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.Tessellator;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Wing model of the Star Wings, matching the vanilla 1.21.1 ElytraModel rendered by Super Cool
 * Calculator 1.7.3 (MIT, XxRonaldxX) in client/gear/StarWingsClient.java: two boxes with texOffs
 * (22,0), size 10x20x2, inflation 1, pivot x = +-5, initial rotation +-15 degrees, right wing
 * mirrored, texture 64x32.
 */
@SideOnly(Side.CLIENT)
public final class StarWingsModel extends ModelBase {

    static final int TEXTURE_WIDTH = 64;
    static final int TEXTURE_HEIGHT = 32;
    static final float DEFAULT_X = 0.2617994F;
    static final float DEFAULT_Z = -0.2617994F;
    static final float CROUCH_X = 0.6981317F;
    static final float CROUCH_Z = -0.7853982F;
    static final float CROUCH_Y_OFFSET = 3.0F;
    static final float CROUCH_Y_ROT = 0.08726646F;
    static final float GLIDE_X = 0.34906584F;
    static final float GLIDE_Z = -(float) Math.PI / 2.0F;
    static final float SMOOTH = 0.1F;

    final WingPart leftWing;
    final WingPart rightWing;

    StarWingsModel() {
        super();
        this.textureWidth = TEXTURE_WIDTH;
        this.textureHeight = TEXTURE_HEIGHT;
        this.leftWing = new WingPart(this, false);
        this.leftWing.setTextureSize(TEXTURE_WIDTH, TEXTURE_HEIGHT);
        this.leftWing.setTextureOffset(22, 0);
        this.leftWing.addBox(-10.0F, 0.0F, 0.0F, 10.0F, 20.0F, 2.0F, 1.0F, 1.0F, 1.0F);
        this.leftWing.setRotationPoint(5.0F, 0.0F, 0.0F);
        this.leftWing.rotateAngleX = DEFAULT_X;
        this.leftWing.rotateAngleY = 0.0F;
        this.leftWing.rotateAngleZ = DEFAULT_Z;
        this.rightWing = new WingPart(this, true);
        this.rightWing.setTextureSize(TEXTURE_WIDTH, TEXTURE_HEIGHT);
        this.rightWing.setTextureOffset(22, 0);
        this.rightWing.addBox(0.0F, 0.0F, 0.0F, 10.0F, 20.0F, 2.0F, 1.0F, 1.0F, 1.0F);
        this.rightWing.setRotationPoint(-5.0F, 0.0F, 0.0F);
        this.rightWing.rotateAngleX = DEFAULT_X;
        this.rightWing.rotateAngleY = 0.0F;
        this.rightWing.rotateAngleZ = -DEFAULT_Z;
    }

    /**
     * Computes the four left-wing values of the 1.21.1 ElytraModel: xRot, yRot, zRot and the Y
     * translation offset. The right wing mirrors yRot and zRot.
     */
    static void computeAngles(boolean gliding, boolean flying, boolean crouching, double motionX, double motionY,
        double motionZ, float[] out) {
        float xRot = DEFAULT_X;
        float zRot = DEFAULT_Z;
        float yOffset = 0.0F;
        float yRot = 0.0F;
        if (gliding || flying) {
            float f4 = 1.0F;
            if (motionY < 0.0D) {
                double length = Math.sqrt(motionX * motionX + motionY * motionY + motionZ * motionZ);
                if (length > 1.0E-6D) {
                    double normalizedY = motionY / length;
                    f4 = 1.0F - (float) Math.pow(-normalizedY, 1.5D);
                }
            }
            xRot = f4 * GLIDE_X + (1.0F - f4) * xRot;
            zRot = f4 * GLIDE_Z + (1.0F - f4) * zRot;
        } else if (crouching) {
            xRot = CROUCH_X;
            zRot = CROUCH_Z;
            yOffset = CROUCH_Y_OFFSET;
            yRot = CROUCH_Y_ROT;
        }
        out[0] = xRot;
        out[1] = yRot;
        out[2] = zRot;
        out[3] = yOffset;
    }

    static float smooth(float current, float target) {
        return current + (target - current) * SMOOTH;
    }

    void setAngles(float xRot, float yRot, float zRot, float yOffset) {
        this.leftWing.rotationPointY = yOffset;
        this.leftWing.rotateAngleX = xRot;
        this.leftWing.rotateAngleY = yRot;
        this.leftWing.rotateAngleZ = zRot;
        this.rightWing.rotationPointY = yOffset;
        this.rightWing.rotateAngleX = xRot;
        this.rightWing.rotateAngleY = -yRot;
        this.rightWing.rotateAngleZ = -zRot;
    }

    void render(float scale) {
        this.leftWing.render(scale);
        this.rightWing.render(scale);
    }

    static final class WingPart extends ModelRenderer {

        final List<ExoArmorModel.ExoBox> boxes = new ArrayList<ExoArmorModel.ExoBox>();
        private boolean compiled;
        private int displayList;
        private int boxU;
        private int boxV;

        WingPart(ModelBase base, boolean mirror) {
            super(base);
            this.mirror = mirror;
        }

        @Override
        public ModelRenderer setTextureOffset(int x, int y) {
            this.boxU = x;
            this.boxV = y;
            return this;
        }

        void addBox(float x, float y, float z, float w, float h, float d, float growX, float growY, float growZ) {
            boxes.add(new ExoArmorModel.ExoBox(this, boxU, boxV, x, y, z, w, h, d, growX, growY, growZ));
        }

        ExoArmorModel.ExoBox box(int index) {
            return boxes.get(index);
        }

        @Override
        public void render(float scale) {
            if (isHidden || !showModel) {
                return;
            }
            if (!compiled) {
                compile(scale);
            }
            boolean rotated = rotateAngleX != 0.0F || rotateAngleY != 0.0F || rotateAngleZ != 0.0F;
            boolean moved = rotationPointX != 0.0F || rotationPointY != 0.0F || rotationPointZ != 0.0F;
            if (!rotated && !moved) {
                if (displayList != 0) {
                    GL11.glCallList(displayList);
                }
            } else if (!rotated) {
                GL11.glTranslatef(rotationPointX * scale, rotationPointY * scale, rotationPointZ * scale);
                if (displayList != 0) {
                    GL11.glCallList(displayList);
                }
                GL11.glTranslatef(-rotationPointX * scale, -rotationPointY * scale, -rotationPointZ * scale);
            } else {
                GL11.glPushMatrix();
                GL11.glTranslatef(rotationPointX * scale, rotationPointY * scale, rotationPointZ * scale);
                if (rotateAngleZ != 0.0F) {
                    GL11.glRotatef(rotateAngleZ * 57.295776F, 0.0F, 0.0F, 1.0F);
                }
                if (rotateAngleY != 0.0F) {
                    GL11.glRotatef(rotateAngleY * 57.295776F, 0.0F, 1.0F, 0.0F);
                }
                if (rotateAngleX != 0.0F) {
                    GL11.glRotatef(rotateAngleX * 57.295776F, 1.0F, 0.0F, 0.0F);
                }
                if (displayList != 0) {
                    GL11.glCallList(displayList);
                }
                GL11.glPopMatrix();
            }
        }

        private void compile(float scale) {
            compiled = true;
            if (boxes.isEmpty()) {
                return;
            }
            displayList = GLAllocation.generateDisplayLists(1);
            GL11.glNewList(displayList, GL11.GL_COMPILE);
            Tessellator tessellator = Tessellator.instance;
            for (ExoArmorModel.ExoBox box : boxes) {
                box.render(tessellator, scale);
            }
            GL11.glEndList();
        }
    }
}
