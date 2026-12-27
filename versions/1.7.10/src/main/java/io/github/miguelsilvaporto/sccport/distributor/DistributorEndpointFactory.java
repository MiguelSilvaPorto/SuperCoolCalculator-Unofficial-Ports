/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Turns a loaded world block entity into an energy endpoint for the distributor: GregTech's
 * IBasicEnergyContainer method shape first, then the CoFH RF method shape. Everything optional
 * is reflected, so GregTech and RF mods are never compile dependencies of this package.
 */
package io.github.miguelsilvaporto.sccport.distributor;

import java.lang.reflect.Method;
import java.util.Locale;

import net.minecraft.inventory.IInventory;
import net.minecraftforge.fluids.IFluidHandler;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.processing.DistributorClassifier;
import io.github.miguelsilvaporto.sccport.processing.EnergyInfo;
import io.github.miguelsilvaporto.sccport.processing.EuEnergyEndpoint;
import io.github.miguelsilvaporto.sccport.processing.EuMachine;
import io.github.miguelsilvaporto.sccport.processing.GregTechPower;
import io.github.miguelsilvaporto.sccport.processing.RfEnergyEndpoint;

/** Detects the energy endpoint behind a foreign tile entity, without naming optional mod classes. */
public final class DistributorEndpointFactory {

    /** Result of probing one tile entity; null means it takes and gives no FE/EU. */
    public static final class Probe {

        public final String blockName;
        public final int meta;
        public final String modId;
        public final String typeId;
        public final String className;
        public final EnergyEndpoint endpoint;
        public final EnergyInfo info;

        Probe(String blockName, int meta, String modId, String typeId, String className, EnergyEndpoint endpoint,
            EnergyInfo info) {
            this.blockName = blockName == null ? "" : blockName;
            this.meta = meta;
            this.modId = modId == null ? "" : modId;
            this.typeId = typeId == null ? "" : typeId;
            this.className = className == null ? "" : className;
            this.endpoint = endpoint;
            this.info = info;
        }

        public String blockId() {
            return blockName + ":" + meta;
        }

        public String ruleBlockKey() {
            return "block:" + blockName + ":" + meta;
        }
    }

    private DistributorEndpointFactory() {}

    public static Probe probe(Object tile, String blockName, int meta, String id) {
        return probe(tile, blockName, meta, id, GregTechPower.euToRfPer100());
    }

