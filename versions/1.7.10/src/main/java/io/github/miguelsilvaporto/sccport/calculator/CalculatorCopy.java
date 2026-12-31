/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Clipboard text of the cost calculator, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * client/screen/CalculatorScreen.java copyToClipboard. Numbers and headings follow the language.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.calculator;

import io.github.miguelsilvaporto.sccport.craft.FluidKey;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;
import io.github.miguelsilvaporto.sccport.window.TextSource;
import io.github.miguelsilvaporto.sccport.window.WindowNumbers;

/** Builds the copy-to-clipboard text of one calculator answer. */
public final class CalculatorCopy {

    public interface Names {

        String itemName(ItemKey key);

        String fluidName(FluidKey key);

        String machineName(String machineType);
    }

    private CalculatorCopy() {}

    public static String build(CalculatorAnswerData data, String targetName, TextSource text, Names names,
        String language) {
        if (data == null) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        out.append(
            text.text(
                "scc.calc.copy.title",
                WindowNumbers.grouped(data.getAmount(), language) + "x",
                targetName == null ? "" : targetName))
            .append("\n\n");
        out.append(text.text("scc.calc.copy.base"))
            .append('\n');
        for (CalculatorAnswerData.Entry entry : data.getBaseResources()) {
            appendEntry(out, entry, text, names, language);
        }
        for (CalculatorAnswerData.FluidEntry entry : data.getBaseFluids()) {
            out.append(
                String.format(
                    "%12s  %s%n",
                    WindowNumbers.grouped(entry.getAmount(), language) + " mB",
                    entry.getFluid() == null || names == null ? ""
                        : names.fluidName(entry.getFluid())));
        }
        if (!data.getSteps()
            .isEmpty()) {
            out.append('\n')
                .append(text.text("scc.calc.copy.steps"))
                .append('\n');
            int index = 1;
            for (CalculatorAnswerData.Step step : data.getSteps()) {
                out.append(
                    String.format(
                        "%3d. %10s  %-28s (%s x%s)%n",
                        index++,
                        WindowNumbers.grouped(step.getProduced(), language) + "x",
                        names == null || step.getItem() == null ? "" : names.itemName(step.getItem()),
                        names == null ? "" : names.machineName(step.getMachineType()),
                        WindowNumbers.grouped(step.getCrafts(), language)));
            }
        }
        if (!data.getLeftovers()
            .isEmpty()) {
            out.append('\n')
                .append(text.text("scc.calc.copy.surplus"))
                .append('\n');
            for (CalculatorAnswerData.Entry entry : data.getLeftovers()) {
                appendEntry(out, entry, text, names, language);
            }
        }
        if (data.isTruncated()) {
            out.append('\n')
                .append(text.text("scc.gui.truncated"))
                .append('\n');
        }
        return out.toString();
    }

    private static void appendEntry(StringBuilder out, CalculatorAnswerData.Entry entry, TextSource text, Names names,
        String language) {
        out.append(
            String.format(
                "%12s  %s%n",
                WindowNumbers.grouped(entry.getAmount(), language) + "x",
                names == null || entry.getItem() == null ? "" : names.itemName(entry.getItem())));
    }
}
