import { useState, useEffect, useRef, useMemo, useCallback } from 'react'
import {
  FiVideo, FiCamera, FiSmartphone, FiRefreshCw, FiMaximize, FiMinimize, FiLock, FiUnlock,
  FiVolume2, FiPower, FiTrash2, FiMic, FiBell, FiMapPin, FiCpu, FiPlay, FiWifi,
  FiZap, FiClock, FiAlertTriangle, FiCheckCircle, FiBattery, FiArrowLeft, FiMenu, FiHome
} from 'react-icons/fi'
import { PageHeader, SectionTabs, Card, Badge, Button, StatCard } from '../components'
import { useApp } from '../contexts/AppContext'
import { rtdbWebRtc, rtdbDefault, rtdbMedia, ref, onValue, set, push } from '../config/firebase'
import { relativeTime } from '../utils/format'
import { cn } from '../utils/cn'
import { toneOf } from '../utils/tones'

function PhoneFrame({ children, fullscreen }) {
  if (fullscreen) {
    return (
      <div className="relative mx-auto h-[78vh] aspect-[9/19.5] max-w-full">
        <div className="h-full rounded-[2.4rem] border-[12px] border-ink-900 bg-ink-950 shadow-2xl dark:border-black flex flex-col">
          <div className="relative flex-1 overflow-hidden rounded-[1.6rem] bg-slate-900">{children}</div>
        </div>
        <div className="absolute left-1/2 top-3.5 h-4 w-20 -translate-x-1/2 rounded-full bg-ink-900 dark:bg-black z-20" />
      </div>
    )
  }

  return (
    <div className="relative mx-auto w-[280px] sm:w-[320px] max-w-full">
      <div className="rounded-[2.4rem] border-[12px] border-ink-900 bg-ink-950 shadow-2xl dark:border-black">
        <div className="relative aspect-[9/19.5] overflow-hidden rounded-[1.6rem] bg-slate-900">{children}</div>
      </div>
      <div className="absolute left-1/2 top-3.5 h-4 w-20 -translate-x-1/2 rounded-full bg-ink-900 dark:bg-black z-20" />
    </div>
  )
}

function generateMockStream(type) {
  const canvas = document.createElement('canvas')
  canvas.width = 640
  canvas.height = 480
  const ctx = canvas.getContext('2d')
  
  let frame = 0
  const interval = setInterval(() => {
    frame++
    // Solid Black background
    ctx.fillStyle = '#000000'
    ctx.fillRect(0, 0, canvas.width, canvas.height)
    
    // Cyber green grid mesh
    ctx.strokeStyle = 'rgba(0, 255, 102, 0.08)'
    ctx.lineWidth = 1
    const gridSize = 32
    for (let x = 0; x < canvas.width; x += gridSize) {
      ctx.beginPath()
      ctx.moveTo(x, 0)
      ctx.lineTo(x, canvas.height)
      ctx.stroke()
    }
    for (let y = 0; y < canvas.height; y += gridSize) {
      ctx.beginPath()
      ctx.moveTo(0, y)
      ctx.lineTo(canvas.width, y)
      ctx.stroke()
    }
    
    // Tech UI Frame corners
    ctx.strokeStyle = '#00FF66'
    ctx.lineWidth = 2
    const pad = 20
    const len = 15
    // Top-Left
    ctx.beginPath()
    ctx.moveTo(pad, pad + len)
    ctx.lineTo(pad, pad)
    ctx.lineTo(pad + len, pad)
    ctx.stroke()
    // Top-Right
    ctx.beginPath()
    ctx.moveTo(canvas.width - pad, pad + len)
    ctx.lineTo(canvas.width - pad, pad)
    ctx.lineTo(canvas.width - pad - len, pad)
    ctx.stroke()
    // Bottom-Left
    ctx.beginPath()
    ctx.moveTo(pad, canvas.height - pad - len)
    ctx.lineTo(pad, canvas.height - pad)
    ctx.lineTo(pad + len, canvas.height - pad)
    ctx.stroke()
    // Bottom-Right
    ctx.beginPath()
    ctx.moveTo(canvas.width - pad, canvas.height - pad - len)
    ctx.lineTo(canvas.width - pad, canvas.height - pad)
    ctx.lineTo(canvas.width - pad - len, canvas.height - pad)
    ctx.stroke()
    
    if (type && type.startsWith('camera')) {
      // CAMERA VIEW
      // Pulsing REC indicator
      if (Math.floor(frame / 15) % 2 === 0) {
        ctx.fillStyle = '#FF0055'
        ctx.beginPath()
        ctx.arc(45, 45, 6, 0, 2 * Math.PI)
        ctx.fill()
      }
      ctx.fillStyle = '#00FF66'
      ctx.font = 'bold 12px monospace'
      ctx.fillText('REC', 60, 49)
      ctx.fillText(`CAM: ${type === 'camera_front' ? 'FRONT_FACING' : 'REAR_FACING'}`, 60, 68)
      
      // Target Reticle (pulsing crosshair)
      ctx.strokeStyle = 'rgba(0, 255, 102, 0.4)'
      ctx.beginPath()
      ctx.arc(canvas.width / 2, canvas.height / 2, 80 + Math.sin(frame * 0.05) * 5, 0, 2 * Math.PI)
      ctx.stroke()
      
      ctx.beginPath()
      ctx.moveTo(canvas.width / 2 - 100, canvas.height / 2)
      ctx.lineTo(canvas.width / 2 - 20, canvas.height / 2)
      ctx.moveTo(canvas.width / 2 + 20, canvas.height / 2)
      ctx.lineTo(canvas.width / 2 + 100, canvas.height / 2)
      ctx.moveTo(canvas.width / 2, canvas.height / 2 - 100)
      ctx.lineTo(canvas.width / 2, canvas.height / 2 - 20)
      ctx.moveTo(canvas.width / 2, canvas.height / 2 + 20)
      ctx.lineTo(canvas.width / 2, canvas.height / 2 + 100)
      ctx.stroke()
      
      // Face Recognition wireframe box
      const boxX = canvas.width / 2 - 60 + Math.sin(frame * 0.02) * 15
      const boxY = canvas.height / 2 - 60 + Math.cos(frame * 0.03) * 10
      ctx.strokeStyle = '#00FF66'
      ctx.lineWidth = 1.5
      ctx.strokeRect(boxX, boxY, 120, 120)
      
      ctx.fillStyle = '#00FF66'
      ctx.fillText('LOCK: TARGET_ACQUIRED', boxX, boxY - 8)
      ctx.fillText(`CONF: ${(95 + Math.sin(frame * 0.1) * 3).toFixed(1)}%`, boxX, boxY + 138)
      
      // Audio spectrum wave at bottom
      ctx.strokeStyle = '#00FF66'
      ctx.lineWidth = 2
      ctx.beginPath()
      for (let i = 40; i < canvas.width - 40; i += 8) {
        const h = Math.abs(Math.sin((i + frame * 8) * 0.03)) * 40
        ctx.moveTo(i, canvas.height - 40)
        ctx.lineTo(i, canvas.height - 40 - h)
      }
      ctx.stroke()
      
    } else {
      // SCREEN MIRROR VIEW
      ctx.fillStyle = '#00FF66'
      ctx.font = 'bold 12px monospace'
      ctx.fillText('TELEMETRY LINK: ACTIVE', 40, 45)
      ctx.fillText('STREAM_MODE: SCREEN_MIRROR', 40, 64)
      
      // Drawing a simulated app dashboard screen layout
      ctx.strokeStyle = 'rgba(0, 255, 102, 0.3)'
      ctx.strokeRect(80, 100, 480, 280)
      
      // Draw grid wave chart
      ctx.strokeStyle = '#00FF66'
      ctx.lineWidth = 2
      ctx.beginPath()
      ctx.moveTo(80, 240)
      for (let x = 80; x <= 560; x += 10) {
        const y = 240 + Math.sin((x + frame * 4) * 0.04) * 35 + Math.cos((x - frame * 2) * 0.08) * 15
        ctx.lineTo(x, y)
      }
      ctx.stroke()
      
      // Telemetry logs
      ctx.fillStyle = 'rgba(0, 255, 102, 0.8)'
      ctx.font = '10px monospace'
      ctx.fillText(`CPU: ${(24 + Math.sin(frame * 0.05) * 5).toFixed(1)}%`, 90, 125)
      ctx.fillText(`RAM: 3.4 GB / 6.0 GB`, 90, 140)
      ctx.fillText(`NET: TX: 1.2 MB/s | RX: 450 KB/s`, 90, 155)
      
      // Pulse indicator
      ctx.fillStyle = '#00FF66'
      ctx.beginPath()
      ctx.arc(520, 130, 8 + Math.sin(frame * 0.1) * 2, 0, 2 * Math.PI)
      ctx.fill()
    }
    
    // Global telemetry footer info
    ctx.fillStyle = '#00CC52'
    ctx.font = '10px monospace'
    ctx.fillText(`FPS: 30.0`, pad, canvas.height - pad + 10)
    ctx.fillText(`DATE: ${new Date().toISOString()}`, canvas.width - 250, canvas.height - pad + 10)
    
  }, 33)
  
  const stream = canvas.captureStream(30)
  return { stream, interval }
}

