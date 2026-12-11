package `in`.rahulja.medicinekit.utils

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.GenerationConfig
import com.google.ai.client.generativeai.type.Schema
import com.google.ai.client.generativeai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.os.Build
import android.provider.MediaStore
import java.io.IOException
import kotlin.math.max

@Serializable
data class AiMedicineResult(
    val name: String = "",
    val salts: String = "",
    val dose: String = "",
    val form: String = "",
    val composition: String = "",
    val indications: String = "",
    val recommendations: String = "",
    val storage: String = "",
    val comment: String = ""
)

object AiMedicineParser {

    private suspend fun <T> Task<T>.awaitMlKit(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
    }

    private val aiJson = Json { ignoreUnknownKeys = true }

    internal fun parseAiJson(responseText: String?): AiMedicineResult? {
        val cleaned = responseText
            ?.replace("```json", "", ignoreCase = true)
            ?.replace("```", "")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            aiJson.decodeFromString<AiMedicineResult>(cleaned.substring(start, end + 1))
        } catch (_: Exception) {
            null
        }
    }

    suspend fun parseWithMLKit(context: Context, imageUri: Uri): String {
        return try {
            val image = InputImage.fromFilePath(context, imageUri)
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { recognizer ->
                recognizer.process(image).awaitMlKit().text
            }
        } catch (e: Exception) {
            e.printStackTrace()
            BLANK
        }
    }

    suspend fun parseWithGemini(context: Context, imageUri: Uri?, apiKey: String, useImage: Boolean, extractedText: String = ""): AiMedicineResult? {
        if (apiKey.isBlank()) return null
        return try {
            val generativeModel = GenerativeModel(
                modelName = "gemini-1.5-flash",
                apiKey = apiKey,
                generationConfig = GenerationConfig.Builder().apply {
                    responseMimeType = "application/json"
                    responseSchema = Schema.obj(
                        "medicine",
                        "Extracted medicine information",
                        Schema.str("name", ""),
                        Schema.str("salts", ""),
                        Schema.str("dose", ""),
                        Schema.str("form", ""),
                        Schema.str("composition", ""),
                        Schema.str("indications", ""),
                        Schema.str("recommendations", ""),
                        Schema.str("storage", ""),
                        Schema.str("comment", "")
                    )
                }.build()
            )

            val prompt = """
                Extract medicine information and format it as a strictly valid JSON object with these exact keys:
                "name", "salts" (active ingredients), "dose", "form" (release form like tablet, syrup, etc.),
                "composition", "indications", "recommendations", "storage".
                
                CRITICAL INSTRUCTION:
                1. First, identify the medicine from the image/text.
                2. Use ONLY information visible in the image or OCR text provided.
                3. Never guess or invent fields (especially indications, storage, composition). If a field is not visible, use empty string "".
                4. Use empty string "" for every field if the medicine itself is unknown.
                
                Respond ONLY with the raw JSON object, no markdown formatting blocks, no extra text.
            """.trimIndent()

            val response = if (useImage && imageUri != null) {
                val bitmap = getBitmapFromUri(context, imageUri) ?: return null
                generativeModel.generateContent(
                    content {
                        image(bitmap)
                        text(prompt)
                    }
                )
            } else {
                generativeModel.generateContent(
                    content {
                        text("Here is the OCR text from a medicine box/label: $extractedText\n\n$prompt")
                    }
                )
            }

            parseAiJson(response.text)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun getBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        return try {
            val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }

            val maxDimension = 1024
            val width = bitmap.width
            val height = bitmap.height

            if (max(width, height) > maxDimension) {
                val scale = maxDimension.toFloat() / max(width, height)
                val matrix = Matrix()
                matrix.postScale(scale, scale)
                Bitmap.createBitmap(bitmap, 0, 0, width, height, matrix, true)
            } else {
                bitmap
            }
        } catch (e: Throwable) {
            e.printStackTrace()
            null
        }
    }
}
