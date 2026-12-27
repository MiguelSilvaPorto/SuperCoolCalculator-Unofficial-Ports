package io.github.miguelsilvaporto.sccport.vault;

import java.util.ArrayList;
import java.util.List;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import io.github.miguelsilvaporto.sccport.tier.StorageTier;

/**
 * Optional CoFH RedstoneFlux bridge. The CoFH API may be absent at runtime, so the energy vault
 * tile cannot name its interfaces at compile time. This creates a tiny subclass of
 * {@link TileEntityEnergyVault} at runtime and adds whichever CoFH interfaces exist; the base
 * class already has all public methods with CoFH 1.7.10 signatures (1 RF = 1 FE). Without the API
 * the subclass simply implements none and everything else keeps working; with it, RF cables,
 * machines and engines see the energy storage as receiver/provider.
 */
public final class RfEnergyBridge {

    private static final String GENERATED_NAME = "io/github/miguelsilvaporto/sccport/vault/VaultEnergyRfTile";
    private static final String BASE_NAME = "io/github/miguelsilvaporto/sccport/vault/TileEntityEnergyVault";
    private static final String[] COFH_INTERFACES = { "cofh.api.energy.IEnergyConnection",
        "cofh.api.energy.IEnergyReceiver", "cofh.api.energy.IEnergyProvider", "cofh.api.energy.IEnergyHandler",
        "cofh.api.energy.IEnergyStorage" };

    private static volatile Class<? extends TileEntityEnergyVault> generated;
    private static volatile boolean tried;
    private static volatile boolean rfAvailable;

    private RfEnergyBridge() {}

    /** True when at least one CoFH energy interface was found on the runtime classpath. */
    public static boolean rfAvailable() {
        ensure();
        return rfAvailable;
    }

    public static Class<? extends TileEntityEnergyVault> tileClass() {
        ensure();
        Class<? extends TileEntityEnergyVault> result = generated;
        return result == null ? TileEntityEnergyVault.class : result;
    }

    private static synchronized void ensure() {
        if (tried) {
            return;
        }
        tried = true;
        try {
            ClassLoader parent = TileEntityEnergyVault.class.getClassLoader();
            List<String> interfaces = new ArrayList<String>();
            for (String name : COFH_INTERFACES) {
                try {
                    Class<?> candidate = Class.forName(name, false, parent);
                    if (candidate.isInterface()) {
                        interfaces.add(name.replace('.', '/'));
                        rfAvailable = true;
                    }
                } catch (Throwable ignored) {
                    // The CoFH API is optional; a missing interface is expected.
                }
            }
            ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            writer.visit(
                Opcodes.V1_6,
                Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                GENERATED_NAME,
                null,
                BASE_NAME,
                interfaces.toArray(new String[0]));
            MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
            constructor.visitCode();
            constructor.visitVarInsn(Opcodes.ALOAD, 0);
            constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, BASE_NAME, "<init>", "()V", false);
            constructor.visitInsn(Opcodes.RETURN);
            constructor.visitMaxs(1, 1);
            constructor.visitEnd();
            writer.visitEnd();
            final byte[] bytes = writer.toByteArray();
            Class<?> made = new ClassLoader(parent) {

                Class<?> define() {
                    return defineClass(GENERATED_NAME.replace('/', '.'), bytes, 0, bytes.length);
                }
            }.define();
            if (TileEntityEnergyVault.class.isAssignableFrom(made)) {
                @SuppressWarnings("unchecked")
                Class<? extends TileEntityEnergyVault> typed = (Class<? extends TileEntityEnergyVault>) made;
                generated = typed;
            }
        } catch (Throwable ignored) {
            generated = null;
        }
    }

    public static TileEntityEnergyVault newTile(StorageTier tier) {
        Class<? extends TileEntityEnergyVault> type = tileClass();
        try {
            TileEntityEnergyVault tile = type.getDeclaredConstructor()
                .newInstance();
            tile.setTierHint(tier);
            return tile;
        } catch (Throwable ignored) {
            return new TileEntityEnergyVault(tier);
        }
    }
}
