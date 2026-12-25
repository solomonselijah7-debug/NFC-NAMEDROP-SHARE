package com.example.data.repository

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class ExtractedContact(
    val displayName: String,
    val phoneNumber: String,
    val email: String,
    val socialHandle: String,
    val tagline: String
)

class GeminiAiRepository {

    private val generalModel by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    private val contactSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "displayName" to Schema.string(description = "Full name of the person"),
                "phoneNumber" to Schema.string(description = "Phone number if present, else empty string"),
                "email" to Schema.string(description = "Email address if present, else empty string"),
                "socialHandle" to Schema.string(description = "Social handle starting with @ if present, else empty string"),
                "tagline" to Schema.string(description = "Concise one-line role or bio under 90 characters")
            )
        )
    }

    private val extractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = contactSchema
            }
        )
    }

    suspend fun polishTagline(
        displayName: String,
        socialHandle: String,
        currentTagline: String
    ): Result<String> {
        return try {
            val prompt = buildString {
                append("Write a single crisp, memorable, modern one-line tagline (max 85 characters, no quotes, no hashtags) ")
                append("for a digital Contact Card belonging to '${displayName.ifBlank { "this user" }}'")
                if (socialHandle.isNotBlank()) append(" ($socialHandle)")
                if (currentTagline.isNotBlank()) {
                    append(". Polish and elevate this draft: \"$currentTagline\"")
                } else {
                    append(". Make it warm, tech-forward, and approachable.")
                }
            }
            val response = withTimeout(60_000L) {
                generalModel.generateContent(prompt)
            }
            val polished = response.text?.trim()?.removeSurrounding("\"")?.take(120)
            if (polished.isNullOrBlank()) {
                Result.failure(IllegalStateException("Gemini returned an empty tagline."))
            } else {
                Result.success(polished)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Tagline polish timed out", e)
            Result.failure(Exception("AI request timed out after 60s. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Tagline polish failed", e)
            Result.failure(e)
        }
    }

    suspend fun extractContactFromText(rawText: String): Result<ExtractedContact> {
        return try {
            require(rawText.isNotBlank()) { "Paste an email signature, bio, or contact snippet first." }
            val prompt = "Extract structured contact card fields from the following text. " +
                "Return empty strings for any missing fields:\n\n$rawText"
            val response = withTimeout(60_000L) {
                extractionModel.generateContent(prompt)
            }
            val jsonString = response.text
                ?: throw IllegalStateException("Gemini returned an empty structured response.")
            val json = JSONObject(jsonString)
            Result.success(
                ExtractedContact(
                    displayName = json.optString("displayName", "").take(60),
                    phoneNumber = json.optString("phoneNumber", "").take(30),
                    email = json.optString("email", "").take(100),
                    socialHandle = json.optString("socialHandle", "").take(60),
                    tagline = json.optString("tagline", "").take(120)
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Contact extraction timed out", e)
            Result.failure(Exception("AI extraction timed out after 60s."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Contact extraction failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateIcebreaker(
        peerName: String,
        peerTagline: String,
        myName: String
    ): Result<String> {
        return try {
            val prompt = "Write one friendly, natural follow-up text message (max 140 characters, no quotes) " +
                "from ${myName.ifBlank { "me" }} to $peerName right after swapping contacts via NameDrop. " +
                if (peerTagline.isNotBlank()) "Their card says: \"$peerTagline\"." else ""
            val response = withTimeout(60_000L) {
                generalModel.generateContent(prompt)
            }
            val text = response.text?.trim()?.removeSurrounding("\"")?.take(200)
            if (text.isNullOrBlank()) {
                Result.failure(IllegalStateException("Gemini returned an empty icebreaker."))
            } else {
                Result.success(text)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Icebreaker timed out", e)
            Result.failure(Exception("AI request timed out after 60s."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Icebreaker failed", e)
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "GeminiAiRepository"
    }
}
