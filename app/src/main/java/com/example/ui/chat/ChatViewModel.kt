package com.example.ui.chat

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CloudAiService
import com.example.ai.CloudStreamEvent
import com.example.data.AiPreferencesRepository
import com.example.data.ConversationRepository
import com.example.model.AiAssistantMode
import com.example.model.AiModelOption
import com.example.model.AiStudioSettings
import com.example.model.AllowedUser
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.ResponseLengthPreference
import com.example.model.ThinkingIntensity
import com.example.model.UiState
import com.example.util.decodeAndScaleBitmap
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingImageAttachment(
    val uri: Uri,
    val bitmap: Bitmap
)

class ChatViewModel(
    private val repository: ConversationRepository,
    private val preferencesRepository: AiPreferencesRepository,
    private val aiService: CloudAiService,
    private val currentUserId: String,
    val isAdmin: Boolean = false
) : ViewModel() {

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _selectedMode = MutableStateFlow(AiAssistantMode.GENERAL)
    val selectedMode: StateFlow<AiAssistantMode> = _selectedMode.asStateFlow()

    val studioSettings: StateFlow<AiStudioSettings> = preferencesRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = AiStudioSettings()
        )

    val deepThinking: StateFlow<Boolean> = studioSettings
        .map { it.thinkingIntensity == ThinkingIntensity.DEEP }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = false
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<PendingImageAttachment?>(null)
    val pendingAttachment: StateFlow<PendingImageAttachment?> = _pendingAttachment.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _streamingModelName = MutableStateFlow("")
    val streamingModelName: StateFlow<String> = _streamingModelName.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    // Keeps in-session attachment bitmaps by orderIndex so newly sent images appear in the bubble.
    private val _sessionAttachmentUris = MutableStateFlow<Map<Pair<String, Long>, Uri>>(emptyMap())
    val sessionAttachmentUris: StateFlow<Map<Pair<String, Long>, Uri>> = _sessionAttachmentUris.asStateFlow()

    private var activeGenerationJob: Job? = null

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", rootError)
                emit(UiState.Error(rootError.message ?: "No se pudieron cargar las conversaciones."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    @OptIn(ExperimentalCoroutinesApi::class)
    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversationId
            .flatMapLatest { convId ->
                if (convId.isNullOrBlank()) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    repository.observeMessages(currentUserId, convId)
                        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val rootError = firestoreError ?: error
                            Log.w(TAG, "Error observing messages", rootError)
                            emit(UiState.Error(rootError.message ?: "No se pudieron cargar los mensajes."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Success(emptyList())
            )

    val allowedUsersState: StateFlow<UiState<List<AllowedUser>>> =
        if (!isAdmin) {
            MutableStateFlow<UiState<List<AllowedUser>>>(UiState.Success(emptyList())).asStateFlow()
        } else {
            repository.observeAllowedUsers()
                .map<List<AllowedUser>, UiState<List<AllowedUser>>> { UiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Error observing allowed users", rootError)
                    emit(UiState.Error(rootError.message ?: "No se pudo cargar la lista RLS."))
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = UiState.Loading
                )
        }

    fun grantUserAccess(email: String, note: String) {
        if (!isAdmin) return
        viewModelScope.launch {
            repository.grantAccess(email, note).onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "No se pudo autorizar el correo."
            }
        }
    }

    fun revokeUserAccess(email: String) {
        if (!isAdmin) return
        viewModelScope.launch {
            repository.revokeAccess(email).onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "No se pudo revocar el acceso."
            }
        }
    }

    fun selectConversation(conversation: Conversation) {
        if (_activeConversationId.value == conversation.id) return
        stopGeneration()
        _activeConversationId.value = conversation.id
        _selectedMode.value = AiAssistantMode.fromId(conversation.modeId)
        _errorBanner.value = null
    }

    fun startNewChat() {
        stopGeneration()
        _activeConversationId.value = null
        _errorBanner.value = null
    }

    fun selectMode(mode: AiAssistantMode) {
        _selectedMode.value = mode
    }

    fun toggleDeepThinking() {
        val next = if (studioSettings.value.thinkingIntensity == ThinkingIntensity.DEEP) {
            ThinkingIntensity.FAST
        } else {
            ThinkingIntensity.DEEP
        }
        viewModelScope.launch {
            preferencesRepository.updateThinkingIntensity(next)
        }
    }

    fun selectModel(model: AiModelOption) {
        viewModelScope.launch {
            preferencesRepository.updateModel(model)
        }
    }

    fun selectThinkingIntensity(intensity: ThinkingIntensity) {
        viewModelScope.launch {
            preferencesRepository.updateThinkingIntensity(intensity)
        }
    }

    fun selectResponseLength(length: ResponseLengthPreference) {
        viewModelScope.launch {
            preferencesRepository.updateResponseLength(length)
        }
    }

    fun updateTemperature(temperature: Float) {
        viewModelScope.launch {
            preferencesRepository.updateTemperature(temperature)
        }
    }

    fun updateCustomInstructions(instructions: String) {
        viewModelScope.launch {
            preferencesRepository.updateCustomInstructions(instructions)
        }
    }

    fun resetStudioSettings() {
        viewModelScope.launch {
            preferencesRepository.resetDefaults()
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun dismissError() {
        _errorBanner.value = null
    }

    fun attachImage(context: Context, uri: Uri, loadErrorMsg: String) {
        viewModelScope.launch {
            try {
                val bitmap = decodeAndScaleBitmap(context.applicationContext, uri)
                if (bitmap != null) {
                    _pendingAttachment.value = PendingImageAttachment(uri = uri, bitmap = bitmap)
                } else {
                    _errorBanner.value = loadErrorMsg
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decode attached image", e)
                _errorBanner.value = loadErrorMsg
            }
        }
    }

    fun clearAttachment() {
        _pendingAttachment.value = null
    }

    fun togglePin(conversation: Conversation) {
        viewModelScope.launch {
            val result = repository.togglePinConversation(
                userId = currentUserId,
                conversationId = conversation.id,
                pinned = !conversation.pinned
            )
            result.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "No se pudo fijar la conversación."
            }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == conversationId) {
                startNewChat()
            }
            val result = repository.deleteConversation(currentUserId, conversationId)
            result.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "No se pudo eliminar la conversación."
            }
        }
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            repository.renameConversation(currentUserId, conversationId, trimmed)
                .onFailure { err ->
                    _errorBanner.value = err.localizedMessage ?: "No se pudo renombrar la conversación."
                }
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _isGenerating.value = false
        _streamingText.value = ""
        _streamingModelName.value = ""
    }

    fun sendMessage(
        rawPrompt: String,
        imageOnlyFallbackPrompt: String,
        timeoutErrorMessage: String,
        emptyResponseMessage: String
    ) {
        if (_isGenerating.value) return
        val attachment = _pendingAttachment.value
        val prompt = rawPrompt.trim().ifEmpty {
            if (attachment != null) imageOnlyFallbackPrompt else ""
        }
        if (prompt.isEmpty()) return

        val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val nextUserOrderIndex = (currentMessages.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
        val mode = _selectedMode.value
        val settings = studioSettings.value
        val deep = settings.thinkingIntensity == ThinkingIntensity.DEEP
        val existingConvId = _activeConversationId.value

        _errorBanner.value = null
        _pendingAttachment.value = null
        _isGenerating.value = true
        _streamingText.value = ""
        _streamingModelName.value = ""

        activeGenerationJob = viewModelScope.launch {
            try {
                val convIdResult = repository.appendUserMessage(
                    userId = currentUserId,
                    existingConversationId = existingConvId,
                    promptText = prompt,
                    mode = mode,
                    hasAttachment = attachment != null,
                    deepThinking = deep,
                    nextOrderIndex = nextUserOrderIndex,
                    fallbackTitle = mode.title
                )

                val convId = convIdResult.getOrElse { err ->
                    _isGenerating.value = false
                    _errorBanner.value = err.localizedMessage ?: "No se pudo guardar el mensaje en la nube."
                    return@launch
                }

                _activeConversationId.value = convId
                if (attachment != null) {
                    _sessionAttachmentUris.value = _sessionAttachmentUris.value +
                        ((convId to nextUserOrderIndex) to attachment.uri)
                }

                var finalReply = ""
                var usedModel = ""

                aiService.streamChatReply(
                    historyMessages = currentMessages,
                    userPrompt = prompt,
                    attachmentBitmap = attachment?.bitmap,
                    mode = mode,
                    settings = settings
                ).collect { event ->
                    when (event) {
                        is CloudStreamEvent.Delta -> {
                            _streamingText.value = event.accumulatedText
                            _streamingModelName.value = event.modelName
                        }
                        is CloudStreamEvent.Completed -> {
                            finalReply = event.fullText
                            usedModel = event.modelName
                        }
                    }
                }

                if (finalReply.isBlank()) {
                    _errorBanner.value = emptyResponseMessage
                } else {
                    val modelSaveResult = repository.appendModelMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        replyText = finalReply,
                        mode = mode,
                        modelUsed = usedModel,
                        deepThinking = deep,
                        orderIndex = nextUserOrderIndex + 1L
                    )
                    modelSaveResult.onFailure { err ->
                        _errorBanner.value = err.localizedMessage ?: "No se pudo guardar la respuesta en la nube."
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Cloud AI generation timed out after fallback", e)
                _errorBanner.value = timeoutErrorMessage
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cloud AI generation failed", e)
                _errorBanner.value = e.localizedMessage ?: "Error al conectar con Gemini en la nube."
            } finally {
                _isGenerating.value = false
                _streamingText.value = ""
                _streamingModelName.value = ""
                activeGenerationJob = null
            }
        }
    }

    fun regenerateLastReply(
        timeoutErrorMessage: String,
        emptyResponseMessage: String
    ) {
        if (_isGenerating.value) return
        val convId = _activeConversationId.value ?: return
        val currentMessages = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val lastUserMsg = currentMessages.lastOrNull { it.role == ChatMessage.ROLE_USER } ?: return
        val historyBeforeLastTurn = currentMessages.takeWhile { it.id != lastUserMsg.id }
        val nextOrderIndex = (currentMessages.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
        val mode = _selectedMode.value
        val settings = studioSettings.value
        val deep = settings.thinkingIntensity == ThinkingIntensity.DEEP

        _errorBanner.value = null
        _isGenerating.value = true
        _streamingText.value = ""
        _streamingModelName.value = ""

        activeGenerationJob = viewModelScope.launch {
            try {
                var finalReply = ""
                var usedModel = ""

                aiService.streamChatReply(
                    historyMessages = historyBeforeLastTurn,
                    userPrompt = lastUserMsg.text,
                    attachmentBitmap = null,
                    mode = mode,
                    settings = settings
                ).collect { event ->
                    when (event) {
                        is CloudStreamEvent.Delta -> {
                            _streamingText.value = event.accumulatedText
                            _streamingModelName.value = event.modelName
                        }
                        is CloudStreamEvent.Completed -> {
                            finalReply = event.fullText
                            usedModel = event.modelName
                        }
                    }
                }

                if (finalReply.isBlank()) {
                    _errorBanner.value = emptyResponseMessage
                } else {
                    repository.appendModelMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        replyText = finalReply,
                        mode = mode,
                        modelUsed = usedModel,
                        deepThinking = deep,
                        orderIndex = nextOrderIndex
                    ).onFailure { err ->
                        _errorBanner.value = err.localizedMessage ?: "No se pudo guardar la respuesta regenerada."
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Cloud AI regeneration timed out", e)
                _errorBanner.value = timeoutErrorMessage
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cloud AI regeneration failed", e)
                _errorBanner.value = e.localizedMessage ?: "Error al regenerar la respuesta."
            } finally {
                _isGenerating.value = false
                _streamingText.value = ""
                _streamingModelName.value = ""
                activeGenerationJob = null
            }
        }
    }

    private companion object {
        const val TAG = "ChatViewModel"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
