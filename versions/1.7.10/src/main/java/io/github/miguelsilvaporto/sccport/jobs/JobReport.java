/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Job explanation in chat, adapted from Super Cool Calculator 1.7.3 (MIT, XxRonaldxX)
 * network/JobReport.java. See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.util.List;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import io.github.miguelsilvaporto.sccport.lang.Localized;
import io.github.miguelsilvaporto.sccport.storage.NetworkView;

/** Chat explanation of the leading job of a network. */
public final class JobReport {

    private JobReport() {}

    public static void explain(EntityPlayerMP player, World world, NetworkView view) {
        if (player == null || world == null) {
            return;
        }
        List<JobView> jobs = JobCatalog.list(world, view, true);
        JobView job = null;
        for (JobView candidate : jobs) {
            if (candidate != null && candidate.target != null && !candidate.finished()) {
                job = candidate;
                if (JobDiagnosis.blocked(candidate.state)) {
                    break;
                }
            }
        }
        if (job == null && !jobs.isEmpty()) {
            job = jobs.get(0);
        }
        player.addChatMessage(
            new ChatComponentTranslation("scc.gui.report.job.title")
                .setChatStyle(new net.minecraft.util.ChatStyle().setColor(EnumChatFormatting.AQUA)));
        if (job == null) {
            player.addChatMessage(new ChatComponentTranslation("scc.msg.explain.none"));
            return;
        }
        ItemStack icon = job.target.toStack(1);
        IChatComponent name = itemName(icon);
        player.addChatMessage(
            new ChatComponentTranslation(
                "scc.msg.explain.job",
                Long.valueOf(job.amount),
                name,
                Integer.valueOf(job.stepOneBased()),
                Integer.valueOf(job.stepCount)));
        player.addChatMessage(new ChatComponentTranslation(JobDiagnosis.headKey(job.state)));
        if (job.hint != null && !job.hint.isEmpty()) {
            player.addChatMessage(new ChatComponentText(Localized.translate(job.hint)));
        }
        String fix = JobDiagnosis.fixKey(job.state);
        if (fix != null) {
            player.addChatMessage(new ChatComponentTranslation(fix));
        }
        if (job.stepIndex >= 0 && job.stepIndex < job.steps.size()) {
            JobView.Step step = job.steps.get(job.stepIndex);
            player.addChatMessage(
                new ChatComponentTranslation(
                    "scc.msg.explain.step",
                    itemName(step.output == null ? null : step.output.toStack(1)),
                    Integer.valueOf(step.outputCount),
                    Long.valueOf(step.done),
                    Long.valueOf(step.crafts)));
            player.addChatMessage(new ChatComponentTranslation("scc.msg.explain.type", step.type));
            if (!step.missing.isEmpty()) {
                player.addChatMessage(new ChatComponentTranslation("scc.gui.report.job.ingredients"));
                int count = 0;
                for (JobView.Missing missing : step.missing) {
                    player.addChatMessage(
                        new ChatComponentTranslation(
                            "scc.gui.jobs.missing",
                            Long.valueOf(missing.need),
                            itemName(missing.item == null ? null : missing.item.toStack(1)),
                            Long.valueOf(missing.have)));
                    if (++count >= 6) {
                        break;
                    }
                }
            }
        }
    }

    private static IChatComponent itemName(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return new ChatComponentText("?");
        }
        try {
            return stack.func_151000_E();
        } catch (RuntimeException e) {
            return new ChatComponentText(
                String.valueOf(
                    stack.getItem()
                        .getUnlocalizedName()));
        }
    }
}
