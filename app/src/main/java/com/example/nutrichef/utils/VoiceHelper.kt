package com.example.nutrichef.utils

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher

object VoiceHelper {
    fun startListening(activity: ComponentActivity, launcher: ActivityResultLauncher<Intent>) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Назовите ингредиент и вес...")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
        }
        try {
            launcher.launch(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}