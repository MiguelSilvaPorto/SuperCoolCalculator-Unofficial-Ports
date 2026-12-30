package io.github.miguelsilvaporto.sccport.diagnostics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.miguelsilvaporto.sccport.CommandNetwork;

/** {@code /scc report} and {@code /scc relatorio}: permission gate, small steps and chat answer. */
class ReportCommandTest {

    @TempDir
    Path temp;

    @BeforeEach
    void setUp() {
        SccLog.resetForTests();
        SccLog.configureForTests(
            temp.resolve("scc")
                .toFile(),
            1024 * 1024,
            5,
            128);
    }

    @AfterEach
    void tearDown() {
        SccLog.resetForTests();
    }

    private static ICommandSender sender(final boolean operator, final List<IChatComponent> messages) {
        return (ICommandSender) Proxy.newProxyInstance(
            ReportCommandTest.class.getClassLoader(),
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
                        return "report_test";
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

    @Test
    void playerWithoutPermissionIsRefusedAndNoReportIsStarted() {
        List<IChatComponent> messages = new ArrayList<IChatComponent>();
        new CommandNetwork().processCommand(sender(false, messages), new String[] { "report" });
        assertEquals(1, messages.size());
        assertEquals("scc.cmd.report.noperm", ((ChatComponentTranslation) messages.get(0)).getKey());
        new CommandNetwork().processCommand(sender(false, messages), new String[] { "relatorio" });
        assertEquals(2, messages.size());
        String[] names = temp.resolve("scc")
            .toFile()
            .list();
        assertTrue(names == null || names.length == 0 || !names[0].startsWith("scc-report-"));
    }

    @Test
    void operatorGetsTheFileNameAndFaultCountInChat() {
        SccLog.fault(SccLog.Part.ORDER, "command-test", "a fault for the report", new IllegalStateException("x"));
        List<IChatComponent> messages = new ArrayList<IChatComponent>();
        ICommandSender operator = sender(true, messages);
        new CommandNetwork().processCommand(operator, new String[] { "relatorio" });
        for (int i = 0; i < 20 && messages.isEmpty(); i++) {
            SccReport.tickServer();
        }
        assertEquals(1, messages.size());
        ChatComponentTranslation done = (ChatComponentTranslation) messages.get(0);
        assertEquals("scc.cmd.report.done", done.getKey());
        String fileName = String.valueOf(done.getFormatArgs()[0]);
        assertTrue(fileName.startsWith("scc-report-") && fileName.endsWith(".txt"), fileName);
        assertEquals(Long.valueOf(1L), done.getFormatArgs()[1]);
        assertTrue(
            temp.resolve("scc")
                .resolve(fileName)
                .toFile()
                .isFile());
    }
}