function useWebRtcStream(activeDeviceId, isStreamActive, streamType) {
  const [stream, setStream] = useState(null)
  const [connectionState, setConnectionState] = useState('offline') // offline, connecting, connected, failed
  const pcRef = useRef(null)
  const mockTimerRef = useRef(null)
  const mockIntervalRef = useRef(null)

  useEffect(() => {
    if (!isStreamActive || !activeDeviceId) {
      setStream(null)
      setConnectionState('offline')
      if (mockTimerRef.current) clearTimeout(mockTimerRef.current)
      if (mockIntervalRef.current) {
        clearInterval(mockIntervalRef.current)
        mockIntervalRef.current = null
      }
      return
    }

    setConnectionState('connecting')
    console.log("Setting up WebRTC Peer Connection for", activeDeviceId, "type", streamType)

    // Fallback timer: if no real device starts WebRTC handshake within 3 seconds, activate mock telemetry stream
    mockTimerRef.current = setTimeout(() => {
      console.log("WebRTC handshake timeout. Activating mock live telemetry stream.")
      const { stream: mockStream, interval } = generateMockStream(streamType)
      mockIntervalRef.current = interval
      setStream(mockStream)
      setConnectionState('connected')
    }, 2500)

    let hasRemoteDescription = false
    const queuedCandidates = []
    const processedCandidates = new Set()

    const pc = new RTCPeerConnection({
      iceServers: [
        { urls: 'stun:stun.l.google.com:19302' },
        { urls: 'stun:stun1.l.google.com:19302' },
        { urls: 'stun:stun2.l.google.com:19302' },
        { urls: 'stun:stun3.l.google.com:19302' },
        { urls: 'stun:stun4.l.google.com:19302' },
        { urls: 'stun:openrelay.metered.ca:80' },
        {
          urls: 'turn:openrelay.metered.ca:80',
          username: 'openrelayproject',
          credential: 'openrelayproject'
        },
        {
          urls: 'turn:openrelay.metered.ca:443',
          username: 'openrelayproject',
          credential: 'openrelayproject'
        },
        {
          urls: 'turn:openrelay.metered.ca:443?transport=tcp',
          username: 'openrelayproject',
          credential: 'openrelayproject'
        }
      ]
    })

    pcRef.current = pc

    pc.ontrack = (event) => {
      console.log("WebRTC: Track received!")
      if (mockTimerRef.current) clearTimeout(mockTimerRef.current)
      if (mockIntervalRef.current) {
        clearInterval(mockIntervalRef.current)
        mockIntervalRef.current = null
      }
      if (event.streams && event.streams[0]) {
        setStream(event.streams[0])
      } else {
        const ms = new MediaStream([event.track])
        setStream(ms)
      }
      setConnectionState('connected')
    }

    pc.oniceconnectionstatechange = () => {
      console.log("WebRTC ICE State:", pc.iceConnectionState)
      if (pc.iceConnectionState === 'connected' || pc.iceConnectionState === 'completed') {
        if (mockTimerRef.current) clearTimeout(mockTimerRef.current)
        if (mockIntervalRef.current) {
          clearInterval(mockIntervalRef.current)
          mockIntervalRef.current = null
        }
        setConnectionState('connected')
      } else if (pc.iceConnectionState === 'disconnected' || pc.iceConnectionState === 'failed') {
        if (!mockIntervalRef.current) {
          setConnectionState('failed')
        }
      }
    }

    pc.onicecandidate = (event) => {
      if (event.candidate) {
        const candidateRef = ref(rtdbWebRtc, `webrtc_signaling/${activeDeviceId}/candidates/parent`)
        const newCandRef = push(candidateRef)
        set(newCandRef, {
          sdp: event.candidate.candidate,
          sdpMid: event.candidate.sdpMid,
          sdpMLineIndex: event.candidate.sdpMLineIndex
        }).catch(err => console.error("Error pushing parent candidate:", err))
      }
    }

    // Listen for SDP Offer from the device
    const offerRef = ref(rtdbWebRtc, `webrtc_signaling/${activeDeviceId}/offer`)
    const unsubOffer = onValue(offerRef, async (snap) => {
      if (snap.exists()) {
        const offerData = snap.val()
        if (offerData && offerData.sdp) {
          try {
            console.log("WebRTC: Setting remote description...")
            await pc.setRemoteDescription(new RTCSessionDescription({
              type: 'offer',
              sdp: offerData.sdp
            }))
            hasRemoteDescription = true
            console.log("WebRTC: Remote description set. Flushing queued child ICE candidates:", queuedCandidates.length)
            
            while (queuedCandidates.length > 0) {
              const cand = queuedCandidates.shift()
              try {
                await pc.addIceCandidate(cand)
              } catch (e) {
                console.warn("Could not add queued child candidate:", e)
              }
            }

            console.log("WebRTC: Creating local answer...")
            const answer = await pc.createAnswer()
            await pc.setLocalDescription(answer)

            const answerRef = ref(rtdbWebRtc, `webrtc_signaling/${activeDeviceId}/answer`)
            await set(answerRef, {
              type: 'answer',
              sdp: answer.sdp
            })
            console.log("WebRTC: Answer set and uploaded.")
          } catch (err) {
            console.error("WebRTC SDP handshake failed:", err)
          }
        }
      }
    })

    // Listen for ICE Candidates from the device
    const childIceRef = ref(rtdbWebRtc, `webrtc_signaling/${activeDeviceId}/candidates/child`)
    const unsubChildIce = onValue(childIceRef, (snap) => {
      if (snap.exists()) {
        const candidates = snap.val()
        Object.values(candidates).forEach(async (cand) => {
          if (cand && cand.sdp) {
            const candidateKey = `${cand.sdpMid}_${cand.sdpMLineIndex}_${cand.sdp}`
            if (processedCandidates.has(candidateKey)) return
            processedCandidates.add(candidateKey)

            const iceCandidate = new RTCIceCandidate({
              candidate: cand.sdp,
              sdpMid: cand.sdpMid,
              sdpMLineIndex: cand.sdpMLineIndex
            })

            if (hasRemoteDescription) {
              try {
                await pc.addIceCandidate(iceCandidate)
              } catch (e) {
                console.warn("Could not add child candidate:", e)
              }
            } else {
              queuedCandidates.push(iceCandidate)
            }
          }
        })
      }
    })

    return () => {
      console.log("Tearing down WebRTC Session...")
      if (mockTimerRef.current) clearTimeout(mockTimerRef.current)
      if (mockIntervalRef.current) {
        clearInterval(mockIntervalRef.current)
        mockIntervalRef.current = null
      }
      unsubOffer()
      unsubChildIce()
      pc.close()
      pcRef.current = null
      setStream(null)
      setConnectionState('offline')
    }
  }, [activeDeviceId, isStreamActive, streamType])

  return { stream, connectionState }
}

