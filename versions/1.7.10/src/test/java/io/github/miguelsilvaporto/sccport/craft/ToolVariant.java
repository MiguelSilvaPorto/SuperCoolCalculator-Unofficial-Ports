package io.github.miguelsilvaporto.sccport.craft;

import java.util.Arrays;
import java.util.List;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** The two tool wear styles required by the task: damage value and NBT only. */
abstract class ToolVariant {

    abstract String name();

    abstract Item newTool(int maxUses);

    abstract ItemStack fresh(Item tool);

    abstract ItemStack withRemaining(Item tool, int maxUses, int remaining);

    ToolKind kind(Item tool) {
        ToolKind kind = ToolLogic.describe(fresh(tool));
        if (kind == null) {
            throw new AssertionError("fresh test tool is not a tool kind");
        }
        return kind;
    }

    long remaining(Item tool, ItemStack stack) {
        return ToolLogic.remainingUses(stack, kind(tool));
    }

    static List<ToolVariant> all() {
        return Arrays.asList(new DamageVariant(), new NbtVariant());
    }

    @Override
    public String toString() {
        return name();
    }

    private static final class DamageVariant extends ToolVariant {

        @Override
        String name() {
            return "damage-wear";
        }

        @Override
        Item newTool(int maxUses) {
            return new TestItems.DamageToolItem(maxUses);
        }

        @Override
        ItemStack fresh(Item tool) {
            return new ItemStack(tool, 1, 0);
        }

        @Override
        ItemStack withRemaining(Item tool, int maxUses, int remaining) {
            return new ItemStack(tool, 1, maxUses - remaining);
        }
    }

    private static final class NbtVariant extends ToolVariant {

        private static final int TOOL_TYPE_DAMAGE = 7;

        @Override
        String name() {
            return "nbt-wear";
        }

        @Override
        Item newTool(int maxUses) {
            return new TestItems.NbtToolItem(maxUses);
        }

        @Override
        ItemStack fresh(Item tool) {
            return new ItemStack(tool, 1, TOOL_TYPE_DAMAGE);
        }

        @Override
        ItemStack withRemaining(Item tool, int maxUses, int remaining) {
            if (remaining >= maxUses) {
                return fresh(tool);
            }
            return TestItems.wornNbtTool((TestItems.NbtToolItem) tool, TOOL_TYPE_DAMAGE, maxUses - remaining);
        }
    }
}
