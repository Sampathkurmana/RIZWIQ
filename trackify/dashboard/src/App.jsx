import { Routes, Route, Navigate } from 'react-router-dom'
import DashboardLayout from './layouts/DashboardLayout'
import NotFound from './pages/NotFound'
import { Overview, DeviceSummary, ActivityFeed } from './pages/Dashboard'
import { Sms, Mms, Drafts, Deleted } from './pages/Messages'
import { InstantMessages } from './pages/InstantMessages'
import { Incoming, Outgoing, Missed, CallStatistics } from './pages/Calls'
import { LiveLocation, LocationHistory, Geofencing, RouteTracking } from './pages/Locations'
import { Gallery, Screenshots as PicturesScreenshots, CameraUploads } from './pages/Pictures'
import { InstalledApps, AppUsage, AppPermissions } from './pages/Apps'
import { Events, Reminders, Tasks } from './pages/Calendar'
import { ContactList, Favorites, Blocked } from './pages/Contacts'
import { BrowsingHistory, Bookmarks, Downloads } from './pages/Browser'
import { DeviceScreenshots, ScreenRecording } from './pages/Screenshots'
import { LiveView, RemoteCamera, RemoteControl, RemoteCommands } from './pages/Remote'
import { InternalStorage, DownloadsFiles, Documents, Images, Videos } from './pages/Files'
import { AppRestrictions, WebsiteRestrictions, ScheduleRestrictions, ScreenTime } from './pages/Restrictions'
import { SendCommand, CommandHistory } from './pages/Commands'
import { SmsAlerts, BatteryAlerts, DeviceOfflineAlerts } from './pages/Alerts'
import { UsageAnalytics, DeviceAnalytics, Reports } from './pages/Statistics'
import { Profile, Settings } from './pages/Account'
import { KeystrokeLogs } from './pages/Keylogger'
import { VoiceRecordings } from './pages/VoiceRecordings'
import { FirebaseDiagnostics } from './pages/FirebaseDiagnostics'
import { useState, useEffect } from 'react'
import { useApp } from './contexts/AppContext'
import Login from './pages/Login'
import ErrorBoundary from './components/ErrorBoundary'

