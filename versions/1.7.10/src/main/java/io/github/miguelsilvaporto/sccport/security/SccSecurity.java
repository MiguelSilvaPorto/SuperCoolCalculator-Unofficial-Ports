/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Per-player network rights adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX),
 * network/SccSecurity.java and network/SccCommands.java (parse/show).
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.security;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.block.NetworkBlocks;
import io.github.miguelsilvaporto.sccport.controller.ControllerConfig;
import io.github.miguelsilvaporto.sccport.controller.TileEntityCalculatorController;
import io.github.miguelsilvaporto.sccport.forge.ForgePower;
import io.github.miguelsilvaporto.sccport.notice.SccNotices;
import io.github.miguelsilvaporto.sccport.storage.NetworkCache;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Server side rights of a network: owner, per-player bits and the checks every action uses. */
public final class SccSecurity {

    public static final double REACH = 12.0D;

    private SccSecurity() {}

    /** True only when the controller setting turns rights checks on. */
    public static boolean securityEnabled() {
        return ControllerConfig.get()
            .security();
    }

    /** One right bit; enum order is the column order of the Security Terminal window. */
    public enum Right {

        TAKE("take", 1),
        PUT("put", 2),
        ORDER("order", 4),
        BUILD("build", 8);

        public static final int ALL = 15;

        private final String id;
        private final int bit;

        Right(String id, int bit) {
            this.id = id;
            this.bit = bit;
        }

        public String id() {
            return id;
        }

        public int bit() {
            return bit;
        }

        public static Right of(String id) {
            if (id == null) {
                return null;
            }
            for (Right right : values()) {
                if (right.id.equalsIgnoreCase(id.trim())) {
                    return right;
                }
            }
            return null;
        }
    }

    /** A trusted player as shown in the Security Terminal window. */
    public static final class Trusted {

        private final UUID id;
        private final String name;
        private final int bits;

        public Trusted(UUID id, String name, int bits) {
            this.id = id;
            this.name = name == null ? "" : name;
            this.bits = bits & Right.ALL;
        }

        public UUID id() {
            return id;
        }

        public String name() {
            return name;
        }

