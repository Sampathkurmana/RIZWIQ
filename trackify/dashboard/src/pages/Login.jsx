import { useState, useEffect, useRef } from 'react'
import { FiLock, FiUser, FiShield, FiTerminal, FiCpu, FiZap, FiWifi, FiEye, FiEyeOff } from 'react-icons/fi'
import { useApp } from '../contexts/AppContext'

const formatTime = (secs) => {
  const h = Math.floor(secs / 3600)
  const m = Math.floor((secs % 3600) / 60)
  const s = secs % 60
  return [
    h > 0 ? String(h).padStart(2, '0') : null,
    String(m).padStart(2, '0'),
    String(s).padStart(2, '0')
  ].filter(Boolean).join(':')
}

export default function Login() {
  const { login, addToast } = useApp()
  // Fields appear empty — defaults are used on submit if left blank
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [loading, setLoading] = useState(false)
  const [terminalLogs, setTerminalLogs] = useState([])
  const [glitchActive, setGlitchActive] = useState(false)
  
  const [failedAttempts, setFailedAttempts] = useState(() => {
    if (typeof window === 'undefined') return 0
    const stored = window.localStorage.getItem('trackify.loginAttempts')
    if (!stored) return 0
    const val = parseInt(stored, 10)
    return isNaN(val) ? 0 : val
  })
  const [lockoutUntil, setLockoutUntil] = useState(() => {
    if (typeof window === 'undefined') return 0
    const stored = window.localStorage.getItem('trackify.lockoutUntil')
    if (!stored) return 0
    const val = parseInt(stored, 10)
    return isNaN(val) ? 0 : val
  })
  const [remainingTime, setRemainingTime] = useState(0)
  const [securityKey, setSecurityKey] = useState('')
  const [verifyingKey, setVerifyingKey] = useState(false)
  const [showPassword, setShowPassword] = useState(false)
  const [showSecurityKey, setShowSecurityKey] = useState(false)
  const [forceShowKeyChallenge, setForceShowKeyChallenge] = useState(false)

  const canvasRef = useRef(null)
  const bootRanRef = useRef(false) // prevents React StrictMode double-run

  // Persist failed attempts
  useEffect(() => {
    if (typeof window === 'undefined') return
    window.localStorage.setItem('trackify.loginAttempts', failedAttempts.toString())
  }, [failedAttempts])

  // Persist and check lockout
  useEffect(() => {
    if (typeof window === 'undefined') return
    if (lockoutUntil) {
      window.localStorage.setItem('trackify.lockoutUntil', lockoutUntil.toString())
    } else {
      window.localStorage.removeItem('trackify.lockoutUntil')
    }
  }, [lockoutUntil])

  // Timer loop for lockout
  useEffect(() => {
    if (!lockoutUntil) return
    const checkLockout = () => {
      const now = Date.now()
      if (now >= lockoutUntil) {
        setLockoutUntil(0)
        setFailedAttempts(0)
        setRemainingTime(0)
        setForceShowKeyChallenge(false)
      } else {
        setRemainingTime(Math.ceil((lockoutUntil - now) / 1000))
      }
    }
    checkLockout()
    const interval = setInterval(checkLockout, 1000)
    return () => clearInterval(interval)
  }, [lockoutUntil])

  // Matrix Code Rain Effect
  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return
    const ctx = canvas.getContext('2d')
    const resizeCanvas = () => {
      canvas.width = window.innerWidth
      canvas.height = window.innerHeight
    }
    resizeCanvas()
    window.addEventListener('resize', resizeCanvas)
    const chars = '01アイウエオカキクケコサシスセソタチツテトナニヌネノABCDEFGHIJKLMNOPQRSTUVWXYZ#$%@!<>[]{}|'
    const alphabet = chars.split('')
    const fontSize = 13
    const columns = Math.floor(canvas.width / fontSize)
    const rainDrops = Array.from({ length: columns }, () => Math.random() * -100)

    const draw = () => {
      ctx.fillStyle = 'rgba(0, 0, 0, 0.04)'
      ctx.fillRect(0, 0, canvas.width, canvas.height)
      for (let i = 0; i < rainDrops.length; i++) {
        const text = alphabet[Math.floor(Math.random() * alphabet.length)]
        // Brighter lead character, dimmer trail
        const brightness = Math.random() > 0.98 ? '#ffffff' : Math.random() > 0.8 ? '#00FF66' : '#00883a'
        ctx.fillStyle = brightness
        ctx.font = fontSize + 'px monospace'
        ctx.fillText(text, i * fontSize, rainDrops[i] * fontSize)
        if (rainDrops[i] * fontSize > canvas.height && Math.random() > 0.975) {
          rainDrops[i] = 0
        }
        rainDrops[i]++
      }
    }
    const interval = setInterval(draw, 28)
    return () => {
      clearInterval(interval)
      window.removeEventListener('resize', resizeCanvas)
    }
  }, [])

  // Boot logs on mount (StrictMode-safe via ref guard)
  useEffect(() => {
    if (bootRanRef.current) return
    bootRanRef.current = true
    const logs = [
      'KERNEL INITIALISED. RIZWIQ v2.0 LOADING...',
      'CRYPTO MODULE: AES-256-GCM [READY]',
      'FIREBASE SYNC DAEMON [ONLINE]',
      'TELEMETRY PIPELINE SECURED.',
      'AWAITING OPERATOR AUTHENTICATION.',
    ]
    logs.forEach((log, index) => {
      setTimeout(() => {
        setTerminalLogs(prev => [...prev, `[INFO] ${log}`])
      }, 280 * (index + 1))
    })
  }, [])

  // Random glitch effect on title every few seconds
  useEffect(() => {
    const glitchInterval = setInterval(() => {
      setGlitchActive(true)
      setTimeout(() => setGlitchActive(false), 150)
    }, 3500)
    return () => clearInterval(glitchInterval)
  }, [])

  const handleSubmit = (e) => {
    e.preventDefault()
    if (loading) return
    
    if (lockoutUntil && Date.now() < lockoutUntil) {
      addToast({ type: 'rose', title: 'System Locked', message: 'Terminal is locked.' })
      return
    }

    const trimmedUser = username.trim()
    const trimmedPass = password
    if (!trimmedUser || !trimmedPass) {
      addToast({ type: 'rose', title: 'Validation Error', message: 'Both Operator ID and Access Token are required.' })
      return
    }

    setLoading(true)
    const hackSteps = [
      '>> INITIATING AUTH CHALLENGE...',
      '>> RSA-4096 HANDSHAKE IN PROGRESS...',
      '>> IDENTITY TOKEN VERIFIED.',
      '>> DECRYPTING SESSION KEY...',
      '>> SECURE CHANNEL ESTABLISHED.',
      '>> GRANTING OPERATOR ACCESS...',
    ]
    let currentStep = 0
    setTerminalLogs(prev => [...prev, '>> AUTH_REQUEST DISPATCHED.'])
    const timer = setInterval(() => {
      if (currentStep < hackSteps.length) {
        setTerminalLogs(prev => [...prev, hackSteps[currentStep]])
        currentStep++
      } else {
        clearInterval(timer)
        const ok = login(trimmedUser, trimmedPass)
        setLoading(false)
        if (ok) {
          setFailedAttempts(0)
          setTerminalLogs(prev => [...prev, '>> ACCESS GRANTED. LOADING CONTROL HUB...'])
          addToast({ type: 'emerald', title: 'Auth Success', message: 'Welcome to RIZWIQ Dashboard.' })
        } else {
          setFailedAttempts(prev => {
            const nextAttempts = prev + 1
            const remaining = 3 - nextAttempts
            if (nextAttempts >= 3) {
              setTerminalLogs(prevLogs => [...prevLogs, '>> ERROR: HANDSHAKE FAILED. INVALID TOKEN.', '>> ATTENTION: VERIFICATION THRESHOLD EXCEEDED (3/3).', '>> SECURE KEY CHALLENGE ENABLED.'])
              addToast({ type: 'rose', title: 'Security Alert', message: 'Failed verification limit reached. Security key required.' })
            } else {
              setTerminalLogs(prevLogs => [...prevLogs, '>> ERROR: HANDSHAKE FAILED. INVALID TOKEN.', `>> ATTEMPTS REMAINING: ${remaining}.`, '>> IDLE.'])
              addToast({ type: 'rose', title: 'Auth Error', message: `Invalid credentials. Attempts remaining: ${remaining}.` })
            }
            return nextAttempts
          })
        }
      }
    }, 200)
  }

  const handleKeySubmit = (e) => {
    e.preventDefault()
    if (!securityKey.trim()) {
      addToast({ type: 'rose', title: 'Validation Error', message: 'Security Key is required.' })
      return
    }
    setVerifyingKey(true)
    setTimeout(() => {
      setVerifyingKey(false)
      if (securityKey === 'Jaihind') {
        setFailedAttempts(0)
        setSecurityKey('')
        setLockoutUntil(0)
        setRemainingTime(0)
        setForceShowKeyChallenge(false)
        setTerminalLogs(prev => [...prev, '>> SECURITY KEY VALIDATED.', '>> CREDENTIALS UNLOCKED.', '>> AWAITING OPERATOR AUTHENTICATION.'])
        addToast({ type: 'emerald', title: 'Verification Success', message: 'Security key accepted. Login page unlocked.' })
      } else {
        setTerminalLogs(prev => [...prev, '>> ERROR: INVALID SECURITY KEY.', '>> ACCESS DENIED.'])
        addToast({ type: 'rose', title: 'Verification Failed', message: 'Incorrect security key.' })
      }
    }, 600)
  }

  const handleBack = () => {
    if (lockoutUntil && Date.now() < lockoutUntil) {
      setForceShowKeyChallenge(false)
    } else {
      const oneHourFromNow = Date.now() + 60 * 60 * 1000
      setLockoutUntil(oneHourFromNow)
      setSecurityKey('')
      setTerminalLogs(prev => [...prev, '>> INTRUDER SHUTDOWN INITIATED.', '>> LOCKING SYSTEM FOR 1 HOUR.'])
      addToast({ type: 'rose', title: 'System Locked', message: 'Terminal locked for 1 hour due to exit action.' })
    }
  }

  return (
    <div className="relative flex min-h-screen items-center justify-center overflow-hidden bg-black font-mono text-[#00FF66]">
      {/* Matrix Rain Canvas */}
      <canvas ref={canvasRef} className="absolute inset-0 z-0 opacity-25" />

      {/* CRT Scanlines overlay */}
      <div className="absolute inset-0 z-[1] pointer-events-none"
        style={{ backgroundImage: 'repeating-linear-gradient(0deg, transparent, transparent 2px, rgba(0,255,102,0.013) 2px, rgba(0,255,102,0.013) 4px)' }}
      />

      {/* Floating binary strings — animated upward drift */}
      {['01001000', '10110010', '11001010', '00101101', '11110000', '01010101', '10001001', '00110110', '11101001', '01111010'].map((bin, i) => (
        <div
          key={i}
          className="absolute text-[#00FF66] font-mono pointer-events-none select-none"
          style={{
            left: `${5 + i * 9.5}%`,
            bottom: '-20px',
            fontSize: '9px',
            opacity: 0.12 + (i % 3) * 0.06,
            animation: `floatUp ${7 + (i % 5) * 2}s linear ${i * 0.8}s infinite`,
            letterSpacing: '0.1em',
            writingMode: 'vertical-lr',
          }}
        >
          {bin}_{['IP','SYS','MEM','CPU','SEC'][i % 5]}_{Math.floor(Math.random() * 255)}
        </div>
      ))}

      {/* Radar / sonar pulse */}
      <div className="absolute inset-0 z-[1] pointer-events-none flex items-center justify-center">
        {[1, 2, 3].map(n => (
          <div
            key={n}
            className="absolute rounded-full border border-[#00FF66]/10"
            style={{
              width: `${n * 220}px`,
              height: `${n * 220}px`,
              animation: `radarPulse 4s ease-out ${n * 1.2}s infinite`,
            }}
          />
        ))}
      </div>

      {/* Animated hex data stream lines — horizontal */}
      {['0xA4F2 >> 0xC9B1 >> 0x3E7D >> AUTH', '192.168.1.1 → GATEWAY → SECURE', 'SHA256:4a2b9f... SIGNED', 'RSA-4096 KEY_EXCHANGE ACTIVE'].map((line, i) => (
        <div
          key={i}
          className="absolute left-0 right-0 font-mono pointer-events-none select-none text-center"
          style={{
            top: `${15 + i * 22}%`,
            fontSize: '8px',
            color: 'rgba(0,255,102,0.07)',
            letterSpacing: '0.2em',
            animation: `slideRight ${14 + i * 3}s linear ${i * 2}s infinite`,
            whiteSpace: 'nowrap',
          }}
        >
          {line}
        </div>
      ))}

      {/* Radial vignette */}
      <div className="absolute inset-0 z-[2] pointer-events-none bg-[radial-gradient(ellipse_at_center,rgba(0,0,0,0)_30%,rgba(0,0,0,0.92)_100%)]" />


      {/* Corner decorations */}
      <div className="absolute top-4 left-4 z-[3] text-[#00FF66]/30 text-[10px] font-mono tracking-widest">
        <div>RIZWIQ_OS v2.0</div>
        <div className="mt-1 flex gap-1">
          {[...Array(8)].map((_, i) => (
            <span key={i} className="h-1 w-1 rounded-full bg-[#00FF66] animate-ping" style={{ animationDelay: `${i * 200}ms`, animationDuration: '2s' }} />
          ))}
        </div>
      </div>
      <div className="absolute top-4 right-4 z-[3] text-right text-[#00FF66]/30 text-[10px] font-mono tracking-widest">
        <div className="flex items-center gap-1 justify-end"><FiWifi className="h-3 w-3" /> ENCRYPTED</div>
        <div className="mt-1">TLS 1.3 ACTIVE</div>
      </div>
      <div className="absolute bottom-4 left-4 z-[3] text-[#00FF66]/20 text-[9px] font-mono">
        NODE_ID: 0xA4F2·C9B1·3E7D
      </div>
      <div className="absolute bottom-4 right-4 z-[3] text-[#00FF66]/20 text-[9px] font-mono">
        UPTIME: 99.97% ▲
      </div>

      {/* Main Terminal Window */}
      <div className="relative z-10 w-full max-w-5xl mx-4 overflow-hidden rounded-2xl border border-[#00FF66]/60 bg-[#020d02] shadow-[0_0_80px_rgba(0,255,102,0.3),inset_0_0_80px_rgba(0,255,102,0.02)] animate-scale-in">

        {/* Top bar */}
        <div className="flex items-center gap-2 border-b border-[#00FF66]/20 bg-[#010901] px-5 py-2.5">
          <span className="h-3 w-3 rounded-full bg-rose-500/80" />
          <span className="h-3 w-3 rounded-full bg-yellow-500/80" />
          <span className="h-3 w-3 rounded-full bg-[#00FF66]/80" />
          <span className="ml-3 text-[10px] tracking-[0.3em] text-[#00FF66]/50 flex-1 text-center">
            RIZWIQ SECURE TERMINAL — OPERATOR ACCESS
          </span>
          <span className="flex items-center gap-1 text-[9px] text-[#00FF66]/40">
            <span className="h-1.5 w-1.5 rounded-full bg-[#00FF66] animate-ping" />
            LIVE
          </span>
        </div>

        <div className="flex flex-col md:flex-row min-h-[480px]">
          {/* Left: Terminal Console */}
          <div className="w-full md:w-[52%] p-6 border-b md:border-b-0 md:border-r border-[#00FF66]/20 bg-[#010901] flex flex-col">
            {/* Console header */}
            <div className="flex items-center gap-2 mb-4 pb-3 border-b border-[#00FF66]/15">
              <span className="h-2 w-2 rounded-full bg-[#00FF66] animate-ping" />
              <FiTerminal className="h-3.5 w-3.5 text-[#00FF66]/70" />
              <span className="text-[9px] font-bold tracking-[0.25em] text-[#00FF66]/70">RIZWIQ_CONSOLE_LOG v2.0</span>
              <span className="ml-auto text-[9px] text-[#00FF66]/30">{new Date().toLocaleTimeString('en-US', { hour12: false })}</span>
            </div>

            {/* Log lines */}
            <div className="flex-1 space-y-1 overflow-y-auto text-[11px] leading-relaxed pr-1">
              {terminalLogs.map((log, idx) => (
                <div key={idx} className="flex gap-2 text-[#00FF66]/85">
                  <span className="shrink-0 text-[#00883a]">
                    {log && typeof log === 'string' && log.startsWith('>>') ? '  ' : '›'}
                  </span>
                  <span>{log}</span>
                </div>
              ))}
              {loading && (
                <div className="flex gap-2 text-[#00FF66]">
                  <span>›</span>
                  <span className="animate-pulse">_ EXECUTION_IN_PROGRESS</span>
                </div>
              )}
              {!loading && terminalLogs.length > 0 && (
                <div className="flex gap-2 text-[#00FF66]/50">
                  <span>›</span>
                  <span className="animate-pulse">_</span>
                </div>
              )}
            </div>

            {/* Status bar */}
            <div className="mt-4 pt-3 border-t border-[#00FF66]/10 grid grid-cols-3 text-[9px] text-[#005523]">
              <span>SYS_SECURE: TRUE</span>
              <span className="text-center">PORT: 443</span>
              <span className="text-right">DAEMONS: ACTIVE</span>
            </div>
          </div>

          {/* Right: Login Form */}
          <div className="w-full md:w-[48%] flex flex-col items-center justify-center p-8 gap-6">
            {remainingTime > 0 && !forceShowKeyChallenge ? (
              /* Lockout Screen */
              <div className="flex flex-col items-center gap-6 w-full text-center">
                <div className="relative">
                  <span className="flex h-16 w-16 items-center justify-center rounded-xl overflow-hidden border border-rose-500/40 bg-black shadow-[0_0_20px_rgba(239,68,68,0.3)]">
                    <img src="/rizwiq_hacker_logo.png" alt="RIZWIQ" className="h-full w-full object-cover grayscale opacity-50" />
                  </span>
                  <div className="absolute inset-[-8px] rounded-xl border border-rose-500/20 animate-spin" style={{ animationDuration: '8s' }} />
                </div>

                <div className="text-center space-y-2">
                  <h2 className="text-lg font-black tracking-[0.18em] uppercase text-rose-500 drop-shadow-[0_0_8px_rgba(239,68,68,0.6)] animate-pulse">
                    TERMINAL LOCKOUT
                  </h2>
                  <p className="text-[10px] tracking-widest text-rose-700 uppercase">
                    UNAUTHORIZED OPERATOR ACTION
                  </p>
                </div>

                <div className="py-6 px-8 rounded-lg border border-rose-500/20 bg-rose-950/10 w-full space-y-3">
                  <div className="text-xs text-rose-500/70 font-semibold tracking-wider uppercase">
                    Time Remaining
                  </div>
                  <div className="text-3xl font-black tracking-widest text-rose-500 font-mono animate-pulse">
                    {formatTime(remainingTime)}
                  </div>
                  <div className="text-[9px] text-rose-800/80 leading-relaxed max-w-[250px] mx-auto pb-1">
                    Security protocols active. Authentication console has been disabled for 1 hour.
                  </div>
                  <button
                    type="button"
                    onClick={() => setForceShowKeyChallenge(true)}
                    className="text-[10px] font-black tracking-widest text-amber-500 hover:text-amber-400 hover:underline transition duration-150 uppercase"
                  >
                    [!] Enter Security Key
                  </button>
                </div>
              </div>
            ) : (failedAttempts >= 3 || forceShowKeyChallenge) ? (
              /* Security Key Challenge */
              <div className="flex flex-col items-center gap-6 w-full">
                <div className="flex flex-col items-center gap-3 w-full">
                  <div className="relative">
                    <span className="flex h-16 w-16 items-center justify-center rounded-xl overflow-hidden border border-amber-500/40 bg-black shadow-[0_0_20px_rgba(245,158,11,0.3)]">
                      <img src="/rizwiq_hacker_logo.png" alt="RIZWIQ" className="h-full w-full object-cover animate-logo-glow" />
                    </span>
                    <div className="absolute inset-[-8px] rounded-xl border border-amber-500/20 animate-spin" style={{ animationDuration: '8s' }} />
                  </div>

                  <div className="text-center">
                    <h2 className="text-lg font-black tracking-[0.18em] uppercase text-amber-500 drop-shadow-[0_0_8px_rgba(245,158,11,0.6)]">
                      KEY CHALLENGE
                    </h2>
                    <p className="mt-1 text-[10px] tracking-widest text-amber-700">
                      THRESHOLD EXCEEDED — PROVIDE CONSOLE KEY
                    </p>
                  </div>
                </div>

                <form className="w-full space-y-4" onSubmit={handleKeySubmit}>
                  <div>
                    <label className="block text-[9px] font-bold uppercase tracking-[0.2em] text-amber-700 mb-1.5">
                      Security Key
                    </label>
                    <div className="flex items-center gap-0 rounded-lg border border-amber-500/25 bg-[#090501] focus-within:border-amber-500/60 focus-within:ring-1 focus-within:ring-amber-500/30 transition-all duration-200">
                      <span className="pl-3 pr-2 shrink-0 text-amber-700">
                        <FiShield className="h-4 w-4" />
                      </span>
                      <input
                        type={showSecurityKey ? 'text' : 'password'}
                        disabled={verifyingKey}
                        value={securityKey}
                        onChange={(e) => setSecurityKey(e.target.value)}
                        placeholder="Enter system key..."
                        className="flex-1 min-w-0 bg-transparent py-2.5 pr-1 text-xs text-amber-500 placeholder-amber-800/50 focus:outline-none disabled:opacity-50"
                      />
                      <button
                        type="button"
                        disabled={verifyingKey}
                        onClick={() => setShowSecurityKey(!showSecurityKey)}
                        className="pr-3 text-amber-700 hover:text-amber-500 transition-colors focus:outline-none"
                      >
                        {showSecurityKey ? <FiEyeOff className="h-4 w-4" /> : <FiEye className="h-4 w-4" />}
                      </button>
                    </div>
                  </div>

                  <button
                    type="submit"
                    disabled={verifyingKey}
                    className="mt-2 w-full flex items-center justify-center gap-2 rounded-lg bg-amber-500 py-2.5 px-4 text-xs font-black text-black hover:bg-amber-400 active:scale-[0.98] transition-all duration-150 disabled:opacity-50 shadow-[0_0_20px_rgba(245,158,11,0.4)] hover:shadow-[0_0_35px_rgba(245,158,11,0.6)] focus:outline-none focus:ring-2 focus:ring-amber-500 focus:ring-offset-2 focus:ring-offset-black"
                  >
                    {verifyingKey ? (
                      <>
                        <FiCpu className="h-3.5 w-3.5 animate-spin" />
                        <span className="tracking-widest">VERIFYING SIGNATURE...</span>
                      </>
                    ) : (
                      <>
                        <FiZap className="h-3.5 w-3.5" />
                        <span className="tracking-widest">VERIFY SYSTEM KEY</span>
                      </>
                    )}
                  </button>
                </form>

                <div className="flex flex-col items-center gap-2 w-full">
                  <button
                    type="button"
                    onClick={handleBack}
                    className="text-[10px] font-black tracking-widest text-rose-500/70 hover:text-rose-400 hover:underline transition duration-150 uppercase"
                  >
                    [!] Back (Intruder Lockout)
                  </button>
                </div>
              </div>
            ) : (
              /* Normal Login View */
              <div className="flex flex-col items-center gap-6 w-full">
                <div className="flex flex-col items-center gap-3 w-full">
                  <div className="relative">
                    <span className="flex h-16 w-16 items-center justify-center rounded-xl overflow-hidden border border-[#00FF66]/40 bg-black shadow-[0_0_20px_rgba(0,255,102,0.3)]">
                      <img src="/rizwiq_hacker_logo.png" alt="RIZWIQ" className="h-full w-full object-cover animate-logo-glow" />
                    </span>
                    <div className="absolute inset-[-8px] rounded-xl border border-[#00FF66]/20 animate-spin" style={{ animationDuration: '8s' }} />
                  </div>

                  <div className="text-center">
                    <h2
                      className={`text-lg font-black tracking-[0.18em] uppercase text-[#00FF66] drop-shadow-[0_0_8px_rgba(0,255,102,0.6)] select-none ${glitchActive ? 'opacity-80' : ''}`}
                      style={glitchActive ? {
                        textShadow: '-2px 0 #ff0040, 2px 0 #00ffff, 0 0 8px rgba(0,255,102,0.6)',
                        transform: 'skewX(-1deg)'
                      } : {
                        textShadow: '0 0 8px rgba(0,255,102,0.6)'
                      }}
                    >
                      RIZWIQ Control Hub
                    </h2>
                    <p className="mt-1 text-[10px] tracking-widest text-[#00883a]">
                      SECURE DEVICE TELEMETRY ACCESS
                    </p>
                  </div>
                </div>

                <form className="w-full space-y-4" onSubmit={handleSubmit}>
                  <div>
                    <label className="block text-[9px] font-bold uppercase tracking-[0.2em] text-[#00883a] mb-1.5">
                      Operator ID
                    </label>
                    <div className="flex items-center gap-0 rounded-lg border border-[#00FF66]/25 bg-[#010901] focus-within:border-[#00FF66]/60 focus-within:ring-1 focus-within:ring-[#00FF66]/30 transition-all duration-200">
                      <span className="pl-3 pr-2 shrink-0 text-[#00883a]">
                        <FiUser className="h-4 w-4" />
                      </span>
                      <input
                        type="text"
                        disabled={loading}
                        value={username}
                        onChange={(e) => setUsername(e.target.value)}
                        className="flex-1 min-w-0 bg-transparent py-2.5 pr-3 text-xs text-[#00FF66] focus:outline-none disabled:opacity-50"
                      />
                    </div>
                  </div>

                  <div>
                    <label className="block text-[9px] font-bold uppercase tracking-[0.2em] text-[#00883a] mb-1.5">
                      Access Token
                    </label>
                    <div className="flex items-center gap-0 rounded-lg border border-[#00FF66]/25 bg-[#010901] focus-within:border-[#00FF66]/60 focus-within:ring-1 focus-within:ring-[#00FF66]/30 transition-all duration-200">
                      <span className="pl-3 pr-2 shrink-0 text-[#00883a]">
                        <FiLock className="h-4 w-4" />
                      </span>
                      <input
                        type={showPassword ? 'text' : 'password'}
                        disabled={loading}
                        value={password}
                        onChange={(e) => setPassword(e.target.value)}
                        className="flex-1 min-w-0 bg-transparent py-2.5 pr-1 text-xs text-[#00FF66] focus:outline-none disabled:opacity-50"
                      />
                      <button
                        type="button"
                        disabled={loading}
                        onClick={() => setShowPassword(!showPassword)}
                        className="pr-3 text-[#00883a] hover:text-[#00FF66] transition-colors focus:outline-none"
                      >
                        {showPassword ? <FiEyeOff className="h-4 w-4" /> : <FiEye className="h-4 w-4" />}
                      </button>
                    </div>
                  </div>

                  <button
                    type="submit"
                    disabled={loading}
                    className="mt-2 w-full flex items-center justify-center gap-2 rounded-lg bg-[#00FF66] py-2.5 px-4 text-xs font-black text-black hover:bg-[#00ee5e] active:scale-[0.98] transition-all duration-150 disabled:opacity-50 shadow-[0_0_20px_rgba(0,255,102,0.4)] hover:shadow-[0_0_35px_rgba(0,255,102,0.6)] focus:outline-none focus:ring-2 focus:ring-[#00FF66] focus:ring-offset-2 focus:ring-offset-black"
                  >
                    {loading ? (
                      <>
                        <FiCpu className="h-3.5 w-3.5 animate-spin" />
                        <span className="tracking-widest">DECRYPTING HANDSHAKE...</span>
                      </>
                    ) : (
                      <>
                        <FiZap className="h-3.5 w-3.5" />
                        <span className="tracking-widest">CONNECT TO CONSOLE</span>
                      </>
                    )}
                  </button>
                  <div className={`text-[10px] font-bold text-center tracking-widest uppercase mt-3 transition-colors duration-200 ${3 - failedAttempts === 1 ? 'text-rose-500 animate-pulse' : 'text-[#00883a]'}`}>
                    Security Attempts Remaining: {3 - failedAttempts} / 3
                  </div>
                </form>
              </div>
            )}

            {/* Security badges */}
            <div className="flex items-center gap-3 text-[8px] text-[#005523]">
              <span className="flex items-center gap-1"><FiShield className="h-2.5 w-2.5" /> AES-256</span>
              <span className="h-2 w-px bg-[#00FF66]/20" />
              <span className="flex items-center gap-1"><FiWifi className="h-2.5 w-2.5" /> TLS 1.3</span>
              <span className="h-2 w-px bg-[#00FF66]/20" />
              <span className="flex items-center gap-1"><FiZap className="h-2.5 w-2.5" /> E2E ENCRYPTED</span>
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}
