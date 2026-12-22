package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.R
import com.example.audio.PulseSoundEngine
import com.example.audio.WebRtcCallEngine
import com.example.audio.WebRtcCallState
import com.example.data.CallSession
import com.example.i18n.LocalAppStrings
import com.example.notifications.PulseNotificationHelper
import com.example.service.ActiveCallService
import com.example.service.ActiveCallServiceState
import com.example.service.IncomingCallRingService
import com.example.service.ScreenShareService
import com.example.service.ScreenShareState
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.delay

private const val ACTIVE_CALL_NOTIFICATION_ID = 4202

private fun applyCallSpeakerRouting(audioManager: AudioManager, speakerOn: Boolean) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = audioManager.availableCommunicationDevices
            val targetType = if (speakerOn) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            } else {
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            }
            val target = devices.firstOrNull { it.type == targetType }
            if (target != null) {
                audioManager.setCommunicationDevice(target)
                return
            }
        }
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = speakerOn
    } catch (_: Exception) {
        try {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerOn
        } catch (_: Exception) {
        }
    }
}

private fun clearCallSpeakerRouting(audioManager: AudioManager) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
        }
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = false
    } catch (_: Exception) {
    }
}

private fun showActiveCallBackgroundNotification(
    context: Context,
    callerName: String,
    bodyText: String,
    returnLabel: String,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    PulseNotificationHelper.createNotificationChannels(context)
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openPending = PendingIntent.getActivity(
        context,
        2001,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(context, PulseNotificationHelper.CHANNEL_ID_ACTIVE_CALL)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(ContextCompat.getColor(context, R.color.notification_accent))
        .setContentTitle(callerName.ifBlank { context.getString(R.string.app_name) })
        .setContentText(bodyText)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(openPending)
        .addAction(android.R.drawable.ic_menu_call, returnLabel, openPending)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setCategory(NotificationCompat.CATEGORY_CALL)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .build()
    nm.notify(ACTIVE_CALL_NOTIFICATION_ID, notification)
}

private fun cancelActiveCallBackgroundNotification(context: Context) {
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(ACTIVE_CALL_NOTIFICATION_ID)
    } catch (_: Exception) {
    }
}

private fun resolveAudioDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: uri.lastPathSegment ?: "Audio"
    } catch (_: Exception) {
        uri.lastPathSegment ?: "Audio"
    }
}

@Composable
fun IncomingCallBanner(
    call: CallSession,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    DisposableEffect(call.id) {
        PulseSoundEngine.startIncomingCallRingtone(context)
        onDispose {
            PulseSoundEngine.stopIncomingCallRingtone(context)
        }
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0A322A),
        tonalElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp)
            .testTag("incoming_call_banner"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(name = call.callerName, photoUrl = call.callerPhotoUrl, size = 48.dp, online = true)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = call.callerName,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = if (call.type == CallSession.TYPE_VIDEO) strings.incomingVideoCall
                    else strings.incomingVoiceCall,
                    color = Color(0xFF7AD8C5),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(
                onClick = onDecline,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFFD64545))
                    .testTag("decline_call_button"),
            ) {
                Icon(Icons.Filled.CallEnd, contentDescription = strings.decline, tint = Color.White)
            }
            Spacer(modifier = Modifier.width(10.dp))
            IconButton(
                onClick = onAccept,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF18B86A))
                    .testTag("accept_call_button"),
            ) {
                Icon(Icons.Filled.Call, contentDescription = strings.accept, tint = Color.White)
            }
        }
    }
}