        public int bits() {
            return bits;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Trusted)) {
                return false;
            }
            Trusted trusted = (Trusted) other;
            return bits == trusted.bits && (id == null ? trusted.id == null : id.equals(trusted.id))
                && name.equals(trusted.name);
        }

        @Override
        public int hashCode() {
            int result = id == null ? 0 : id.hashCode();
            result = 31 * result + name.hashCode();
            return 31 * result + bits;
        }
    }

    public static boolean isOperator(EntityPlayer player) {
        if (player == null) {
            return false;
        }
        try {
            return player.canCommandSenderUseCommand(2, "scc");
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** All controllers in a scanned network, in scan order. */
    public static List<TileEntityCalculatorController> controllers(NetworkView view) {
        if (view == null) {
            return Collections.emptyList();
        }
        List<TileEntityCalculatorController> found = new ArrayList<TileEntityCalculatorController>();
        for (NetworkView.Site site : view.sites()) {
            TileEntity tile;
            try {
                tile = view.world()
                    .getTileEntity(site.x(), site.y(), site.z());
            } catch (Throwable ignored) {
                tile = null;
            }
            if (tile instanceof TileEntityCalculatorController) {
                found.add((TileEntityCalculatorController) tile);
            }
        }
        // A network that is joined from another dimension keeps the rights of its own controller.
        for (NetworkView.Remote far : view.remote()) {
            TileEntity tile = far.world()
                .getTileEntity(
                    far.site()
                        .x(),
                    far.site()
                        .y(),
                    far.site()
                        .z());
            if (tile instanceof TileEntityCalculatorController) {
                found.add((TileEntityCalculatorController) tile);
            }
        }
        return found;
    }

    public static TileEntityCalculatorController firstController(NetworkView view) {
        List<TileEntityCalculatorController> list = controllers(view);
        return list.isEmpty() ? null : list.get(0);
    }

    /** Finds the controller of the network at the position without loading any chunk. */
    public static TileEntityCalculatorController controllerAt(World world, int x, int y, int z) {
        if (world == null || !world.blockExists(x, y, z)) {
            return null;
        }
        try {
            return firstController(NetworkCache.view(world, x, y, z));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean may(EntityPlayer player, NetworkView view, Right right) {
        if (player == null || view == null || right == null) {
            return true;
        }
        if (!securityEnabled()) {
            return true;
        }
        if (isOperator(player)) {
            return true;
        }
        TileEntityCalculatorController controller = firstController(view);
        if (controller == null) {
            return true;
        }
        UUID owner = controller.owner();
        UUID id = player.getUniqueID();
        if (owner == null || owner.equals(id)) {
            return true;
        }
        return (controller.effectiveRights(id) & right.bit()) != 0;
    }

    public static boolean mayId(UUID playerId, NetworkView view, Right right) {
        if (view == null || right == null) {
            return true;
        }
        if (!securityEnabled()) {
            return true;
        }
        TileEntityCalculatorController controller = firstController(view);
        if (controller == null) {
            return true;
        }
        if (playerId == null) {
            return false;
        }
        UUID owner = controller.owner();
        if (owner == null || owner.equals(playerId)) {
            return true;
        }
        return (controller.effectiveRights(playerId) & right.bit()) != 0;
    }

    public static boolean mayManage(EntityPlayer player, TileEntityCalculatorController controller) {
        if (player == null) {
            return false;
        }
        if (isOperator(player)) {
            return true;
        }
        if (controller == null) {
            return false;
        }
        UUID owner = controller.owner();
        return owner == null || owner.equals(player.getUniqueID());
    }

    public static boolean check(EntityPlayer player, NetworkView view, Right right) {
        if (may(player, view, right)) {
            return true;
        }
        if (player != null && right != null) {
            say(player, "scc.msg.security.denied", new ChatComponentTranslation("scc.right." + right.id()));
        }
        return false;
    }

    public static boolean check(EntityPlayer player, World world, int x, int y, int z, Right right) {
        if (world == null || world.isRemote
            || player == null
            || right == null
            || !securityEnabled()
            || isOperator(player)) {
            return true;
        }
        NetworkView view;
        try {
            view = world.blockExists(x, y, z) ? NetworkCache.view(world, x, y, z) : null;
        } catch (Throwable ignored) {
            view = null;
        }
        return check(player, view, right);
    }

    /**
     * Check against the network touching a non-network block (Star Anvil / Star Forge): their own
     * position is not a network site, so look at the six neighbours and the forge frame links.
     * Outside a network there is nothing to check and the action stays open as before.
     */
    public static boolean checkNear(EntityPlayer player, World world, int x, int y, int z, Right right) {
        if (world == null || world.isRemote
            || player == null
            || right == null
            || !securityEnabled()
            || isOperator(player)) {
            return true;
        }
        NetworkView view = touchingNetwork(world, x, y, z);
        return view == null || check(player, view, right);
    }

    /** The UUID-only version of {@link #checkNear} for a block still in flight. */
    public static boolean mayNear(UUID playerId, World world, int x, int y, int z, Right right) {
        if (world == null || world.isRemote || right == null || !securityEnabled()) {
            return true;
        }
        NetworkView view = touchingNetwork(world, x, y, z);
        return view == null || mayId(playerId, view, right);
    }

    private static NetworkView touchingNetwork(World world, int x, int y, int z) {
        int[][] neighbours = { { x, y, z }, { x + 1, y, z }, { x - 1, y, z }, { x, y + 1, z }, { x, y - 1, z },
            { x, y, z + 1 }, { x, y, z - 1 } };
        for (int[] position : neighbours) {
            NetworkView found = networkAt(world, position[0], position[1], position[2]);
            if (found != null) {
                return found;
            }
        }
        for (int[] position : ForgePower.scanPositions(x, y, z)) {
            NetworkView found = networkAt(world, position[0], position[1], position[2]);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static NetworkView networkAt(World world, int x, int y, int z) {
        if (!world.blockExists(x, y, z)) {
            return null;
        }
        try {
            if (!NetworkBlocks.isNetworkBlock(world.getBlock(x, y, z))) {
                return null;
            }
            NetworkView view = NetworkCache.view(world, x, y, z);
            return view != null && !view.sites()
                .isEmpty() && !controllers(view).isEmpty() ? view : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Break rule: the controller itself only its owner or an operator, everything else needs BUILD. */
    public static boolean checkBreak(EntityPlayer player, World world, int x, int y, int z, TileEntity tile) {
        if (player == null || world == null || world.isRemote) {
            return true;
        }
        if (!securityEnabled()) {
            return true;
        }
        if (isOperator(player)) {
            return true;
        }
        if (tile instanceof TileEntityCalculatorController) {
            if (mayManage(player, (TileEntityCalculatorController) tile)) {
                return true;
            }
            say(player, "scc.msg.security.controller");
            return false;
        }
        NetworkView view;
        try {
            view = world.blockExists(x, y, z) ? NetworkCache.view(world, x, y, z) : null;
        } catch (Throwable ignored) {
            view = null;
        }
        if ((view == null || controllers(view).isEmpty()) && world.blockExists(x, y, z)
            && !NetworkBlocks.isNetworkBlock(world.getBlock(x, y, z))) {
            NetworkView near = touchingNetwork(world, x, y, z);
            if (near != null) {
                view = near;
            }
        }
        return check(player, view, Right.BUILD);
    }

    /** True when placing an SCC block at placedPos is allowed next to every controller of the network. */
    public static boolean mayJoin(EntityPlayer player, NetworkView view, int placedX, int placedY, int placedZ) {
        if (player == null || view == null) {
            return true;
        }
        if (!securityEnabled()) {
            return true;
        }
        if (isOperator(player)) {
            return true;
        }
        for (TileEntityCalculatorController controller : controllers(view)) {
            if (controller.xCoord == placedX && controller.yCoord == placedY && controller.zCoord == placedZ) {
                continue;
            }
            UUID owner = controller.owner();
            UUID id = player.getUniqueID();
            if (owner != null && !owner.equals(id) && (controller.effectiveRights(id) & Right.BUILD.bit()) == 0) {
                return false;
            }
        }
        return true;
    }

    /** Placement helper that also tells the player why a secured network refused the block. */
    public static boolean checkJoin(EntityPlayer player, World world, int placedX, int placedY, int placedZ) {
        if (player == null || world == null || world.isRemote) {
            return true;
        }
        if (!mayJoin(player, world, placedX, placedY, placedZ)) {
            say(player, "scc.msg.security.denied", new ChatComponentTranslation("scc.right.build"));
            return false;
        }
        return true;
    }

    public static boolean mayJoin(EntityPlayer player, World world, int placedX, int placedY, int placedZ) {
        if (world == null || player == null || world.isRemote) {
            return true;
        }
        if (!securityEnabled()) {
            return true;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    int nx = placedX + dx;
                    int ny = placedY + dy;
                    int nz = placedZ + dz;
                    if (!world.blockExists(nx, ny, nz)) {
                        continue;
                    }
                    NetworkView view;
                    try {
                        view = NetworkCache.view(world, nx, ny, nz);
                    } catch (Throwable ignored) {
                        continue;
                    }
                    if (view != null && !mayJoin(player, view, placedX, placedY, placedZ)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    public static boolean inReach(EntityPlayer player, World world, int x, int y, int z) {
        if (player == null || world == null || !world.blockExists(x, y, z)) {
            return false;
        }
        double dx = Math.floor(player.posX) - x;
        double dy = Math.floor(player.posY) - y;
        double dz = Math.floor(player.posZ) - z;
        return dx * dx + dy * dy + dz * dz <= REACH * REACH;
    }

    public static int parse(String text) {
        if (text == null || text.trim()
            .isEmpty()) {
            return Right.ALL;
        }
        int bits = 0;
        for (String part : text.split("[,;+ ]")) {
            Right right = Right.of(part);
            if (right != null) {
                bits |= right.bit();
            }
        }
        return bits == 0 ? Right.ALL : bits;
    }

    public static String show(int bits) {
        bits &= Right.ALL;
        if (bits == Right.ALL) {
            return "all";
        }
        StringBuilder text = new StringBuilder();
        for (Right right : Right.values()) {
            if ((bits & right.bit()) != 0) {
                if (text.length() > 0) {
                    text.append(',');
                }
                text.append(right.id());
            }
        }
        return text.length() == 0 ? "none" : text.toString();
    }

    public static void say(EntityPlayer player, String key, Object... args) {
        SccNotices.actionBar(player, key, args);
    }

    public static void warn(EntityPlayer player, String key, Object... args) {
        if (player != null) {
            player.addChatMessage(
                new ChatComponentTranslation(key, io.github.miguelsilvaporto.sccport.lang.ChatNumbers.args(args)));
        }
    }
}
