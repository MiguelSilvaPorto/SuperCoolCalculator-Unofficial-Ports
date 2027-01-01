/*
 * Energy bridge of the Transfer Calculator, adapted from Super Cool Calculator 1.7.3 (MIT,
 * XxRonaldxX), NetworkView energy methods and StorageConnectorBlockEntity.drawEnergy/giveEnergy;
 * see licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.block;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import io.github.miguelsilvaporto.sccport.controller.EnergyEndpoint;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.storage.ConnectorRef;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;
import io.github.miguelsilvaporto.sccport.storage.StorageWorld;
import io.github.miguelsilvaporto.sccport.transfer.TransferEnergy;

/**
 * Connects the pure {@link TransferEnergy} engine to the world. Network energy is summed from
 * the Calculator Controller buffers and the energy storages/machines behind Storage Connectors
 * (and SCC energy storage endpoints when present). Foreign machines are read through CoFH 1.7.10
 * method shapes ({@code receiveEnergy(ForgeDirection,int,boolean)} and friends) by reflection, so
 * the port compiles and runs when the CoFH API is absent; 1 RF is 1 FE.
 */
final class TransferCalculatorEnergy {

    private TransferCalculatorEnergy() {}

    /** Node of the block in front of the calculator on one face, or null when it has no energy. */
    static TransferEnergy.Node target(World world, int x, int y, int z, int side) {
        if (world == null || world.isRemote) {
            return null;
        }
        try {
            if (!world.blockExists(x, y, z)) {
                return null;
            }
            return nodeOf(world.getTileEntity(x, y, z), side);
        } catch (Throwable ignored) {
            io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                "Transfer Calculator energy operation failed",
                ignored);
            return null;
        }
    }

    /** The summed energy storage of one network view. */
    static TransferEnergy.Node network(NetworkView view) {
        return view == null ? null : new Network(view);
    }

    /** Adapter for one tile entity, or null when it exposes no CoFH-style energy methods. */
    static TransferEnergy.Node nodeOf(Object candidate, int side) {
        if (!(candidate instanceof TileEntity)) {
            return null;
        }
        TileEntity tile = (TileEntity) candidate;
        if (tile instanceof TileEntityCalculatorController) {
            return new ControllerNode((TileEntityCalculatorController) tile);
        }
        if (tile instanceof EnergyEndpoint) {
            return new EndpointNode((EnergyEndpoint) tile);
        }
        EnergyMethods methods = EnergyMethods.of(tile.getClass());
        if (methods == null) {
            return null;
        }
        return new ReflectedNode(tile, side, methods);
    }

    private static final class ControllerNode implements TransferEnergy.Node {

        private final TileEntityCalculatorController controller;

        ControllerNode(TileEntityCalculatorController controller) {
            this.controller = controller;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }

        @Override
        public long stored() {
            return Math.max(
                0L,
                controller.energy()
                    .stored());
        }

        @Override
        public long capacity() {
            return Math.max(
                0L,
                controller.energy()
                    .capacity());
        }

        @Override
        public long extract(long amount, boolean simulate) {
            return 0L;
        }

        @Override
        public long receive(long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            long request = Math.min(amount, Integer.MAX_VALUE);
            long accepted = controller.energy()
                .receiveInternal((int) request, simulate);
            return Math.max(0L, Math.min(request, accepted));
        }
    }

    private static final class EndpointNode implements TransferEnergy.Node {

        private final EnergyEndpoint endpoint;

        EndpointNode(EnergyEndpoint endpoint) {
            this.endpoint = endpoint;
        }

        @Override
        public boolean canExtract() {
            return true;
        }

        @Override
        public boolean canReceive() {
            return true;
        }

        @Override
        public long stored() {
            try {
                return Math.max(0L, endpoint.stored());
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                return 0L;
            }
        }

        @Override
        public long capacity() {
            try {
                return Math.max(0L, endpoint.capacity());
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                return 0L;
            }
        }

        @Override
        public long extract(long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            try {
                return clamp(endpoint.extract(amount, simulate), amount);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                return 0L;
            }
        }

        @Override
        public long receive(long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            try {
                return clamp(endpoint.insert(amount, simulate), amount);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                return 0L;
            }
        }
    }

    private static final class EnergyMethods {

        final Method receiveSide;
        final Method receivePlain;
        final Method extractSide;
        final Method extractPlain;
        final Method storedSide;
        final Method storedPlain;
        final Method capacitySide;
        final Method capacityPlain;
        final Method canConnect;
        final Method canExtract;
        final Method canReceive;

        private EnergyMethods(Method receiveSide, Method receivePlain, Method extractSide, Method extractPlain,
            Method storedSide, Method storedPlain, Method capacitySide, Method capacityPlain, Method canConnect,
            Method canExtract, Method canReceive) {
            this.receiveSide = receiveSide;
            this.receivePlain = receivePlain;
            this.extractSide = extractSide;
            this.extractPlain = extractPlain;
            this.storedSide = storedSide;
            this.storedPlain = storedPlain;
            this.capacitySide = capacitySide;
            this.capacityPlain = capacityPlain;
            this.canConnect = canConnect;
            this.canExtract = canExtract;
            this.canReceive = canReceive;
        }

        boolean hasTransfer() {
            return receiveSide != null || receivePlain != null || extractSide != null || extractPlain != null;
        }

        static EnergyMethods of(Class<?> type) {
            EnergyMethods cached = CACHE.get(type);
            if (cached != null) {
                return cached == NONE ? null : cached;
            }
            EnergyMethods resolved = resolve(type);
            CACHE.put(type, resolved == null ? NONE : resolved);
            return resolved;
        }

        private static EnergyMethods resolve(Class<?> type) {
            Method receiveSide = null;
            Method receivePlain = null;
            Method extractSide = null;
            Method extractPlain = null;
            Method storedSide = null;
            Method storedPlain = null;
            Method capacitySide = null;
            Method capacityPlain = null;
            Method canConnect = null;
            Method canExtract = null;
            Method canReceive = null;
            try {
                for (Method method : type.getMethods()) {
                    if (method.getDeclaringClass() == Object.class) {
                        continue;
                    }
                    Class<?>[] parameters = method.getParameterTypes();
                    String name = method.getName();
                    if ("receiveEnergy".equals(name)) {
                        if (parameters.length == 3 && parameters[0] == ForgeDirection.class
                            && parameters[1] == int.class
                            && parameters[2] == boolean.class) {
                            receiveSide = method;
                        } else if (parameters.length == 2 && parameters[0] == int.class
                            && parameters[1] == boolean.class) {
                                receivePlain = method;
                            }
                    } else if ("extractEnergy".equals(name)) {
                        if (parameters.length == 3 && parameters[0] == ForgeDirection.class
                            && parameters[1] == int.class
                            && parameters[2] == boolean.class) {
                            extractSide = method;
                        } else if (parameters.length == 2 && parameters[0] == int.class
                            && parameters[1] == boolean.class) {
                                extractPlain = method;
                            }
                    } else if ("getEnergyStored".equals(name)) {
                        if (parameters.length == 1 && parameters[0] == ForgeDirection.class) {
                            storedSide = method;
                        } else if (parameters.length == 0) {
                            storedPlain = method;
                        }
                    } else if ("getMaxEnergyStored".equals(name)) {
                        if (parameters.length == 1 && parameters[0] == ForgeDirection.class) {
                            capacitySide = method;
                        } else if (parameters.length == 0) {
                            capacityPlain = method;
                        }
                    } else if ("canConnectEnergy".equals(name) && parameters.length == 1
                        && parameters[0] == ForgeDirection.class) {
                            canConnect = method;
                        } else if ("canExtract".equals(name) && parameters.length == 0) {
                            canExtract = method;
                        } else if ("canReceive".equals(name) && parameters.length == 0) {
                            canReceive = method;
                        }
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                return null;
            }
            EnergyMethods methods = new EnergyMethods(
                receiveSide,
                receivePlain,
                extractSide,
                extractPlain,
                storedSide,
                storedPlain,
                capacitySide,
                capacityPlain,
                canConnect,
                canExtract,
                canReceive);
            return methods.hasTransfer() ? methods : null;
        }
    }

    private static final EnergyMethods NONE = new EnergyMethods(
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null);
    private static final Map<Class<?>, EnergyMethods> CACHE = new ConcurrentHashMap<Class<?>, EnergyMethods>();

    private static final class ReflectedNode implements TransferEnergy.Node {

        private final TileEntity tile;
        private final int side;
        private final EnergyMethods methods;

        ReflectedNode(TileEntity tile, int side, EnergyMethods methods) {
            this.tile = tile;
            this.side = side;
            this.methods = methods;
        }

        private ForgeDirection direction() {
            return side >= 0 && side < 6 ? ForgeDirection.getOrientation(side) : ForgeDirection.UNKNOWN;
        }

        private boolean connected() {
            if (methods.canConnect == null) {
                return true;
            }
            Object result = invoke(methods.canConnect, direction());
            return result instanceof Boolean && ((Boolean) result).booleanValue();
        }

        @Override
        public boolean canExtract() {
            if (!connected()) {
                return false;
            }
            if (methods.canExtract != null) {
                Object result = invoke(methods.canExtract);
                return result instanceof Boolean && ((Boolean) result).booleanValue();
            }
            return methods.extractSide != null || methods.extractPlain != null;
        }

        @Override
        public boolean canReceive() {
            if (!connected()) {
                return false;
            }
            if (methods.canReceive != null) {
                Object result = invoke(methods.canReceive);
                return result instanceof Boolean && ((Boolean) result).booleanValue();
            }
            return methods.receiveSide != null || methods.receivePlain != null;
        }

        @Override
        public long stored() {
            if (!connected()) {
                return 0L;
            }
            Number value = number(
                methods.storedSide != null ? invoke(methods.storedSide, direction()) : call(methods.storedPlain));
            return value == null ? 0L : Math.max(0L, value.longValue());
        }

        @Override
        public long capacity() {
            if (!connected()) {
                return 0L;
            }
            Number value = number(
                methods.capacitySide != null ? invoke(methods.capacitySide, direction()) : call(methods.capacityPlain));
            return value == null ? 0L : Math.max(0L, value.longValue());
        }

        @Override
        public long extract(long amount, boolean simulate) {
            if (amount <= 0L || !canExtract()) {
                return 0L;
            }
            int request = (int) Math.min(amount, Integer.MAX_VALUE);
            Number value = number(
                methods.extractSide != null
                    ? invoke(methods.extractSide, direction(), Integer.valueOf(request), Boolean.valueOf(simulate))
                    : call(methods.extractPlain, Integer.valueOf(request), Boolean.valueOf(simulate)));
            return value == null ? 0L : clamp(value.longValue(), amount);
        }

        @Override
        public long receive(long amount, boolean simulate) {
            if (amount <= 0L || !canReceive()) {
                return 0L;
            }
            int request = (int) Math.min(amount, Integer.MAX_VALUE);
            Number value = number(
                methods.receiveSide != null
                    ? invoke(methods.receiveSide, direction(), Integer.valueOf(request), Boolean.valueOf(simulate))
                    : call(methods.receivePlain, Integer.valueOf(request), Boolean.valueOf(simulate)));
            return value == null ? 0L : clamp(value.longValue(), amount);
        }

        private Object call(Method method, Object... args) {
            return method == null ? null : invoke(method, args);
        }

        private Object invoke(Method method, Object... args) {
            try {
                return method.invoke(tile, args);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                return null;
            }
        }

        private static Number number(Object value) {
            return value instanceof Number ? (Number) value : null;
        }
    }

    private static final class Network implements TransferEnergy.Node {

        private final NetworkView view;

        Network(NetworkView view) {
            this.view = view;
        }

        private static Set<Object> seen() {
            return Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        }

        private List<TileEntityCalculatorController> controllers() {
            List<TileEntityCalculatorController> result = new ArrayList<TileEntityCalculatorController>();
            Set<Object> seen = seen();
            List<NetworkView.Site> sites;
            try {
                sites = view.sites();
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                return result;
            }
            for (NetworkView.Site site : sites) {
                try {
                    if (!view.world()
                        .isLoaded(site.x(), site.y(), site.z())) {
                        continue;
                    }
                    TileEntity tile = view.world()
                        .getTileEntity(site.x(), site.y(), site.z());
                    if (tile instanceof TileEntityCalculatorController && seen.add(tile)) {
                        result.add((TileEntityCalculatorController) tile);
                    }
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                        "Transfer Calculator energy operation failed",
                        ignored);
                    // An unreadable site is not a controller.
                }
            }
            return result;
        }

        @Override
        public boolean canExtract() {
            return true;
        }

        @Override
        public boolean canReceive() {
            return true;
        }

        @Override
        public boolean isOnline() {
            List<TileEntityCalculatorController> controllers = controllers();
            if (controllers.isEmpty()) {
                return true;
            }
            for (TileEntityCalculatorController controller : controllers) {
                if (!controller.energy()
                    .isPowerOffline()) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public long stored() {
            long total = 0L;
            Set<Object> seen = seen();
            try {
                List<ConnectorRef> connectors = view.storages();
                for (ConnectorRef connector : connectors) {
                    if (connector == null || !connector.alive() || !connector.reads()) {
                        continue;
                    }
                    TileEntity tile = targetTile(connector);
                    if (tile == null || tile instanceof TileEntityCalculatorController || !seen.add(tile)) {
                        continue;
                    }
                    TransferEnergy.Node node = nodeOf(tile, connector.targetSide());
                    if (node != null) {
                        total = saturatedAdd(total, node.stored());
                    }
                }
                total = addSiteEndpoints(total, seen);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                // Keep what was already counted.
            }
            for (TileEntityCalculatorController controller : controllers()) {
                if (seen.add(controller)) {
                    total = saturatedAdd(
                        total,
                        controller.energy()
                            .stored());
                }
            }
            return total;
        }

        @Override
        public long capacity() {
            long total = 0L;
            Set<Object> seen = seen();
            try {
                List<ConnectorRef> connectors = view.storages();
                for (ConnectorRef connector : connectors) {
                    if (connector == null || !connector.alive() || !connector.reads()) {
                        continue;
                    }
                    TileEntity tile = targetTile(connector);
                    if (tile == null || tile instanceof TileEntityCalculatorController || !seen.add(tile)) {
                        continue;
                    }
                    TransferEnergy.Node node = nodeOf(tile, connector.targetSide());
                    if (node != null) {
                        total = saturatedAdd(total, node.capacity());
                    }
                }
                total = addSiteEndpointCapacity(total, seen);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                // Keep what was already counted.
            }
            for (TileEntityCalculatorController controller : controllers()) {
                if (seen.add(controller)) {
                    total = saturatedAdd(
                        total,
                        controller.energy()
                            .capacity());
                }
            }
            return total;
        }

        private long addSiteEndpoints(long total, Set<Object> seen) {
            for (NetworkView.Site site : view.sites()) {
                try {
                    if (!view.world()
                        .isLoaded(site.x(), site.y(), site.z())) {
                        continue;
                    }
                    TileEntity tile = view.world()
                        .getTileEntity(site.x(), site.y(), site.z());
                    if (tile instanceof EnergyEndpoint && !(tile instanceof TileEntityCalculatorController)
                        && seen.add(tile)) {
                        TransferEnergy.Node node = nodeOf(tile, -1);
                        if (node != null) {
                            total = saturatedAdd(total, node.stored());
                        }
                    }
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                        "Transfer Calculator energy operation failed",
                        ignored);
                    // Ignore unreadable sites.
                }
            }
            return total;
        }

        private long addSiteEndpointCapacity(long total, Set<Object> seen) {
            for (NetworkView.Site site : view.sites()) {
                try {
                    if (!view.world()
                        .isLoaded(site.x(), site.y(), site.z())) {
                        continue;
                    }
                    TileEntity tile = view.world()
                        .getTileEntity(site.x(), site.y(), site.z());
                    if (tile instanceof EnergyEndpoint && !(tile instanceof TileEntityCalculatorController)
                        && seen.add(tile)) {
                        TransferEnergy.Node node = nodeOf(tile, -1);
                        if (node != null) {
                            total = saturatedAdd(total, node.capacity());
                        }
                    }
                } catch (Throwable ignored) {
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                        io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                        "Transfer Calculator energy operation failed",
                        ignored);
                    // Ignore unreadable sites.
                }
            }
            return total;
        }

        @Override
        public long receive(long amount, boolean simulate) {
            long moved = put(amount, simulate);
            if (!simulate) {
                view.bookFed(io.github.miguelsilvaporto.sccport.controller.PowerGroups.SRC_TRANSFER, moved);
            }
            return moved;
        }

        private long put(long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            long remaining = amount;
            Set<Object> seen = seen();
            try {
                for (ConnectorRef connector : view.storages()) {
                    if (remaining <= 0L) {
                        break;
                    }
                    if (connector == null || !connector.alive() || !connector.writes()) {
                        continue;
                    }
                    TileEntity tile = targetTile(connector);
                    if (tile == null || tile instanceof TileEntityCalculatorController || !seen.add(tile)) {
                        continue;
                    }
                    TransferEnergy.Node node = nodeOf(tile, connector.targetSide());
                    if (node == null || !node.canReceive()) {
                        continue;
                    }
                    long accepted = node.receive(remaining, simulate);
                    accepted = Math.max(0L, Math.min(remaining, accepted));
                    remaining -= accepted;
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                // Continue with the controllers below.
            }
            try {
                for (NetworkView.Site site : view.sites()) {
                    if (remaining <= 0L) {
                        break;
                    }
                    if (!view.world()
                        .isLoaded(site.x(), site.y(), site.z())) {
                        continue;
                    }
                    TileEntity tile = view.world()
                        .getTileEntity(site.x(), site.y(), site.z());
                    if (tile instanceof EnergyEndpoint && !(tile instanceof TileEntityCalculatorController)
                        && seen.add(tile)) {
                        TransferEnergy.Node node = nodeOf(tile, -1);
                        if (node != null && node.canReceive()) {
                            long accepted = node.receive(remaining, simulate);
                            remaining -= Math.max(0L, Math.min(remaining, accepted));
                        }
                    }
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                // Continue with the controllers below.
            }
            for (TileEntityCalculatorController controller : controllers()) {
                if (remaining <= 0L) {
                    break;
                }
                if (!seen.add(controller)) {
                    continue;
                }
                long accepted = controller.energy()
                    .receiveInternal((int) Math.min(remaining, Integer.MAX_VALUE), simulate);
                remaining -= Math.max(0L, Math.min(remaining, accepted));
            }
            return amount - remaining;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            if (view.isShed(io.github.miguelsilvaporto.sccport.controller.PowerGroups.EXPORT)) {
                return 0L;
            }
            long moved = take(amount, simulate);
            if (!simulate) {
                view.bookDraw(io.github.miguelsilvaporto.sccport.controller.PowerGroups.EXPORT, moved);
            }
            return moved;
        }

        private long take(long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            long remaining = amount;
            Set<Object> seen = seen();
            try {
                List<ConnectorRef> order = view.takeOrder();
                for (ConnectorRef connector : order) {
                    if (remaining <= 0L) {
                        break;
                    }
                    if (connector == null || !connector.alive() || !connector.reads()) {
                        continue;
                    }
                    TileEntity tile = targetTile(connector);
                    if (tile == null || tile instanceof TileEntityCalculatorController || !seen.add(tile)) {
                        continue;
                    }
                    TransferEnergy.Node node = nodeOf(tile, connector.targetSide());
                    if (node == null || !node.canExtract()) {
                        continue;
                    }
                    long taken = node.extract(remaining, simulate);
                    remaining -= Math.max(0L, Math.min(remaining, taken));
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                // Continue with the controllers below.
            }
            try {
                for (NetworkView.Site site : view.sites()) {
                    if (remaining <= 0L) {
                        break;
                    }
                    if (!view.world()
                        .isLoaded(site.x(), site.y(), site.z())) {
                        continue;
                    }
                    TileEntity tile = view.world()
                        .getTileEntity(site.x(), site.y(), site.z());
                    if (tile instanceof EnergyEndpoint && !(tile instanceof TileEntityCalculatorController)
                        && seen.add(tile)) {
                        TransferEnergy.Node node = nodeOf(tile, -1);
                        if (node != null && node.canExtract()) {
                            long taken = node.extract(remaining, simulate);
                            remaining -= Math.max(0L, Math.min(remaining, taken));
                        }
                    }
                }
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                // Continue with the controllers below.
            }
            for (TileEntityCalculatorController controller : controllers()) {
                if (remaining <= 0L) {
                    break;
                }
                if (!seen.add(controller)) {
                    continue;
                }
                long taken = controller.energy()
                    .spareEnergy(remaining, simulate);
                remaining -= Math.max(0L, Math.min(remaining, taken));
            }
            return amount - remaining;
        }

        private TileEntity targetTile(ConnectorRef connector) {
            StorageWorld world = view.world();
            if (world == null) {
                return null;
            }
            int x = connector.targetX();
            int y = connector.targetY();
            int z = connector.targetZ();
            try {
                if (!world.isLoaded(x, y, z)) {
                    return null;
                }
                return world.getTileEntity(x, y, z);
            } catch (Throwable ignored) {
                io.github.miguelsilvaporto.sccport.diagnostics.SccLog.warning(
                    io.github.miguelsilvaporto.sccport.diagnostics.SccLog.Part.NETWORK,
                    "Transfer Calculator energy operation failed",
                    ignored);
                return null;
            }
        }
    }

    private static long clamp(long value, long max) {
        if (value <= 0L) {
            return 0L;
        }
        return Math.min(value, Math.max(0L, max));
    }

    private static long saturatedAdd(long first, long second) {
        if (second <= 0L) {
            return first;
        }
        if (Long.MAX_VALUE - first < second) {
            return Long.MAX_VALUE;
        }
        return first + second;
    }
}