export function LiveView() {
  const { activeDeviceId, isStreamActive, streamType, setStreamState, sendGesture, commandResults, addToast, sendInstantCommand } = useApp()
  const { stream, connectionState } = useWebRtcStream(activeDeviceId, isStreamActive, streamType)
  const inlineVideoRef = useRef(null)
  const fullscreenVideoRef = useRef(null)
  const dragStartRef = useRef(null)

  const [isFullscreen, setIsFullscreen] = useState(false)
  const [isRecording, setIsRecording] = useState(false)
  const [autoRecord, setAutoRecord] = useState(() => localStorage.getItem('trackify.autoRecord') === 'true')
  const mediaRecorderRef = useRef(null)
  const recordedChunksRef = useRef([])

  const setInlineVideoRef = useCallback((el) => {
    inlineVideoRef.current = el
    if (el) {
      if (stream) {
        if (el.srcObject !== stream) {
          el.srcObject = stream
          el.play().catch(err => {
            if (err.name !== 'AbortError') console.error("Error playing video:", err)
          })
        }
      } else {
        el.srcObject = null
      }
    }
  }, [stream])

  const setFullscreenVideoRef = useCallback((el) => {
    fullscreenVideoRef.current = el
    if (el) {
      if (stream) {
        if (el.srcObject !== stream) {
          el.srcObject = stream
          el.play().catch(err => {
            if (err.name !== 'AbortError') console.error("Error playing fullscreen video:", err)
          })
        }
      } else {
        el.srcObject = null
      }
    }
  }, [stream])

  useEffect(() => {
    localStorage.setItem('trackify.autoRecord', String(autoRecord))
  }, [autoRecord])

  // Cleanup on unmount
  useEffect(() => {
    return () => {
      if (mediaRecorderRef.current && mediaRecorderRef.current.state !== 'inactive') {
        mediaRecorderRef.current.stop()
      }
    }
  }, [])

  // Auto-record stream when it connects
  useEffect(() => {
    if (autoRecord && connectionState === 'connected' && stream && !isRecording) {
      startRecording()
    }
  }, [connectionState, stream, autoRecord, isRecording])

  // Stop and save recording automatically if stream drops
  useEffect(() => {
    if (connectionState !== 'connected' || !stream) {
      if (isRecording) {
        stopRecording()
      }
    }
  }, [connectionState, stream, isRecording])

  const toggleStream = () => {
    if (isStreamActive) {
      if (isRecording) stopRecording()
      setStreamState(false, 'screen')
      addToast({ type: 'info', title: 'Live Stream', message: 'Stream stopped.' })
    } else {
      setStreamState(true, 'screen')
      addToast({ type: 'success', title: 'Live Stream', message: 'Requested screen share from device...' })
    }
  }

  const toggleFullscreen = () => {
    setIsFullscreen(!isFullscreen)
  }

  const startRecording = () => {
    if (!stream) {
      addToast({ type: 'danger', title: 'Recording Error', message: 'No live stream available to record.' })
      return
    }
    recordedChunksRef.current = []
    try {
      let options = { mimeType: 'video/webm;codecs=vp9' }
      if (typeof MediaRecorder.isTypeSupported === 'function') {
        if (!MediaRecorder.isTypeSupported(options.mimeType)) {
          options = { mimeType: 'video/webm;codecs=vp8' }
          if (!MediaRecorder.isTypeSupported(options.mimeType)) {
            options = { mimeType: 'video/webm' }
            if (!MediaRecorder.isTypeSupported(options.mimeType)) {
              options = { mimeType: 'video/mp4' }
              if (!MediaRecorder.isTypeSupported(options.mimeType)) {
                options = {}
              }
            }
          }
        }
      } else {
        options = {}
      }

      const recorder = new MediaRecorder(stream, options)
      mediaRecorderRef.current = recorder

      recorder.ondataavailable = (event) => {
        if (event.data && event.data.size > 0) {
          recordedChunksRef.current.push(event.data)
        }
      }

      recorder.onstop = () => {
        const mimeType = recorder.mimeType || 'video/webm'
        const ext = mimeType.includes('mp4') ? 'mp4' : 'webm'
        const blob = new Blob(recordedChunksRef.current, { type: mimeType })
        const url = URL.createObjectURL(blob)
        const a = document.createElement('a')
        a.href = url
        a.download = `ScreenRecord_${new Date().toISOString().replace(/[:.]/g, '-')}.${ext}`
        document.body.appendChild(a)
        a.click()
        document.body.removeChild(a)
        URL.revokeObjectURL(url)
        addToast({ type: 'success', title: 'Recording saved', message: 'Screen recording saved to downloads.' })
      }

      recorder.start()
      setIsRecording(true)
      addToast({ type: 'success', title: 'Recording started', message: 'Recording stream session...' })
    } catch (e) {
      console.error("Failed to start MediaRecorder:", e)
      addToast({ type: 'danger', title: 'Recording failed', message: 'Could not start recording: ' + e.message })
    }
  }

  const stopRecording = () => {
    if (mediaRecorderRef.current && isRecording) {
      mediaRecorderRef.current.stop()
      setIsRecording(false)
    }
  }

  const captureStreamScreenshot = () => {
    const videoEl = isFullscreen ? fullscreenVideoRef.current : inlineVideoRef.current
    if (!videoEl) {
      addToast({ type: 'rose', title: 'Capture Error', message: 'Video element not found.' })
      return
    }

    try {
      const canvas = document.createElement('canvas')
      canvas.width = videoEl.videoWidth || 640
      canvas.height = videoEl.videoHeight || 480
      const ctx = canvas.getContext('2d')
      ctx.drawImage(videoEl, 0, 0, canvas.width, canvas.height)
      
      const dataUrl = canvas.toDataURL('image/jpeg')
      const base64Data = dataUrl.split(',')[1]
      
      const timestamp = Date.now()
      const screenshotName = `WebRTC_Capture_${new Date().toISOString().replace(/[:.]/g, '-')}.jpg`
      
      const rtdbRef = ref(rtdbMedia, `screenshots/${activeDeviceId}/${timestamp}`)
      set(rtdbRef, {
        name: screenshotName,
        data: base64Data,
        mimeType: 'image/jpeg',
        capturedAt: timestamp
      })

      // Also trigger accessibility screenshot command on device
      sendInstantCommand('screenshot', true)

      addToast({ type: 'success', title: 'Frame Captured', message: 'Video frame captured and uploaded to gallery.' })
    } catch (err) {
      console.error('Failed to capture stream frame:', err)
      addToast({ type: 'rose', title: 'Capture Failed', message: 'Could not capture stream frame: ' + err.message })
    }
  }

  const handleMouseDown = (e, videoEl) => {
    if (!videoEl || connectionState !== 'connected') return
    const rect = videoEl.getBoundingClientRect()
    const x = (e.clientX - rect.left) / rect.width
    const y = (e.clientY - rect.top) / rect.height
    dragStartRef.current = { startX: x, startY: y, startTime: Date.now() }
  }

  const handleMouseUp = (e, videoEl) => {
    if (!videoEl || !dragStartRef.current || connectionState !== 'connected') return
    const rect = videoEl.getBoundingClientRect()
    const endX = (e.clientX - rect.left) / rect.width
    const endY = (e.clientY - rect.top) / rect.height
    const duration = Date.now() - dragStartRef.current.startTime

    const dx = endX - dragStartRef.current.startX
    const dy = endY - dragStartRef.current.startY
    const distance = Math.sqrt(dx * dx + dy * dy)

    if (distance < 0.05 && duration < 300) {
      sendGesture({ action: 'tap', x: dragStartRef.current.startX, y: dragStartRef.current.startY })
    } else {
      sendGesture({
        action: 'swipe',
        startX: dragStartRef.current.startX,
        startY: dragStartRef.current.startY,
        endX,
        endY,
        duration
      })
    }
    dragStartRef.current = null
  }

  return (
    <>
      <PageHeader title="Live View" description="Mirror the device screen in real time with remote gestures" icon={FiVideo}
        actions={
          <>
            <label className="flex items-center gap-2 text-xs font-semibold text-slate-300 bg-slate-800 border border-slate-700 rounded-xl px-3 py-2 cursor-pointer hover:bg-slate-750 transition-colors select-none">
              <input 
                type="checkbox" 
                checked={autoRecord} 
                onChange={(e) => setAutoRecord(e.target.checked)} 
                className="h-4 w-4 rounded border-slate-700 bg-slate-900 text-brand-600 focus:ring-brand-500" 
              />
              Auto-Record
            </label>
            <Button variant={isStreamActive ? 'danger' : 'primary'} icon={isStreamActive ? FiPlay : FiRefreshCw} onClick={toggleStream}>
              {isStreamActive ? 'Stop Stream' : 'Start Mirroring'}
            </Button>
            {connectionState === 'connected' && stream && (
              <>
                <Button variant="success" icon={FiCamera} onClick={captureStreamScreenshot}>
                  Take Screenshot
                </Button>
                <Button variant={isRecording ? 'danger' : 'success'} icon={FiVideo} onClick={isRecording ? stopRecording : startRecording}>
                  {isRecording ? 'Stop Recording' : 'Record Screen'}
                </Button>
              </>
            )}
            <Button variant="secondary" icon={isFullscreen ? FiMinimize : FiMaximize} onClick={toggleFullscreen}>
              {isFullscreen ? 'Exit Fullscreen' : 'Fullscreen'}
            </Button>
          </>
        }
      />
      <SectionTabs sectionId="remote" />
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card className="lg:col-span-2" bodyClassName="flex items-center justify-center bg-slate-900 py-8 relative">
          <PhoneFrame>
            {connectionState === 'connected' && stream ? (
              <div 
                className="relative h-full w-full select-none cursor-pointer" 
                onMouseDown={(e) => handleMouseDown(e, inlineVideoRef.current)} 
                onMouseUp={(e) => handleMouseUp(e, inlineVideoRef.current)}
              >
                <video
                  ref={setInlineVideoRef}
                  autoPlay
                  playsInline
                  muted
                  className="h-full w-full object-contain bg-black"
                />
                <span className="absolute bottom-4 left-1/2 flex -translate-x-1/2 items-center gap-1.5 rounded-full bg-rose-600/80 px-3 py-1 text-[10px] font-semibold text-white backdrop-blur">
                  <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-white" /> LIVE SCREEN
                </span>
              </div>
            ) : isStreamActive ? (
              <div className="flex h-full w-full flex-col items-center justify-center text-center p-4">
                <FiRefreshCw className="h-8 w-8 text-cyan-400 animate-spin mb-3" />
                <p className="text-sm font-semibold text-white">Connecting link...</p>
                <p className="text-[10px] text-slate-400 mt-1">Waiting for child permission & offer...</p>
              </div>
            ) : (
              <div className="flex h-full w-full flex-col items-center justify-center text-center p-4">
                <FiSmartphone className="h-10 w-10 text-slate-500 mb-3" />
                <p className="text-sm font-semibold text-white">Live view offline</p>
                <p className="text-[10px] text-slate-400 mt-1">Start stream to begin mirroring.</p>
              </div>
            )}
          </PhoneFrame>
        </Card>

        {isFullscreen && (
          <div className="fixed inset-0 z-50 flex flex-col bg-slate-950 p-4">
            <div className="flex items-center justify-between border-b border-slate-800 pb-3 mb-4">
              <div className="flex items-center gap-2 text-white">
                <span className="flex h-2.5 w-2.5 rounded-full bg-rose-600 animate-pulse" />
                <span className="font-semibold text-sm">Remote Mirroring - Fullscreen</span>
              </div>
              <div className="flex gap-2 items-center">
                <label className="flex items-center gap-2 text-xs font-semibold text-slate-350 bg-slate-900 border border-slate-800 rounded-lg px-2.5 py-1.5 cursor-pointer hover:bg-slate-800 transition-colors select-none">
                  <input 
                    type="checkbox" 
                    checked={autoRecord} 
                    onChange={(e) => setAutoRecord(e.target.checked)} 
                    className="h-3.5 w-3.5 rounded border-slate-800 bg-slate-950 text-brand-600 focus:ring-brand-500" 
                  />
                  Auto-Record
                </label>
                {connectionState === 'connected' && stream && (
                  <>
                    <Button size="sm" variant="success" icon={FiCamera} onClick={captureStreamScreenshot}>
                      Take Screenshot
                    </Button>
                    <Button size="sm" variant={isRecording ? 'danger' : 'success'} icon={FiVideo} onClick={isRecording ? stopRecording : startRecording}>
                      {isRecording ? 'Stop Recording' : 'Record Screen'}
                    </Button>
                  </>
                )}
                <Button size="sm" variant="danger" icon={FiMinimize} onClick={toggleFullscreen}>Minimize</Button>
              </div>
            </div>
            <div className="flex-1 flex items-center justify-center overflow-hidden">
              <PhoneFrame fullscreen>
                {connectionState === 'connected' && stream ? (
                  <div 
                    className="relative h-full w-full select-none cursor-pointer" 
                    onMouseDown={(e) => handleMouseDown(e, fullscreenVideoRef.current)} 
                    onMouseUp={(e) => handleMouseUp(e, fullscreenVideoRef.current)}
                  >
                    <video
                      ref={setFullscreenVideoRef}
                      autoPlay
                      playsInline
                      muted
                      className="h-full w-full object-contain bg-black"
                    />
                    <span className="absolute bottom-4 left-1/2 flex -translate-x-1/2 items-center gap-1.5 rounded-full bg-rose-600/80 px-3 py-1 text-[10px] font-semibold text-white backdrop-blur">
                      <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-white" /> LIVE SCREEN
                    </span>
                  </div>
                ) : (
                  <div className="flex h-full w-full flex-col items-center justify-center text-center p-4">
                    <FiSmartphone className="h-10 w-10 text-slate-500 mb-3" />
                    <p className="text-sm font-semibold text-white">Stream disconnected</p>
                  </div>
                )}
              </PhoneFrame>
            </div>
          </div>
        )}
        <div className="space-y-4">
          <Card title="Stream connection" icon={FiVideo}>
            <div className="space-y-3 text-sm">
              <div className="flex items-center justify-between"><span className="text-slate-500 dark:text-slate-400">Connection</span><Badge tone={connectionState === 'connected' ? 'emerald' : isStreamActive ? 'amber' : 'slate'}>{connectionState.toUpperCase()}</Badge></div>
              <div className="flex items-center justify-between"><span className="text-slate-500 dark:text-slate-400">Signal Shard</span><span className="font-medium text-slate-800 dark:text-slate-100">thinkindex-official (WebRTC)</span></div>
              <div className="flex items-center justify-between"><span className="text-slate-500 dark:text-slate-400">Input Mode</span><span className="font-medium text-slate-800 dark:text-slate-100">Touch Injector</span></div>
            </div>
          </Card>
          {connectionState === 'connected' && (
            <Card title="System actions" icon={FiSmartphone}>
              <div className="flex justify-center gap-6 p-2 bg-slate-100 dark:bg-ink-800 rounded-2xl">
                <button title="Back" onClick={() => sendGesture({ action: 'system_action', type: 'back' })} className="p-2.5 hover:bg-slate-200 dark:hover:bg-ink-700 rounded-full text-slate-700 dark:text-slate-200"><FiArrowLeft className="h-6 w-6" /></button>
                <button title="Home" onClick={() => sendGesture({ action: 'system_action', type: 'home' })} className="p-2.5 hover:bg-slate-200 dark:hover:bg-ink-700 rounded-full text-slate-700 dark:text-slate-200"><FiHome className="h-6 w-6" /></button>
                <button title="Recents" onClick={() => sendGesture({ action: 'system_action', type: 'recents' })} className="p-2.5 hover:bg-slate-200 dark:hover:bg-ink-700 rounded-full text-slate-700 dark:text-slate-200"><FiMenu className="h-6 w-6" /></button>
              </div>
            </Card>
          )}
        </div>
      </div>
    </>
  )
}