    public static Probe probe(Object tile, String blockName, int meta, String id, long euToRfPer100) {
        if (tile == null) {
            return null;
        }
        String name = blockName == null || blockName.isEmpty() ? tile.getClass()
            .getName() : blockName;
        String modId = modId(name, tile).toLowerCase(Locale.ROOT);
        String typeId = "";
        String className = hierarchy(tile.getClass());

        // GregTech EU method shape: getStoredEU/getEUCapacity/getInputVoltage/getInputAmperage/injectEnergyUnits.
        if (EuMachine.Reflective.matches(tile)) {
            Object metaTile = invoke(tile, "getMetaTileEntity");
            String metaClass = metaTile == null ? "" : hierarchy(metaTile.getClass());
            String metaName = metaTile == null ? ""
                : metaTile.getClass()
                    .getName();
            typeId = metaName.isEmpty() ? tile.getClass()
                .getName() : metaName;
            className = (hierarchy(tile.getClass()) + " " + metaClass).trim();
            String lower = (className + " " + typeId + " " + name).toLowerCase(Locale.ROOT);
            boolean batteryClass = DistributorClassifier.isBatteryClassName(lower)
                || DistributorClassifier.isNamedStorage(typeId)
                || DistributorClassifier.isNamedStorage(className);
            boolean multiBlockController = !batteryClass && lower.contains("multiblockbase");
            EuMachine.Reflective machine = new EuMachine.Reflective(tile, null);
            long voltage = machine.maxVoltage();
            long amperage = machine.maxAmperage();
            boolean canReceive = voltage > 0L && amperage > 0L && !multiBlockController;
            boolean canExtract = batteryClass || lower.contains("dynamo") || lower.contains("generator");
            boolean hasItems = tile instanceof IInventory || tile instanceof IFluidHandler;
            EnergyInfo info = new EnergyInfo(
                name + ":" + meta,
                typeId,
                className,
                canReceive,
                canExtract,
                false,
                hasItems,
                false,
                null);
            EnergyEndpoint endpoint = new EuEnergyEndpoint(machine, id, euToRfPer100);
            return new Probe(name, meta, modId, typeId, className, endpoint, info);
        }

        // GregTech cable/pipe tiles do not expose the machine method shape. Remember known storage
        // and ignored names so a cable is shown as a battery and a wireless hatch is left alone.
        String lower = (className + " " + name).toLowerCase(Locale.ROOT);
        boolean gtLook = lower.contains("basemetatileentity") || lower.contains("basemetapipeentity")
            || lower.contains("mte")
            || lower.startsWith("gregtech:");
        if (gtLook) {
            boolean cable = lower.contains("cable") || lower.contains("pipe");
            boolean wireless = DistributorClassifier.isIgnoredName(
                new EnergyInfo(name + ":" + meta, typeId, className, false, false, false, false, false, null));
            boolean storage = DistributorClassifier.isBatteryClassName(lower)
                || DistributorClassifier.isNamedStorage(typeId)
                || DistributorClassifier.isNamedStorage(className);
            if (cable || wireless || storage) {
                typeId = tile.getClass()
                    .getName();
                EnergyInfo info = new EnergyInfo(
                    name + ":" + meta,
                    typeId,
                    className,
                    false,
                    true,
                    false,
                    false,
                    false,
                    null);
                EnergyEndpoint endpoint = new UnavailableEndpoint(id, EnergyEndpoint.Kind.BATTERY);
                return new Probe(name, meta, modId, typeId, className, endpoint, info);
            }
            return null;
        }

        // CoFH RF/FE method shape: receiveEnergy / extractEnergy (2 or 3 arguments).
        RfEnergyEndpoint rf = RfEnergyEndpoint.wrap(tile, null, id, EnergyEndpoint.Kind.MACHINE);
        if (rf == null) {
            return null;
        }
        typeId = tile.getClass()
            .getName();
        className = hierarchy(tile.getClass());
        boolean hasItems = tile instanceof IInventory || tile instanceof IFluidHandler;
        EnergyInfo baseInfo = RfEnergyEndpoint.info(tile, name + ":" + meta, typeId, hasItems, null);
        EnergyInfo info = new EnergyInfo(
            name + ":" + meta,
            typeId,
            className,
            baseInfo.canReceive,
            baseInfo.canExtract,
            baseInfo.sameSidesBothWays,
            hasItems,
            false,
            baseInfo.tags);
        return new Probe(name, meta, modId, typeId, className, rf, info);
    }

    private static String modId(String blockName, Object tile) {
        int split = blockName == null ? -1 : blockName.indexOf(':');
        if (split > 0) {
            return blockName.substring(0, split);
        }
        String name = tile == null ? ""
            : tile.getClass()
                .getName()
                .toLowerCase(Locale.ROOT);
        if (name.contains("gregtech")) {
            return "gregtech";
        }
        if (name.startsWith("crazypants.enderio")) {
            return "enderio";
        }
        if (name.startsWith("ic2.")) {
            return "ic2";
        }
        if (name.startsWith("cofh.")) {
            return "thermalexpansion";
        }
        if (name.startsWith("mods.railcraft")) {
            return "railcraft";
        }
        if (name.startsWith("buildcraft")) {
            return "buildcraft";
        }
        return "";
    }

    /** All classes and interfaces in the hierarchy, so a subclass never hides its parent kind. */
    static String hierarchy(Class<?> type) {
        if (type == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        Class<?> current = type;
        while (current != null && current != Object.class) {
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(current.getName());
            current = current.getSuperclass();
        }
        for (Class<?> iface : type.getInterfaces()) {
            out.append(' ')
                .append(iface.getName());
        }
        return out.toString();
    }

    private static Object invoke(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Method method = target.getClass()
                .getMethod(name);
            method.setAccessible(true);
            return method.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** A tile that is known to be a storage/cable/network part but cannot be injected/read by us. */
    static final class UnavailableEndpoint implements EnergyEndpoint {

        private final String id;
        private final Kind kind;

        UnavailableEndpoint(String id, Kind kind) {
            this.id = id == null ? "unavailable" : id;
            this.kind = kind == null ? Kind.BATTERY : kind;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public Kind kind() {
            return kind;
        }

        @Override
        public long stored() {
            return 0L;
        }

        @Override
        public long capacity() {
            return 0L;
        }

        @Override
        public long insert(long amount, boolean simulate) {
            return 0L;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            return 0L;
        }
    }

}
