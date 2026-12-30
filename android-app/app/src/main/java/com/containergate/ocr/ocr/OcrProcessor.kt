package com.containergate.ocr.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.io.File

class OcrProcessor(private val context: Context) {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeLinesFromFile(file: File): List<OcrTextLine> {
        if (!file.exists()) return emptyList()
        val image = InputImage.fromFilePath(context, Uri.fromFile(file))
        val result = recognizer.process(image).await()
        val lines = mutableListOf<OcrTextLine>()
        for (block in result.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                lines.add(
                    OcrTextLine(
                        text = line.text,
                        left = box.left,
                        top = box.top,
                        right = box.right,
                        bottom = box.bottom
                    )
                )
            }
        }
        return lines
    }

    suspend fun scanLicensePlate(photoFile: File): LicensePlateOcrResult {
        val lines = recognizeLinesFromFile(photoFile)
        return LicensePlateParser.parse(lines)
    }

    suspend fun scanContainer(photoFile: File): ContainerOcrResult {
        val lines = recognizeLinesFromFile(photoFile)
        return ContainerIsoParser.parse(lines)
    }
}
