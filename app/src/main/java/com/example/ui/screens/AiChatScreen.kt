package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.AiAttachment
import com.example.ai.AiChatMessage
import com.example.audio.PulseSoundEngine
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.AiChatViewModel
import com.example.ui.AiErrorKind
import com.example.ui.theme.LocalPulseColors
import com.example.util.MediaUtils
import java.io.ByteArrayOutputStream
import kotlin.math.max

private const val MAX_FILE_BYTES = 4 * 1024 * 1024L // 4 MB
private const val MAX_IMAGE_DIM = 1280

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatScreen(
    aiViewModel: AiChatViewModel = viewModel(),
    initialPrompt: String? = null,
    onInitialPromptConsumed: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val context = LocalContext.current
    val pulse = LocalPulseColors.current
    val uiState by aiViewModel.uiState.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var pendingAttachment by remember { mutableStateOf<AiAttachment?>(null) }
    var showHistorySheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val currentSession = uiState.currentSession
    val messages = currentSession?.messages.orEmpty()
    val isThinkingHere = uiState.isThinking && uiState.thinkingSessionId == uiState.currentSessionId
    val streamingHere = if (isThinkingHere) uiState.streamingText else ""

    // Zero-permission Android Photo Picker for multimodal vision Q&A
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            val loaded = readImageAttachment(context, uri)
            if (loaded != null) {
                PulseSoundEngine.playClick()
                pendingAttachment = loaded
            } else {
                onShowMessage(strings.aiFileTooLarge)
            }
        }
    }

    // Document/file picker (PDF, TXT, MD, CSV, JSON, code)
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val loaded = readFileAttachment(context, uri)
            if (loaded != null) {
                PulseSoundEngine.playClick()
                pendingAttachment = loaded
            } else {
                onShowMessage(strings.aiFileTooLarge)
            }
        }
    }

    // System Speech-to-Text dictation launcher
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrEmpty()) {
                inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
            }
        }
    }

    fun launchVoiceInput() {
        PulseSoundEngine.playClick()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.code)
            putExtra(RecognizerIntent.EXTRA_PROMPT, strings.aiVoiceListening)
        }
        try {
            voiceLauncher.launch(intent)
        } catch (_: Exception) {
            onShowMessage(strings.aiVoiceUnsupported)
        }
    }

    var imageGenMode by remember { mutableStateOf(false) }

    fun submitCurrent() {
        val text = inputText.trim()
        val attachment = pendingAttachment
        if ((text.isEmpty() && attachment == null) || uiState.isThinking) return
        if (imageGenMode) {
            if (text.isEmpty()) return
            inputText = ""
            pendingAttachment = null
            aiViewModel.generateImage(
                rawPrompt = text,
                referenceImage = attachment?.takeIf { it.isImage },
                labelFallback = strings.aiGeneratedImageLabel,
            )
            return
        }
        val promptToSend = if (text.isEmpty() && attachment?.isImage == true) {
            strings.aiImagePromptHint
        } else {
            text
        }
        inputText = ""
        pendingAttachment = null
        aiViewModel.sendPrompt(
            rawText = promptToSend,
            language = language,
            attachment = attachment,
        )
    }

    fun copyText(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("PulseChat AI", text))
        PulseSoundEngine.playClick()
        onShowMessage(strings.aiCopiedReply)
    }

    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) {
            aiViewModel.startNewChat()
            inputText = initialPrompt
            onInitialPromptConsumed()
        }
    }

    val aiDensity = androidx.compose.ui.platform.LocalDensity.current
    val aiImeOpen = WindowInsets.ime.getBottom(aiDensity) > 0

    LaunchedEffect(messages.size, streamingHere.length, isThinkingHere) {
        val count = messages.size + if (streamingHere.isNotEmpty() || isThinkingHere) 1 else 0
        if (count > 0) {
            listState.animateScrollToItem(count - 1)
        }
    }
    LaunchedEffect(aiImeOpen) {
        val count = messages.size + if (streamingHere.isNotEmpty() || isThinkingHere) 1 else 0
        if (aiImeOpen && count > 0) {
            listState.scrollToItem(count - 1)
        }
    }

    val errorBannerText = when (val err = uiState.error) {
        AiErrorKind.Timeout -> strings.aiErrorTimeout
        AiErrorKind.Empty -> strings.aiErrorEmpty
        AiErrorKind.ImageTimeout -> strings.aiImageGenTimeout
        AiErrorKind.ImageEmpty -> strings.aiImageGenEmpty
        is AiErrorKind.Connection -> err.detail?.let { "${strings.aiErrorConnection} $it" } ?: strings.aiErrorTitle
        null -> null
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Futuristic Glass Header Bar
        Surface(
            color = pulse.glassSurface,
            border = BorderStroke(1.dp, pulse.glassBorder),
            shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(pulse.auroraStart, pulse.auroraEnd))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = if (pulse.isDark) Color(0xFF022624) else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = currentSession?.title ?: strings.aiWelcomeTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (uiState.isThinking) {
                            Text(
                                text = strings.aiThinking,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = {
                            PulseSoundEngine.playClick()
                            showHistorySheet = true
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                            .testTag("ai_history_button"),
                    ) {
                        Icon(
                            Icons.Filled.History,
                            contentDescription = strings.aiHistoryTitle,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = { aiViewModel.startNewChat() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(pulse.auroraStart, pulse.auroraEnd)))
                            .testTag("ai_new_chat_button"),
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = strings.aiNewChat,
                            tint = if (pulse.isDark) Color(0xFF022624) else Color.White,
                        )
                    }
                }
            }
        }

        // Mode Switcher Pills: Chat vs Generate Image
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = if (!imageGenMode) MaterialTheme.colorScheme.primary else pulse.glassSurface,
                border = BorderStroke(1.dp, if (!imageGenMode) MaterialTheme.colorScheme.primary else pulse.glassBorder),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable {
                        PulseSoundEngine.playClick()
                        imageGenMode = false
                    }
                    .testTag("ai_mode_chat_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = if (!imageGenMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.aiModeChat,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (!imageGenMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = if (imageGenMode) MaterialTheme.colorScheme.primary else pulse.glassSurface,
                border = BorderStroke(1.dp, if (imageGenMode) MaterialTheme.colorScheme.primary else pulse.glassBorder),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable {
                        PulseSoundEngine.playClick()
                        imageGenMode = true
                    }
                    .testTag("ai_mode_image_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.Filled.Palette,
                        contentDescription = null,
                        tint = if (imageGenMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.aiModeImage,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (imageGenMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Messages area
        if (messages.isEmpty() && !isThinkingHere && streamingHere.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(pulse.auroraStart, pulse.auroraEnd))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = if (pulse.isDark) Color(0xFF022624) else Color.White,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                    Text(
                        text = strings.aiWelcomeTitle,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = strings.aiWelcomeSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    // Futuristic Quick Prompt Suggestion Pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        if (imageGenMode) {
                            QuickPromptChip(strings.aiStyleRealistic) {
                                inputText = "${strings.aiStyleRealistic}: "
                            }
                            QuickPromptChip(strings.aiStyleAnime) {
                                inputText = "${strings.aiStyleAnime}: "
                            }
                            QuickPromptChip(strings.aiStyle3d) {
                                inputText = "${strings.aiStyle3d}: "
                            }
                            QuickPromptChip(strings.aiStyleLogo) {
                                inputText = "${strings.aiStyleLogo}: "
                            }
                        } else {
                            QuickPromptChip(strings.aiModeImage) {
                                imageGenMode = true
                            }
                            QuickPromptChip(strings.aiQuickSummarize) { inputText = "${strings.aiQuickSummarize}: " }
                            QuickPromptChip(strings.aiQuickTranslate) { inputText = "${strings.aiQuickTranslate}: " }
                            QuickPromptChip(strings.aiQuickWrite) { inputText = "${strings.aiQuickWrite}: " }
                            QuickPromptChip(strings.aiQuickAnalyzeImage) {
                                imagePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(messages, key = { _, msg -> msg.id }) { index, msg ->
                    val isLastAssistant = msg.role != "user" && index == messages.lastIndex
                    AiMessageBubble(
                        msg = msg,
                        showRegenerate = isLastAssistant && !uiState.isThinking,
                        onCopy = { copyText(msg.text) },
                        onRegenerate = { aiViewModel.regenerateLastReply(language) },
                        onSaveImage = { bmp ->
                            val ok = MediaUtils.saveBitmapToGallery(context, bmp)
                            PulseSoundEngine.playClick()
                            onShowMessage(if (ok) strings.aiImageSaved else strings.aiImageSaveFailed)
                        },
                        onShareImage = { bmp ->
                            MediaUtils.shareBitmap(context, bmp, msg.text)
                        },
                    )
                }
                if (streamingHere.isNotEmpty()) {
                    item(key = "streaming_reply") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 22.dp),
                                color = pulse.glassSurface,
                                border = BorderStroke(1.dp, pulse.glassBorder),
                                modifier = Modifier.widthIn(max = 315.dp),
                            ) {
                                Text(
                                    text = streamingHere,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                } else if (isThinkingHere) {
                    item(key = "thinking_indicator") {
                        Surface(
                            shape = if (uiState.isGeneratingImage) RoundedCornerShape(22.dp) else CircleShape,
                            color = pulse.glassSurface,
                            border = BorderStroke(1.dp, pulse.glassBorder),
                            modifier = Modifier.padding(start = 4.dp),
                        ) {
                            if (uiState.isGeneratingImage) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .widthIn(min = 220.dp, max = 280.dp)
                                        .padding(horizontal = 20.dp, vertical = 28.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(34.dp),
                                        strokeWidth = 3.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = strings.aiGeneratingImage,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = strings.aiThinking,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Error banner
        if (errorBannerText != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("ai_error_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.ErrorOutline,
                        contentDescription = strings.aiErrorTitle,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.aiErrorTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            text = errorBannerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    uiState.lastFailed?.let { failed ->
                        IconButton(
                            onClick = {
                                if (failed.isImageGen) {
                                    aiViewModel.generateImage(
                                        rawPrompt = failed.prompt,
                                        referenceImage = failed.attachment,
                                        labelFallback = strings.aiGeneratedImageLabel,
                                        isRetry = true,
                                        targetSessionOverride = failed.sessionId,
                                    )
                                } else {
                                    aiViewModel.sendPrompt(
                                        rawText = failed.prompt,
                                        language = language,
                                        attachment = failed.attachment,
                                        isRetry = true,
                                        targetSessionOverride = failed.sessionId,
                                    )
                                }
                            },
                            modifier = Modifier.testTag("ai_retry_button"),
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = strings.retry,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        }

        // Pending attachment preview strip
        pendingAttachment?.let { att ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = pulse.glassSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (att.isImage && !att.base64Data.isNullOrBlank()) {
                        val bmp = remember(att.base64Data) { decodePreviewBitmap(att.base64Data) }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = att.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = att.name,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { pendingAttachment = null }) {
                        Icon(Icons.Filled.Close, contentDescription = strings.close)
                    }
                }
            }
        }

        // Futuristic Glass Composer with circular Image, File, Mic & Send buttons
        Surface(
            color = pulse.glassSurface,
            border = BorderStroke(1.dp, pulse.glassBorder),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(
                        onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        enabled = !uiState.isThinking,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                            .testTag("ai_attach_image_button"),
                    ) {
                        Icon(
                            Icons.Filled.Image,
                            contentDescription = strings.aiAttachImage,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            filePicker.launch(
                                arrayOf("application/pdf", "text/*", "application/json"),
                            )
                        },
                        enabled = !uiState.isThinking,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                            .testTag("ai_attach_file_button"),
                    ) {
                        Icon(
                            Icons.Filled.AttachFile,
                            contentDescription = strings.aiAttachFile,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            val pasted = MediaUtils.readClipboardImageBase64(
                                context = context,
                                maxDim = MAX_IMAGE_DIM,
                                maxBase64Len = 1_500_000,
                            )
                            if (pasted != null) {
                                pendingAttachment = AiAttachment(
                                    name = pasted.third,
                                    mimeType = "image/jpeg",
                                    base64Data = pasted.first,
                                )
                                PulseSoundEngine.playClick()
                                onShowMessage(strings.imagePasted)
                            } else {
                                onShowMessage(strings.noImageInClipboard)
                            }
                        },
                        enabled = !uiState.isThinking,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                            .testTag("ai_paste_image_button"),
                    ) {
                        Icon(
                            Icons.Filled.ContentPaste,
                            contentDescription = strings.pasteImage,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = when {
                                    imageGenMode && pendingAttachment?.isImage == true -> strings.aiImageEditHint
                                    imageGenMode -> strings.aiImagePromptPlaceholder
                                    pendingAttachment != null -> strings.aiSendImageHint
                                    else -> strings.aiInputHint
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = pulse.glassBorder,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitCurrent() }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_chat_input"),
                    )
                    if (inputText.isBlank() && pendingAttachment == null) {
                        IconButton(
                            onClick = ::launchVoiceInput,
                            enabled = !uiState.isThinking,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f))
                                .testTag("ai_voice_button"),
                        ) {
                            Icon(
                                Icons.Filled.Mic,
                                contentDescription = strings.aiVoiceInput,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = ::submitCurrent,
                            enabled = !uiState.isThinking,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(pulse.auroraStart, pulse.auroraEnd)))
                                .testTag("ai_send_button"),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = strings.send,
                                tint = if (pulse.isDark) Color(0xFF022624) else Color.White,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        strings.aiHistoryTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    TextButton(
                        onClick = {
                            aiViewModel.startNewChat()
                            showHistorySheet = false
                        },
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.aiNewChat)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (uiState.sessions.isEmpty()) {
                    Text(
                        text = strings.aiEmptyHistory,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        itemsIndexed(uiState.sessions, key = { _, s -> s.id }) { _, session ->
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = if (session.id == uiState.currentSessionId) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    pulse.glassSurface
                                },
                                border = BorderStroke(1.dp, pulse.glassBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable {
                                        aiViewModel.selectSession(session.id)
                                        showHistorySheet = false
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = session.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { aiViewModel.deleteSession(session.id) }) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = strings.aiDeleteChat,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPromptChip(label: String, onClick: () -> Unit) {
    val pulse = LocalPulseColors.current
    Surface(
        shape = CircleShape,
        color = pulse.glassSurface,
        border = BorderStroke(1.dp, pulse.glassBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun AiMessageBubble(
    msg: AiChatMessage,
    showRegenerate: Boolean,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onSaveImage: (Bitmap) -> Unit = {},
    onShareImage: (Bitmap) -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val pulse = LocalPulseColors.current
    val isUser = msg.role == "user"
    val previewBitmap = remember(msg.imageBase64) {
        msg.imageBase64?.takeIf { it.isNotBlank() }?.let { decodePreviewBitmap(it) }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 22.dp,
                bottomStart = if (isUser) 22.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 22.dp,
            ),
            color = if (isUser) MaterialTheme.colorScheme.primary else pulse.glassSurface,
            border = if (isUser) null else BorderStroke(1.dp, pulse.glassBorder),
            shadowElevation = if (isUser) 4.dp else 2.dp,
            modifier = Modifier.widthIn(max = 315.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = msg.attachmentName ?: strings.aiGeneratedImageLabel,
                        contentScale = if (isUser) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (isUser) 220.dp else 320.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    if (msg.text.isNotBlank()) Spacer(modifier = Modifier.height(8.dp))
                } else if (!msg.attachmentName.isNullOrBlank() && isUser) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = msg.attachmentName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (msg.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                }
                if (msg.text.isNotBlank()) {
                    Text(
                        text = msg.text,
                        color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (!isUser && (msg.text.isNotBlank() || previewBitmap != null)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (previewBitmap != null) {
                    IconButton(
                        onClick = { onSaveImage(previewBitmap) },
                        modifier = Modifier.testTag("ai_save_image_button"),
                    ) {
                        Icon(
                            Icons.Filled.Download,
                            contentDescription = strings.aiSaveImage,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = { onShareImage(previewBitmap) },
                        modifier = Modifier.testTag("ai_share_image_button"),
                    ) {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = strings.share,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (msg.text.isNotBlank()) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = strings.aiCopyReply,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (showRegenerate && previewBitmap == null) {
                    IconButton(onClick = onRegenerate) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = strings.aiRegenerate,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun decodePreviewBitmap(base64: String): Bitmap? = try {
    val bytes = Base64.decode(base64, Base64.NO_WRAP)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
} catch (_: Exception) {
    null
}

private fun readImageAttachment(context: Context, uri: Uri): AiAttachment? = try {
    val name = queryDisplayName(context, uri) ?: "image.jpg"
    context.contentResolver.openInputStream(uri)?.use { stream ->
        val raw = BitmapFactory.decodeStream(stream) ?: return null
        val scale = MAX_IMAGE_DIM.toFloat() / max(raw.width, raw.height).coerceAtLeast(1)
        val resized = if (scale < 1f) {
            Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt(), (raw.height * scale).toInt(), true)
        } else {
            raw
        }
        val out = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 78, out)
        val bytes = out.toByteArray()
        if (bytes.size > MAX_FILE_BYTES) return null
        AiAttachment(
            name = name,
            mimeType = "image/jpeg",
            base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP),
        )
    }
} catch (_: Exception) {
    null
}

private fun readFileAttachment(context: Context, uri: Uri): AiAttachment? = try {
    val name = queryDisplayName(context, uri) ?: "file"
    val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    if (bytes.size > MAX_FILE_BYTES) return null
    val isText = mime.startsWith("text/") || mime == "application/json" ||
        name.endsWith(".md") || name.endsWith(".csv") || name.endsWith(".txt")
    if (isText) {
        AiAttachment(name = name, mimeType = mime, textContent = bytes.toString(Charsets.UTF_8))
    } else {
        AiAttachment(name = name, mimeType = mime, base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP))
    }
} catch (_: Exception) {
    null
}

private fun queryDisplayName(context: Context, uri: Uri): String? = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
} catch (_: Exception) {
    null
}
