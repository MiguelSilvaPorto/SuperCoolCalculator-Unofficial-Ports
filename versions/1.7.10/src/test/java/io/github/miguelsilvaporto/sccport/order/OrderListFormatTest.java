package io.github.miguelsilvaporto.sccport.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import io.github.miguelsilvaporto.sccport.order.client.OrderBookClient;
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
}
