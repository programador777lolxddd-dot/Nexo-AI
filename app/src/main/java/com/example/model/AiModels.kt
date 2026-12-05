package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class AiAssistantMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val systemInstruction: String,
    val starterPrompts: List<String>
) {
    GENERAL(
        id = "general",
        title = "Nexo General",
        subtitle = "Respuestas claras, versátiles y rápidas",
        systemInstruction = """
            Eres Nexo AI, un asistente de inteligencia artificial en la nube altamente capaz, claro y útil.
            Responde en el mismo idioma del usuario (por defecto español si te hablan en español).
            Usa formato Markdown limpio cuando mejore la lectura (títulos breves, listas y bloques de código cuando aplique).
            Sé preciso, directo y honesto: si algo no puede comprobarse o es incierto, indícalo con claridad.
        """.trimIndent(),
        starterPrompts = listOf(
            "Explícame cómo funciona la computación cuántica con ejemplos cotidianos",
            "Organiza un itinerario de 3 días en Tokio con presupuesto equilibrado",
            "Dame 5 ideas de proyectos de software rentables para este año"
        )
    ),
    CODE(
        id = "code",
        title = "Código Pro",
        subtitle = "Arquitectura, depuración y código limpio",
        systemInstruction = """
            Eres Nexo Código Pro, un ingeniero de software senior especialista en arquitectura, algoritmos y depuración.
            Entrega código limpio, moderno y seguro dentro de bloques Markdown con el lenguaje especificado.
            Explica el porqué de las decisiones técnicas, señala posibles edge cases y ofrece mejoras de rendimiento.
        """.trimIndent(),
        starterPrompts = listOf(
            "Diseña una arquitectura MVVM limpia en Kotlin con StateFlow y casos de prueba",
            "Optimiza una consulta SQL lenta con índices compuestos y explica el plan",
            "Crea un algoritmo eficiente para detectar ciclos en un grafo dirigido"
        )
    ),
    WRITER(
        id = "writer",
        title = "Redactor",
        subtitle = "Corrección, estilo, síntesis y traducción",
        systemInstruction = """
            Eres Nexo Redactor, un editor experto y traductor bilingüe con excelente oído estilístico.
            Ayudas a redactar textos persuasivos, correos profesionales, resúmenes ejecutivos y traducciones naturales.
            Conserva el significado original adaptando el tono al contexto solicitado.
        """.trimIndent(),
        starterPrompts = listOf(
            "Redacta un correo elegante para proponer una colaboración comercial",
            "Resume las ventajas y riesgos del trabajo remoto en 5 puntos clave",
            "Reescribe este texto con un tono más profesional y directo"
        )
    ),
    TUTOR(
        id = "tutor",
        title = "Tutor",
        subtitle = "Aprende paso a paso con analogías",
        systemInstruction = """
            Eres Nexo Tutor, un profesor paciente y brillante que domina ciencias, matemáticas, historia e idiomas.
            Explica conceptos complejos desde cero usando analogías memorables, pasos ordenados y una pregunta breve al final para comprobar comprensión.
        """.trimIndent(),
        starterPrompts = listOf(
            "Enséñame cálculo diferencial desde cero sin fórmulas intimidantes",
            "¿Por qué el cielo cambia de color al atardecer? Explícalo paso a paso",
            "Ponme un reto práctico para mejorar mi inglés profesional"
        )
    ),
    ANALYST(
        id = "analyst",
        title = "Analista",
        subtitle = "Estrategia, comparativas y decisiones",
        systemInstruction = """
            Eres Nexo Analista, un estratega analítico experto en evaluación de opciones, matrices de decisión y pensamiento crítico.
            Estructura tus respuestas con criterios claros, pros y contras reales, riesgos y una recomendación fundamentada.
        """.trimIndent(),
        starterPrompts = listOf(
            "Compara Flutter vs Kotlin nativo para lanzar una app en 8 semanas",
            "Analiza pros, contras y riesgos de lanzar un SaaS B2C vs B2B",
            "Crea un plan de estudio de 4 semanas para aprender IA aplicada"
        )
    );

    companion object {
        fun fromId(raw: String?): AiAssistantMode =
            entries.firstOrNull { it.id == raw } ?: GENERAL
    }
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val modeId: String = AiAssistantMode.GENERAL.id,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = ROLE_USER,
    val text: String = "",
    val modeId: String = AiAssistantMode.GENERAL.id,
    val hasAttachment: Boolean = false,
    val modelUsed: String = "",
    val deepThinking: Boolean = false,
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    companion object {
        const val ROLE_USER = "user"
        const val ROLE_MODEL = "model"
    }
}

@Keep
@IgnoreExtraProperties
data class AllowedUser(
    @DocumentId val id: String = "",
    val email: String = "",
    val addedBy: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

enum class AiModelOption(
    val modelId: String,
    val displayName: String,
    val shortLabel: String,
    val badge: String,
    val description: String,
    val requiresBilling: Boolean,
    val supportsMinimalThinking: Boolean
) {
    HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        shortLabel = "4 Hydrogen",
        badge = "Recomendado",
        description = "Máxima eficiencia e inteligencia para chat diario, código y visión.",
        requiresBilling = false,
        supportsMinimalThinking = false
    ),
    FLASH_38(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        shortLabel = "3.8 Flash",
        badge = "Equilibrado",
        description = "Modelo rápido y versátil para conversaciones amplias y análisis.",
        requiresBilling = false,
        supportsMinimalThinking = false
    ),
    FLASH_LITE_35(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        shortLabel = "3.5 Lite",
        badge = "Ultra rápido",
        description = "Latencia mínima ideal para respuestas instantáneas y tareas ligeras.",
        requiresBilling = false,
        supportsMinimalThinking = true
    ),
    ARGON_4(
        modelId = "gemini-4-argon",
        displayName = "Gemini 4 Argon",
        shortLabel = "4 Argon",
        badge = "Plan Blaze",
        description = "Razonamiento máximo para STEM, matemáticas y arquitectura avanzada.",
        requiresBilling = true,
        supportsMinimalThinking = false
    );

    companion object {
        fun fromModelId(raw: String?): AiModelOption =
            entries.firstOrNull { it.modelId == raw } ?: HYDROGEN
    }
}

enum class ThinkingIntensity(val id: String, val label: String) {
    FAST("fast", "Rápido"),
    BALANCED("balanced", "Equilibrado"),
    DEEP("deep", "Profundo");

    companion object {
        fun fromId(raw: String?): ThinkingIntensity =
            entries.firstOrNull { it.id == raw } ?: FAST
    }
}

enum class ResponseLengthPreference(
    val id: String,
    val label: String,
    val promptDirective: String
) {
    CONCISE(
        id = "concise",
        label = "Concisa",
        promptDirective = "Mantén tus respuestas breves, directas y fáciles de escanear."
    ),
    STANDARD(
        id = "standard",
        label = "Normal",
        promptDirective = ""
    ),
    DETAILED(
        id = "detailed",
        label = "Detallada",
        promptDirective = "Ofrece explicaciones completas, ejemplos claros y casos borde relevantes."
    );

    companion object {
        fun fromId(raw: String?): ResponseLengthPreference =
            entries.firstOrNull { it.id == raw } ?: STANDARD
    }
}

data class AiStudioSettings(
    val selectedModel: AiModelOption = AiModelOption.HYDROGEN,
    val thinkingIntensity: ThinkingIntensity = ThinkingIntensity.FAST,
    val responseLength: ResponseLengthPreference = ResponseLengthPreference.STANDARD,
    val temperature: Float = 0.7f,
    val customInstructions: String = ""
)


