package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class TransferRateFormatterTest {
    @Test
    fun reportsSubMegabyteRatesInKilobytesWithoutInflatingThem() {
        assertEquals("", TransferRateFormatter.speed(0L))
        assertEquals("512 B/s", TransferRateFormatter.speed(512L))
        assertEquals("64 KB/s", TransferRateFormatter.speed(64L * 1024L))
        assertEquals("512 KB/s", TransferRateFormatter.speed(512L * 1024L))
    }

    @Test
    fun reportsMegabyteRatesWithOneDecimalPlace() {
        assertEquals("1.0 MB/s", TransferRateFormatter.speed(1024L * 1024L))
        assertEquals("1.5 MB/s", TransferRateFormatter.speed(1536L * 1024L))
    }

    @Test
    fun formatsEtaAndOmitsUnknownOrCompletedEstimates() {
        assertEquals("", TransferRateFormatter.eta(0L))
        assertEquals("", TransferRateFormatter.eta(-1L))
        assertEquals("剩余 0分1秒", TransferRateFormatter.eta(1L))
        assertEquals("剩余 1分0秒", TransferRateFormatter.eta(60L))
        assertEquals("剩余 2分5秒", TransferRateFormatter.eta(125L))
    }
}
