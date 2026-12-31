package io.github.miguelsilvaporto.sccport.block;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.util.IIcon;

import io.github.miguelsilvaporto.sccport.SccPort;

/** Block icons shared by the cable/connector/panel blocks and the ISBRHs; textures from SCC 1.7.3 (MIT, XxRonaldxX). */
public final class BlockIcons {

    public static IIcon cable;
    public static IIcon connectorFront;
    public static IIcon connectorBack;
    public static IIcon connectorSide;
    public static IIcon connectorTop;
    public static IIcon terminalFront;
    public static IIcon terminalBack;
    public static IIcon terminalSideL;
    public static IIcon terminalSideR;
    public static IIcon terminalTop;
    public static IIcon terminalBottom;
    public static IIcon craftingTerminalFront;
    public static IIcon craftingTerminalBack;
    public static IIcon craftingTerminalSideL;
    public static IIcon craftingTerminalSideR;
    public static IIcon craftingTerminalTop;
    public static IIcon craftingTerminalBottom;
    public static IIcon securityTerminalFront;
    public static IIcon securityTerminalBack;
    public static IIcon securityTerminalSideL;
    public static IIcon securityTerminalSideR;
    public static IIcon securityTerminalTop;
    public static IIcon securityTerminalBottom;
    public static IIcon antennaSide;
    public static IIcon antennaParts;
    public static IIcon antennaTop;
    public static IIcon antennaBottom;
    public static IIcon transmitterSide;
    public static IIcon transmitterActive;
    public static IIcon transmitterTop;
    public static IIcon transmitterBottom;
    public static IIcon receiverSide;
    public static IIcon receiverActive;
    public static IIcon receiverTop;
    public static IIcon receiverBottom;
    public static IIcon storageMonitorFront;
    public static IIcon storageMonitorBack;
    public static IIcon storageMonitorSide;
    public static IIcon storageMonitorTop;
    public static IIcon craftingMonitorFront;
    public static IIcon craftingMonitorBack;
    public static IIcon craftingMonitorSide;
    public static IIcon craftingMonitorTop;
    public static IIcon calculatorMonitorFront;
    public static IIcon calculatorMonitorBack;
    public static IIcon calculatorMonitorSide;
    public static IIcon calculatorMonitorTop;

    private BlockIcons() {}

    @cpw.mods.fml.relauncher.SideOnly(cpw.mods.fml.relauncher.Side.CLIENT)
    public static void register(IIconRegister register) {
        // Every time: each resource reload builds a new texture sheet, old icons would show other textures.
        cable = register.registerIcon(SccPort.MODID + ":cable");
        connectorFront = register.registerIcon(SccPort.MODID + ":storage_connector_front");
        connectorBack = register.registerIcon(SccPort.MODID + ":storage_connector_back");
        connectorSide = register.registerIcon(SccPort.MODID + ":storage_connector_side_l");
        connectorTop = register.registerIcon(SccPort.MODID + ":storage_connector_top");
        terminalFront = register.registerIcon(SccPort.MODID + ":terminal_front");
        terminalBack = register.registerIcon(SccPort.MODID + ":terminal_back");
        terminalSideL = register.registerIcon(SccPort.MODID + ":terminal_side_l");
        terminalSideR = register.registerIcon(SccPort.MODID + ":terminal_side_r");
        terminalTop = register.registerIcon(SccPort.MODID + ":terminal_top");
        terminalBottom = register.registerIcon(SccPort.MODID + ":terminal_bottom");
        craftingTerminalFront = register.registerIcon(SccPort.MODID + ":crafting_terminal_front");
        craftingTerminalBack = register.registerIcon(SccPort.MODID + ":crafting_terminal_back");
        craftingTerminalSideL = register.registerIcon(SccPort.MODID + ":crafting_terminal_side_l");
        craftingTerminalSideR = register.registerIcon(SccPort.MODID + ":crafting_terminal_side_r");
        craftingTerminalTop = register.registerIcon(SccPort.MODID + ":crafting_terminal_top");
        craftingTerminalBottom = register.registerIcon(SccPort.MODID + ":crafting_terminal_bottom");
        securityTerminalFront = register.registerIcon(SccPort.MODID + ":security_terminal_front");
        securityTerminalBack = register.registerIcon(SccPort.MODID + ":security_terminal_back");
        securityTerminalSideL = register.registerIcon(SccPort.MODID + ":security_terminal_side_l");
        securityTerminalSideR = register.registerIcon(SccPort.MODID + ":security_terminal_side_r");
        securityTerminalTop = register.registerIcon(SccPort.MODID + ":security_terminal_top");
        securityTerminalBottom = register.registerIcon(SccPort.MODID + ":security_terminal_bottom");
        antennaSide = register.registerIcon(SccPort.MODID + ":network_antenna");
        antennaParts = register.registerIcon(SccPort.MODID + ":network_antenna_parts");
        antennaTop = register.registerIcon(SccPort.MODID + ":network_antenna_top");
        antennaBottom = register.registerIcon(SccPort.MODID + ":network_antenna_bottom");
        transmitterSide = register.registerIcon(SccPort.MODID + ":wireless_transmitter");
        transmitterActive = register.registerIcon(SccPort.MODID + ":wireless_transmitter_active");
        transmitterTop = register.registerIcon(SccPort.MODID + ":wireless_transmitter_top");
        transmitterBottom = register.registerIcon(SccPort.MODID + ":wireless_transmitter_bottom");
        receiverSide = register.registerIcon(SccPort.MODID + ":wireless_receiver");
        receiverActive = register.registerIcon(SccPort.MODID + ":wireless_receiver_active");
        receiverTop = register.registerIcon(SccPort.MODID + ":wireless_receiver_top");
        receiverBottom = register.registerIcon(SccPort.MODID + ":wireless_receiver_bottom");
        storageMonitorFront = register.registerIcon(SccPort.MODID + ":storage_monitor_front");
        storageMonitorBack = register.registerIcon(SccPort.MODID + ":storage_monitor_back");
        storageMonitorSide = register.registerIcon(SccPort.MODID + ":storage_monitor_side");
        storageMonitorTop = register.registerIcon(SccPort.MODID + ":storage_monitor_top");
        craftingMonitorFront = register.registerIcon(SccPort.MODID + ":crafting_monitor_front");
        craftingMonitorBack = register.registerIcon(SccPort.MODID + ":crafting_monitor_back");
        craftingMonitorSide = register.registerIcon(SccPort.MODID + ":crafting_monitor_side");
        craftingMonitorTop = register.registerIcon(SccPort.MODID + ":crafting_monitor_top");
        calculatorMonitorFront = register.registerIcon(SccPort.MODID + ":calculator_monitor_front");
        calculatorMonitorBack = register.registerIcon(SccPort.MODID + ":calculator_monitor_back");
        calculatorMonitorSide = register.registerIcon(SccPort.MODID + ":calculator_monitor_side");
        calculatorMonitorTop = register.registerIcon(SccPort.MODID + ":calculator_monitor_top");
    }
}
