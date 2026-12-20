export const RTC_CONFIG: RTCConfiguration = {
  iceServers: [
    { urls: "stun:stun.l.google.com:19302" },
    { urls: "stun:stun1.l.google.com:19302" },
  ],
};

export const SCREEN_SHARE_CONSTRAINTS: DisplayMediaStreamOptions = {
  video: {
    width: { ideal: 1280, min: 1280 },
    height: { ideal: 720, min: 720 },
    frameRate: { ideal: 30, max: 30 },
  },
  audio: false,
};

export const SCREEN_SHARE_FALLBACK_CONSTRAINTS: DisplayMediaStreamOptions = {
  video: {
    width: { ideal: 1280 },
    height: { ideal: 720 },
    frameRate: { ideal: 30, max: 30 },
  },
  audio: false,
};

export function createPeerConnection(
  localStream: MediaStream | null,
  onRemoteStream: (stream: MediaStream) => void,
  onIceCandidate: (candidate: RTCIceCandidateInit) => void
): RTCPeerConnection {
  const pc = new RTCPeerConnection(RTC_CONFIG);

  if (localStream) {
    localStream.getTracks().forEach((track) => pc.addTrack(track, localStream));
  }

  pc.ontrack = (event) => {
    const [remoteStream] = event.streams;
    if (remoteStream) {
      onRemoteStream(remoteStream);
    } else if (event.track) {
      onRemoteStream(new MediaStream([event.track]));
    }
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
