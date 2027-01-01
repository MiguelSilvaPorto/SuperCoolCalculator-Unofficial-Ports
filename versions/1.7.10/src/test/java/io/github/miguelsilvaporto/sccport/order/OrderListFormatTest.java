package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.client.OrderBookClient;
import io.github.miguelsilvaporto.sccport.order.client.OrderClipboard;
import io.github.miguelsilvaporto.sccport.order.client.OrderFormat;
import io.github.miguelsilvaporto.sccport.order.client.StockChart;
import io.github.miguelsilvaporto.sccport.storage.ItemKey;

class OrderListFormatTest {

    @Test
    void shortNumbersFollowTheGameLanguage() {
        assertEquals("999", OrderFormat.shortNumber(999L, "en_US"));
        assertEquals("10.0k", OrderFormat.shortNumber(10000L, "en_US"));
        assertEquals("10,0k", OrderFormat.shortNumber(10000L, "pt_BR"));
        assertEquals("1.5M", OrderFormat.shortNumber(1500000L, "en_US"));
        assertEquals("1,5M", OrderFormat.shortNumber(1500000L, "pt_BR"));
        assertEquals("2.0B", OrderFormat.shortNumber(2000000000L, "en_US"));
        assertEquals("-15.0k", OrderFormat.shortNumber(-15000L, "en_US"));
        assertEquals("1,234", OrderFormat.shortNumber(1234L, "en_US"));
        assertEquals("1.234", OrderFormat.shortNumber(1234L, "pt_BR"));
    }

    @Test
    void stockChartSeriesAndRangeIgnoreUnknownPoints() {
        long[] fine = new long[StockWatch.FINE];
        Arrays.fill(fine, StockWatch.UNKNOWN);
        fine[0] = 5L;
        fine[1] = 9L;
        fine[2] = 3L;
        long[] coarse = new long[StockWatch.COARSE];
        Arrays.fill(coarse, StockWatch.UNKNOWN);
        ItemKey key = ItemKey.of(new net.minecraft.item.ItemStack(new net.minecraft.item.Item(), 1));
        OrderBookClient.Watch watch = new OrderBookClient.Watch(
            key,
            true,
            0L,
            10,
            9L,
            fine,
            new long[StockWatch.FINE],
            coarse,
            0L,
            true,
            false,
            false);
        assertEquals(5L, StockChart.series(watch, false)[0]);
        assertEquals(StockWatch.UNKNOWN, StockChart.series(watch, true)[0]);
        long[] range = StockChart.range(watch, false);
        assertEquals(3L, range[0]);
        assertEquals(9L, range[1]);
        assertNull(StockChart.range(watch, true), "all unknown points have no range");
        assertNull(StockChart.range(null, false));
        assertEquals(0, StockChart.series(null, false).length);
    }

    @Test
    void watchPinnedWithoutPinsSaysSoInsteadOfTheFullWatchText() {
        assertEquals("scc.gui.watch.pinned.none", OrderFormat.pinnedStatusKey(0, 32, 0));
        assertEquals("scc.msg.watch.full", OrderFormat.pinnedStatusKey(3, 0, 0));
        assertEquals("scc.gui.watch.pinned.already", OrderFormat.pinnedStatusKey(3, 29, 0));
        assertEquals("scc.gui.watch.pinned.done", OrderFormat.pinnedStatusKey(3, 29, 2));
    }

    @Test
    void clipboardImportReportsLinesThatWereNotUnderstood() {
        NBTTagCompound clip = new NBTTagCompound();
        clip.setString("r", "imported");
        clip.setInteger("n", 2);
        clip.setInteger("dropped", 0);
        clip.setInteger("unknown", 3);
        OrderClipboard.Notice notice = OrderClipboard.read(clip);
        assertEquals("scc.gui.orderlist.clipboard.imported", notice.key());
        assertEquals(3, notice.unknown());
        String text = notice.text(new OrderClipboard.Translator() {

            @Override
            public String format(String key, Object... args) {
                if (args == null || args.length == 0) {
                    return key;
                }
                StringBuilder out = new StringBuilder(key);
                for (Object arg : args) {
                    out.append('|')
                        .append(arg);
                }
                return out.toString();
            }
        });
        assertTrue(text.contains("scc.gui.orderlist.clipboard.unknown|3"), text);
        assertTrue(text.contains("scc.gui.orderlist.clipboard.imported|2|0"), text);
        NBTTagCompound clean = new NBTTagCompound();
        clean.setString("r", "done");
        clean.setInteger("n", 1);
        clean.setInteger("unknown", 0);
        String without = OrderClipboard.read(clean)
            .text(new OrderClipboard.Translator() {

                @Override
                public String format(String key, Object... args) {
                    return key;
                }
            });
        assertTrue(!without.contains("unknown"), without);
    }
}
