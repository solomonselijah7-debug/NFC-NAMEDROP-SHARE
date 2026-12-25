package com.example.nfc

import android.app.Activity
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep

object NfcTapHelper {

    /**
     * Enables NFC Reader Mode safely on devices with NFC hardware enabled.
     * Returns true if Reader Mode was activated, false otherwise.
     */
    fun enableReaderMode(activity: Activity, callback: NfcAdapter.ReaderCallback): Boolean {
        val adapter = runCatching { NfcAdapter.getDefaultAdapter(activity) }.getOrNull() ?: return false
        if (!adapter.isEnabled) return false
        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        return runCatching {
            adapter.enableReaderMode(activity, callback, flags, null)
            true
        }.getOrDefault(false)
    }

    fun disableReaderMode(activity: Activity) {
        val adapter = runCatching { NfcAdapter.getDefaultAdapter(activity) }.getOrNull() ?: return
        runCatching { adapter.disableReaderMode(activity) }
    }

    /**
     * Performs a two-way ISO-DEP APDU exchange with the peer's NameDropHceService.
     * Automatically falls back to the standard 12-byte SELECT_APDU if the peer only accepts legacy SELECT.
     */
    fun exchangeWithPeer(tag: Tag?, outgoingPayload: String = NameDropHceService.currentPayload): Result<NfcContactPayload> {
        val isoDep = IsoDep.get(tag)
            ?: return Result.failure(IllegalStateException("Tag is not IsoDep compatible."))
        return try {
            isoDep.timeout = 2200
            isoDep.connect()

            var response = isoDep.transceive(NameDropHceService.buildTwoWaySelectApdu(outgoingPayload))
            if (!isStatusOk(response)) {
                response = isoDep.transceive(NameDropHceService.SELECT_APDU)
            }
            if (!isStatusOk(response) || response == null || response.size < 2) {
                return Result.failure(IllegalStateException("Peer did not respond with NameDrop status OK."))
            }

            val payloadBytes = response.copyOfRange(0, response.size - 2)
            val receivedText = String(payloadBytes, Charsets.UTF_8)
            Result.success(NameDropHceService.parsePayload(receivedText))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { isoDep.close() }
        }
    }

    private fun isStatusOk(response: ByteArray?): Boolean {
        if (response == null || response.size < 2) return false
        val sw1 = response[response.size - 2]
        val sw2 = response[response.size - 1]
        return sw1 == NameDropHceService.STATUS_OK[0] && sw2 == NameDropHceService.STATUS_OK[1]
    }
}
