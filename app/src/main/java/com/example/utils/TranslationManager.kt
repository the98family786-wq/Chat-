package com.example.utils

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.tasks.await

data class TranslationLanguageOption(val code: String, val label: String)

object TranslationManager {
    val supportedLanguages = listOf(
        TranslationLanguageOption(TranslateLanguage.ENGLISH, "English"),
        TranslationLanguageOption(TranslateLanguage.SPANISH, "Spanish"),
        TranslationLanguageOption(TranslateLanguage.FRENCH, "French"),
        TranslationLanguageOption(TranslateLanguage.GERMAN, "German"),
        TranslationLanguageOption(TranslateLanguage.ARABIC, "Arabic"),
        TranslationLanguageOption(TranslateLanguage.HINDI, "Hindi"),
        TranslationLanguageOption(TranslateLanguage.URDU, "Urdu"),
        TranslationLanguageOption(TranslateLanguage.PORTUGUESE, "Portuguese"),
        TranslationLanguageOption(TranslateLanguage.CHINESE, "Chinese"),
        TranslationLanguageOption(TranslateLanguage.JAPANESE, "Japanese")
    )

    suspend fun translateText(
        text: String,
        targetLangCode: String,
        sourceLangCode: String = TranslateLanguage.ENGLISH
    ): Result<String> {
        if (text.isBlank()) return Result.success(text)
        val resolvedTarget = supportedLanguages.firstOrNull { it.code == targetLangCode }?.code
            ?: TranslateLanguage.SPANISH
        val resolvedSource = if (resolvedTarget == sourceLangCode) TranslateLanguage.SPANISH else sourceLangCode
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(resolvedSource)
            .setTargetLanguage(resolvedTarget)
            .build()
        val translator = Translation.getClient(options)
        return try {
            val conditions = DownloadConditions.Builder().build()
            translator.downloadModelIfNeeded(conditions).await()
            val translated = translator.translate(text).await()
            Result.success(translated)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            translator.close()
        }
    }
}
