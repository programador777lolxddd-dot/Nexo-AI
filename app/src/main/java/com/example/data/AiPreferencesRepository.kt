package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AiModelOption
import com.example.model.AiStudioSettings
import com.example.model.ResponseLengthPreference
import com.example.model.ThinkingIntensity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.aiSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexo_ai_settings")

class AiPreferencesRepository(private val context: Context) {

    private object Keys {
        val MODEL_ID = stringPreferencesKey("selected_model_id")
        val THINKING_INTENSITY = stringPreferencesKey("thinking_intensity")
        val RESPONSE_LENGTH = stringPreferencesKey("response_length")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val CUSTOM_INSTRUCTIONS = stringPreferencesKey("custom_instructions")
    }

    val settingsFlow: Flow<AiStudioSettings> = context.aiSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(androidx.datastore.preferences.core.emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            AiStudioSettings(
                selectedModel = AiModelOption.fromModelId(prefs[Keys.MODEL_ID]),
                thinkingIntensity = ThinkingIntensity.fromId(prefs[Keys.THINKING_INTENSITY]),
                responseLength = ResponseLengthPreference.fromId(prefs[Keys.RESPONSE_LENGTH]),
                temperature = (prefs[Keys.TEMPERATURE] ?: 0.7f).coerceIn(0f, 1.2f),
                customInstructions = prefs[Keys.CUSTOM_INSTRUCTIONS].orEmpty()
            )
        }

    suspend fun updateModel(model: AiModelOption) {
        context.aiSettingsDataStore.edit { it[Keys.MODEL_ID] = model.modelId }
    }

    suspend fun updateThinkingIntensity(intensity: ThinkingIntensity) {
        context.aiSettingsDataStore.edit { it[Keys.THINKING_INTENSITY] = intensity.id }
    }

    suspend fun updateResponseLength(length: ResponseLengthPreference) {
        context.aiSettingsDataStore.edit { it[Keys.RESPONSE_LENGTH] = length.id }
    }

    suspend fun updateTemperature(temperature: Float) {
        context.aiSettingsDataStore.edit { it[Keys.TEMPERATURE] = temperature.coerceIn(0f, 1.2f) }
    }

    suspend fun updateCustomInstructions(instructions: String) {
        context.aiSettingsDataStore.edit { it[Keys.CUSTOM_INSTRUCTIONS] = instructions.take(1000) }
    }

    suspend fun resetDefaults() {
        context.aiSettingsDataStore.edit { it.clear() }
    }
}