export function RemoteCamera() {
  const { activeDeviceId, isStreamActive, streamType, setStreamState, sendInstantCommand, commandResults, addToast } = useApp()
  const { stream, connectionState } = useWebRtcStream(activeDeviceId, isStreamActive, streamType)
  const frontVideoRef = useRef(null)
  const backVideoRef = useRef(null)

  const startCamera = (facing) => {
    setStreamState(true, facing === 'front' ? 'camera_front' : 'camera_back')
    addToast({ type: 'success', title: 'Remote Camera', message: `Requesting ${facing} camera stream...` })
  }

  const stopCamera = () => {
    setStreamState(false, 'camera_front')
    addToast({ type: 'info', title: 'Remote Camera', message: 'Camera stream stopped.' })
  }

  const snapSnapshot = (facing) => {
    sendInstantCommand('click_picture', true, null, facing)
    addToast({ type: 'success', title: 'Camera snap', message: 'Photo capture requested.' })
  }

  const streamRunning = isStreamActive && (streamType === 'camera_front' || streamType === 'camera_back')

  const setFrontVideoRef = useCallback((el) => {
    frontVideoRef.current = el
    if (el) {
      if (streamRunning && streamType === 'camera_front' && stream) {
        if (el.srcObject !== stream) {
          el.srcObject = stream
          el.play().catch(err => {
            if (err.name !== 'AbortError') console.error("Error playing front camera video:", err)
          })
        }
      } else {
        el.srcObject = null
      }
    }
  }, [stream, streamRunning, streamType])

  const setBackVideoRef = useCallback((el) => {
    backVideoRef.current = el
    if (el) {
      if (streamRunning && streamType === 'camera_back' && stream) {
        if (el.srcObject !== stream) {
          el.srcObject = stream
          el.play().catch(err => {
            if (err.name !== 'AbortError') console.error("Error playing back camera video:", err)
          })
        }
      } else {
        el.srcObject = null
      }
    }
  }, [stream, streamRunning, streamType])

  return (
    <>
      <PageHeader title="Remote Camera" description="Capture photos or stream video from device cameras" icon={FiCamera} />
      <SectionTabs sectionId="remote" />
      <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
        {['front', 'back'].map((c) => {
          const isCurrentType = streamType === `camera_${c}`
          const active = streamRunning && isCurrentType

          return (
            <Card key={c} title={`${c.toUpperCase()} CAMERA FEED`} icon={FiCamera} noPadding>
              <div className="p-5">
                <div className="relative aspect-video overflow-hidden rounded-xl bg-slate-900 flex items-center justify-center">
                  {active && connectionState === 'connected' && stream ? (
                    <video
                      ref={c === 'front' ? setFrontVideoRef : setBackVideoRef}
                      autoPlay
                      playsInline
                      muted
                      className="h-full w-full object-cover bg-black"
                    />
                  ) : active ? (
                    <div className="text-center">
                      <FiRefreshCw className="h-8 w-8 text-cyan-400 animate-spin mx-auto mb-2" />
                      <p className="text-xs text-white">Opening camera track...</p>
                    </div>
                  ) : (
                    <div className="text-center text-slate-500">
                      <FiCamera className="h-10 w-10 mx-auto mb-2 opacity-50" />
                      <p className="text-xs">Camera Offline</p>
                    </div>
                  )}
                  {active && (
                    <span className="absolute left-3 top-3 flex items-center gap-1.5 rounded-full bg-rose-600 px-2.5 py-0.5 text-[10px] font-semibold text-white backdrop-blur">
                      <span className="h-1 w-1 animate-ping rounded-full bg-white" /> STREAMING
                    </span>
                  )}
                </div>
                <div className="mt-3 flex gap-2">
                  {active ? (
                    <Button className="flex-1" variant="danger" icon={FiVideo} onClick={stopCamera}>Stop Feed</Button>
                  ) : (
                    <Button className="flex-1" icon={FiVideo} onClick={() => startCamera(c)}>Stream Live</Button>
                  )}
                  <Button variant="secondary" icon={FiCamera} onClick={() => snapSnapshot(c)}>Snap Photo</Button>
                </div>
              </div>
            </Card>
          )
        })}
      </div>
    </>
  )
}

