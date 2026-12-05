package com.hengji.app

import com.hengji.app.application.PickedImportDocument
import com.hengji.app.application.UserDocumentPolicy
import com.hengji.app.application.UserDocumentPurpose
import com.hengji.app.importflow.ImportDocumentFormat
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object JvmCsvBytesDecoder {
    fun decodeWithChineseCsvFallback(
        displayName: String,
        bytes: ByteArray,
        format: ImportDocumentFormat,
        purpose: UserDocumentPurpose,
    ): PickedImportDocument = try {
        UserDocumentPolicy.decode(
            displayName = displayName,
            bytes = bytes,
            format = format,
            purpose = purpose,
        )
    } catch (utf8Error: kotlin.text.CharacterCodingException) {
        if (format != ImportDocumentFormat.Csv || purpose != UserDocumentPurpose.TransactionImport) {
            throw utf8Error
        }
        val gbText = try {
            Charset.forName("GB18030")
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            throw utf8Error
        }
        UserDocumentPolicy.decode(
            displayName = displayName,
            bytes = gbText.encodeToByteArray(),
            format = format,
            purpose = purpose,
        )
    }
}
