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
  createPeerConnection,
  inspectConnectionQuality,
  SCREEN_SHARE_CONSTRAINTS,
  SCREEN_SHARE_FALLBACK_CONSTRAINTS,
  type QualitySample,
} from "../services/webrtc";
import { startIncomingRingtone, stopIncomingRingtone } from "../services/soundEffects";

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
    return () => {
      stopIncomingRingtone();
    };
  }, [call.id]);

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
  const pcRef = useRef<RTCPeerConnection | null>(null);
  const localStreamRef = useRef<MediaStream | null>(null);
  const screenStreamRef = useRef<MediaStream | null>(null);
  const remoteStreamRef = useRef<MediaStream | null>(null);
  const addedScreenSenderRef = useRef<RTCRtpSender | null>(null);
  const addedCandidatesRef = useRef<Set<string>>(new Set());
  const lastAppliedOfferRef = useRef<string>("");
  const lastAppliedAnswerRef = useRef<string>("");
  const prevSharingUidRef = useRef<string>("");
  const qualitySampleRef = useRef<QualitySample>({ packetsSent: 0, packetsLost: 0 });
  const isSharingRef = useRef<boolean>(false);

  const [muted, setMuted] = useState(false);
  const [camOn, setCamOn] = useState(isVideo);
  const [facing, setFacing] = useState<"user" | "environment">("user");
  const [seconds, setSeconds] = useState(0);
  const [mediaError, setMediaError] = useState<string | null>(null);
  const [isSelfSharing, setIsSelfSharing] = useState(false);
  const [lowQuality, setLowQuality] = useState(false);
  const [shareBanner, setShareBanner] = useState<string | null>(null);

  const peerIsSharing =
    Boolean(call.screenSharingUid) && call.screenSharingUid !== currentUserId;
  const anySharing = isSelfSharing || peerIsSharing;
  const activeSharerName = peerIsSharing
    ? call.screenSharingName || peerName
    : currentUserName;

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
      if (pc && pc.signalingState !== "closed") {
        if (addedScreenSenderRef.current) {
          // Voice call: remove dynamically added screen-share video sender and renegotiate
          try {
            pc.removeTrack(addedScreenSenderRef.current);
            const offer = await pc.createOffer();
            await pc.setLocalDescription(offer);
            if (offer.sdp) {
              await updateCallOfferSdp(call.id, offer.sdp).catch(() => {});
            }
          } catch {
            // Ignore renegotiation errors during teardown
          }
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
      }

      isSharingRef.current = false;
      setIsSelfSharing(false);
      setLowQuality(false);

      if (notifyServer) {
        await updateCallScreenSharing(call.id, "", "").catch(() => {});
      }
    },
    [call.id, isVideo]
  );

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
      if (localVideoRef.current && stream) {
        localVideoRef.current.srcObject = stream;
      }

      const pc = createPeerConnection(
        stream,
        (remoteStream) => {
          remoteStreamRef.current = remoteStream;
          if (remoteVideoRef.current) {
            remoteVideoRef.current.srcObject = remoteStream;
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
      localStreamRef.current?.getTracks().forEach((tr) => tr.stop());
      localStreamRef.current = null;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [call.id, isCaller, isVideo]);

  // Attach streams to video elements when layout switches between voice/video/screen share
  useEffect(() => {
    if (remoteVideoRef.current && remoteStreamRef.current) {
      remoteVideoRef.current.srcObject = remoteStreamRef.current;
    }
    if (localVideoRef.current && localStreamRef.current) {
      localVideoRef.current.srcObject = localStreamRef.current;
    }
    if (localScreenRef.current && screenStreamRef.current) {
      localScreenRef.current.srcObject = screenStreamRef.current;
    }
  }, [isSelfSharing, peerIsSharing, camOn]);

  // Handle initial signaling + SDP renegotiation (e.g. voice call screen share start/stop)
  useEffect(() => {
    const pc = pcRef.current;
    if (!pc || pc.signalingState === "closed") return;

    const handleRenegotiation = async () => {
      if (
        call.answerSdp &&
        call.answerSdp !== lastAppliedAnswerRef.current &&
        pc.signalingState === "have-local-offer"
      ) {
        lastAppliedAnswerRef.current = call.answerSdp;
        try {
          await pc.setRemoteDescription({ type: "answer", sdp: call.answerSdp });
        } catch {
          // Ignore stale answer
        }
      } else if (
        call.offerSdp &&
        call.offerSdp !== lastAppliedOfferRef.current &&
        (!isCaller || pc.signalingState === "stable")
      ) {
        // Skip applying our own offer if we just set it locally
        if (pc.localDescription?.sdp === call.offerSdp) {
          lastAppliedOfferRef.current = call.offerSdp;
          return;
        }
        lastAppliedOfferRef.current = call.offerSdp;
        try {
          await pc.setRemoteDescription({ type: "offer", sdp: call.offerSdp });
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
        pc.addIceCandidate(JSON.parse(raw)).catch(() => {});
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
    if (
      typeof navigator === "undefined" ||
      !navigator.mediaDevices ||
      typeof navigator.mediaDevices.getDisplayMedia !== "function"
    ) {
      setMediaError(t.screenShareUnsupported);
      return;
    }

    let screenStream: MediaStream;
    try {
      screenStream = await navigator.mediaDevices.getDisplayMedia(SCREEN_SHARE_CONSTRAINTS);
    } catch (err: unknown) {
      const name = err instanceof Error ? err.name : "";
      if (name === "OverconstrainedError") {
        try {
          screenStream = await navigator.mediaDevices.getDisplayMedia(
            SCREEN_SHARE_FALLBACK_CONSTRAINTS
          );
        } catch {
          setMediaError(t.screenShareDenied);
          return;
        }
      } else if (name === "NotAllowedError" || name === "PermissionDeniedError" || name === "AbortError") {
        setMediaError(t.screenShareDenied);
        return;
      } else {
        setMediaError(t.screenShareUnsupported);
        return;
      }
    }

    const screenTrack = screenStream.getVideoTracks()[0];
    if (!screenTrack) {
      screenStream.getTracks().forEach((tr) => tr.stop());
      setMediaError(t.screenShareUnsupported);
      return;
    }

    screenStreamRef.current = screenStream;
    screenTrack.onended = () => {
      stopScreenShareInternal(true).catch(() => {});
    };

    const pc = pcRef.current;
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
        try {
          const offer = await pc.createOffer();
          await pc.setLocalDescription(offer);
          if (offer.sdp) {
            await updateCallOfferSdp(call.id, offer.sdp).catch(() => {});
          }
        } catch {
          // Wait for peer to stabilize
        }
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

  function toggleMute() {
    const next = !muted;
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
    if (isSharingRef.current) {
      await stopScreenShareInternal(true);
    }
    onEnd();
  }

  const mm = String(Math.floor(seconds / 60)).padStart(2, "0");
  const ss = String(seconds % 60).padStart(2, "0");

  return (
    <div className="fixed inset-0 z-50 flex flex-col items-center justify-between bg-gradient-to-b from-[#0A2E27] to-[#061613] text-white p-6 overflow-hidden">
      {/* Remote video / remote shared screen surface (always mounted so audio/video tracks attach cleanly) */}
      <video
        ref={remoteVideoRef}
        autoPlay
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

      {/* Top status & sharing badges */}
      <div className="relative z-20 flex w-full max-w-4xl flex-col items-center gap-2">
        {anySharing && (
          <div className="flex flex-wrap items-center justify-center gap-2">
            <div className="inline-flex items-center gap-2 rounded-full bg-[#096E5E]/95 px-4 py-1.5 text-xs font-semibold shadow-lg backdrop-blur border border-[#43CFAF]/50">
              <span className="h-2 w-2 rounded-full bg-red-400 animate-pulse" />
              <ScreenShare className="h-4 w-4 text-[#7AD8C5]" />
              <span>
                {isSelfSharing
                  ? t.screenSharingActive
                  : t.peerStartedScreenShare(activeSharerName)}
              </span>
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

        {mediaError && (
          <div className="mt-1 rounded-2xl bg-red-600/90 px-4 py-2 text-xs max-w-md text-center shadow-lg">
            {mediaError}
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
      <div className="relative z-20 flex flex-col items-center gap-3 mb-2">
        {isSelfSharing && (
          <button
            onClick={() => stopScreenShareInternal(true)}
            className="inline-flex items-center gap-2 rounded-full bg-red-600 hover:bg-red-700 px-5 py-2.5 text-sm font-semibold shadow-xl transition"
          >
            <MonitorOff className="h-4 w-4" />
            <span>{t.stopSharing}</span>
          </button>
        )}

        <div className="flex items-center gap-3 rounded-full bg-black/60 backdrop-blur-md px-5 py-3 border border-white/10 shadow-2xl">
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

          {/* Share Screen Button (available in BOTH video and voice calls) */}
          <button
            onClick={toggleScreenShare}
            className={`flex h-12 w-12 items-center justify-center rounded-full transition ${
              isSelfSharing
                ? "bg-[#18B86A] text-white shadow-lg ring-2 ring-[#43CFAF]"
                : "bg-white/15 hover:bg-white/25"
            }`}
            aria-label={isSelfSharing ? t.stopSharing : t.shareScreen}
            title={isSelfSharing ? t.stopSharing : t.shareScreen}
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
