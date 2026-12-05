package com.example.ui.chat

import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.signOut
import com.example.model.AiAssistantMode
import com.example.model.AiStudioSettings
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.UiState
import com.example.ui.components.MarkdownMessageText
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainFeatureScreen(viewModel: ChatViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser = remember { Firebase.auth.currentUser }

    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val studioSettings by viewModel.studioSettings.collectAsStateWithLifecycle()
    val deepThinking by viewModel.deepThinking.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val streamingModelName by viewModel.streamingModelName.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val sessionAttachmentUris by viewModel.sessionAttachmentUris.collectAsStateWithLifecycle()
    val allowedUsersState by viewModel.allowedUsersState.collectAsStateWithLifecycle()

    var inputText by rememberSaveable { mutableStateOf("") }
    var showModeSheet by remember { mutableStateOf(false) }
    var showStudioSheet by remember { mutableStateOf(false) }
    var showCloudDialog by remember { mutableStateOf(false) }
    var showRlsDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Conversation?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val imageLoadErrorMsg = stringResource(R.string.chat_image_load_error)
    val imageOnlyFallbackPrompt = stringResource(R.string.chat_image_only_prompt)
    val timeoutErrorMsg = stringResource(R.string.chat_timeout_error)
    val emptyResponseMsg = stringResource(R.string.chat_empty_response_error)
    val copiedToast = stringResource(R.string.chat_copied_toast)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImage(context, uri, imageLoadErrorMsg)
        }
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedScreen = maxWidth >= 840.dp

        val drawerContent: @Composable () -> Unit = {
            ChatDrawerContent(
                userName = currentUser?.displayName,
                userEmail = currentUser?.email,
                userPhotoUrl = currentUser?.photoUrl?.toString(),
                isAdmin = viewModel.isAdmin,
                searchQuery = searchQuery,
                onSearchQueryChange = viewModel::updateSearchQuery,
                conversationsState = conversationsState,
                activeConversationId = activeConversationId,
                onNewChat = {
                    viewModel.startNewChat()
                    if (!isExpandedScreen) scope.launch { drawerState.close() }
                },
                onOpenRlsDialog = {
                    showRlsDialog = true
                    if (!isExpandedScreen) scope.launch { drawerState.close() }
                },
                onSelectConversation = { conv ->
                    viewModel.selectConversation(conv)
                    if (!isExpandedScreen) scope.launch { drawerState.close() }
                },
                onTogglePin = viewModel::togglePin,
                onRenameConversation = { conv ->
                    renameTarget = conv
                    renameDraft = conv.title
                    if (!isExpandedScreen) scope.launch { drawerState.close() }
                },
                onDeleteConversation = viewModel::deleteConversation,
                onSignOut = {
                    viewModel.stopGeneration()
                    signOut(credentialManager, scope)
                }
            )
        }

        val chatScaffold: @Composable () -> Unit = {
            ChatMainScaffold(
                isExpandedScreen = isExpandedScreen,
                onOpenDrawer = { scope.launch { drawerState.open() } },
                onNewChat = viewModel::startNewChat,
                selectedMode = selectedMode,
                studioSettings = studioSettings,
                onOpenModeSheet = { showModeSheet = true },
                onOpenStudioSheet = { showStudioSheet = true },
                deepThinking = deepThinking,
                onToggleDeepThinking = viewModel::toggleDeepThinking,
                messagesState = messagesState,
                activeConversationId = activeConversationId,
                sessionAttachmentUris = sessionAttachmentUris,
                isGenerating = isGenerating,
                streamingText = streamingText,
                streamingModelName = streamingModelName,
                errorBanner = errorBanner,
                onDismissError = viewModel::dismissError,
                pendingAttachment = pendingAttachment,
                onPickImage = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemoveAttachment = viewModel::clearAttachment,
                inputText = inputText,
                onInputTextChange = { inputText = it },
                onSend = { prompt ->
                    inputText = ""
                    viewModel.sendMessage(
                        rawPrompt = prompt,
                        imageOnlyFallbackPrompt = imageOnlyFallbackPrompt,
                        timeoutErrorMessage = timeoutErrorMsg,
                        emptyResponseMessage = emptyResponseMsg
                    )
                },
                onStop = viewModel::stopGeneration,
                onRegenerate = {
                    viewModel.regenerateLastReply(
                        timeoutErrorMessage = timeoutErrorMsg,
                        emptyResponseMessage = emptyResponseMsg
                    )
                },
                onSelectMode = viewModel::selectMode,
                copiedToast = copiedToast
            )
        }

        if (isExpandedScreen) {
            PermanentNavigationDrawer(
                drawerContent = drawerContent,
                content = chatScaffold
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = drawerContent,
                content = chatScaffold
            )
        }
    }

    if (showModeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showModeSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Especialistas en la nube",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                AiAssistantMode.entries.forEach { mode ->
                    val isSelected = mode == selectedMode
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                viewModel.selectMode(mode)
                                showModeSheet = false
                            }
                            .testTag("mode_option_${mode.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = modeIcon(mode),
                                contentDescription = null,
                                tint = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showStudioSheet) {
        AiStudioConfigSheet(
            settings = studioSettings,
            onSelectModel = viewModel::selectModel,
            onSelectThinkingIntensity = viewModel::selectThinkingIntensity,
            onSelectResponseLength = viewModel::selectResponseLength,
            onUpdateTemperature = viewModel::updateTemperature,
            onUpdateCustomInstructions = viewModel::updateCustomInstructions,
            onResetDefaults = viewModel::resetStudioSettings,
            onOpenCloudInfo = {
                showStudioSheet = false
                showCloudDialog = true
            },
            onDismiss = { showStudioSheet = false }
        )
    }

    if (showCloudDialog) {
        AlertDialog(
            onDismissRequest = { showCloudDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CloudDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.nav_cloud_info_title)) },
            text = { Text(stringResource(R.string.nav_cloud_info_body)) },
            confirmButton = {
                TextButton(onClick = { showCloudDialog = false }) {
                    Text(stringResource(R.string.nav_close))
                }
            }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.nav_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it.take(120) },
                    placeholder = { Text(stringResource(R.string.nav_rename_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_conversation_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renameConversation(target.id, renameDraft)
                        renameTarget = null
                    },
                    enabled = renameDraft.trim().isNotEmpty(),
                    modifier = Modifier.testTag("confirm_rename_button")
                ) {
                    Text(stringResource(R.string.nav_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.nav_cancel))
                }
            }
        )
    }

    if (showRlsDialog && viewModel.isAdmin) {
        RlsAccessDialog(
            adminEmail = currentUser?.email.orEmpty(),
            allowedUsersState = allowedUsersState,
            onGrantAccess = viewModel::grantUserAccess,
            onRevokeAccess = viewModel::revokeUserAccess,
            onDismiss = { showRlsDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatMainScaffold(
    isExpandedScreen: Boolean,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    selectedMode: AiAssistantMode,
    studioSettings: AiStudioSettings,
    onOpenModeSheet: () -> Unit,
    onOpenStudioSheet: () -> Unit,
    deepThinking: Boolean,
    onToggleDeepThinking: () -> Unit,
    messagesState: UiState<List<ChatMessage>>,
    activeConversationId: String?,
    sessionAttachmentUris: Map<Pair<String, Long>, Uri>,
    isGenerating: Boolean,
    streamingText: String,
    streamingModelName: String,
    errorBanner: String?,
    onDismissError: () -> Unit,
    pendingAttachment: PendingImageAttachment?,
    onPickImage: () -> Unit,
    onRemoveAttachment: () -> Unit,
    inputText: String,
    onInputTextChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onRegenerate: () -> Unit,
    onSelectMode: (AiAssistantMode) -> Unit,
    copiedToast: String
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var speakingMessageId by remember { mutableStateOf<String?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    val ttsEngine = remember(context) {
        lateinit var instance: TextToSpeech
        instance = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val es = Locale.forLanguageTag("es-ES")
                val langRes = instance.setLanguage(es)
                if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    instance.setLanguage(Locale.getDefault())
                }
                ttsReady = true
            }
        }
        instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (speakingMessageId == utteranceId) {
                    speakingMessageId = null
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (speakingMessageId == utteranceId) {
                    speakingMessageId = null
                }
            }
        })
        instance
    }

    DisposableEffect(ttsEngine) {
        onDispose {
            ttsEngine.stop()
            ttsEngine.shutdown()
        }
    }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(messages.size, streamingText, isGenerating) {
        val totalItems = messages.size + (if (isGenerating) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem((totalItems - 1).coerceAtLeast(0))
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    if (!isExpandedScreen) {
                        IconButton(
                            onClick = onOpenDrawer,
                            modifier = Modifier.testTag("open_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = stringResource(R.string.nav_open_drawer)
                            )
                        }
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onOpenModeSheet)
                                .testTag("mode_selector_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = modeIcon(selectedMode),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = selectedMode.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onOpenStudioSheet)
                                .testTag("model_selector_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = studioSettings.selectedModel.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onNewChat,
                        modifier = Modifier.testTag("top_new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddComment,
                            contentDescription = stringResource(R.string.nav_new_chat)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 820.dp)
            ) {
                when (messagesState) {
                    is UiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = messagesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    is UiState.Success -> {
                        if (messages.isEmpty() && !isGenerating) {
                            EmptyChatHero(
                                selectedMode = selectedMode,
                                onSelectMode = onSelectMode,
                                onStarterClick = { starter -> onSend(starter) }
                            )
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(messages, key = { it.id.ifBlank { "${it.orderIndex}_${it.role}" } }) { msg ->
                                    val attachmentUri = activeConversationId?.let { convId ->
                                        sessionAttachmentUris[convId to msg.orderIndex]
                                    }
                                    val msgKey = msg.id.ifBlank { "${msg.orderIndex}_${msg.role}" }
                                    val isLastModelMsg =
                                        msg.role == ChatMessage.ROLE_MODEL &&
                                            msg.id == messages.lastOrNull { it.role == ChatMessage.ROLE_MODEL }?.id

                                    ChatMessageBubble(
                                        message = msg,
                                        attachmentUri = attachmentUri,
                                        showRegenerate = isLastModelMsg && !isGenerating,
                                        isSpeaking = speakingMessageId == msgKey,
                                        onToggleSpeak = {
                                            if (speakingMessageId == msgKey) {
                                                ttsEngine.stop()
                                                speakingMessageId = null
                                            } else if (ttsReady) {
                                                val cleanSpeech = stripMarkdownForSpeech(msg.text)
                                                if (cleanSpeech.isNotBlank()) {
                                                    speakingMessageId = msgKey
                                                    ttsEngine.speak(
                                                        cleanSpeech,
                                                        TextToSpeech.QUEUE_FLUSH,
                                                        null,
                                                        msgKey
                                                    )
                                                }
                                            }
                                        },
                                        onCopy = {
                                            clipboard.setText(AnnotatedString(msg.text))
                                            Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                        },
                                        onShare = {
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, msg.text)
                                            }
                                            context.startActivity(
                                                Intent.createChooser(sendIntent, context.getString(R.string.chat_share_message))
                                            )
                                        },
                                        onRegenerate = onRegenerate,
                                        onQuickAction = onSend,
                                        onCodeCopied = {
                                            Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }

                                if (isGenerating) {
                                    item(key = "streaming_reply") {
                                        StreamingAssistantBubble(
                                            streamingText = streamingText,
                                            modelName = streamingModelName,
                                            deepThinking = deepThinking,
                                            onCodeCopied = {
                                                Toast.makeText(context, copiedToast, Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Error banner if AI or Firestore hit an issue
            AnimatedVisibility(visible = !errorBanner.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = errorBanner.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissError) {
                            Text(
                                text = stringResource(R.string.chat_error_dismiss),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Bottom Composer
            ChatComposerBar(
                inputText = inputText,
                onInputTextChange = onInputTextChange,
                deepThinking = deepThinking,
                onToggleDeepThinking = onToggleDeepThinking,
                pendingAttachment = pendingAttachment,
                onPickImage = onPickImage,
                onRemoveAttachment = onRemoveAttachment,
                isGenerating = isGenerating,
                onSend = { onSend(inputText) },
                onStop = onStop
            )
        }
    }
}

@Composable
private fun EmptyChatHero(
    selectedMode: AiAssistantMode,
    onSelectMode: (AiAssistantMode) -> Unit,
    onStarterClick: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "hero_card") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(146.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_banner),
                    contentDescription = stringResource(R.string.hero_banner_description),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(18.dp)
                ) {
                    Text(
                        text = stringResource(R.string.chat_empty_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.chat_empty_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "mode_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiAssistantMode.entries.forEach { mode ->
                    val selected = mode == selectedMode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        label = { Text(mode.title) },
                        leadingIcon = {
                            Icon(
                                imageVector = modeIcon(mode),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }

        items(selectedMode.starterPrompts, key = { it }) { prompt ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onStarterClick(prompt) }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    attachmentUri: Uri?,
    showRegenerate: Boolean,
    isSpeaking: Boolean,
    onToggleSpeak: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRegenerate: () -> Unit,
    onQuickAction: (String) -> Unit,
    onCodeCopied: () -> Unit
) {
    val isUser = message.role == ChatMessage.ROLE_USER
    if (isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
                modifier = Modifier.widthIn(max = 620.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (attachmentUri != null) {
                        AsyncImage(
                            model = attachmentUri,
                            contentDescription = stringResource(R.string.chat_attachment_badge),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(Modifier.height(8.dp))
                    } else if (message.hasAttachment) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.chat_attachment_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (message.modelUsed.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = if (message.deepThinking) "${message.modelUsed} · Pro" else message.modelUsed,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    MarkdownMessageText(
                        markdown = message.text,
                        textColor = MaterialTheme.colorScheme.onSurface,
                        onCodeCopied = onCodeCopied
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(
                            onClick = onToggleSpeak,
                            modifier = Modifier.testTag("speak_message_button_${message.id}")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Rounded.StopCircle else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = stringResource(
                                    if (isSpeaking) R.string.chat_stop_listening else R.string.chat_listen_message
                                ),
                                tint = if (isSpeaking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.chat_copy_message),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onShare) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.chat_share_message),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (showRegenerate) {
                            IconButton(onClick = onRegenerate) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.chat_regenerate_message),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (showRegenerate) {
                val summarizePrompt = stringResource(R.string.chat_quick_summarize_prompt)
                val simplifyPrompt = stringResource(R.string.chat_quick_simplify_prompt)
                val translatePrompt = stringResource(R.string.chat_quick_translate_prompt)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = { onQuickAction(summarizePrompt) },
                        label = { Text(stringResource(R.string.chat_quick_summarize)) },
                        modifier = Modifier.testTag("quick_action_summarize")
                    )
                    AssistChip(
                        onClick = { onQuickAction(simplifyPrompt) },
                        label = { Text(stringResource(R.string.chat_quick_simplify)) },
                        modifier = Modifier.testTag("quick_action_simplify")
                    )
                    AssistChip(
                        onClick = { onQuickAction(translatePrompt) },
                        label = { Text(stringResource(R.string.chat_quick_translate)) },
                        modifier = Modifier.testTag("quick_action_translate")
                    )
                }
            }
        }
    }
}

private fun stripMarkdownForSpeech(raw: String): String = raw
    .replace(Regex("```[\\s\\S]*?```"), " bloque de código ")
    .replace(Regex("[*_`#>~]"), "")
    .replace(Regex("\\s+"), " ")
    .trim()

@Composable
private fun StreamingAssistantBubble(
    streamingText: String,
    modelName: String,
    deepThinking: Boolean,
    onCodeCopied: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "cloud_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(18.dp)
                        .alpha(pulseAlpha)
                )
                Text(
                    text = if (modelName.isNotBlank()) modelName else stringResource(R.string.chat_thinking_status),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (deepThinking) {
                    Text(
                        text = "· ${stringResource(R.string.chat_deep_thinking)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (streamingText.isBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = stringResource(R.string.chat_thinking_status),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                MarkdownMessageText(
                    markdown = streamingText,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    isStreaming = true,
                    onCodeCopied = onCodeCopied
                )
            }
        }
    }
}

@Composable
private fun ChatComposerBar(
    inputText: String,
    onInputTextChange: (String) -> Unit,
    deepThinking: Boolean,
    onToggleDeepThinking: () -> Unit,
    pendingAttachment: PendingImageAttachment?,
    onPickImage: () -> Unit,
    onRemoveAttachment: () -> Unit,
    isGenerating: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 820.dp)
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = deepThinking,
                onClick = onToggleDeepThinking,
                label = { Text(stringResource(R.string.chat_deep_thinking)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                modifier = Modifier.testTag("deep_thinking_toggle")
            )

            if (pendingAttachment != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = pendingAttachment.uri,
                            contentDescription = stringResource(R.string.chat_attachment_badge),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(6.dp))
                        IconButton(
                            onClick = onRemoveAttachment,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.chat_remove_attachment),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(26.dp),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(26.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                IconButton(
                    onClick = onPickImage,
                    enabled = !isGenerating,
                    modifier = Modifier
                        .padding(start = 2.dp, bottom = 4.dp)
                        .size(48.dp)
                        .testTag("attach_image_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = stringResource(R.string.chat_attach_image),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                TextField(
                    value = inputText,
                    onValueChange = onInputTextChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.chat_input_placeholder),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    },
                    maxLines = 5,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("message_input")
                )

                val canSend = inputText.isNotBlank() || pendingAttachment != null
                IconButton(
                    onClick = if (isGenerating) onStop else onSend,
                    enabled = isGenerating || canSend,
                    modifier = Modifier
                        .padding(end = 2.dp, bottom = 4.dp)
                        .size(48.dp)
                        .testTag("send_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isGenerating) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else if (canSend) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isGenerating) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(
                                if (isGenerating) R.string.chat_stop_generation else R.string.chat_send_message
                            ),
                            tint = if (isGenerating) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else if (canSend) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
