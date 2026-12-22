function buildIceServers(): RTCIceServer[] {
  const servers: RTCIceServer[] = [
    { urls: "stun:stun.l.google.com:19302" },
    { urls: "stun:stun1.l.google.com:19302" },
  ];

  const turnUrlRaw = (import.meta.env.VITE_TURN_URL as string | undefined)?.trim();
  const turnUsername = (import.meta.env.VITE_TURN_USERNAME as string | undefined)?.trim();
  const turnCredential = (import.meta.env.VITE_TURN_CREDENTIAL as string | undefined)?.trim();

  if (turnUrlRaw) {
    const urls = turnUrlRaw
      .split(",")
      .map((u) => u.trim())
      .filter(Boolean);
    if (urls.length > 0) {
      const turnEntry: RTCIceServer = { urls };
      if (turnUsername) turnEntry.username = turnUsername;
      if (turnCredential) turnEntry.credential = turnCredential;
      servers.push(turnEntry);
    }
  }

  return servers;
}

export const RTC_CONFIG: RTCConfiguration = {
  iceServers: buildIceServers(),
  iceCandidatePoolSize: 4,
};

export function hasTurnServerConfigured(): boolean {
  return Boolean(RTC_CONFIG.iceServers?.some((s) => {
    const list = Array.isArray(s.urls) ? s.urls : [s.urls];
    return list.some((u) => u.startsWith("turn:") || u.startsWith("turns:"));
  }));
}

export function buildScreenShareConstraints(includeAudio: boolean): DisplayMediaStreamOptions {
  return {
    video: {
      width: { ideal: 1280, min: 1280 },
      height: { ideal: 720, min: 720 },
      frameRate: { ideal: 30, max: 30 },
    },
    audio: includeAudio,
  };
}

export function buildScreenShareFallbackConstraints(includeAudio: boolean): DisplayMediaStreamOptions {
  return {
    video: {
      width: { ideal: 1280 },
      height: { ideal: 720 },
      frameRate: { ideal: 30, max: 30 },
    },
    audio: includeAudio,
  };
}

export const SCREEN_SHARE_CONSTRAINTS: DisplayMediaStreamOptions = buildScreenShareConstraints(false);
export const SCREEN_SHARE_FALLBACK_CONSTRAINTS: DisplayMediaStreamOptions = buildScreenShareFallbackConstraints(false);

export function isDisplayMediaSupported(): boolean {
  return (
    typeof navigator !== "undefined" &&
    Boolean(navigator.mediaDevices) &&
    typeof navigator.mediaDevices.getDisplayMedia === "function"
  );
}

export function createPeerConnection(
  localStream: MediaStream | null,
  onRemoteStream: (stream: MediaStream) => void,
  onIceCandidate: (candidate: RTCIceCandidateInit) => void
): RTCPeerConnection {
  const pc = new RTCPeerConnection(RTC_CONFIG);

  if (localStream) {
    localStream.getTracks().forEach((track) => {
      if (track.kind === "audio") {
        track.enabled = true;
      }
      pc.addTrack(track, localStream);
    });
  }

  const aggregatedRemoteStream = new MediaStream();
  pc.ontrack = (event) => {
    const incomingTracks = event.streams[0]?.getTracks() ?? (event.track ? [event.track] : []);
    incomingTracks.forEach((track) => {
      if (!aggregatedRemoteStream.getTracks().some((t) => t.id === track.id)) {
        aggregatedRemoteStream.addTrack(track);
      }
      track.onunmute = () => {
        onRemoteStream(aggregatedRemoteStream);
      };
      track.onended = () => {
        if (aggregatedRemoteStream.getTracks().some((t) => t.id === track.id)) {
          aggregatedRemoteStream.removeTrack(track);
          onRemoteStream(aggregatedRemoteStream);
        }
      };
    });
    onRemoteStream(aggregatedRemoteStream);
  };

  pc.onicecandidate = (event) => {
    if (event.candidate) {
      onIceCandidate(event.candidate.toJSON());
    }
  };

  return pc;
}

export async function applyScreenSenderQuality(
  sender: RTCRtpSender | null,
  lowQuality: boolean
): Promise<void> {
  if (!sender || sender.track?.kind !== "video") return;
  try {
    const params = sender.getParameters();
    if (!params.encodings || params.encodings.length === 0) {
      params.encodings = [{}];
    }
    params.encodings[0].maxBitrate = lowQuality ? 650_000 : 2_500_000;
    params.encodings[0].maxFramerate = lowQuality ? 15 : 30;
    params.encodings[0].scaleResolutionDownBy = lowQuality ? 1.5 : 1.0;
    if ("degradationPreference" in params) {
      (params as RTCRtpSendParameters & { degradationPreference?: string }).degradationPreference =
        "maintain-resolution";
    }
    await sender.setParameters(params);
  } catch {
    // Some browsers restrict changing sender parameters dynamically
  }
}

export interface QualitySample {
  packetsSent: number;
  packetsLost: number;
}

export async function inspectConnectionQuality(
  pc: RTCPeerConnection,
  prev: QualitySample
): Promise<{ lowQuality: boolean; next: QualitySample }> {
  try {
    const stats = await pc.getStats();
    let packetsSent = prev.packetsSent;
    let packetsLost = prev.packetsLost;
    let rttMs = 0;
    let availableOutBitrate = Infinity;

    stats.forEach((report) => {
      if (report.type === "outbound-rtp" && report.kind === "video") {
        if (typeof report.packetsSent === "number") packetsSent = report.packetsSent;
      }
      if (report.type === "remote-inbound-rtp" && report.kind === "video") {
        if (typeof report.packetsLost === "number") packetsLost = report.packetsLost;
        if (typeof report.roundTripTime === "number") rttMs = report.roundTripTime * 1000;
      }
      if (report.type === "candidate-pair" && report.state === "succeeded") {
        if (typeof report.availableOutgoingBitrate === "number") {
          availableOutBitrate = report.availableOutgoingBitrate;
        }
        if (typeof report.currentRoundTripTime === "number" && rttMs === 0) {
          rttMs = report.currentRoundTripTime * 1000;
        }
      }
    });

    const deltaSent = Math.max(0, packetsSent - prev.packetsSent);
    const deltaLost = Math.max(0, packetsLost - prev.packetsLost);
    const lossRate = deltaSent + deltaLost > 0 ? deltaLost / (deltaSent + deltaLost) : 0;

    const lowQuality =
      lossRate > 0.08 || rttMs > 450 || availableOutBitrate < 700_000;

    return {
      lowQuality,
      next: { packetsSent, packetsLost },
    };
  } catch {
    return { lowQuality: false, next: prev };
  }
}
