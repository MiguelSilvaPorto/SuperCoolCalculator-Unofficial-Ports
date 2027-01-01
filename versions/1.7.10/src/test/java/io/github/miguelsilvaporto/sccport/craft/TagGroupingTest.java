package io.github.miguelsilvaporto.sccport.craft;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.tag.NetworkTag;
import io.github.miguelsilvaporto.sccport.tag.NetworkTags;
import io.github.miguelsilvaporto.sccport.tag.TagEntry;
import io.github.miguelsilvaporto.sccport.tag.TagGrouping;
import io.github.miguelsilvaporto.sccport.tag.TagRule;

class TagGroupingTest {

    private static ItemStack stack(Item item) {
        return new ItemStack(item, 1, 0);
    }

    @Test
    void groupsByFirstMatchingTagAndPutsUntaggedLast() {
        Item iron = TestItems.item();
        Item gold = TestItems.item();
        Item dirt = TestItems.item();
        NetworkTags tags = new NetworkTags();
        NetworkTag ironTag = new NetworkTag("Iron", stack(iron), 0xAAAAAA, TagRule.NONE);
        ironTag.addEntry(TagEntry.item(true, stack(iron)));
        NetworkTag goldTag = new NetworkTag("Gold", stack(gold), 0xFFCC00, TagRule.NONE);
        goldTag.addEntry(TagEntry.item(true, stack(gold)));
        tags.add(ironTag);
        tags.add(goldTag);

        List<ItemStack> entries = Arrays.asList(stack(dirt), stack(gold), stack(iron));
        TagGrouping.Result<ItemStack> result = TagGrouping
            .group(entries, tags, new TagGrouping.EntryAccess<ItemStack>() {

                @Override
                public ItemStack stack(ItemStack entry) {
                    return entry;
                }
            });

        assertEquals(3, result.flatEntries.size());
        // first tag group (Iron) comes first, then Gold, then untagged (dirt) last
        assertSame(
            iron,
            result.flatEntries.get(0)
                .getItem());
        assertSame(
            gold,
            result.flatEntries.get(1)
                .getItem());
        assertSame(
            dirt,
            result.flatEntries.get(2)
                .getItem());
        assertEquals(3, result.sections.size());
        assertEquals("Iron", result.sections.get(0).tag.getName());
        assertEquals("Gold", result.sections.get(1).tag.getName());
        assertNull(result.sections.get(2).tag);
    }

    @Test
    void collapsedSectionHidesItsItems() {
        Item iron = TestItems.item();
        Item dirt = TestItems.item();
        NetworkTags tags = new NetworkTags();
        NetworkTag ironTag = new NetworkTag("Iron", stack(iron), 0xAAAAAA, TagRule.NONE);
        ironTag.addEntry(TagEntry.item(true, stack(iron)));
        tags.add(ironTag);

        List<ItemStack> entries = Arrays.asList(stack(iron), stack(dirt));
        Set<Integer> collapsed = new HashSet<Integer>();
        collapsed.add(Integer.valueOf(0)); // collapse Iron
        TagGrouping.Result<ItemStack> result = TagGrouping
            .group(entries, tags, collapsed, new TagGrouping.EntryAccess<ItemStack>() {

                @Override
                public ItemStack stack(ItemStack entry) {
                    return entry;
                }
            });

        assertEquals(2, result.flatEntries.size());
        // visible only contains untagged dirt (Iron was collapsed)
        assertEquals(1, result.visibleEntries.size());
        assertSame(
            dirt,
            result.visibleEntries.get(0)
                .getItem());
        // headers still present
        assertEquals(2, result.visibleHeaders.size());
    }

    @Test
    void firstMatchingTagInPriorityOrderWins() {
        Item item = TestItems.item();
        NetworkTags tags = new NetworkTags();
        NetworkTag first = new NetworkTag("First", stack(item), 0x111111, TagRule.NONE);
        first.addEntry(TagEntry.item(true, stack(item)));
        NetworkTag second = new NetworkTag("Second", stack(item), 0x222222, TagRule.NONE);
        second.addEntry(TagEntry.item(true, stack(item)));
        tags.add(first);
        tags.add(second);

        List<ItemStack> entries = Collections.singletonList(stack(item));
        TagGrouping.Result<ItemStack> result = TagGrouping
            .group(entries, tags, new TagGrouping.EntryAccess<ItemStack>() {

                @Override
                public ItemStack stack(ItemStack entry) {
                    return entry;
                }
            });
        assertEquals(1, result.sections.size());
        assertEquals("First", result.sections.get(0).tag.getName());
    }
}
