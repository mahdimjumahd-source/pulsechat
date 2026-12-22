import React, { useCallback, useEffect, useRef, useState } from "react";
import {
  Mic,
  MicOff,
  Phone,
  PhoneOff,
  Video,
  VideoOff,
  RefreshCw,
  MonitorUp,
  MonitorOff,
  ScreenShare,
  SignalHigh,
  SignalLow,
  Music,
  Pause,
  Play,
  Volume2,
  VolumeX,
  Bell,
  AlertTriangle,
  X,
} from "lucide-react";
import type { CallSession } from "../types";
import type { Strings } from "../i18n/translations";
import { Avatar } from "./Avatar";
import {
  appendIceCandidate,
  updateCallOfferSdp,
  updateCallScreenSharing,
  updateCallStatus,
} from "../services/chatService";
import {
  applyScreenSenderQuality,
  buildScreenShareConstraints,
  buildScreenShareFallbackConstraints,
  createPeerConnection,
  inspectConnectionQuality,
  isDisplayMediaSupported,
  type QualitySample,
} from "../services/webrtc";
import { startIncomingRingtone, stopIncomingRingtone } from "../services/soundEffects";
import {
  closeOngoingCallNotification,
  isNotificationSupported,
  requestCallNotificationPermission,
  showOngoingCallNotification,
} from "../services/callNotifications";

interface IncomingCallBannerProps {
  t: Strings;
  call: CallSession;
  onAccept: () => void;
  onDecline: () => void;
}

export const IncomingCallBanner: React.FC<IncomingCallBannerProps> = ({
  t,
  call,
  onAccept,
  onDecline,
}) => {
  useEffect(() => {
    startIncomingRingtone();
    showOngoingCallNotification({
      callerName: call.callerName,
      bodyText: call.type === "video" ? t.incomingVideoCall : t.incomingVoiceCall,
      returnLabel: t.returnToCall,
    }).catch(() => {});
    return () => {
      stopIncomingRingtone();
      closeOngoingCallNotification().catch(() => {});
    };
  }, [call.id, call.callerName, call.type, t.incomingVideoCall, t.incomingVoiceCall, t.returnToCall]);

  return (
    <div className="fixed top-4 inset-x-4 z-50 mx-auto max-w-md rounded-3xl bg-[#0A322A] text-white shadow-2xl border border-[#43CFAF]/30 p-4 flex items-center gap-3">
      <Avatar name={call.callerName} photoUrl={call.callerPhotoUrl} size={46} online />
      <div className="flex-1 min-w-0">
        <div className="font-semibold truncate">{call.callerName}</div>
        <div className="text-xs text-[#7AD8C5]">
          {call.type === "video" ? t.incomingVideoCall : t.incomingVoiceCall}
        </div>
      </div>
      <button
        onClick={() => {
          stopIncomingRingtone();
          onDecline();
        }}
        className="h-11 w-11 rounded-full bg-red-600 hover:bg-red-700 flex items-center justify-center transition"
        aria-label={t.decline}
      >
        <PhoneOff className="h-5 w-5" />
      </button>
      <button
        onClick={() => {
          stopIncomingRingtone();
          onAccept();
        }}
        className="h-11 w-11 rounded-full bg-[#18B86A] hover:bg-emerald-500 flex items-center justify-center transition"
        aria-label={t.accept}
      >
        <Phone className="h-5 w-5" />
      </button>
    </div>
  );
};

interface ActiveCallModalProps {
  t: Strings;
  call: CallSession;
  currentUserId: string;
  currentUserName: string;
  onNotify?: (message: string) => void;
  onEnd: () => void;
}