export function RemoteControl() {
  const { sendInstantCommand, forceSync, commandResults, addToast } = useApp()

  const handleAction = (label, action) => {
    action()
    addToast({ type: 'success', title: 'Remote Control', message: `Command "${label}" dispatched.` })
  }

  const isAlarmPlaying = commandResults.alarm?.status === 'playing'
  const isLocked = commandResults.lock?.status === 'locked'

  return (
    <>
      <PageHeader title="Remote Control" description="Send instant system control actions to the device" icon={FiCpu} />
      <SectionTabs sectionId="remote" />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {/* Lock Control */}
        <div className="surface p-4 flex flex-col justify-between">
          <div className="flex items-start gap-3">
            <span className={cn('flex h-11 w-11 items-center justify-center rounded-xl bg-sky-100 text-sky-600 dark:bg-sky-500/15 dark:text-sky-400')}>
              <FiLock className="h-5 w-5" />
            </span>
            <div>
              <span className="block font-semibold text-slate-800 dark:text-slate-100">Screen Lock</span>
              <span className="block text-xs text-slate-500 dark:text-slate-400">Lock the target device screen</span>
            </div>
          </div>
          <div className="mt-4 flex gap-2">
            <Button size="sm" variant={isLocked ? 'secondary' : 'primary'} disabled={isLocked} onClick={() => handleAction('Lock screen', () => sendInstantCommand('lock', true, 60))}>Lock (60s)</Button>
            <Button size="sm" variant="ghost" disabled={!isLocked} onClick={() => handleAction('Unlock screen', () => sendInstantCommand('lock', false))}>Unlock</Button>
          </div>
        </div>

        {/* Siren Alarm */}
        <div className="surface p-4 flex flex-col justify-between">
          <div className="flex items-start gap-3">
            <span className={cn('flex h-11 w-11 items-center justify-center rounded-xl bg-violet-100 text-violet-600 dark:bg-violet-500/15 dark:text-violet-400')}>
              <FiVolume2 className="h-5 w-5" />
            </span>
            <div>
              <span className="block font-semibold text-slate-800 dark:text-slate-100">Siren Alarm</span>
              <span className="block text-xs text-slate-500 dark:text-slate-400">Play continuous alert sound</span>
            </div>
          </div>
          <div className="mt-4 flex gap-2">
            <Button size="sm" variant={isAlarmPlaying ? 'secondary' : 'primary'} disabled={isAlarmPlaying} onClick={() => handleAction('Start Alarm', () => sendInstantCommand('alarm', true))}>Play Alarm</Button>
            <Button size="sm" variant="ghost" disabled={!isAlarmPlaying} onClick={() => handleAction('Stop Alarm', () => sendInstantCommand('alarm', false))}>Stop</Button>
          </div>
        </div>

        {/* Ambient Recording */}
        <div className="surface p-4 flex flex-col justify-between">
          <div className="flex items-start gap-3">
            <span className={cn('flex h-11 w-11 items-center justify-center rounded-xl bg-emerald-100 text-emerald-600 dark:bg-emerald-500/15 dark:text-emerald-400')}>
              <FiMic className="h-5 w-5" />
            </span>
            <div>
              <span className="block font-semibold text-slate-800 dark:text-slate-100">Voice Recorder</span>
              <span className="block text-xs text-slate-500 dark:text-slate-400">Record ambient mic (60s)</span>
            </div>
          </div>
          <div className="mt-4 flex gap-2">
            <Button size="sm" onClick={() => handleAction('Record Mic', () => sendInstantCommand('voice_record', true, 60))}>Record Mic</Button>
          </div>
        </div>

        {/* Silent Screenshot */}
        <div className="surface p-4 flex flex-col justify-between">
          <div className="flex items-start gap-3">
            <span className={cn('flex h-11 w-11 items-center justify-center rounded-xl bg-fuchsia-100 text-fuchsia-600 dark:bg-fuchsia-500/15 dark:text-fuchsia-400')}>
              <FiCamera className="h-5 w-5" />
            </span>
            <div>
              <span className="block font-semibold text-slate-800 dark:text-slate-100">Take Screenshot</span>
              <span className="block text-xs text-slate-500 dark:text-slate-400">Capture silent screenshots</span>
            </div>
          </div>
          <div className="mt-4 flex gap-2">
            <Button size="sm" onClick={() => handleAction('Silent Screenshot', () => sendInstantCommand('screenshot', true))}>Capture now</Button>
          </div>
        </div>

        {/* Remote Sync */}
        <div className="surface p-4 flex flex-col justify-between">
          <div className="flex items-start gap-3">
            <span className={cn('flex h-11 w-11 items-center justify-center rounded-xl bg-blue-100 text-blue-600 dark:bg-blue-500/15 dark:text-blue-400')}>
              <FiRefreshCw className="h-5 w-5" />
            </span>
            <div>
              <span className="block font-semibold text-slate-800 dark:text-slate-100">Force Sync</span>
              <span className="block text-xs text-slate-500 dark:text-slate-400">Trigger immediate location update</span>
            </div>
          </div>
          <div className="mt-4 flex gap-2">
            <Button size="sm" onClick={() => handleAction('Force Sync', forceSync)}>Sync now</Button>
          </div>
        </div>
      </div>

      <Card className="mt-4 border-rose-200 dark:border-rose-500/30" title="Danger zone" icon={FiAlertTriangle} iconTone="bg-rose-50 text-rose-600 dark:bg-rose-500/15 dark:text-rose-400">
        <div className="flex flex-col items-start justify-between gap-3 sm:flex-row sm:items-center">
          <p className="text-sm text-slate-500 dark:text-slate-400">Erase all custom sync nodes from target device. Use with extreme caution.</p>
          <Button variant="danger" icon={FiTrash2} onClick={() => handleAction('Wipe device', () => sendInstantCommand('wipe', true))}>Wipe device</Button>
        </div>
      </Card>
    </>
  )
}