@Composable
fun ActiveCallScreen(
    call: CallSession,
    currentUserId: String,
    onEndCall: () -> Unit,
    onOfferSdp: (String) -> Unit = {},
    onAnswerSdp: (String) -> Unit = {},
    onLocalIceCandidate: (isCaller: Boolean, candidateJson: String) -> Unit = { _, _ -> },
    onToggleScreenShare: (Boolean) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val mediaProjectionManager = remember(context) {
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
    }

    val isCaller = call.callerId == currentUserId
    val isSelfSharing by ScreenShareState.isSharing.collectAsStateWithLifecycle()
    val latestScreenFrame by ScreenShareState.latestFrame.collectAsStateWithLifecycle()
    val resolutionLabel by ScreenShareState.resolutionLabel.collectAsStateWithLifecycle()
    val captureError by ScreenShareState.errorMessage.collectAsStateWithLifecycle()

    val isVideo = call.type == CallSession.TYPE_VIDEO
    val peerName = if (isCaller) call.calleeName else call.callerName
    val peerPhoto = if (isCaller) call.calleePhotoUrl else call.callerPhotoUrl
    val peerAccountId = if (isCaller) call.calleeAccountId else call.callerAccountId

    val peerIsSharing = call.screenSharingUid.isNotBlank() && call.screenSharingUid != currentUserId
    val anySharing = isSelfSharing || peerIsSharing
    val activeSharerName = if (peerIsSharing) {
        call.screenSharingName.ifBlank { peerName }
    } else {
        peerName
    }

    var isMuted by remember { mutableStateOf(false) }
    var isSpeakerOn by remember { mutableStateOf(isVideo) }
    var isCameraOn by remember { mutableStateOf(isVideo) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var screenShareError by remember { mutableStateOf<String?>(null) }
    var bgWarning by remember { mutableStateOf<String?>(null) }
    var shareBanner by remember { mutableStateOf<String?>(null) }
    var prevSelfSharing by remember { mutableStateOf(false) }
    var prevPeerSharingUid by remember { mutableStateOf("") }
    var wasSharingBeforeBackground by remember { mutableStateOf(false) }
    var callAudioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var callAudioName by remember { mutableStateOf<String?>(null) }
    var isCallAudioPlaying by remember { mutableStateOf(false) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasNotifPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val hasHardwareCamera = remember {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { map ->
            hasMicPermission = map[Manifest.permission.RECORD_AUDIO] == true || hasMicPermission
            hasCameraPermission = map[Manifest.permission.CAMERA] == true || hasCameraPermission
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasNotifPermission = map[Manifest.permission.POST_NOTIFICATIONS] == true || hasNotifPermission
            }
        },
    )

    fun stopAndReleaseCallAudio() {
        try {
            callAudioPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            callAudioPlayer?.release()
        } catch (_: Exception) {
        }
        callAudioPlayer = null
        callAudioName = null
        isCallAudioPlaying = false
    }

    val callAudioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            stopAndReleaseCallAudio()
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(context, uri)
                    setOnCompletionListener {
                        isCallAudioPlaying = false
                    }
                    setOnErrorListener { _, _, _ ->
                        stopAndReleaseCallAudio()
                        screenShareError = strings.callAudioError
                        true
                    }
                    prepare()
                    start()
                }
                callAudioPlayer = player
                callAudioName = resolveAudioDisplayName(context, uri)
                isCallAudioPlaying = true
                screenShareError = null
            } catch (_: Exception) {
                stopAndReleaseCallAudio()
                screenShareError = strings.callAudioError
            }
        },
    )

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                screenShareError = null
                bgWarning = null
                ScreenShareState.clearError()
                ScreenShareService.start(
                    context = context,
                    resultCode = result.resultCode,
                    data = result.data!!,
                    title = peerName.ifBlank { strings.appName },
                    body = strings.screenSharingActive,
                    stopLabel = strings.stopSharing,
                    returnLabel = strings.returnToCall,
                )
                onToggleScreenShare(true)
            } else {
                screenShareError = strings.screenShareDenied
            }
        },
    )

    fun handleStopScreenShare() {
        ScreenShareService.stop(context)
        if (call.screenSharingUid == currentUserId || isSelfSharing) {
            onToggleScreenShare(false)
        }
    }

    fun handleEndCallWithCleanup() {
        stopAndReleaseCallAudio()
        cancelActiveCallBackgroundNotification(context)
        ActiveCallService.stop(context)
        ActiveCallServiceState.clearEndRequest()
        if (isSelfSharing || call.screenSharingUid == currentUserId) {
            ScreenShareService.stop(context)
            onToggleScreenShare(false)
        }
        onEndCall()
    }

    BackHandler(onBack = ::handleEndCallWithCleanup)

    // Keep Firestore in sync if user stops sharing from the system notification or OS bar
    LaunchedEffect(isSelfSharing) {
        if (prevSelfSharing && !isSelfSharing) {
            onToggleScreenShare(false)
        }
        prevSelfSharing = isSelfSharing
    }

    // Surface peer screen-sharing start/stop notifications
    LaunchedEffect(call.screenSharingUid) {
        val currUid = call.screenSharingUid
        if (prevPeerSharingUid != currUid) {
            if (currUid.isNotBlank() && currUid != currentUserId) {
                val msg = strings.peerStartedScreenShare(call.screenSharingName.ifBlank { peerName })
                shareBanner = msg
                onShowMessage(msg)
            } else if (prevPeerSharingUid.isNotBlank() && prevPeerSharingUid != currentUserId && currUid.isBlank()) {
                val msg = strings.peerStoppedScreenShare(peerName)
                shareBanner = msg
                onShowMessage(msg)
            }
            prevPeerSharingUid = currUid
        }
    }

    LaunchedEffect(shareBanner) {
        if (shareBanner != null) {
            delay(4000)
            shareBanner = null
        }
    }

    LaunchedEffect(captureError) {
        if (!captureError.isNullOrBlank()) {
            screenShareError = captureError
        }
    }

    LaunchedEffect(Unit) {
        val needed = mutableListOf<String>()
        if (!hasMicPermission) needed.add(Manifest.permission.RECORD_AUDIO)
        if (isVideo && !hasCameraPermission && hasHardwareCamera) needed.add(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) permissionsLauncher.launch(needed.toTypedArray())
    }

    val endCallRequested by ActiveCallServiceState.endRequested.collectAsStateWithLifecycle()
    LaunchedEffect(endCallRequested) {
        if (endCallRequested) {
            handleEndCallWithCleanup()
        }
    }

    // Start the microphone Foreground Service so call audio/mic stay active on Android 8.1 / 10 / 13+
    LaunchedEffect(hasMicPermission, peerName, call.id) {
        if (hasMicPermission) {
            ActiveCallService.start(
                context = context,
                title = peerName.ifBlank { strings.appName },
                body = context.getString(R.string.notification_channel_active_call_name),
                returnLabel = strings.returnToCall,
                endLabel = strings.endCall,
            )
        }
    }

    // Observe app background/foreground transitions for ongoing call notification & capture alerts
    DisposableEffect(lifecycleOwner, peerName, call.status) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val sharingNow = ScreenShareState.isSharing.value
                    wasSharingBeforeBackground = sharingNow
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    applyCallSpeakerRouting(audioManager, isSpeakerOn)
                    if (!sharingNow && !ActiveCallServiceState.isRunning.value) {
                        showActiveCallBackgroundNotification(
                            context = context,
                            callerName = peerName.ifBlank { strings.appName },
                            bodyText = context.getString(R.string.notification_channel_active_call_name),
                            returnLabel = strings.returnToCall,
                        )
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    cancelActiveCallBackgroundNotification(context)
                    audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                    applyCallSpeakerRouting(audioManager, isSpeakerOn)
                    if (wasSharingBeforeBackground && !ScreenShareState.isSharing.value) {
                        bgWarning = strings.backgroundScreenStopped
                    }
                    wasSharingBeforeBackground = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Real native WebRTC bidirectional voice audio engine
    val webRtcEngine = remember(call.id, isCaller) {
        WebRtcCallEngine(
            context = context,
            isCaller = isCaller,
            onLocalOfferSdp = onOfferSdp,
            onLocalAnswerSdp = onAnswerSdp,
            onLocalIceCandidate = { json -> onLocalIceCandidate(isCaller, json) },
        )
    }
    val rtcState by webRtcEngine.connectionState.collectAsStateWithLifecycle()

    // Stop any incoming ringtone service the moment ActiveCallScreen opens
    LaunchedEffect(call.id) {
        IncomingCallRingService.stop(context)
    }

    // Start WebRTC audio engine once microphone permission is granted
    LaunchedEffect(hasMicPermission, webRtcEngine) {
        if (hasMicPermission) {
            webRtcEngine.start()
        }
    }

    // Feed remote SDP offer/answer into WebRTC engine
    LaunchedEffect(call.offerSdp, webRtcEngine, hasMicPermission) {
        if (hasMicPermission && !isCaller && call.offerSdp.isNotBlank()) {
            webRtcEngine.onRemoteOfferReceived(call.offerSdp)
        }
    }
    LaunchedEffect(call.answerSdp, webRtcEngine, hasMicPermission) {
        if (hasMicPermission && isCaller && call.answerSdp.isNotBlank()) {
            webRtcEngine.onRemoteAnswerReceived(call.answerSdp)
        }
    }

    // Feed remote ICE candidates into WebRTC engine (automatically queued until SDP ready)
    val remoteCandidates = if (isCaller) call.calleeCandidates else call.callerCandidates
    LaunchedEffect(remoteCandidates, webRtcEngine, hasMicPermission) {
        if (hasMicPermission && remoteCandidates.isNotEmpty()) {
            webRtcEngine.onRemoteIceCandidatesReceived(remoteCandidates)
        }
    }

    DisposableEffect(webRtcEngine) {
        onDispose {
            webRtcEngine.dispose()
        }
    }

    // Manage AudioFocus, AudioManager mode/speaker routing, and clean up services on exit
    DisposableEffect(Unit) {
        val prevMode = audioManager.mode
        val focusRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .build()
                .also { audioManager.requestAudioFocus(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                null,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE,
            )
            null
        }

        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        applyCallSpeakerRouting(audioManager, isSpeakerOn)

        onDispose {
            stopAndReleaseCallAudio()
            cancelActiveCallBackgroundNotification(context)
            IncomingCallRingService.stop(context)
            ActiveCallService.stop(context)
            ActiveCallServiceState.clearEndRequest()
            audioManager.isMicrophoneMute = false
            clearCallSpeakerRouting(audioManager)
            audioManager.mode = prevMode
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                audioManager.abandonAudioFocusRequest(focusRequest)
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
            if (ScreenShareState.isSharing.value) {
                ScreenShareService.stop(context)
            }
            ScreenShareState.clearError()
        }
    }

    LaunchedEffect(isMuted, webRtcEngine) {
        audioManager.isMicrophoneMute = isMuted
        webRtcEngine.setMuted(isMuted)
    }

    LaunchedEffect(isSpeakerOn) {
        applyCallSpeakerRouting(audioManager, isSpeakerOn)
    }

    LaunchedEffect(call.status) {
        if (call.status == CallSession.STATUS_ACCEPTED) {
            while (true) {
                delay(1000)
                elapsedSeconds++
            }
        }
    }

    val formattedTimer = remember(elapsedSeconds) {
        val m = elapsedSeconds / 60
        val s = elapsedSeconds % 60
        "%02d:%02d".format(m, s)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (isSelfSharing) Brush.verticalGradient(listOf(Color(0xFF0A1412), Color.Black))
                else Brush.verticalGradient(listOf(Color(0xFF0A2E27), Color(0xFF061613)))
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Main media surface: live shared screen preview OR full-screen CameraX preview
        if (isSelfSharing) {
            val frame = latestScreenFrame
            if (frame != null) {
                Image(
                    bitmap = frame.asImageBitmap(),
                    contentDescription = strings.screenSharingActive,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF061613)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Filled.ScreenShare,
                            contentDescription = null,
                            tint = Color(0xFF43CFAF),
                            modifier = Modifier.size(64.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = strings.screenSharingActive,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        } else if (isVideo && isCameraOn && hasCameraPermission && hasHardwareCamera) {
            CameraPreviewSurface(
                useFrontCamera = useFrontCamera,
                lifecycleOwner = lifecycleOwner,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f)),
            )
        }

        // Camera PiP corner card during video call (live mini preview when screen sharing!)
        if (isVideo) {
            if (isSelfSharing && isCameraOn && hasCameraPermission && hasHardwareCamera) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(width = 104.dp, height = 148.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(2.dp, Color(0xFF43CFAF).copy(alpha = 0.8f), RoundedCornerShape(20.dp))
                        .background(Color.Black),
                ) {
                    CameraPreviewSurface(
                        useFrontCamera = useFrontCamera,
                        lifecycleOwner = lifecycleOwner,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else if (!isSelfSharing) {
                Surface(
                    color = Color(0xFF0D2A24).copy(alpha = 0.85f),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .border(1.dp, Color(0xFF43CFAF).copy(alpha = 0.5f), CircleShape),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (isCameraOn && hasCameraPermission) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                            contentDescription = null,
                            tint = Color(0xFF43CFAF),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (useFrontCamera) "Front" else "Back",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }

        // Compact peer chip at TopStart while screen sharing
        if (anySharing) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(name = peerName, photoUrl = peerPhoto, size = 32.dp, online = true)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = peerName,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (peerIsSharing) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Filled.ScreenShare,
                                    contentDescription = strings.screenSharingActive,
                                    tint = Color(0xFF43CFAF),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Text(
                            text = if (call.status == CallSession.STATUS_ACCEPTED) formattedTimer else strings.calling,
                            color = Color(0xFF7AD8C5),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }

        // Top center status badges & peer header
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (anySharing) 76.dp else 56.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (anySharing) {
                Surface(
                    color = Color(0xFF096E5E).copy(alpha = 0.94f),
                    shape = CircleShape,
                    modifier = Modifier
                        .border(1.dp, Color(0xFF43CFAF).copy(alpha = 0.6f), CircleShape)
                        .testTag("screen_share_status_badge"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF5C5C)),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            Icons.Filled.ScreenShare,
                            contentDescription = null,
                            tint = Color(0xFF7AD8C5),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSelfSharing) {
                                if (resolutionLabel.isNotBlank()) "${strings.screenSharingActive} • $resolutionLabel"
                                else strings.screenSharingActive
                            } else {
                                strings.peerStartedScreenShare(activeSharerName)
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                        if (isSelfSharing) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = Color(0xFFD64545),
                                shape = CircleShape,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable(onClick = ::handleStopScreenShare)
                                    .testTag("status_bar_stop_share_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Filled.StopScreenShare,
                                        contentDescription = strings.stopSharing,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = strings.stopSharing,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }
                    }
                }

                if (isSelfSharing) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(
                            text = strings.screenShareAndroidNote,
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            } else {
                UserAvatar(name = peerName, photoUrl = peerPhoto, size = 104.dp, online = true)
                Spacer(modifier = Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = peerName,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    if (peerIsSharing) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            Icons.Filled.ScreenShare,
                            contentDescription = strings.screenSharingActive,
                            tint = Color(0xFF43CFAF),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (peerAccountId.isNotBlank()) {
                    Text(
                        text = peerAccountId,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF7AD8C5),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = when (call.status) {
                        CallSession.STATUS_RINGING -> strings.calling
                        CallSession.STATUS_ACCEPTED -> "${strings.callConnected} • $formattedTimer"
                        CallSession.STATUS_DECLINED -> strings.callDeclined
                        else -> strings.callEnded
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.9f),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.SignalCellularAlt,
                        contentDescription = null,
                        tint = Color(0xFF43CFAF),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when (rtcState) {
                            WebRtcCallState.CONNECTED -> strings.qualityGood
                            WebRtcCallState.CONNECTING -> "WebRTC • ..."
                            WebRtcCallState.RECONNECTING -> "Reconnecting..."
                            WebRtcCallState.FAILED -> "TURN/ICE failed"
                            WebRtcCallState.IDLE -> strings.qualityGood
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (rtcState == WebRtcCallState.FAILED) Color(0xFFFF8A80) else Color(0xFF7AD8C5),
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    color = Color.Black.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Text(
                        text = strings.qualityNotice,
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            if (shareBanner != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = Color(0xFF0A322A).copy(alpha = 0.95f),
                    shape = CircleShape,
                    modifier = Modifier.border(1.dp, Color(0xFF43CFAF).copy(alpha = 0.5f), CircleShape),
                ) {
                    Text(
                        text = shareBanner.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            if (bgWarning != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = Color(0xFFD97706).copy(alpha = 0.95f),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = bgWarning.orEmpty(),
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        IconButton(onClick = { bgWarning = null }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = strings.close,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            if (screenShareError != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = Color(0xFFD64545).copy(alpha = 0.92f),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text(
                        text = screenShareError.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            if (!hasMicPermission || (isVideo && !hasCameraPermission) || screenShareError == strings.screenShareDenied) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD64545)),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.openSettings)
                }
            }
        }

        // Bottom Controls (all rounded pills / circles)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (callAudioName != null) {
                Surface(
                    color = Color(0xFF0A322A).copy(alpha = 0.95f),
                    shape = CircleShape,
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .border(1.dp, Color(0xFF43CFAF).copy(alpha = 0.55f), CircleShape)
                        .testTag("call_audio_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = Color(0xFF43CFAF),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = callAudioName.orEmpty(),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (isCallAudioPlaying) strings.callAudioPlaying else strings.callAudioStopped,
                                color = Color(0xFF7AD8C5),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = {
                                val p = callAudioPlayer ?: return@IconButton
                                if (p.isPlaying) {
                                    p.pause()
                                    isCallAudioPlaying = false
                                } else {
                                    p.start()
                                    isCallAudioPlaying = true
                                }
                            },
                        ) {
                            Icon(
                                if (isCallAudioPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isCallAudioPlaying) strings.callAudioStopped else strings.callAudioPlaying,
                                tint = Color.White,
                            )
                        }
                        IconButton(onClick = ::stopAndReleaseCallAudio) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = strings.close,
                                tint = Color.White,
                            )
                        }
                    }
                }
            }

            if (isSelfSharing) {
                Button(
                    onClick = ::handleStopScreenShare,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD64545)),
                    shape = CircleShape,
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .height(48.dp)
                        .testTag("stop_screen_share_button"),
                ) {
                    Icon(Icons.Filled.StopScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.stopSharing, fontWeight = FontWeight.SemiBold)
                }
            }

            Surface(
                color = Color.Black.copy(alpha = 0.6f),
                shape = CircleShape,
                modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallControlCircle(
                        active = isMuted,
                        onClick = { isMuted = !isMuted },
                        label = if (isMuted) strings.unmute else strings.mute,
                        icon = {
                            Icon(
                                if (isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                                contentDescription = if (isMuted) strings.unmute else strings.mute,
                                tint = Color.White,
                            )
                        },
                    )
                    if (isVideo) {
                        CallControlCircle(
                            active = !isCameraOn,
                            onClick = { isCameraOn = !isCameraOn },
                            label = if (isCameraOn) strings.cameraOff else strings.cameraOn,
                            icon = {
                                Icon(
                                    if (isCameraOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                                    contentDescription = strings.cameraOff,
                                    tint = Color.White,
                                )
                            },
                        )
                        CallControlCircle(
                            active = false,
                            onClick = { useFrontCamera = !useFrontCamera },
                            label = strings.switchCamera,
                            icon = {
                                Icon(
                                    Icons.Filled.Cameraswitch,
                                    contentDescription = strings.switchCamera,
                                    tint = Color.White,
                                )
                            },
                        )
                    } else {
                        CallControlCircle(
                            active = isSpeakerOn,
                            onClick = { isSpeakerOn = !isSpeakerOn },
                            label = if (isSpeakerOn) strings.speaker else strings.earpiece,
                            icon = {
                                Icon(
                                    Icons.Filled.VolumeUp,
                                    contentDescription = strings.speaker,
                                    tint = Color.White,
                                )
                            },
                        )
                    }

                    // Add Call Audio button (zero-permission system document picker)
                    CallControlCircle(
                        active = callAudioName != null,
                        activeColor = Color(0xFF18B86A),
                        onClick = { callAudioPickerLauncher.launch(arrayOf("audio/*")) },
                        label = strings.addCallAudio,
                        modifier = Modifier.testTag("add_call_audio_button"),
                        icon = {
                            Icon(
                                Icons.Filled.MusicNote,
                                contentDescription = strings.addCallAudio,
                                tint = Color.White,
                            )
                        },
                    )

                    // Screen Share button (available in BOTH video and voice calls)
                    CallControlCircle(
                        active = isSelfSharing,
                        activeColor = Color(0xFF18B86A),
                        onClick = {
                            if (isSelfSharing) {
                                handleStopScreenShare()
                            } else {
                                if (mediaProjectionManager == null) {
                                    screenShareError = strings.screenShareUnsupported
                                } else {
                                    try {
                                        screenCaptureLauncher.launch(mediaProjectionManager.createScreenCaptureIntent())
                                    } catch (_: Exception) {
                                        screenShareError = strings.screenShareUnsupported
                                    }
                                }
                            }
                        },
                        label = if (isSelfSharing) strings.stopSharing else strings.shareScreen,
                        modifier = Modifier.testTag("screen_share_button"),
                        icon = {
                            Icon(
                                if (isSelfSharing) Icons.Filled.StopScreenShare else Icons.Filled.ScreenShare,
                                contentDescription = if (isSelfSharing) strings.stopSharing else strings.shareScreen,
                                tint = Color.White,
                            )
                        },
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = ::handleEndCallWithCleanup,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFD64545))
                                .testTag("end_call_button"),
                        ) {
                            Icon(Icons.Filled.CallEnd, contentDescription = strings.endCall, tint = Color.White)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.endCall,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraPreviewSurface(
    useFrontCamera: Boolean,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { ctx -> PreviewView(ctx) },
        update = { previewView ->
            val future = ProcessCameraProvider.getInstance(previewView.context)
            future.addListener({
                try {
                    val provider = future.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val selector = if (useFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA
                    else CameraSelector.DEFAULT_BACK_CAMERA
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview)
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(previewView.context))
        },
        modifier = modifier,
    )
}

@Composable
private fun CallControlCircle(
    active: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFF43CFAF).copy(alpha = 0.35f),
    icon: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(52.dp),
    ) {
        IconButton(
            onClick = onClick,
            modifier = modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (active) activeColor else Color.White.copy(alpha = 0.16f)),
        ) {
            icon()
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.9f),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