export const ActiveCallModal: React.FC<ActiveCallModalProps> = ({
  t,
  call,
  currentUserId,
  currentUserName,
  onNotify,
  onEnd,
}) => {
  const isCaller = call.callerId === currentUserId;
  const isVideo = call.type === "video";
  const peerName = isCaller ? call.calleeName : call.callerName;
  const peerPhoto = isCaller ? call.calleePhotoUrl : call.callerPhotoUrl;

  const localVideoRef = useRef<HTMLVideoElement | null>(null);
  const localScreenRef = useRef<HTMLVideoElement | null>(null);
  const remoteVideoRef = useRef<HTMLVideoElement | null>(null);
  const remoteAudioRef = useRef<HTMLAudioElement | null>(null);
  const remoteAudioStreamRef = useRef<MediaStream | null>(null);
  const audioFileInputRef = useRef<HTMLInputElement | null>(null);
  const callAudioElRef = useRef<HTMLAudioElement | null>(null);
  const callAudioUrlRef = useRef<string | null>(null);
  const callAudioCtxRef = useRef<AudioContext | null>(null);
  const callAudioDestRef = useRef<MediaStreamAudioDestinationNode | null>(null);
  const pcRef = useRef<RTCPeerConnection | null>(null);
  const localStreamRef = useRef<MediaStream | null>(null);
  const screenStreamRef = useRef<MediaStream | null>(null);
  const remoteStreamRef = useRef<MediaStream | null>(null);
  const addedScreenSenderRef = useRef<RTCRtpSender | null>(null);
  const addedScreenAudioSenderRef = useRef<RTCRtpSender | null>(null);
  const addedCallAudioSenderRef = useRef<RTCRtpSender | null>(null);
  const addedCandidatesRef = useRef<Set<string>>(new Set());
  const pendingCandidatesRef = useRef<RTCIceCandidateInit[]>([]);
  const lastAppliedOfferRef = useRef<string>("");
  const lastAppliedAnswerRef = useRef<string>("");
  const prevSharingUidRef = useRef<string>("");
  const qualitySampleRef = useRef<QualitySample>({ packetsSent: 0, packetsLost: 0 });
  const isSharingRef = useRef<boolean>(false);
  const mutedRef = useRef<boolean>(false);
  const wasSharingBeforeBgRef = useRef<boolean>(false);
  const hadLiveMicBeforeBgRef = useRef<boolean>(false);
  const callAudioPlayingRef = useRef<boolean>(false);

  const screenShareSupported = isDisplayMediaSupported();

  const [muted, setMuted] = useState(false);
  const [camOn, setCamOn] = useState(isVideo);
  const [facing, setFacing] = useState<"user" | "environment">("user");
  const [seconds, setSeconds] = useState(0);
  const [mediaError, setMediaError] = useState<string | null>(null);
  const [bgWarning, setBgWarning] = useState<string | null>(null);
  const [notifHint, setNotifHint] = useState(false);
  const [isSelfSharing, setIsSelfSharing] = useState(false);
  const [shareScreenAudio, setShareScreenAudio] = useState(true);
  const [lowQuality, setLowQuality] = useState(false);
  const [shareBanner, setShareBanner] = useState<string | null>(null);
  const [callAudioName, setCallAudioName] = useState<string | null>(null);
  const [callAudioPlaying, setCallAudioPlaying] = useState(false);

  const peerIsSharing =
    Boolean(call.screenSharingUid) && call.screenSharingUid !== currentUserId;
  const anySharing = isSelfSharing || peerIsSharing;
  const activeSharerName = peerIsSharing
    ? call.screenSharingName || peerName
    : currentUserName;

  const renegotiateOffer = useCallback(
    async (pc: RTCPeerConnection) => {
      if (pc.signalingState === "closed") return;
      try {
        const offer = await pc.createOffer();
        await pc.setLocalDescription(offer);
        if (offer.sdp) {
          await updateCallOfferSdp(call.id, offer.sdp).catch(() => {});
        }
      } catch {
        // Ignore transient renegotiation errors
      }
    },
    [call.id]
  );

  const showTransientBanner = useCallback(
    (msg: string) => {
      setShareBanner(msg);
      onNotify?.(msg);
      window.setTimeout(() => {
        setShareBanner((curr) => (curr === msg ? null : curr));
      }, 4000);
    },
    [onNotify]
  );

  // Sync peer screen-sharing notifications via Firestore state
  useEffect(() => {
    const prevUid = prevSharingUidRef.current;
    const currUid = call.screenSharingUid || "";
    prevSharingUidRef.current = currUid;

    if (prevUid === currUid) return;

    if (currUid && currUid !== currentUserId) {
      showTransientBanner(t.peerStartedScreenShare(call.screenSharingName || peerName));
    } else if (prevUid && prevUid !== currentUserId && !currUid) {
      showTransientBanner(t.peerStoppedScreenShare(peerName));
    }
  }, [call.screenSharingUid, call.screenSharingName, currentUserId, peerName, showTransientBanner, t]);

  const stopCallAudioInternal = useCallback(
    async (renegotiate: boolean) => {
      callAudioPlayingRef.current = false;
      setCallAudioPlaying(false);
      setCallAudioName(null);

      const el = callAudioElRef.current;
      callAudioElRef.current = null;
      if (el) {
        try {
          el.pause();
          el.src = "";
        } catch {}
      }
      if (callAudioUrlRef.current) {
        try {
          URL.revokeObjectURL(callAudioUrlRef.current);
        } catch {}
        callAudioUrlRef.current = null;
      }

      const dest = callAudioDestRef.current;
      callAudioDestRef.current = null;
      if (dest) {
        dest.stream.getTracks().forEach((tr) => tr.stop());
      }
      const ctx = callAudioCtxRef.current;
      callAudioCtxRef.current = null;
      if (ctx) {
        ctx.close().catch(() => {});
      }

      const pc = pcRef.current;
      const sender = addedCallAudioSenderRef.current;
      addedCallAudioSenderRef.current = null;
      if (pc && sender && pc.signalingState !== "closed") {
        try {
          pc.removeTrack(sender);
          if (renegotiate) {
            await renegotiateOffer(pc);
          }
        } catch {}
      }
    },
    [renegotiateOffer]
  );

  const stopScreenShareInternal = useCallback(
    async (notifyServer: boolean) => {
      const stream = screenStreamRef.current;
      screenStreamRef.current = null;
      if (stream) {
        stream.getTracks().forEach((tr) => {
          tr.onended = null;
          tr.stop();
        });
      }
      if (localScreenRef.current) {
        localScreenRef.current.srcObject = null;
      }

      const pc = pcRef.current;
      let needsRenegotiate = false;
      if (pc && pc.signalingState !== "closed") {
        if (addedScreenAudioSenderRef.current) {
          try {
            pc.removeTrack(addedScreenAudioSenderRef.current);
            needsRenegotiate = true;
          } catch {}
          addedScreenAudioSenderRef.current = null;
        }
        if (addedScreenSenderRef.current) {
          // Voice call: remove dynamically added screen-share video sender and renegotiate
          try {
            pc.removeTrack(addedScreenSenderRef.current);
            needsRenegotiate = true;
          } catch {}
          addedScreenSenderRef.current = null;
        } else if (isVideo) {
          // Video call: restore camera video track seamlessly
          const camTrack = localStreamRef.current?.getVideoTracks()[0] ?? null;
          const videoSender = pc.getSenders().find((s) => s.track?.kind === "video");
          if (videoSender) {
            await videoSender.replaceTrack(camTrack).catch(() => {});
            await applyScreenSenderQuality(videoSender, false);
          }
        }
        if (needsRenegotiate) {
          await renegotiateOffer(pc);
        }
      } else {
        addedScreenAudioSenderRef.current = null;
        addedScreenSenderRef.current = null;
      }

      isSharingRef.current = false;
      setIsSelfSharing(false);
      setLowQuality(false);

      if (notifyServer) {
        await updateCallScreenSharing(call.id, "", "").catch(() => {});
      }
    },
    [call.id, isVideo, renegotiateOffer]
  );

  // Request notification permission when call starts and keep ongoing notification in sync
  useEffect(() => {
    let active = true;
    requestCallNotificationPermission().then((perm) => {
      if (!active) return;
      if (perm === "denied") {
        setNotifHint(true);
      } else if (perm === "granted") {
        setNotifHint(false);
        const bodyText = isSharingRef.current
          ? t.screenSharingActive
          : call.status === "accepted"
          ? t.callConnected
          : t.calling;
        showOngoingCallNotification({
          callerName: peerName,
          bodyText,
          returnLabel: t.returnToCall,
        }).catch(() => {});
      }
    });
    return () => {
      active = false;
      closeOngoingCallNotification().catch(() => {});
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [call.id]);

  useEffect(() => {
    const bodyText = isSelfSharing
      ? t.screenSharingActive
      : call.status === "accepted"
      ? t.callConnected
      : t.calling;
    showOngoingCallNotification({
      callerName: peerName,
      bodyText,
      returnLabel: t.returnToCall,
    }).catch(() => {});
  }, [peerName, call.status, isSelfSharing, t.screenSharingActive, t.callConnected, t.calling, t.returnToCall]);

  // Monitor visibilitychange & pagehide so audio stays active and user is alerted if OS stops capture
  useEffect(() => {
    const onGoingBackground = () => {
      // Keep mic audio track enabled as much as possible when not muted
      localStreamRef.current?.getAudioTracks().forEach((tr) => {
        if (!mutedRef.current) tr.enabled = true;
      });
      wasSharingBeforeBgRef.current = isSharingRef.current;
      hadLiveMicBeforeBgRef.current = Boolean(
        localStreamRef.current?.getAudioTracks().some((tr) => tr.readyState === "live")
      );
      showOngoingCallNotification({
        callerName: peerName,
        bodyText: isSharingRef.current ? t.screenSharingActive : t.callConnected,
        returnLabel: t.returnToCall,
      }).catch(() => {});
    };

    const onReturningForeground = () => {
      // Check if screen capture was killed in background
      if (wasSharingBeforeBgRef.current) {
        const liveScreenVideo = screenStreamRef.current
          ?.getVideoTracks()
          .some((tr) => tr.readyState === "live");
        if (!liveScreenVideo && isSharingRef.current) {
          setBgWarning(t.backgroundScreenStopped);
          stopScreenShareInternal(true).catch(() => {});
        }
        wasSharingBeforeBgRef.current = false;
      }

      // Check if mic audio track was terminated in background
      if (hadLiveMicBeforeBgRef.current) {
        const hasLiveMic = Boolean(
          localStreamRef.current?.getAudioTracks().some((tr) => tr.readyState === "live")
        );
        if (!hasLiveMic) {
          setBgWarning(t.backgroundAudioStopped);
        }
        hadLiveMicBeforeBgRef.current = false;
      }

      // Resume playback elements if browser paused them while hidden
      remoteVideoRef.current?.play().catch(() => {});
      if (callAudioPlayingRef.current) {
        callAudioElRef.current?.play().catch(() => {});
      }
      if (callAudioCtxRef.current?.state === "suspended") {
        callAudioCtxRef.current.resume().catch(() => {});
      }
    };

    const handleVisibilityChange = () => {
      if (document.hidden) {
        onGoingBackground();
      } else {
        onReturningForeground();
      }
    };

    const handlePageHide = () => {
      onGoingBackground();
    };

    document.addEventListener("visibilitychange", handleVisibilityChange);
    window.addEventListener("pagehide", handlePageHide);
    window.addEventListener("pageshow", onReturningForeground);

    return () => {
      document.removeEventListener("visibilitychange", handleVisibilityChange);
      window.removeEventListener("pagehide", handlePageHide);
      window.removeEventListener("pageshow", onReturningForeground);
    };
  }, [
    peerName,
    stopScreenShareInternal,
    t.backgroundAudioStopped,
    t.backgroundScreenStopped,
    t.callConnected,
    t.returnToCall,
    t.screenSharingActive,
  ]);

  // Initialize PeerConnection once per call
  useEffect(() => {
    let active = true;

    async function initWebRtc() {
      let stream: MediaStream | null = null;
      try {
        stream = await navigator.mediaDevices.getUserMedia({
          audio: true,
          video: isVideo ? { facingMode: "user" } : false,
        });
      } catch {
        setMediaError(t.cameraPermissionDenied);
      }
      if (!active) {
        stream?.getTracks().forEach((tr) => tr.stop());
        return;
      }
      localStreamRef.current = stream;
      if (stream) {
        stream.getAudioTracks().forEach((tr) => {
          tr.enabled = !mutedRef.current;
          tr.onended = () => {
            if (active) {
              setBgWarning(t.backgroundAudioStopped);
            }
          };
        });
      }
      if (localVideoRef.current && stream) {
        localVideoRef.current.srcObject = stream;
      }

      const pc = createPeerConnection(
        stream,
        (remoteStream) => {
          remoteStreamRef.current = remoteStream;
          if (remoteVideoRef.current) {
            remoteVideoRef.current.srcObject = remoteStream;
            remoteVideoRef.current.play().catch(() => {});
          }
          // Route remote audio tracks through a dedicated <audio> element so voice
          // stays audible on Android Chrome / WebView even when <video> is hidden.
          const audioTracks = remoteStream.getAudioTracks();
          if (audioTracks.length > 0 && remoteAudioRef.current) {
            const audioOnly = new MediaStream(audioTracks);
            remoteAudioStreamRef.current = audioOnly;
            remoteAudioRef.current.srcObject = audioOnly;
            remoteAudioRef.current.play().catch(() => {});
          }
        },
        (candidate) => {
          appendIceCandidate(call.id, isCaller ? "caller" : "callee", candidate).catch(() => {});
        }
      );
      pcRef.current = pc;

      if (isCaller) {
        const offer = await pc.createOffer();
        await pc.setLocalDescription(offer);
        if (offer.sdp) {
          await updateCallStatus(call.id, "ringing").catch(() => {});
          await updateCallOfferSdp(call.id, offer.sdp).catch(() => {});
        }
      } else if (call.offerSdp) {
        try {
          lastAppliedOfferRef.current = call.offerSdp;
          await pc.setRemoteDescription({ type: "offer", sdp: call.offerSdp });
          const answer = await pc.createAnswer();
          await pc.setLocalDescription(answer);
          await updateCallStatus(call.id, "accepted", answer.sdp).catch(() => {});
        } catch {
          // Will retry when fresh offer arrives
        }
      }
    }

    initWebRtc();

    return () => {
      active = false;
      if (isSharingRef.current) {
        screenStreamRef.current?.getTracks().forEach((tr) => tr.stop());
        screenStreamRef.current = null;
        isSharingRef.current = false;
        updateCallScreenSharing(call.id, "", "").catch(() => {});
      }
      pcRef.current?.close();
      pcRef.current = null;
      localStreamRef.current?.getTracks().forEach((tr) => {
        tr.onended = null;
        tr.stop();
      });
      localStreamRef.current = null;
      stopCallAudioInternal(false).catch(() => {});
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [call.id, isCaller, isVideo]);

  // Attach streams to media elements when layout switches between voice/video/screen share
  useEffect(() => {
    if (remoteVideoRef.current && remoteStreamRef.current) {
      remoteVideoRef.current.srcObject = remoteStreamRef.current;
      remoteVideoRef.current.play().catch(() => {});
    }
    if (remoteAudioRef.current && remoteAudioStreamRef.current) {
      remoteAudioRef.current.srcObject = remoteAudioStreamRef.current;
      remoteAudioRef.current.play().catch(() => {});
    }
    if (localVideoRef.current && localStreamRef.current) {
      localVideoRef.current.srcObject = localStreamRef.current;
    }
    if (localScreenRef.current && screenStreamRef.current) {
      localScreenRef.current.srcObject = screenStreamRef.current;
    }
  }, [isSelfSharing, peerIsSharing, camOn]);

  // Handle initial signaling + SDP renegotiation + queued ICE candidates
  useEffect(() => {
    const pc = pcRef.current;
    if (!pc || pc.signalingState === "closed") return;

    const isRealSdp = (sdp?: string) =>
      Boolean(sdp && sdp.length > 80 && sdp.includes("m=audio") && !sdp.includes("127.0.0.1"));

    const flushPendingCandidates = () => {
      if (!pc.remoteDescription || pc.signalingState === "closed") return;
      while (pendingCandidatesRef.current.length > 0) {
        const next = pendingCandidatesRef.current.shift();
        if (next) {
          pc.addIceCandidate(next).catch(() => {});
        }
      }
    };

    const handleRenegotiation = async () => {
      if (
        isRealSdp(call.answerSdp) &&
        call.answerSdp !== lastAppliedAnswerRef.current &&
        pc.signalingState === "have-local-offer"
      ) {
        lastAppliedAnswerRef.current = call.answerSdp!;
        try {
          await pc.setRemoteDescription({ type: "answer", sdp: call.answerSdp });
          flushPendingCandidates();
        } catch {
          // Ignore stale answer
        }
      } else if (
        isRealSdp(call.offerSdp) &&
        call.offerSdp !== lastAppliedOfferRef.current &&
        (!isCaller || pc.signalingState === "stable")
      ) {
        // Skip applying our own offer if we just set it locally
        if (pc.localDescription?.sdp === call.offerSdp) {
          lastAppliedOfferRef.current = call.offerSdp!;
          return;
        }
        lastAppliedOfferRef.current = call.offerSdp!;
        try {
          await pc.setRemoteDescription({ type: "offer", sdp: call.offerSdp });
          flushPendingCandidates();
          const answer = await pc.createAnswer();
          await pc.setLocalDescription(answer);
          await updateCallStatus(call.id, "accepted", answer.sdp).catch(() => {});
        } catch {
          // Ignore race conditions
        }
      }
    };

    handleRenegotiation();

    const remoteList = isCaller ? call.calleeCandidates : call.callerCandidates;
    remoteList.forEach((raw) => {
      if (addedCandidatesRef.current.has(raw)) return;
      addedCandidatesRef.current.add(raw);
      try {
        const parsed = JSON.parse(raw) as RTCIceCandidateInit;
        if (pc.remoteDescription) {
          pc.addIceCandidate(parsed).catch(() => {});
        } else {
          pendingCandidatesRef.current.push(parsed);
        }
      } catch {}
    });
  }, [
    call.id,
    call.offerSdp,
    call.answerSdp,
    call.callerCandidates,
    call.calleeCandidates,
    isCaller,
  ]);

  // Call duration timer
  useEffect(() => {
    if (call.status !== "accepted") return;
    const id = window.setInterval(() => setSeconds((s) => s + 1), 1000);
    return () => window.clearInterval(id);
  }, [call.status]);

  // Adaptive quality monitor while sharing screen
  useEffect(() => {
    if (!isSelfSharing) return;
    const id = window.setInterval(async () => {
      const pc = pcRef.current;
      if (!pc || pc.signalingState === "closed") return;
      const result = await inspectConnectionQuality(pc, qualitySampleRef.current);
      qualitySampleRef.current = result.next;
      setLowQuality(result.lowQuality);
      const videoSender =
        addedScreenSenderRef.current ??
        pc.getSenders().find((s) => s.track?.kind === "video") ??
        null;
      await applyScreenSenderQuality(videoSender, result.lowQuality);
    }, 4000);
    return () => window.clearInterval(id);
  }, [isSelfSharing]);

  async function startScreenShare() {
    setMediaError(null);
    setBgWarning(null);
    if (!screenShareSupported) {
      setMediaError(t.screenShareUnsupported);
      return;
    }

    let screenStream: MediaStream | null = null;
    const attempts = shareScreenAudio
      ? [
          buildScreenShareConstraints(true),
          buildScreenShareFallbackConstraints(true),
          buildScreenShareFallbackConstraints(false),
        ]
      : [
          buildScreenShareConstraints(false),
          buildScreenShareFallbackConstraints(false),
        ];

    for (let i = 0; i < attempts.length; i++) {
      try {
        screenStream = await navigator.mediaDevices.getDisplayMedia(attempts[i]);
        break;
      } catch (err: unknown) {
        const name = err instanceof Error ? err.name : "";
        if (name === "NotAllowedError" || name === "PermissionDeniedError" || name === "AbortError") {
          setMediaError(t.screenShareDenied);
          return;
        }
        // Try next relaxed constraint (e.g. without system audio)
        if (i === attempts.length - 1) {
          setMediaError(t.screenShareUnsupported);
          return;
        }
      }
    }

    if (!screenStream) {
      setMediaError(t.screenShareUnsupported);
      return;
    }

    const screenTrack = screenStream.getVideoTracks()[0];
    if (!screenTrack) {
      screenStream.getTracks().forEach((tr) => tr.stop());
      setMediaError(t.screenShareUnsupported);
      return;
    }

    screenStreamRef.current = screenStream;
    screenTrack.onended = () => {
      if (document.hidden) {
        setBgWarning(t.backgroundScreenStopped);
      }
      stopScreenShareInternal(true).catch(() => {});
    };

    const screenAudioTrack = screenStream.getAudioTracks()[0] ?? null;
    if (screenAudioTrack) {
      screenAudioTrack.onended = () => {
        if (addedScreenAudioSenderRef.current && pcRef.current && pcRef.current.signalingState !== "closed") {
          try {
            pcRef.current.removeTrack(addedScreenAudioSenderRef.current);
          } catch {}
          addedScreenAudioSenderRef.current = null;
        }
      };
    }

    const pc = pcRef.current;
    let needsRenegotiate = false;
    if (pc && pc.signalingState !== "closed") {
      const existingVideoSender = pc.getSenders().find((s) => s.track?.kind === "video");
      if (existingVideoSender && isVideo) {
        // Video call: seamlessly swap camera track with screen track (camera stays alive for PiP)
        await existingVideoSender.replaceTrack(screenTrack).catch(() => {});
        await applyScreenSenderQuality(existingVideoSender, false);
        addedScreenSenderRef.current = null;
      } else {
        // Voice call (or no video sender yet): add screen video track & renegotiate SDP
        const sender = pc.addTrack(screenTrack, screenStream);
        addedScreenSenderRef.current = sender;
        await applyScreenSenderQuality(sender, false);
        needsRenegotiate = true;
      }

      if (screenAudioTrack) {
        const audioSender = pc.addTrack(screenAudioTrack, screenStream);
        addedScreenAudioSenderRef.current = audioSender;
        needsRenegotiate = true;
      }

      if (needsRenegotiate) {
        await renegotiateOffer(pc);
      }
    }

    isSharingRef.current = true;
    setIsSelfSharing(true);
    setLowQuality(false);
    if (localScreenRef.current) {
      localScreenRef.current.srcObject = screenStream;
    }

    await updateCallScreenSharing(call.id, currentUserId, currentUserName).catch(() => {});
  }

  async function toggleScreenShare() {
    if (isSelfSharing) {
      await stopScreenShareInternal(true);
    } else {
      await startScreenShare();
    }
  }

  async function handleCallAudioSelected(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;

    const AudioCtxCtor =
      window.AudioContext ||
      (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
    if (!AudioCtxCtor) {
      setMediaError(t.callAudioUnsupported);
      return;
    }

    await stopCallAudioInternal(false);

    try {
      const objectUrl = URL.createObjectURL(file);
      const audioEl = new Audio(objectUrl);
      audioEl.loop = false;
      audioEl.preload = "auto";
      audioEl.onended = () => {
        callAudioPlayingRef.current = false;
        setCallAudioPlaying(false);
      };

      const ctx = new AudioCtxCtor();
      if (ctx.state === "suspended") {
        await ctx.resume().catch(() => {});
      }
      const source = ctx.createMediaElementSource(audioEl);
      const dest = ctx.createMediaStreamDestination();
      source.connect(dest);
      source.connect(ctx.destination);

      const audioTrack = dest.stream.getAudioTracks()[0];
      if (!audioTrack) {
        ctx.close().catch(() => {});
        URL.revokeObjectURL(objectUrl);
        setMediaError(t.callAudioUnsupported);
        return;
      }

      callAudioUrlRef.current = objectUrl;
      callAudioElRef.current = audioEl;
      callAudioCtxRef.current = ctx;
      callAudioDestRef.current = dest;

      const pc = pcRef.current;
      if (pc && pc.signalingState !== "closed") {
        const sender = pc.addTrack(audioTrack, dest.stream);
        addedCallAudioSenderRef.current = sender;
        await renegotiateOffer(pc);
      }

      await audioEl.play();
      callAudioPlayingRef.current = true;
      setCallAudioName(file.name);
      setCallAudioPlaying(true);
      setMediaError(null);
    } catch {
      await stopCallAudioInternal(false);
      setMediaError(t.callAudioUnsupported);
    }
  }

  function toggleCallAudioPlayback() {
    const el = callAudioElRef.current;
    if (!el) return;
    if (el.paused) {
      callAudioCtxRef.current?.resume().catch(() => {});
      el.play()
        .then(() => {
          callAudioPlayingRef.current = true;
          setCallAudioPlaying(true);
        })
        .catch(() => {});
    } else {
      el.pause();
      callAudioPlayingRef.current = false;
      setCallAudioPlaying(false);
    }
  }

  function toggleMute() {
    const next = !muted;
    mutedRef.current = next;
    setMuted(next);
    localStreamRef.current?.getAudioTracks().forEach((tr) => (tr.enabled = !next));
  }

  function toggleCam() {
    const next = !camOn;
    setCamOn(next);
    localStreamRef.current?.getVideoTracks().forEach((tr) => (tr.enabled = next));
  }

  async function switchCamera() {
    if (!isVideo) return;
    const nextFacing = facing === "user" ? "environment" : "user";
    setFacing(nextFacing);
    try {
      const newStream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: nextFacing },
        audio: false,
      });
      const newTrack = newStream.getVideoTracks()[0];
      if (!newTrack) return;

      const oldTracks = localStreamRef.current?.getVideoTracks() ?? [];
      oldTracks.forEach((tr) => {
        localStreamRef.current?.removeTrack(tr);
        tr.stop();
      });
      localStreamRef.current?.addTrack(newTrack);
      newTrack.enabled = camOn;

      if (localVideoRef.current && localStreamRef.current) {
        localVideoRef.current.srcObject = localStreamRef.current;
      }

      // Only swap outbound sender track if we are NOT actively sharing the screen
      if (!isSharingRef.current && pcRef.current) {
        const videoSender = pcRef.current.getSenders().find((s) => s.track?.kind === "video");
        await videoSender?.replaceTrack(newTrack).catch(() => {});
      }
    } catch {
      setMediaError(t.cameraPermissionDenied);
    }
  }

  async function handleEnd() {
    await stopCallAudioInternal(false);
    if (isSharingRef.current) {
      await stopScreenShareInternal(true);
    }
    await closeOngoingCallNotification();
    onEnd();
  }

  const mm = String(Math.floor(seconds / 60)).padStart(2, "0");
  const ss = String(seconds % 60).padStart(2, "0");

  return (
    <div className="fixed inset-0 z-50 flex flex-col items-center justify-between bg-gradient-to-b from-[#0A2E27] to-[#061613] text-white p-6 overflow-hidden">
      {/* Dedicated remote audio element for reliable playback on Android Chrome / WebView */}
      <audio ref={remoteAudioRef} autoPlay playsInline className="hidden" />

      {/* Remote video / remote shared screen surface (muted because remoteAudioRef plays audio) */}
      <video
        ref={remoteVideoRef}
        autoPlay
        muted
        playsInline
        className={`absolute inset-0 h-full w-full transition-opacity ${
          peerIsSharing
            ? "object-contain bg-black opacity-100 z-0"
            : isVideo && !isSelfSharing
            ? "object-cover opacity-90 z-0"
            : "opacity-0 pointer-events-none"
        }`}
      />

      {/* Local screen share preview when self is sharing */}
      {isSelfSharing && (
        <video
          ref={localScreenRef}
          autoPlay
          muted
          playsInline
          className="absolute inset-0 h-full w-full object-contain bg-black z-0"
        />
      )}

      {/* Hidden audio file picker for sharing call audio */}
      <input
        ref={audioFileInputRef}
        type="file"
        accept="audio/*"
        className="hidden"
        onChange={handleCallAudioSelected}
      />

      {/* Top status & sharing badges */}
      <div className="relative z-20 flex w-full max-w-4xl flex-col items-center gap-2">
        {anySharing && (
          <div className="flex flex-wrap items-center justify-center gap-2">
            <div className="inline-flex items-center gap-2 rounded-full bg-[#096E5E]/95 ps-4 pe-2 py-1.5 text-xs font-semibold shadow-lg backdrop-blur border border-[#43CFAF]/50">
              <span className="h-2 w-2 rounded-full bg-red-400 animate-pulse" />
              <ScreenShare className="h-4 w-4 text-[#7AD8C5]" />
              <span>
                {isSelfSharing
                  ? t.screenSharingActive
                  : t.peerStartedScreenShare(activeSharerName)}
              </span>
              {isSelfSharing && (
                <button
                  onClick={() => stopScreenShareInternal(true)}
                  className="ms-1 inline-flex items-center gap-1 rounded-full bg-red-600 hover:bg-red-700 px-2.5 py-1 text-[11px] font-semibold text-white transition"
                  aria-label={t.stopSharing}
                >
                  <MonitorOff className="h-3 w-3" />
                  <span>{t.stopSharing}</span>
                </button>
              )}
            </div>
            {isSelfSharing && (
              <div
                className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-[11px] font-medium backdrop-blur border ${
                  lowQuality
                    ? "bg-amber-600/90 border-amber-300/60"
                    : "bg-black/60 border-[#43CFAF]/40"
                }`}
              >
                {lowQuality ? (
                  <SignalLow className="h-3.5 w-3.5" />
                ) : (
                  <SignalHigh className="h-3.5 w-3.5 text-[#43CFAF]" />
                )}
                <span>{lowQuality ? t.screenShareLowQuality : t.screenShareHdLabel}</span>
              </div>
            )}
          </div>
        )}

        {shareBanner && (
          <div className="rounded-full bg-[#0A322A]/95 border border-[#43CFAF]/50 px-4 py-2 text-xs font-medium shadow-xl">
            {shareBanner}
          </div>
        )}

        {bgWarning && (
          <div className="inline-flex items-center gap-2 rounded-2xl bg-amber-600/95 border border-amber-300/50 px-3.5 py-2 text-xs font-medium max-w-md shadow-xl">
            <AlertTriangle className="h-4 w-4 shrink-0" />
            <span className="flex-1">{bgWarning}</span>
            <button
              onClick={() => setBgWarning(null)}
              className="rounded-full p-0.5 hover:bg-white/20 transition"
              aria-label={t.close}
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        )}

        {notifHint && isNotificationSupported() && (
          <div className="inline-flex items-center gap-2 rounded-full bg-black/60 border border-white/15 px-3.5 py-1.5 text-[11px] text-emerald-100 max-w-md">
            <Bell className="h-3.5 w-3.5 shrink-0 text-[#43CFAF]" />
            <span>{t.notifPermissionHint}</span>
            <button
              onClick={() => setNotifHint(false)}
              className="rounded-full p-0.5 hover:bg-white/20 transition"
              aria-label={t.close}
            >
              <X className="h-3 w-3" />
            </button>
          </div>
        )}

        {mediaError && (
          <div className="mt-1 inline-flex items-center gap-2 rounded-2xl bg-red-600/90 px-4 py-2 text-xs max-w-md text-center shadow-lg">
            <span className="flex-1">{mediaError}</span>
            <button
              onClick={() => setMediaError(null)}
              className="rounded-full p-0.5 hover:bg-white/20 transition"
              aria-label={t.close}
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        )}
      </div>

      {/* Peer info header: compact pill when screen sharing, centered hero otherwise */}
      {anySharing ? (
        <div className="absolute top-5 start-5 z-20 flex items-center gap-2.5 rounded-full bg-black/60 backdrop-blur px-3.5 py-2 border border-white/15">
          <Avatar name={peerName} photoUrl={peerPhoto} size={32} online />
          <div className="min-w-0">
            <div className="flex items-center gap-1.5 text-sm font-semibold truncate">
              <span className="truncate max-w-[140px]">{peerName}</span>
              {peerIsSharing && (
                <ScreenShare className="h-3.5 w-3.5 shrink-0 text-[#43CFAF]" />
              )}
            </div>
            <div className="text-[11px] text-emerald-200">
              {call.status === "accepted" ? `${mm}:${ss}` : t.calling}
            </div>
          </div>
        </div>
      ) : (
        <div className="relative z-10 flex flex-col items-center text-center">
          <Avatar name={peerName} photoUrl={peerPhoto} size={96} online />
          <div className="mt-4 flex items-center gap-2">
            <h2 className="text-2xl font-bold">{peerName}</h2>
            {peerIsSharing && <ScreenShare className="h-5 w-5 text-[#43CFAF]" />}
          </div>
          <p className="mt-1 text-emerald-200 text-sm">
            {call.status === "ringing"
              ? t.calling
              : call.status === "accepted"
              ? `${t.callConnected} • ${mm}:${ss}`
              : call.status === "declined"
              ? t.callDeclined
              : t.callEnded}
          </p>
        </div>
      )}

      {/* Local camera PiP corner preview (shown in video calls whenever camera is on) */}
      {isVideo && camOn && (
        <video
          ref={localVideoRef}
          autoPlay
          muted
          playsInline
          className="absolute top-5 end-5 z-20 h-36 w-24 sm:h-40 sm:w-28 rounded-2xl border-2 border-[#43CFAF]/70 object-cover shadow-2xl bg-black"
        />
      )}

      {/* Bottom Controls */}
      <div className="relative z-20 flex flex-col items-center gap-2.5 mb-2 max-w-full">
        {/* Active shared audio file pill */}
        {callAudioName && (
          <div className="inline-flex items-center gap-2 rounded-full bg-[#0A322A]/95 border border-[#43CFAF]/50 px-3 py-1.5 text-xs shadow-xl max-w-[92vw]">
            <Music className="h-4 w-4 text-[#43CFAF] shrink-0" />
            <div className="min-w-0 max-w-[160px]">
              <div className="truncate font-semibold">{callAudioName}</div>
              <div className="text-[10px] text-emerald-200">
                {callAudioPlaying ? t.callAudioPlaying : t.callAudioStopped}
              </div>
            </div>
            <button
              onClick={toggleCallAudioPlayback}
              className="flex h-8 w-8 items-center justify-center rounded-full bg-white/15 hover:bg-white/25 transition shrink-0"
              aria-label={callAudioPlaying ? t.callAudioStopped : t.callAudioPlaying}
            >
              {callAudioPlaying ? <Pause className="h-3.5 w-3.5" /> : <Play className="h-3.5 w-3.5" />}
            </button>
            <button
              onClick={() => stopCallAudioInternal(true)}
              className="flex h-8 w-8 items-center justify-center rounded-full bg-red-600/80 hover:bg-red-600 transition shrink-0"
              aria-label={t.close}
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        )}

        {/* Secondary pills: system screen audio toggle + unsupported device hint */}
        <div className="flex flex-wrap items-center justify-center gap-2">
          {screenShareSupported && !isSelfSharing && (
            <button
              onClick={() => setShareScreenAudio((v) => !v)}
              className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-[11px] font-medium border transition ${
                shareScreenAudio
                  ? "bg-[#096E5E]/80 border-[#43CFAF]/60 text-white"
                  : "bg-black/45 border-white/15 text-white/75"
              }`}
              title={t.shareSystemAudio}
            >
              {shareScreenAudio ? (
                <Volume2 className="h-3.5 w-3.5 text-[#7AD8C5]" />
              ) : (
                <VolumeX className="h-3.5 w-3.5" />
              )}
              <span>{t.shareSystemAudio}</span>
            </button>
          )}
          {!screenShareSupported && (
            <div className="inline-flex items-center gap-1.5 rounded-full bg-black/55 border border-amber-300/35 px-3 py-1 text-[11px] text-amber-200 max-w-xs text-center">
              <AlertTriangle className="h-3.5 w-3.5 shrink-0" />
              <span className="truncate">{t.screenShareUnsupported}</span>
            </div>
          )}
          {isSelfSharing && (
            <button
              onClick={() => stopScreenShareInternal(true)}
              className="inline-flex items-center gap-2 rounded-full bg-red-600 hover:bg-red-700 px-5 py-2 text-xs font-semibold shadow-xl transition"
            >
              <MonitorOff className="h-4 w-4" />
              <span>{t.stopSharing}</span>
            </button>
          )}
        </div>

        <div className="flex items-center gap-2.5 sm:gap-3 rounded-full bg-black/60 backdrop-blur-md px-4 sm:px-5 py-3 border border-white/10 shadow-2xl">
          <button
            onClick={toggleMute}
            className={`flex h-12 w-12 items-center justify-center rounded-full transition ${
              muted ? "bg-[#43CFAF]/40" : "bg-white/15 hover:bg-white/25"
            }`}
            aria-label={muted ? t.unmute : t.mute}
            title={muted ? t.unmute : t.mute}
          >
            {muted ? <MicOff className="h-5 w-5" /> : <Mic className="h-5 w-5" />}
          </button>

          {isVideo && (
            <>
              <button
                onClick={toggleCam}
                className={`flex h-12 w-12 items-center justify-center rounded-full transition ${
                  !camOn ? "bg-[#43CFAF]/40" : "bg-white/15 hover:bg-white/25"
                }`}
                aria-label={camOn ? t.cameraOff : t.cameraOn}
                title={camOn ? t.cameraOff : t.cameraOn}
              >
                {camOn ? <Video className="h-5 w-5" /> : <VideoOff className="h-5 w-5" />}
              </button>
              <button
                onClick={switchCamera}
                className="flex h-12 w-12 items-center justify-center rounded-full bg-white/15 hover:bg-white/25 transition"
                aria-label={t.switchCamera}
                title={t.switchCamera}
              >
                <RefreshCw className="h-5 w-5" />
              </button>
            </>
          )}

          {/* Add Call Audio File button */}
          <button
            onClick={() => audioFileInputRef.current?.click()}
            className={`flex h-12 w-12 items-center justify-center rounded-full transition ${
              callAudioName
                ? "bg-[#18B86A] text-white shadow-lg ring-2 ring-[#43CFAF]"
                : "bg-white/15 hover:bg-white/25"
            }`}
            aria-label={t.addCallAudio}
            title={t.addCallAudio}
          >
            <Music className="h-5 w-5" />
          </button>

          {/* Share Screen Button (available in BOTH video and voice calls) */}
          <button
            onClick={toggleScreenShare}
            className={`flex h-12 w-12 items-center justify-center rounded-full transition ${
              isSelfSharing
                ? "bg-[#18B86A] text-white shadow-lg ring-2 ring-[#43CFAF]"
                : !screenShareSupported
                ? "bg-white/10 text-white/50"
                : "bg-white/15 hover:bg-white/25"
            }`}
            aria-label={isSelfSharing ? t.stopSharing : t.shareScreen}
            title={!screenShareSupported ? t.screenShareUnsupported : isSelfSharing ? t.stopSharing : t.shareScreen}
          >
            {isSelfSharing ? (
              <MonitorOff className="h-5 w-5" />
            ) : (
              <MonitorUp className="h-5 w-5" />
            )}
          </button>

          <button
            onClick={handleEnd}
            className="flex h-14 w-14 items-center justify-center rounded-full bg-red-600 hover:bg-red-700 transition shadow-lg"
            aria-label={t.endCall}
            title={t.endCall}
          >
            <PhoneOff className="h-6 w-6" />
          </button>
        </div>
      </div>
    </div>
  );
};
