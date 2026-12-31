package io.github.miguelsilvaporto.sccport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import org.junit.jupiter.api.Test;

class SccExtraCommandsTest {

    @Test
    void drainReportsNoWaterloggingIn1710() {
        List<IChatComponent> messages = new ArrayList<IChatComponent>();
        ICommandSender op = sender(true, messages);
        boolean handled = SccExtraCommands.handle(op, new String[] { "drain", "4" }, true);
        assertTrue(handled);
        assertEquals("scc.cmd.drain.none", ((ChatComponentTranslation) messages.get(0)).getKey());
    }

    @Test
    void profileTogglesAndReports() {
        List<IChatComponent> messages = new ArrayList<IChatComponent>();
        ICommandSender op = sender(true, messages);
        assertTrue(SccExtraCommands.handle(op, new String[] { "profile", "on" }, true));
        assertEquals("scc.cmd.profile.on", ((ChatComponentTranslation) messages.get(0)).getKey());
        messages.clear();
        assertTrue(SccExtraCommands.handle(op, new String[] { "profile" }, true));
        assertEquals("scc.cmd.profile.report", ((ChatComponentTranslation) messages.get(0)).getKey());
        messages.clear();
        assertTrue(SccExtraCommands.handle(op, new String[] { "profile", "reset" }, true));
        assertEquals("scc.cmd.profile.reset", ((ChatComponentTranslation) messages.get(0)).getKey());
        messages.clear();
        assertTrue(SccExtraCommands.handle(op, new String[] { "profile", "off" }, true));
        assertEquals("scc.cmd.profile.off", ((ChatComponentTranslation) messages.get(0)).getKey());
        messages.clear();
        assertTrue(SccExtraCommands.handle(op, new String[] { "profile" }, true));
        assertEquals("scc.cmd.profile.notrunning", ((ChatComponentTranslation) messages.get(0)).getKey());
    }

    @Test
    void unknownCommandNotHandled() {
        List<IChatComponent> messages = new ArrayList<IChatComponent>();
        ICommandSender op = sender(true, messages);
        assertFalse(SccExtraCommands.handle(op, new String[] { "nope" }, true));
        assertTrue(messages.isEmpty());
    }

    @Test
    void nonOpIsRefused() {
        List<IChatComponent> messages = new ArrayList<IChatComponent>();
        ICommandSender player = sender(false, messages);
        assertTrue(SccExtraCommands.handle(player, new String[] { "drain" }, false));
        assertEquals("scc.cmd.controller.nopermission", ((ChatComponentTranslation) messages.get(0)).getKey());
    }

    private static ICommandSender sender(final boolean operator, final List<IChatComponent> messages) {
        return (ICommandSender) Proxy.newProxyInstance(
            SccExtraCommandsTest.class.getClassLoader(),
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
                        return "scc_test";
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
