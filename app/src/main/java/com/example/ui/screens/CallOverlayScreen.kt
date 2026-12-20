package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.PulseSoundEngine
import com.example.data.CallSession
import com.example.i18n.LocalAppStrings
import com.example.service.ScreenShareService
import com.example.service.ScreenShareState
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.delay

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

    val isSelfSharing by ScreenShareState.isSharing.collectAsStateWithLifecycle()
    val latestScreenFrame by ScreenShareState.latestFrame.collectAsStateWithLifecycle()
    val resolutionLabel by ScreenShareState.resolutionLabel.collectAsStateWithLifecycle()
    val captureError by ScreenShareState.errorMessage.collectAsStateWithLifecycle()

    val isVideo = call.type == CallSession.TYPE_VIDEO
    val peerName = if (call.callerId == currentUserId) call.calleeName else call.callerName
    val peerPhoto = if (call.callerId == currentUserId) call.calleePhotoUrl else call.callerPhotoUrl
    val peerAccountId = if (call.callerId == currentUserId) call.calleeAccountId else call.callerAccountId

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
    var shareBanner by remember { mutableStateOf<String?>(null) }
    var prevSelfSharing by remember { mutableStateOf(false) }
    var prevPeerSharingUid by remember { mutableStateOf("") }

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
    val hasHardwareCamera = remember {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { map ->
            hasMicPermission = map[Manifest.permission.RECORD_AUDIO] == true || hasMicPermission
            hasCameraPermission = map[Manifest.permission.CAMERA] == true || hasCameraPermission
        },
    )

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                screenShareError = null
                ScreenShareState.clearError()
                ScreenShareService.start(
                    context = context,
                    resultCode = result.resultCode,
                    data = result.data!!,
                    title = strings.appName,
                    body = strings.screenSharingActive,
                    stopLabel = strings.stopSharing,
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
        if (needed.isNotEmpty()) permissionsLauncher.launch(needed.toTypedArray())
    }

    // Manage AudioManager speaker/mic state safely and clean up ScreenShareService on exit
    DisposableEffect(Unit) {
        val prevMode = audioManager.mode
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = isSpeakerOn
        onDispose {
            audioManager.isMicrophoneMute = false
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = prevMode
            if (ScreenShareState.isSharing.value) {
                ScreenShareService.stop(context)
            }
            ScreenShareState.clearError()
        }
    }

    LaunchedEffect(isMuted) {
        audioManager.isMicrophoneMute = isMuted
    }

    LaunchedEffect(isSpeakerOn) {
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = isSpeakerOn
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
                        text = strings.qualityGood,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF7AD8C5),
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
                        .padding(horizontal = 10.dp, vertical = 12.dp),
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
        modifier = Modifier.width(64.dp),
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