function Preloader({ theme, onComplete }) {
  const [dots, setDots] = useState('')
  const [terminalLines, setTerminalLines] = useState([])
  const [progress, setProgress] = useState(0)

  useEffect(() => {
    const interval = setInterval(() => {
      setDots(d => (d.length >= 3 ? '' : d + '.'))
    }, 400)
    return () => clearInterval(interval)
  }, [])

  useEffect(() => {
    if (theme !== 'hacker') {
      const timer = setInterval(() => {
        setProgress(p => {
          if (p >= 100) {
            clearInterval(timer)
            setTimeout(onComplete, 400)
            return 100
          }
          return p + 4
        })
      }, 50)
      return () => clearInterval(timer)
    }

    const lines = [
      '>> BOOTING RIZWIQ TELEMETRY SYSTEM v2.0...',
      '>> ESTABLISHING SECURE DECRYPTION LAYER...',
      '>> CONNECTING TO COGNITIVE AGENTS...',
      '>> INITIALIZING SOC TELEMETRY PIPELINES...',
      '>> DECKEY VALIDATED. SYSTEM ONLINE.',
    ]
    let currentLine = 0
    // Print first line immediately so the screen isn't black
    setTerminalLines([lines[0]])
    currentLine = 1
    const printTimer = setInterval(() => {
      if (currentLine < lines.length) {
        setTerminalLines(prev => [...prev, lines[currentLine]])
        currentLine++
      } else {
        clearInterval(printTimer)
        setTimeout(onComplete, 300)
      }
    }, 100)

    return () => clearInterval(printTimer)
  }, [theme, onComplete])

  if (theme === 'hacker') {
    return (
      <div className="fixed inset-0 z-[9999] flex flex-col justify-between bg-black p-6 font-mono text-[#00FF66]">
        <div className="space-y-2">
          {terminalLines.map((line, idx) => (
            <div key={idx} className="whitespace-pre-wrap">{line}</div>
          ))}
          <div className="animate-pulse">_</div>
        </div>
        <div className="flex flex-col gap-2">
          <div className="flex justify-between text-xs">
            <span>RIZWIQ TERMINAL LOADING</span>
            <span>SYSTEM_ONLINE_100%</span>
          </div>
          <div className="h-2 w-full overflow-hidden border border-[#00FF66]/40 bg-[#00FF66]/10">
            <div 
              className="h-full bg-[#00FF66] shadow-[0_0_10px_#00FF66] transition-all duration-150"
              style={{ width: `${Math.min((terminalLines.length / 6) * 100, 100)}%` }}
            />
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="fixed inset-0 z-[9999] flex flex-col items-center justify-center bg-black text-white">
      <div className="absolute inset-0 bg-[radial-gradient(circle_at_center,rgba(0,229,255,0.05)_0%,transparent_70%)] pointer-events-none" />
      <div className="relative flex flex-col items-center gap-6">
        <div className="relative flex h-24 w-24 items-center justify-center rounded-2xl overflow-hidden shadow-[0_0_30px_rgba(0,229,255,0.15)] animate-pulse">
          <img src="/rizwiq_logo.png" alt="Logo" className="h-full w-full object-contain" />
        </div>
        <div className="flex flex-col items-center">
          <span className="text-2xl font-black tracking-[0.2em] bg-gradient-to-r from-[#39FF14] to-[#00E5FF] bg-clip-text text-transparent">
            RIZWIQ
          </span>
          <span className="mt-1.5 text-xs font-semibold uppercase tracking-[0.3em] text-slate-500">
            Cyber Defense Platform
          </span>
        </div>
        <div className="mt-4 flex flex-col items-center gap-2">
          <div className="h-1.5 w-48 overflow-hidden rounded-full bg-slate-800">
            <div 
              className="h-full bg-gradient-to-r from-[#39FF14] to-[#00E5FF] shadow-[0_0_8px_rgba(0,229,255,0.4)] transition-all duration-150"
              style={{ width: `${progress}%` }}
            />
          </div>
          <span className="text-[10px] font-bold text-cyan-400 tracking-wider">
            DECRYPTING KEY SYSTEM{dots}
          </span>
        </div>
      </div>
    </div>
  )
}

export default function App() {
  const { isAuthenticated, theme } = useApp()
  // Only show the preloader on first visit (not logged in yet). Skip it if already authenticated.
  const [preloading, setPreloading] = useState(!isAuthenticated)

  if (preloading) {
    return <Preloader theme={theme} onComplete={() => setPreloading(false)} />
  }

  if (!isAuthenticated) {
    return (
      <ErrorBoundary>
        <Routes>
          <Route path="/login" element={<Login />} />
          <Route path="*" element={<Navigate to="/login" replace />} />
        </Routes>
      </ErrorBoundary>
    )
  }

  return (
    <Routes>
      <Route element={<DashboardLayout />}>
        <Route index element={<Navigate to="/dashboard" replace />} />
        <Route path="/login" element={<Navigate to="/dashboard" replace />} />

        <Route path="/dashboard" element={<Overview />} />
        <Route path="/dashboard/device-summary" element={<DeviceSummary />} />
        <Route path="/dashboard/activity" element={<ActivityFeed />} />

        <Route path="/messages/sms" element={<Sms />} />
        <Route path="/messages/instant" element={<InstantMessages />} />
        <Route path="/messages/mms" element={<Mms />} />
        <Route path="/messages/drafts" element={<Drafts />} />
        <Route path="/messages/deleted" element={<Deleted />} />

        <Route path="/calls/incoming" element={<Incoming />} />
        <Route path="/calls/outgoing" element={<Outgoing />} />
        <Route path="/calls/missed" element={<Missed />} />
        <Route path="/calls/statistics" element={<CallStatistics />} />

        <Route path="/locations/live" element={<LiveLocation />} />
        <Route path="/locations/history" element={<LocationHistory />} />
        <Route path="/locations/geofencing" element={<Geofencing />} />
        <Route path="/locations/routes" element={<RouteTracking />} />

        <Route path="/pictures/gallery" element={<Gallery />} />
        <Route path="/pictures/screenshots" element={<PicturesScreenshots />} />
        <Route path="/pictures/camera" element={<CameraUploads />} />

        <Route path="/apps/installed" element={<InstalledApps />} />
        <Route path="/apps/usage" element={<AppUsage />} />
        <Route path="/apps/permissions" element={<AppPermissions />} />

        <Route path="/calendar/events" element={<Events />} />
        <Route path="/calendar/reminders" element={<Reminders />} />
        <Route path="/calendar/tasks" element={<Tasks />} />

        <Route path="/contacts/list" element={<ContactList />} />
        <Route path="/contacts/favorites" element={<Favorites />} />
        <Route path="/contacts/blocked" element={<Blocked />} />

        <Route path="/browser/history" element={<BrowsingHistory />} />
        <Route path="/browser/bookmarks" element={<Bookmarks />} />
        <Route path="/browser/downloads" element={<Downloads />} />

        <Route path="/screenshots/device" element={<DeviceScreenshots />} />
        <Route path="/screenshots/recording" element={<ScreenRecording />} />

        <Route path="/remote/live-view" element={<LiveView />} />
        <Route path="/remote/camera" element={<RemoteCamera />} />
        <Route path="/remote/control" element={<RemoteControl />} />
        <Route path="/remote/commands" element={<RemoteCommands />} />

        <Route path="/files/internal" element={<InternalStorage />} />
        <Route path="/files/downloads" element={<DownloadsFiles />} />
        <Route path="/files/documents" element={<Documents />} />
        <Route path="/files/images" element={<Images />} />
        <Route path="/files/videos" element={<Videos />} />

        <Route path="/restrictions/apps" element={<AppRestrictions />} />
        <Route path="/restrictions/websites" element={<WebsiteRestrictions />} />
        <Route path="/restrictions/schedule" element={<ScheduleRestrictions />} />
        <Route path="/restrictions/screen-time" element={<ScreenTime />} />

        <Route path="/commands/send" element={<SendCommand />} />
        <Route path="/commands/history" element={<CommandHistory />} />

        <Route path="/alerts/sms" element={<SmsAlerts />} />
        <Route path="/alerts/battery" element={<BatteryAlerts />} />
        <Route path="/alerts/offline" element={<DeviceOfflineAlerts />} />

        <Route path="/statistics/usage" element={<UsageAnalytics />} />
        <Route path="/statistics/device" element={<DeviceAnalytics />} />
        <Route path="/statistics/reports" element={<Reports />} />

        <Route path="/account/profile" element={<Profile />} />
        <Route path="/account/settings" element={<Settings />} />
        <Route path="/account/diagnostics" element={<FirebaseDiagnostics />} />

        <Route path="/keylogger/logs" element={<KeystrokeLogs />} />
        <Route path="/voice/recordings" element={<VoiceRecordings />} />

        <Route path="*" element={<NotFound />} />
      </Route>
    </Routes>
  )
}
