package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.lang.ChatNumbers;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeCatalog;
import io.github.miguelsilvaporto.sccport.processing.MachineRecipeStats;
import io.github.miguelsilvaporto.sccport.processing.RailcraftRecipeReader;
import mods.railcraft.api.crafting.RailcraftCraftingManager;

/** {@code /scc status}: permission gate and the complete accounting lines. */
class StatusCommandTest {

    @AfterEach
    void clear() {
        MachineRecipeCatalog.clear();
        RailcraftCraftingManager.cokeOven = null;
        RailcraftCraftingManager.blastFurnace = null;
    }

    /**
     * The game asks this first and refuses unknown commands to ordinary players, so help and the manual never opened.
     */
    @Test
    void everyPlayerMayAskForHelpAndTheManual() {
        List<IChatComponent> messages = new ArrayList<IChatComponent>();
        ICommandSender player = sender(false, messages);
        assertTrue(new CommandNetwork().canCommandSenderUseCommand(player));
        new CommandNetwork().processCommand(player, new String[] { "help" });
        assertTrue(messages.size() > 1);
        messages.clear();
        new CommandNetwork().processCommand(player, new String[] { "status" });
        assertEquals("scc.cmd.status.noperm", ((ChatComponentTranslation) messages.get(0)).getKey());
    }

    @Test
    void operatorSeesEveryStatusSectionAndRefusesNothingSilently() {
        final List<IChatComponent> messages = new ArrayList<IChatComponent>();
        ICommandSender operator = sender(true, messages);
        new CommandNetwork().processCommand(operator, new String[] { "status" });
        List<String> keys = new ArrayList<String>();
        for (IChatComponent message : messages) {
            assertTrue(message instanceof ChatComponentTranslation, String.valueOf(message));
            keys.add(((ChatComponentTranslation) message).getKey());
        }
        assertEquals(
            java.util.Arrays.asList(
                "scc.cmd.status.header",
                "scc.cmd.status.lists",
                "scc.cmd.status.recipes",
                "scc.cmd.status.included",
                "scc.cmd.status.left",
                "scc.cmd.status.assembly",
                "scc.vault.status"),
            keys);
        MachineRecipeStats.Summary summary = MachineRecipeCatalog.status();
        assertTrue(
            summary.balanced(),
            summary.totals()
                .summary());
        assertEquals(0, summary.readLists(), "status alone must not read any recipe list");
    }

    @Test
    void statusShowsReadListsRecipesAndRefusalReasonsFromCachedStats() {
        RailcraftCraftingManager.cokeOven = new RailcraftCraftingManager.Manager(
            Collections.<Object>singletonList(new Object()));
        MachineRecipeCatalog.indexFor(RailcraftRecipeReader.COKE_OVEN);
        MachineRecipeStats.Summary summary = MachineRecipeCatalog.status();
        assertEquals(1, summary.readLists());
        assertEquals(
            1L,
            summary.totals()
                .raw());
        assertEquals(
            1L,
            summary.totals()
                .refused(MachineRecipeStats.Refusal.NO_INPUT));
        assertTrue(
            summary.balanced(),
            summary.totals()
                .summary());

        final List<IChatComponent> messages = new ArrayList<IChatComponent>();
        new CommandNetwork().processCommand(sender(true, messages), new String[] { "status" });
        assertEquals(7, messages.size());
        ChatComponentTranslation lists = (ChatComponentTranslation) messages.get(1);
        assertEquals("1", rawNumber(lists.getFormatArgs()[1]));
        ChatComponentTranslation recipes = (ChatComponentTranslation) messages.get(2);
        assertEquals("1", rawNumber(recipes.getFormatArgs()[0]));
        ChatComponentTranslation left = (ChatComponentTranslation) messages.get(4);
        assertEquals("1", rawNumber(left.getFormatArgs()[2]), "no_input refusal is shown");
        ChatComponentTranslation vault = (ChatComponentTranslation) messages.get(6);
        assertEquals("scc.vault.status", vault.getKey());
        assertEquals(6, vault.getFormatArgs().length, "file counts, waiting writes and failures are shown");
    }

    @Test
    void playerWithoutPermissionIsRefusedWithoutReadingRecipes() {
        final List<IChatComponent> messages = new ArrayList<IChatComponent>();
        ICommandSender player = sender(false, messages);
        new CommandNetwork().processCommand(player, new String[] { "status" });
        assertEquals(1, messages.size());
        assertEquals("scc.cmd.status.noperm", ((ChatComponentTranslation) messages.get(0)).getKey());
    }

    private static String rawNumber(Object arg) {
        assertTrue(arg instanceof ChatComponentTranslation, "expected a number component but was " + arg);
        ChatComponentTranslation marker = (ChatComponentTranslation) arg;
        assertEquals(ChatNumbers.KEY, marker.getKey());
        assertEquals(1, marker.getFormatArgs().length);
        return String.valueOf(marker.getFormatArgs()[0]);
    }

    private static ICommandSender sender(final boolean operator, final List<IChatComponent> messages) {
        return (ICommandSender) Proxy.newProxyInstance(
            StatusCommandTest.class.getClassLoader(),
            new Class<?>[] { ICommandSender.class },
            new InvocationHandler() {

                @Override
                public Object invoke(Object proxy, Method method, Object[] args) {
                    String name = method.getName();
                    if ("canCommandSenderUseCommand".equals(name)) {
                        return Boolean.valueOf(operator);
                    }
                    if ("addChatMessage".equals(name)) {
                        if (args != null && args.length > 0 && args[0] instanceof IChatComponent) {
                            messages.add((IChatComponent) args[0]);
                        }
                        return null;
                    }
                    if ("getCommandSenderName".equals(name)) {
                        return "scc_status_test";
                    }
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) {
                        return Boolean.FALSE;
                    }
                    if (type == int.class) {
                        return Integer.valueOf(0);
                    }
                    if (type == long.class) {
                        return Long.valueOf(0L);
                    }
                    return null;
                }
            });
    }
}
