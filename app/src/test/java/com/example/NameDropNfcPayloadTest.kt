package com.example

import com.example.nfc.NameDropHceService
import com.example.nfc.NfcContactPayload
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NameDropNfcPayloadTest {

    @Test
    fun selectApduMatchesCustomNameDropAid() {
        val expected = byteArrayOf(
            0x00, 0xA4.toByte(), 0x04, 0x00, 0x07,
            0xF0.toByte(), 0x4E, 0x44, 0x52, 0x4F, 0x50, 0x01
        )
        assertArrayEquals(expected, NameDropHceService.SELECT_APDU)
        assertArrayEquals(byteArrayOf(0x90.toByte(), 0x00), NameDropHceService.STATUS_OK)
        assertArrayEquals(byteArrayOf(0x6F, 0x00), NameDropHceService.STATUS_UNKNOWN)
    }

    @Test
    fun parseDefaultPayloadReturnsExpectedFields() {
        val parsed = NameDropHceService.parsePayload(NameDropHceService.DEFAULT_PAYLOAD)
        assertEquals("Elijah", parsed.name)
        assertEquals("@elijah", parsed.handle)
        assertEquals("Hi from NFC NameDrop Share!", parsed.message)
        assertFalse(parsed.isMediaMode)
    }

    @Test
    fun encodeAndParseContactRoundTripSanitizesPipes() {
        val encoded = NameDropHceService.encodePayload(
            name = "Maya|Lin",
            handle = "@mayalin",
            phone = "+1 415 555 0142",
            email = "maya@studio.dev",
            message = "Nice meeting you | today"
        )
        val parsed = NameDropHceService.parsePayload(encoded)
        assertEquals("Maya Lin", parsed.name)
        assertEquals("@mayalin", parsed.handle)
        assertEquals("+1 415 555 0142", parsed.phone)
        assertEquals("maya@studio.dev", parsed.email)
        assertEquals("Nice meeting you   today", parsed.message)
        assertFalse(parsed.isMediaMode)
    }

    @Test
    fun encodeAndParseMediaModeSetsCountAndFlag() {
        val encoded = NameDropHceService.encodePayload(
            name = "Elijah",
            message = "3 items ready via Quick Share",
            mode = NfcContactPayload.MODE_MEDIA,
            mediaCount = 3
        )
        val parsed = NameDropHceService.parsePayload(encoded)
        assertTrue(parsed.isMediaMode)
        assertEquals(3, parsed.mediaCount)
        assertEquals("Elijah", parsed.name)
    }

    @Test
    fun twoWaySelectApduStartsWithSelectHeader() {
        val apdu = NameDropHceService.buildTwoWaySelectApdu("NAME:Elijah|HANDLE:@elijah|MSG:Yo")
        assertTrue(apdu.size > NameDropHceService.SELECT_APDU.size)
        assertArrayEquals(
            NameDropHceService.SELECT_APDU,
            apdu.copyOfRange(0, NameDropHceService.SELECT_APDU.size)
        )
        val embedded = String(
            apdu.copyOfRange(NameDropHceService.SELECT_APDU.size, apdu.size),
            Charsets.UTF_8
        )
        assertEquals("Elijah", NameDropHceService.parsePayload(embedded).name)
    }

    @Test
    fun malformedOrBlankPayloadFallsBackGracefully() {
        val blank = NameDropHceService.parsePayload("   ")
        assertEquals("Nearby NFC Device", blank.name)

        val plain = NameDropHceService.parsePayload("Hello raw tag")
        assertEquals("Nearby NFC Device", plain.name)
        assertEquals("Hello raw tag", plain.message)
    }
}