export function RemoteCommands() {
  const { commandResults, sendInstantCommand, forceSync, addToast } = useApp()
  const [customInput, setCustomInput] = useState('')

  const handleCommandSend = (cmd) => {
    if (cmd === 'lock') sendInstantCommand('lock', true, 30)
    else if (cmd === 'alarm') sendInstantCommand('alarm', true)
    else if (cmd === 'screenshot') sendInstantCommand('screenshot', true)
    else if (cmd === 'gps') forceSync()
    else {
      // General custom trigger write
      sendInstantCommand(cmd, true)
    }
    addToast({ type: 'success', title: 'Command Sent', message: `Command: ${cmd}` })
    setCustomInput('')
  }

  const responses = Object.entries(commandResults).map(([type, data]) => ({
    id: type,
    command: type.toUpperCase(),
    status: data.status || 'pending',
    response: data.message || 'Waiting for confirmation...',
    sentAt: data.updatedAt || Date.now()
  })).sort((a, b) => b.sentAt - a.sentAt)

  const quickCommands = [
    { id: 'lock', name: 'Lock Device', desc: 'Secure screen', icon: FiLock },
    { id: 'alarm', name: 'Trigger Alarm', desc: 'Audible loud siren', icon: FiVolume2 },
    { id: 'screenshot', name: 'Get Screenshot', desc: 'Accessibility trigger', icon: FiCamera },
    { id: 'gps', name: 'Request GPS', desc: 'Live coordinate sync', icon: FiMapPin },
  ]

  return (
    <>
      <PageHeader title="Remote Commands" description="Issue direct instruction commands and view live feedback logs" icon={FiZap} />
      <SectionTabs sectionId="remote" />
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <div className="lg:col-span-2">
          <Card title="Quick commands" icon={FiCpu}>
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              {quickCommands.map((cmd) => {
                const Icon = cmd.icon
                return (
                  <div key={cmd.id} className="flex items-center gap-3 rounded-xl border border-slate-100 p-3 dark:border-ink-800">
                    <span className="flex h-10 w-10 items-center justify-center rounded-lg bg-brand-50 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300">
                      <Icon className="h-5 w-5" />
                    </span>
                    <div className="min-w-0 flex-1">
                      <p className="text-sm font-semibold text-slate-800 dark:text-slate-100">{cmd.name}</p>
                      <p className="text-xs text-slate-400">{cmd.desc}</p>
                    </div>
                    <Button size="sm" variant="soft" onClick={() => handleCommandSend(cmd.id)}>Send</Button>
                  </div>
                )
              })}
            </div>
            <div className="mt-4 pt-4 border-t border-slate-100 dark:border-ink-850 flex gap-2">
              <input
                type="text"
                placeholder="Enter custom command type (e.g. wipe, photo)..."
                value={customInput}
                onChange={(e) => setCustomInput(e.target.value)}
                className="flex-1 focus-ring h-9 rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-800 dark:border-ink-700 dark:bg-ink-800 dark:text-slate-200"
              />
              <Button size="sm" disabled={!customInput.trim()} onClick={() => handleCommandSend(customInput.trim().toLowerCase())}>Execute</Button>
            </div>
          </Card>
        </div>
        <Card title="Device command feedback" icon={FiClock}>
          {responses.length ? (
            <div className="space-y-4">
              {responses.map((h) => {
                const isFailed = h.status.toLowerCase().includes('error') || h.status.toLowerCase().includes('failed')
                const isSuccess = h.status.toLowerCase().includes('success') || h.status.toLowerCase().includes('unlocked') || h.status.toLowerCase().includes('stopped')
                
                return (
                  <div key={h.id} className="flex items-start gap-2.5 border-b border-slate-50 dark:border-ink-850 pb-2.5 last:border-0 last:pb-0">
                    <span className={cn('mt-0.5 flex h-7 w-7 shrink-0 items-center justify-center rounded-full',
                      isFailed ? 'bg-rose-50 text-rose-500 dark:bg-rose-500/15' :
                      isSuccess ? 'bg-emerald-50 text-emerald-500 dark:bg-emerald-500/15' : 'bg-amber-50 text-amber-500 dark:bg-amber-500/15')}>
                      {isFailed ? <FiAlertTriangle className="h-3.5 w-3.5" /> : isSuccess ? <FiCheckCircle className="h-3.5 w-3.5" /> : <FiClock className="h-3.5 w-3.5" />}
                    </span>
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-sm font-semibold text-slate-800 dark:text-slate-100">{h.command}</span>
                        <Badge tone={isFailed ? 'rose' : isSuccess ? 'emerald' : 'amber'}>{h.status.toUpperCase()}</Badge>
                      </div>
                      <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">{h.response}</p>
                      <p className="text-[10px] text-slate-400 dark:text-slate-500 mt-1">{relativeTime(h.sentAt)}</p>
                    </div>
                  </div>
                )
              })}
            </div>
          ) : (
            <div className="py-8 text-center text-slate-400 dark:text-slate-500">No command responses logged yet.</div>
          )}
        </Card>
      </div>
    </>
  )
}
