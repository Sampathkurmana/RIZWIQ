import { useState, useMemo } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  ResponsiveContainer, AreaChart, Area, BarChart, Bar, PieChart, Pie, Cell,
  RadialBarChart, RadialBar, XAxis, YAxis, CartesianGrid, Tooltip, Legend,
} from 'recharts'
import {
  FiSmartphone, FiBattery, FiBarChart2, FiHardDrive, FiCpu, FiWifi, FiActivity,
  FiMessageSquare, FiImage, FiPhone, FiCamera, FiUsers, FiGrid, FiFolder, FiBell,
  FiMapPin, FiLock, FiVolume2, FiArrowRight, FiClock, FiGlobe, FiAlertTriangle, FiMonitor,
  FiPhoneCall, FiShield, FiCheckCircle, FiXCircle, FiMic, FiShare2, FiCopy, FiHelpCircle, FiDownload
} from 'react-icons/fi'
import { PageHeader, Card, ChartCard, StatCard, GradientCard, Badge, Button, ProgressBar, SectionTabs, MapPlaceholder } from '../components'
import Modal from '../components/Modal'
import { useApp } from '../contexts/AppContext'
import { useChartTheme } from '../hooks/useChartTheme'
import { getDevice, quickStatus, devices as mockDevices } from '../data/devices'
import { activityFeed as mockActivityFeed } from '../data/activity'
import { dailyActivity, batteryTrend as mockBatteryTrend, activityDistribution, screenTimeTrend, deviceHealth as mockDeviceHealth } from '../data/analytics'
import { appUsageToday } from '../data/apps'
import { storageBreakdown as mockStorageBreakdown } from '../data/files'
import { currentLocation as mockCurrentLocation, locationHistory as mockLocationHistory } from '../data/locations'
import { relativeTime, formatNumber } from '../utils/format'
import { cn } from '../utils/cn'
import { toneOf } from '../utils/tones'

const statusIcons = { battery: FiBattery, signal: FiBarChart2, storage: FiHardDrive, ram: FiCpu, network: FiWifi, temp: FiActivity }

const summaryCards = [
  { key: 'sms', label: 'Messages', icon: FiMessageSquare, tone: 'sky', to: '/messages/sms' },
  { key: 'mms', label: 'MMS', icon: FiImage, tone: 'violet', to: '/messages/mms' },
  { key: 'calls', label: 'Calls', icon: FiPhone, tone: 'emerald', to: '/calls/incoming' },
  { key: 'pictures', label: 'Pictures', icon: FiCamera, tone: 'fuchsia', to: '/pictures/gallery' },
  { key: 'contacts', label: 'Contacts', icon: FiUsers, tone: 'blue', to: '/contacts/list' },
  { key: 'apps', label: 'Apps', icon: FiGrid, tone: 'amber', to: '/apps/installed' },
  { key: 'files', label: 'Files', icon: FiFolder, tone: 'teal', to: '/files/internal' },
  { key: 'alerts', label: 'Alerts', icon: FiBell, tone: 'rose', to: '/alerts/sms' },
]

export const activityMeta = {
  sms: { icon: FiMessageSquare, tone: 'sky' },
  call: { icon: FiPhone, tone: 'emerald' },
  location: { icon: FiMapPin, tone: 'violet' },
  alert: { icon: FiAlertTriangle, tone: 'rose' },
  app: { icon: FiGrid, tone: 'amber' },
  photo: { icon: FiCamera, tone: 'fuchsia' },
  screenshot: { icon: FiMonitor, tone: 'blue' },
  web: { icon: FiGlobe, tone: 'teal' },
  battery: { icon: FiBattery, tone: 'orange' },
}

function DeviceInfoCard({ device }) {
  const { addToast, forceSync, sendInstantCommand, toggleAssembleMode } = useApp()

  const handleLocate = async () => {
    await forceSync()
    addToast({ type: 'success', title: 'Location requested', message: 'Force-sync location command sent to device.' })
  }
  const handleRing = async () => {
    await sendInstantCommand('alarm', true)
    addToast({ type: 'success', title: 'Alarm sent', message: 'Alarm/siren command sent to device.' })
  }
  const handleLock = async () => {
    await sendInstantCommand('lock', true, 60)
    addToast({ type: 'success', title: 'Device locked', message: 'Lock command sent — device will lock for 60 seconds.' })
  }

  const specs = [
    { label: 'IMEI 1', value: device.imei1 || device.imei || 'N/A' },
    { label: 'IMEI 2', value: device.imei2 || 'N/A' },
    { label: 'OS Version', value: device.osVersion },
    { label: 'Phone (SIM 1)', value: device.sim1Number || device.phone || 'N/A' },
    { label: 'Carrier (SIM 1)', value: device.sim1Operator || device.carrier || 'N/A' },
    { label: 'Phone (SIM 2)', value: device.sim2Number || 'N/A' },
    { label: 'Carrier (SIM 2)', value: device.sim2Operator || 'N/A' },
    { label: 'Last Active', value: relativeTime(device.lastActive) },
    { label: 'Location', value: device.location },
    { label: 'IP Address', value: device.ipAddress },
    { label: 'Battery Status', value: device.batteryStatus || 'Unknown' },
    { label: 'Root / Jailbreak', value: device.rooted ? 'Detected' : 'Not detected' },
  ]
  return (
    <div className="surface overflow-hidden">
      <div className="flex flex-col gap-4 bg-gradient-to-r from-brand-600 to-violet-600 p-5 text-white sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-4">
          <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-white/15 backdrop-blur">
            <FiSmartphone className="h-7 w-7" />
          </span>
          <div>
            <div className="flex items-center gap-2">
              <h2 className="text-lg font-bold">{device.name}</h2>
              <span className={cn('inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-xs font-medium', device.online ? 'bg-emerald-400/20 text-emerald-50' : 'bg-white/15 text-white/80')}>
                <span className={cn('h-1.5 w-1.5 rounded-full', device.online ? 'bg-emerald-300' : 'bg-white/60')} />
                {device.online ? 'Online' : 'Offline'}
              </span>
            </div>
            <p className="text-sm text-white/80">{device.model} · {device.owner}</p>
          </div>
        </div>
        <div className="flex flex-wrap gap-2">
          <Button variant="secondary" size="sm" icon={FiMapPin} onClick={handleLocate} className="border-white/20 bg-white/15 text-white hover:bg-white/25 dark:border-white/20 dark:bg-white/15 dark:text-white dark:hover:bg-white/25">Locate</Button>
          <Button variant="secondary" size="sm" icon={FiVolume2} onClick={handleRing} className="border-white/20 bg-white/15 text-white hover:bg-white/25 dark:border-white/20 dark:bg-white/15 dark:text-white dark:hover:bg-white/25">Ring</Button>
          <Button variant="secondary" size="sm" icon={FiLock} onClick={handleLock} className="border-white/20 bg-white/15 text-white hover:bg-white/25 dark:border-white/20 dark:bg-white/15 dark:text-white dark:hover:bg-white/25">Lock</Button>
        </div>
      </div>
      
      {/* Assemble Mode Control Bar */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between border-t border-slate-100 dark:border-ink-800 bg-slate-50 dark:bg-ink-950 px-5 py-3 gap-3">
        <div className="flex items-center gap-2 text-xs font-medium text-slate-500 dark:text-slate-400">
          <span className={cn("inline-flex h-2.5 w-2.5 rounded-full", device.assembleMode ? "bg-emerald-500 animate-pulse" : "bg-amber-500")} />
          <span>ASSEMBLE MODE: <strong>{device.assembleMode ? 'ACTIVE TRACKING' : 'STANDBY MODE'}</strong></span>
        </div>
        <div className="flex items-center gap-2">
          <span className="text-xs text-slate-400 dark:text-slate-500">
            {device.assembleMode ? 'Click to suspend advanced tracking' : 'Click to activate advanced tracking'}
          </span>
          <button
            onClick={async () => {
              await toggleAssembleMode(!device.assembleMode)
              addToast({
                type: 'success',
                title: device.assembleMode ? 'Standby Mode Activated' : 'Assemble Mode Enabled',
                message: device.assembleMode 
                  ? 'Advanced tracking modules suspended (low battery mode).' 
                  : 'All real-time tracking modules activated.'
              })
            }}
            className={cn(
              "relative inline-flex h-6 w-11 shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors duration-200 ease-in-out focus:outline-none",
              device.assembleMode ? "bg-emerald-500" : "bg-slate-300 dark:bg-slate-700"
            )}
          >
            <span
              className={cn(
                "pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow ring-0 transition duration-200 ease-in-out",
                device.assembleMode ? "translate-x-5" : "translate-x-0"
              )}
            />
          </button>
        </div>
      </div>

      <div className="grid grid-cols-2 gap-px bg-slate-100 dark:bg-ink-800 md:grid-cols-4">
        {specs.map((s) => (
          <div key={s.label} className="bg-white p-4 dark:bg-ink-900">
            <p className="text-xs font-medium text-slate-400">{s.label}</p>
            <p className="mt-1 truncate text-sm font-semibold text-slate-800 dark:text-slate-100" title={String(s.value)}>{s.value}</p>
          </div>
        ))}
      </div>
    </div>
  )
}

export function ActivityList({ items, className }) {
  return (
    <ol className={cn('relative space-y-1', className)}>
      {items.map((a, i) => {
        const meta = activityMeta[a.kind] || activityMeta.app
        const Icon = meta.icon
        const t = toneOf(meta.tone)
        const last = i === items.length - 1
        return (
          <li key={a.id} className="relative flex gap-3 pb-4">
            {!last && <span className="absolute left-[18px] top-9 h-full w-px bg-slate-100 dark:bg-ink-800" />}
            <span className={cn('z-10 flex h-9 w-9 shrink-0 items-center justify-center rounded-full', t.soft)}>
              <Icon className="h-4 w-4" />
            </span>
            <div className="min-w-0 flex-1">
              <div className="flex items-center justify-between gap-2">
                <p className="text-sm font-medium text-slate-800 dark:text-slate-100">{a.title}</p>
                <span className="shrink-0 text-xs text-slate-400">{relativeTime(a.date)}</span>
              </div>
              <p className="truncate text-sm text-slate-500 dark:text-slate-400">{a.description}</p>
            </div>
          </li>
        )
      })}
    </ol>
  )
}

// Helper: parse numeric GB value from strings like "6.0 GB" or "128.0 GB"
function parseGB(str) {
  if (!str) return 0
  const n = parseFloat(String(str))
  return isNaN(n) ? 0 : n
}

function MonitoringModuleStatusCard({ device }) {
  const isAssembleMode = device.assembleMode

  const modules = [
    { name: 'GPS Location Engine', active: isAssembleMode, type: 'Location' },
    { name: 'SMS ContentObserver', active: isAssembleMode, type: 'Telephony' },
    { name: 'Call Log Observer', active: isAssembleMode, type: 'Telephony' },
    { name: 'Keylogger capture', active: isAssembleMode, type: 'Input' },
    { name: 'Browser History Observer', active: isAssembleMode, type: 'Web' },
    { name: 'Notification Listener', active: isAssembleMode, type: 'Notification' },
  ]

  const syncIntervalText = isAssembleMode
    ? 'Adaptive (1m Wi-Fi / 3m Mobile Data)'
    : 'Standby (15m low-resource heartbeat)'

  return (
    <Card
      title="Monitoring Service Diagnostic Panel"
      subtitle={`Connection State: ${device.online ? 'Online' : 'Offline'} · Mode: ${isAssembleMode ? 'Assemble Mode (Active)' : 'Standby Mode (Suspended)'}`}
      icon={FiShield}
    >
      <div className="space-y-4">
        {/* Connection Diagnostics */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 border-b border-slate-100 dark:border-ink-800 pb-4">
          <div>
            <span className="text-xs font-semibold text-slate-400 dark:text-slate-500 uppercase tracking-wider block">Agent Connection</span>
            <span className={cn(
              "inline-flex items-center gap-1.5 mt-1 text-sm font-bold",
              device.online ? "text-emerald-500" : "text-rose-500"
            )}>
              <span className={cn("h-2 w-2 rounded-full", device.online ? "bg-emerald-500 animate-pulse" : "bg-rose-500")} />
              {device.online ? 'Online (Real-time)' : 'Offline (Last seen: ' + relativeTime(device.lastActive) + ')'}
            </span>
          </div>
          <div>
            <span className="text-xs font-semibold text-slate-400 dark:text-slate-500 uppercase tracking-wider block">Sync Frequency</span>
            <span className="text-sm font-bold text-slate-700 dark:text-slate-200 mt-1 block">
              {syncIntervalText}
            </span>
          </div>
          <div>
            <span className="text-xs font-semibold text-slate-400 dark:text-slate-500 uppercase tracking-wider block">Service Health</span>
            <span className={cn(
              "inline-flex items-center gap-1.5 mt-1 text-sm font-bold",
              device.online ? (isAssembleMode ? "text-emerald-500" : "text-blue-500") : "text-amber-500"
            )}>
              {device.online ? (isAssembleMode ? 'Healthy (Connected)' : 'Standby / Energy Saving') : 'Standby / Low Resource'}
            </span>
          </div>
        </div>

        {/* Modules status */}
        <div>
          <span className="text-xs font-semibold text-slate-400 dark:text-slate-500 uppercase tracking-wider block mb-3">Monitoring Modules Status</span>
          <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-3">
            {modules.map((m) => (
              <div
                key={m.name}
                className={cn(
                  "flex items-center justify-between rounded-xl border p-3.5 text-xs font-medium transition-colors",
                  m.active
                    ? "border-emerald-100 bg-emerald-50/50 text-emerald-800 dark:border-emerald-500/20 dark:bg-emerald-500/5 dark:text-emerald-400"
                    : "border-amber-100 bg-amber-50/40 text-amber-800 dark:border-amber-500/10 dark:bg-amber-500/5 dark:text-amber-400"
                )}
              >
                <div className="min-w-0 flex-1">
                  <p className="font-bold truncate text-slate-800 dark:text-slate-200">{m.name}</p>
                  <p className="text-[10px] text-slate-400 dark:text-slate-500 mt-0.5">{m.type}</p>
                </div>
                <div className="flex items-center gap-1 shrink-0 ml-2">
                  <span className={cn("h-1.5 w-1.5 rounded-full", m.active ? "bg-emerald-500 animate-pulse" : "bg-amber-500")} />
                  <span className="uppercase text-[10px] font-bold">{m.active ? 'Active' : 'Suspended'}</span>
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </Card>
  )
}

export function Overview() {
  const {
    activeDeviceId,
    devices,
    deviceStatus,
    liveLocation,
    calls,
    messages,
    alerts,
    pictures,
    apps,
    activeCall,
    addToast,
  } = useApp()
  const navigate = useNavigate()
  const [showGuideModal, setShowGuideModal] = useState(false)
  const c = useChartTheme()

  const devicesList = devices.length > 0 ? devices : mockDevices
  const activeDevice = devicesList.find(d => d.id === activeDeviceId) || devicesList[0] || {
    id: activeDeviceId,
    name: 'Loading device...',
    model: 'Android Device',
    osVersion: 'Android',
    lastActive: Date.now()
  }

  // Compile real device info and specs
  const specs = deviceStatus?.detailedSpecs || {}
  const mergedDevice = useMemo(() => {
    const ramTotal   = parseGB(specs.ramTotal)   || activeDevice.ram?.total || 4
    const ramUsed    = specs.ramAvailable ? Math.max(0, ramTotal - parseGB(specs.ramAvailable)) : activeDevice.ram?.used || 0
    const storTotal  = parseGB(specs.storageTotal)     || activeDevice.storage?.total || 64
    const storUsed   = specs.storageAvailable ? Math.max(0, storTotal - parseGB(specs.storageAvailable)) : activeDevice.storage?.used || 0

    return {
      id: activeDeviceId || activeDevice.id,
      name: activeDevice.name,
      model: specs.modelNum || specs.model || activeDevice.model,
      owner: specs.owner || activeDevice.owner || 'Primary User',
      online: (deviceStatus?.state === 'online') || activeDevice.online || false,
      assembleMode: deviceStatus?.assembleMode || false,
      imei: specs.sim1Imei || activeDevice.imei || activeDeviceId || 'N/A',
      imei1: specs.sim1Imei || activeDevice.imei || activeDeviceId || 'N/A',
      imei2: specs.sim2Imei || activeDevice.imei2 || 'N/A',
      osVersion: specs.osVersion || activeDevice.osVersion || 'Android',
      phone: specs.sim1Number || specs.phone || specs.phoneNumber || activeDevice.phone || 'N/A',
      sim1Number: specs.sim1Number || activeDevice.sim1Number || 'N/A',
      sim2Number: specs.sim2Number || activeDevice.sim2Number || 'N/A',
      sim1Operator: specs.sim1Operator || activeDevice.sim1Operator || 'N/A',
      sim2Operator: specs.sim2Operator || activeDevice.sim2Operator || 'N/A',
      carrier: specs.sim1Operator || specs.carrier || deviceStatus?.networkType || activeDevice.carrier || 'N/A',
      lastActive: deviceStatus?.lastSeen || activeDevice.lastActive,
      location: liveLocation ? `${liveLocation.latitude.toFixed(4)}, ${liveLocation.longitude.toFixed(4)}` : activeDevice.location || 'N/A',
      ipAddress: specs.ipAddress || activeDevice.ipAddress || 'N/A',
      rooted: specs.rooted || activeDevice.rooted || false,
      temperature: specs.temperature || activeDevice.temperature || 'N/A',
      batteryLevel: deviceStatus?.batteryLevel ?? activeDevice.batteryLevel ?? 50,
      batteryStatus: specs.batteryStatus || activeDevice.batteryStatus || 'Unknown',
      charging: deviceStatus?.isCharging || activeDevice.charging || false,
      networkType: deviceStatus?.networkType || activeDevice.networkType || 'WiFi',
      signal: specs.signalStrength || activeDevice.signal || 4,
      cpu: specs.cpu || activeDevice.cpu || 'N/A',
      kernel: specs.kernel || activeDevice.kernel || 'N/A',
      baseband: specs.baseband || activeDevice.baseband || 'N/A',
      securityUpdate: specs.securityUpdate || activeDevice.securityUpdate || 'N/A',
      storage: { used: storUsed, total: storTotal },
      ram:     { used: ramUsed,  total: ramTotal },
      summary: {
        sms: messages.length || activeDevice.summary?.sms || 0,
        mms: activeDevice.summary?.mms || 0,
        calls: calls.length || activeDevice.summary?.calls || 0,
        pictures: pictures.length || activeDevice.summary?.pictures || 0,
        contacts: activeDevice.summary?.contacts || 0,
        apps: apps.length || activeDevice.summary?.apps || 0,
        files: activeDevice.summary?.files || 0,
        alerts: alerts.length || activeDevice.summary?.alerts || 0
      }
    }
  }, [activeDeviceId, activeDevice, specs, deviceStatus, liveLocation, calls, messages, pictures, alerts, apps])

  const status = quickStatus(mergedDevice)

  // Live call banner
  const isActiveCall = activeCall && (activeCall.state === 'ringing' || activeCall.state === 'active')

  // Real activity feed derived from Firebase logs
  const activityFeed = useMemo(() => {
    const list = []
    
    calls.forEach(cl => {
      list.push({
        id: `call-${cl.id}`,
        kind: 'call',
        title: `${cl.type === 'incoming' ? 'Incoming' : 'Outgoing'} Call`,
        description: `${cl.name} (${cl.number}) - Duration: ${cl.duration}s`,
        date: cl.date
      })
    })

    messages.forEach(m => {
      list.push({
        id: `sms-${m.id}`,
        kind: 'sms',
        title: `SMS ${m.type === 'received' ? 'Received' : 'Sent'}`,
        description: `${m.name} (${m.number}): ${m.message}`,
        date: m.date
      })
    })

    alerts.forEach(a => {
      list.push({
        id: `alert-${a.id}`,
        kind: 'alert',
        title: a.title || 'System Alert',
        description: a.detail || '',
        date: new Date(a.timestamp).toISOString()
      })
    })

    return list.sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime())
  }, [calls, messages, alerts])

  // Custom battery history derived from current live battery or seeding a subtle trend
  const batteryData = useMemo(() => {
    const level = mergedDevice.batteryLevel
    return [
      { time: '12:00', level: Math.min(100, level + 15) },
      { time: '14:00', level: Math.min(100, level + 10) },
      { time: '16:00', level: Math.min(100, level + 5) },
      { time: '18:00', level: level },
    ]
  }, [mergedDevice.batteryLevel])

  const curLocation = {
    address: liveLocation ? `Coords: ${liveLocation.latitude.toFixed(5)}, ${liveLocation.longitude.toFixed(5)} (Speed: ${liveLocation.speed} km/h)` : 'No active location signal',
    updatedAt: liveLocation?.timestamp || Date.now()
  }

  const locationHistoryPoints = useMemo(() => {
    if (!liveLocation) return []
    return [{
      lat: liveLocation.latitude,
      lng: liveLocation.longitude,
      label: 'Live Location'
    }]
  }, [liveLocation])

  return (
    <>
      <PageHeader title="Overview" description={`Real-time snapshot of ${mergedDevice.name}`} icon={FiActivity} />
      <SectionTabs sectionId="dashboard" />

      <div className="space-y-6">
        <DeviceInfoCard device={mergedDevice} />

        <MonitoringModuleStatusCard device={mergedDevice} />

        {/* Live call alert banner */}
        {isActiveCall && (
          <div className="flex items-center gap-4 rounded-xl border border-rose-200 bg-rose-50 px-5 py-4 dark:border-rose-500/30 dark:bg-rose-500/10">
            <span className="relative flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-rose-100 dark:bg-rose-500/20">
              <FiPhoneCall className="h-5 w-5 text-rose-600 dark:text-rose-400" />
              <span className="absolute -right-0.5 -top-0.5 h-3 w-3 animate-ping rounded-full bg-rose-500" />
              <span className="absolute -right-0.5 -top-0.5 h-3 w-3 rounded-full bg-rose-500" />
            </span>
            <div className="flex-1">
              <p className="text-sm font-semibold text-rose-800 dark:text-rose-300">
                {activeCall.state === 'ringing' ? '📞 Incoming call ringing' : '📞 Call in progress'}
              </p>
              <p className="text-xs text-rose-600 dark:text-rose-400">
                {activeCall.number || 'Unknown number'}{activeCall.name ? ` · ${activeCall.name}` : ''}
                {activeCall.duration ? ` · ${activeCall.duration}s` : ''}
              </p>
            </div>
            <Badge tone="red">LIVE</Badge>
          </div>
        )}

        {/* Quick status */}
        <div>
          <h3 className="mb-3 text-sm font-semibold text-slate-500 dark:text-slate-400">Device status</h3>
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 xl:grid-cols-6">
            {status.map((s) => (
              <GradientCard key={s.key} label={s.label} value={s.value} sub={s.sub} tone={s.tone} icon={statusIcons[s.key]} />
            ))}
          </div>
        </div>

        {/* Monitoring summary */}
        <div>
          <h3 className="mb-3 text-sm font-semibold text-slate-500 dark:text-slate-400">Monitoring summary</h3>
          <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
            {summaryCards.map((s) => (
              <StatCard
                key={s.key}
                label={s.label}
                value={formatNumber(mergedDevice.summary[s.key])}
                icon={s.icon}
                tone={s.tone}
                sub="View details"
                onClick={() => navigate(s.to)}
              />
            ))}
          </div>
        </div>

        {/* Analytics row 1 */}
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
          <ChartCard title="Daily activity" subtitle="Last 7 days" icon={FiBarChart2} className="lg:col-span-2" height={300}>
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={dailyActivity} margin={{ top: 10, right: 12, left: -12, bottom: 0 }}>
                <defs>
                  {['apps', 'web', 'sms', 'calls'].map((k, i) => (
                    <linearGradient key={k} id={`g-${k}`} x1="0" y1="0" x2="0" y2="1">
                      <stop offset="5%" stopColor={['#6366f1', '#0ea5e9', '#22c55e', '#f59e0b'][i]} stopOpacity={0.35} />
                      <stop offset="95%" stopColor={['#6366f1', '#0ea5e9', '#22c55e', '#f59e0b'][i]} stopOpacity={0} />
                    </linearGradient>
                  ))}
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
                <XAxis dataKey="day" tick={c.tickStyle} axisLine={false} tickLine={false} />
                <YAxis tick={c.tickStyle} axisLine={false} tickLine={false} />
                <Tooltip contentStyle={c.tooltip} />
                <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
                <Area type="monotone" dataKey="apps" stroke="#6366f1" strokeWidth={2} fill="url(#g-apps)" />
                <Area type="monotone" dataKey="web" stroke="#0ea5e9" strokeWidth={2} fill="url(#g-web)" />
                <Area type="monotone" dataKey="sms" stroke="#22c55e" strokeWidth={2} fill="url(#g-sms)" />
                <Area type="monotone" dataKey="calls" stroke="#f59e0b" strokeWidth={2} fill="url(#g-calls)" />
              </AreaChart>
            </ResponsiveContainer>
          </ChartCard>

          <ChartCard title="Activity by category" subtitle="Share of usage" icon={FiActivity} height={300}>
            <ResponsiveContainer width="100%" height="100%">
              <PieChart>
                <Pie data={activityDistribution} dataKey="value" nameKey="name" cx="50%" cy="50%" innerRadius={55} outerRadius={85} paddingAngle={3}>
                  {activityDistribution.map((e) => <Cell key={e.name} fill={e.color} stroke="none" />)}
                </Pie>
                <Tooltip contentStyle={c.tooltip} formatter={(v) => `${v}%`} />
                <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
              </PieChart>
            </ResponsiveContainer>
          </ChartCard>
        </div>

        {/* Analytics row 2 */}
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
          <ChartCard title="Battery (24h)" icon={FiBattery} height={240}>
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={batteryData} margin={{ top: 10, right: 12, left: -16, bottom: 0 }}>
                <defs>
                  <linearGradient id="g-batt" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#22c55e" stopOpacity={0.4} />
                    <stop offset="95%" stopColor="#22c55e" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
                <XAxis dataKey="time" tick={c.tickStyle} axisLine={false} tickLine={false} />
                <YAxis domain={[0, 100]} tick={c.tickStyle} axisLine={false} tickLine={false} />
                <Tooltip contentStyle={c.tooltip} formatter={(v) => `${v}%`} />
                <Area type="monotone" dataKey="level" stroke="#22c55e" strokeWidth={2} fill="url(#g-batt)" />
              </AreaChart>
            </ResponsiveContainer>
          </ChartCard>

          <ChartCard title="Top apps by usage" subtitle="Minutes today" icon={FiGrid} height={240}>
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={appUsageToday} layout="vertical" margin={{ top: 4, right: 12, left: 10, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke={c.grid} horizontal={false} />
                <XAxis type="number" tick={c.tickStyle} axisLine={false} tickLine={false} />
                <YAxis type="category" dataKey="name" width={70} tick={c.tickStyle} axisLine={false} tickLine={false} />
                <Tooltip contentStyle={c.tooltip} formatter={(v) => `${v} min`} cursor={{ fill: c.grid, opacity: 0.3 }} />
                <Bar dataKey="minutes" radius={[0, 6, 6, 0]} barSize={14}>
                  {appUsageToday.map((e) => <Cell key={e.name} fill={e.color === '#000000' ? '#475569' : e.color} />)}
                </Bar>
              </BarChart>
            </ResponsiveContainer>
          </ChartCard>

          <ChartCard title="Daily screen time" subtitle="Minutes" icon={FiClock} height={240}>
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={screenTimeTrend} margin={{ top: 10, right: 12, left: -16, bottom: 0 }}>
                <defs>
                  <linearGradient id="g-screen" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#6366f1" stopOpacity={0.4} />
                    <stop offset="95%" stopColor="#6366f1" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
                <XAxis dataKey="day" tick={c.tickStyle} axisLine={false} tickLine={false} />
                <YAxis tick={c.tickStyle} axisLine={false} tickLine={false} />
                <Tooltip contentStyle={c.tooltip} formatter={(v) => `${v} min`} />
                <Area type="monotone" dataKey="minutes" stroke="#6366f1" strokeWidth={2} fill="url(#g-screen)" />
              </AreaChart>
            </ResponsiveContainer>
          </ChartCard>
        </div>

        {/* Timeline + location */}
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
          <Card title="Recent activity" subtitle="Latest events across the device" icon={FiActivity} className="lg:col-span-2" action={<Button size="sm" variant="ghost" iconRight={FiArrowRight} onClick={() => navigate('/dashboard/activity')}>View all</Button>}>
            {activityFeed.length ? <ActivityList items={activityFeed.slice(0, 6)} /> : <p className="py-6 text-center text-sm text-slate-400">No recent activity detected.</p>}
          </Card>

          <Card title="Live location" subtitle={curLocation.address} icon={FiMapPin} noPadding>
            <div className="p-5 pt-0">
              <MapPlaceholder points={locationHistoryPoints} height={210} label={`Updated ${relativeTime(curLocation.updatedAt)}`} />
              <Button variant="soft" size="md" iconRight={FiArrowRight} className="mt-4 w-full" onClick={() => navigate('/locations/live')}>
                Open live tracking
              </Button>
            </div>
          </Card>
        </div>
      </div>
    </>
  )
}

export function DeviceSummary() {
  const { activeDeviceId, setActiveDeviceId, devices, deviceStatus, addToast } = useApp()
  const c = useChartTheme()
  const [showGuideModal, setShowGuideModal] = useState(false)

  const activeDevice = devices.find(d => d.id === activeDeviceId) || {
    id: activeDeviceId,
    name: 'Loading device...',
    model: 'Android Device',
    osVersion: 'Android',
    lastActive: Date.now()
  }

  const specs = deviceStatus?.detailedSpecs || {}
  const perms = deviceStatus?.permissions || {}

  const mergedDevice = useMemo(() => {
    const ramTotal   = parseGB(specs.ramTotal)       || 4
    const ramAvail   = parseGB(specs.ramAvailable)   || 0
    const ramUsed    = Math.max(0, ramTotal - ramAvail)
    const storTotal  = parseGB(specs.storageTotal)     || 64
    const storAvail  = parseGB(specs.storageAvailable) || 0
    const storUsed   = Math.max(0, storTotal - storAvail)
    return {
      id: activeDeviceId,
      name: activeDevice.name,
      model: specs.modelNum || specs.model || activeDevice.model,
      owner: specs.owner || 'Primary User',
      online: (deviceStatus?.state === 'online') || false,
      assembleMode: deviceStatus?.assembleMode || false,
      imei: specs.sim1Imei || activeDeviceId,
      imei1: specs.sim1Imei || activeDeviceId,
      imei2: specs.sim2Imei || 'N/A',
      osVersion: specs.osVersion || activeDevice.osVersion || 'Android',
      phone: specs.sim1Number || specs.phone || specs.phoneNumber || 'N/A',
      sim1Number: specs.sim1Number || 'N/A',
      sim2Number: specs.sim2Number || 'N/A',
      sim1Operator: specs.sim1Operator || 'N/A',
      sim2Operator: specs.sim2Operator || 'N/A',
      carrier: specs.sim1Operator || specs.carrier || deviceStatus?.networkType || 'N/A',
      lastActive: deviceStatus?.lastSeen || activeDevice.lastActive,
      ipAddress: specs.ipAddress || 'N/A',
      rooted: specs.rooted || false,
      temperature: specs.temperature || 'N/A',
      batteryLevel: deviceStatus?.batteryLevel ?? 50,
      batteryStatus: specs.batteryStatus || 'Unknown',
      charging: deviceStatus?.isCharging || false,
      networkType: deviceStatus?.networkType || 'WiFi',
      signal: specs.signalStrength || 4,
      cpu: specs.cpu || 'N/A',
      kernel: specs.kernel || 'N/A',
      baseband: specs.baseband || 'N/A',
      securityUpdate: specs.securityUpdate || 'N/A',
      storage: { used: storUsed, total: storTotal },
      ram:     { used: ramUsed,  total: ramTotal },
    }
  }, [activeDeviceId, activeDevice, specs, deviceStatus])

  const health = [
    { label: 'Storage used', value: Math.round((mergedDevice.storage.used / mergedDevice.storage.total) * 100), tone: 'violet', detail: `${mergedDevice.storage.used} / ${mergedDevice.storage.total} GB` },
    { label: 'Memory used', value: Math.round((mergedDevice.ram.used / mergedDevice.ram.total) * 100), tone: 'blue', detail: `${mergedDevice.ram.used} / ${mergedDevice.ram.total} GB` },
    { label: 'Battery', value: mergedDevice.batteryLevel, tone: 'emerald', detail: mergedDevice.charging ? 'Charging' : 'Discharging' },
    { label: 'Signal', value: mergedDevice.signal * 25, tone: 'sky', detail: `${mergedDevice.networkType}` },
  ]
  
  const hw = [
    { label: 'Model', value: mergedDevice.model },
    { label: 'Operating system', value: mergedDevice.osVersion },
    { label: 'IMEI 1', value: mergedDevice.imei1 },
    { label: 'IMEI 2', value: mergedDevice.imei2 },
    { label: 'Phone (SIM 1)', value: mergedDevice.sim1Number },
    { label: 'Carrier (SIM 1)', value: mergedDevice.sim1Operator },
    { label: 'Phone (SIM 2)', value: mergedDevice.sim2Number },
    { label: 'Carrier (SIM 2)', value: mergedDevice.sim2Operator },
    { label: 'CPU', value: mergedDevice.cpu },
    { label: 'Kernel', value: mergedDevice.kernel },
    { label: 'Baseband', value: mergedDevice.baseband },
    { label: 'Security update', value: mergedDevice.securityUpdate },
    { label: 'IP address', value: mergedDevice.ipAddress },
    { label: 'Battery status', value: mergedDevice.batteryStatus },
    { label: 'Root / Jailbreak', value: mergedDevice.rooted ? 'Detected' : 'Not detected' },
    { label: 'Owner', value: mergedDevice.owner },
  ]

  // Permissions health derived from status node
  const permChecks = [
    { key: 'accessibility',       label: 'Accessibility' },
    { key: 'overlay',             label: 'Draw Overlay' },
    { key: 'notificationAccess',  label: 'Notifications' },
    { key: 'location',            label: 'Location' },
    { key: 'sms',                 label: 'SMS Read' },
    { key: 'callLog',             label: 'Call Logs' },
    { key: 'contacts',            label: 'Contacts' },
    { key: 'camera',              label: 'Camera' },
    { key: 'microphone',          label: 'Microphone' },
    { key: 'storage',             label: 'Storage' },
    { key: 'deviceAdmin',         label: 'Device Admin' },
    { key: 'batteryUnrestricted', label: 'Battery Unrestricted' },
  ]

  const storageBreakdown = useMemo(() => {
    const total = mergedDevice.storage.total
    const used = mergedDevice.storage.used
    const free = total - used
    return [
      { label: 'System & Apps', value: Math.round(used * 0.7), color: '#6366f1' },
      { label: 'Media Files', value: Math.round(used * 0.2), color: '#38bdf8' },
      { label: 'Other Cache', value: Math.round(used * 0.1), color: '#fb7185' },
      { label: 'Free Space', value: Math.round(free), color: '#e2e8f0' },
    ]
  }, [mergedDevice.storage])

  const deviceHealth = useMemo(() => {
    return [
      { label: 'Battery Health', value: 92, color: '#10b981' },
      { label: 'RAM Efficiency', value: Math.max(10, 100 - Math.round((mergedDevice.ram.used / mergedDevice.ram.total) * 100)), color: '#3b82f6' },
      { label: 'Storage Available', value: Math.max(10, 100 - Math.round((mergedDevice.storage.used / mergedDevice.storage.total) * 100)), color: '#8b5cf6' },
    ]
  }, [mergedDevice.ram, mergedDevice.storage])

  return (
    <>
      <PageHeader title="Device Summary" description="Hardware, health and connected devices" icon={FiSmartphone} />
      <SectionTabs sectionId="dashboard" />

      <div className="space-y-6">
        <DeviceInfoCard device={mergedDevice} />

        <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
          <Card title="Device health" subtitle="Resource utilisation" icon={FiActivity}>
            <div className="space-y-4">
              {health.map((h) => (
                <ProgressBar key={h.label} label={h.label} valueLabel={h.detail} value={h.value} tone={h.tone} />
              ))}
            </div>
          </Card>

          <ChartCard title="Health score" subtitle="Combined metrics" icon={FiActivity} height={260}>
            <ResponsiveContainer width="100%" height="100%">
              <RadialBarChart innerRadius="30%" outerRadius="100%" data={deviceHealth} startAngle={90} endAngle={-270}>
                <RadialBar background dataKey="value" cornerRadius={8}>
                  {deviceHealth.map((e) => <Cell key={e.label} fill={e.color} />)}
                </RadialBar>
                <Tooltip contentStyle={c.tooltip} formatter={(v, n, p) => [`${v}%`, p.payload.label]} />
              </RadialBarChart>
            </ResponsiveContainer>
          </ChartCard>

          <ChartCard title="Storage breakdown" subtitle="By type" icon={FiHardDrive} height={260}>
            <ResponsiveContainer width="100%" height="100%">
              <PieChart>
                <Pie data={storageBreakdown} dataKey="value" nameKey="label" cx="50%" cy="50%" outerRadius={85}>
                  {storageBreakdown.map((e) => <Cell key={e.label} fill={e.color} stroke="none" />)}
                </Pie>
                <Tooltip contentStyle={c.tooltip} formatter={(v) => `${v} GB`} />
                <Legend iconType="circle" wrapperStyle={{ fontSize: 11 }} />
              </PieChart>
            </ResponsiveContainer>
          </ChartCard>
        </div>

        <Card title="Hardware information" icon={FiCpu}>
          <div className="grid grid-cols-1 gap-px overflow-hidden rounded-lg bg-slate-100 dark:bg-ink-800 sm:grid-cols-2 lg:grid-cols-4">
            {hw.map((h) => (
              <div key={h.label} className="bg-white p-4 dark:bg-ink-900">
                <p className="text-xs font-medium text-slate-400">{h.label}</p>
                <p className="mt-1 truncate text-sm font-semibold text-slate-800 dark:text-slate-100" title={String(h.value)}>{h.value}</p>
              </div>
            ))}
          </div>
        </Card>

        <Card title="Agent Sharing & Safe Installation" subtitle="Deploy the child companion agent to start tracking this device" icon={FiShare2}>
          <div className="flex flex-col md:flex-row items-stretch gap-6">
            <div className="flex-1 flex flex-col justify-between space-y-4">
              <div>
                <p className="text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
                  To monitor this device, the companion app (<strong>System Health Monitor</strong>) must be installed. 
                  Since direct APK file sharing is blocked by messaging apps like Instagram and Facebook, 
                  sharing the <strong>direct download link</strong> is the most reliable way.
                </p>
                <div className="mt-4">
                  <label className="block text-xs font-semibold text-slate-400 dark:text-slate-500 uppercase tracking-wider mb-2">
                    Universal HTTPS Download Link
                  </label>
                  <div className="flex items-center gap-2">
                    <input 
                      type="text" 
                      readOnly 
                      value="https://skillsupriselab.com/kss/childagent.apk" 
                      className="flex-1 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2 text-xs font-mono text-slate-700 dark:border-ink-800 dark:bg-ink-950 dark:text-slate-300"
                    />
                    <Button 
                      variant="secondary" 
                      size="sm" 
                      icon={FiCopy} 
                      onClick={() => {
                        navigator.clipboard.writeText("https://skillsupriselab.com/kss/childagent.apk")
                        addToast({ type: 'success', title: 'Link copied', message: 'Download link copied to clipboard.' })
                      }}
                    >
                      Copy
                    </Button>
                  </div>
                </div>
              </div>
              <div className="flex flex-wrap gap-2 pt-2">
                <Button 
                  variant="primary" 
                  size="md" 
                  icon={FiShare2} 
                  onClick={async () => {
                    if (navigator.share) {
                      try {
                        await navigator.share({
                          title: 'System Health Monitor Agent',
                          text: 'Download the companion agent to secure and monitor this device:',
                          url: 'https://skillsupriselab.com/kss/childagent.apk'
                        })
                      } catch (e) {
                        // ignore or fallback
                      }
                    } else {
                      navigator.clipboard.writeText("https://skillsupriselab.com/kss/childagent.apk")
                      addToast({ type: 'success', title: 'Link copied', message: 'Download link copied to clipboard.' })
                    }
                  }}
                >
                  Share Link
                </Button>
                <Button 
                  variant="secondary" 
                  size="md" 
                  icon={FiHelpCircle} 
                  onClick={() => setShowGuideModal(true)}
                >
                  Antivirus Bypass Guide
                </Button>
              </div>
            </div>
            
            <div className="hidden md:flex flex-col items-center justify-center border-l border-slate-100 dark:border-ink-800 pl-6 w-52 shrink-0">
              <div className="bg-white dark:bg-slate-800 p-2.5 rounded-2xl border border-slate-100 dark:border-ink-800 shadow-soft">
                <div className="flex flex-col items-center gap-2">
                  <span className="flex h-36 w-36 items-center justify-center rounded-xl bg-slate-50 dark:bg-slate-900 border border-slate-200 dark:border-slate-800">
                    <FiSmartphone className="h-12 w-12 text-slate-300 dark:text-slate-700 animate-pulse" />
                  </span>
                  <span className="text-[10px] font-semibold text-slate-400 uppercase tracking-wider">Scan Link to Install</span>
                </div>
              </div>
            </div>
          </div>
        </Card>

        <Modal
          open={showGuideModal}
          onClose={() => setShowGuideModal(false)}
          title="Antivirus & Play Protect Installation Guide"
          description="Follow these steps to safely install the child companion app without errors."
          icon={FiShield}
          size="lg"
        >
          <div className="space-y-6">
            <div className="rounded-xl border border-emerald-100 bg-emerald-50/50 p-4 text-sm text-emerald-800 dark:border-emerald-500/20 dark:bg-emerald-500/5 dark:text-emerald-400">
              <strong>Why is this guide needed?</strong> The child companion app contains advanced monitoring/tracking features (GPS, SMS, call logs) which antivirus programs and Google Play Protect flag by design for user privacy. Since this is an authorized family monitoring setup, you can safely install it by following the steps below.
            </div>

            <div className="space-y-4">
              <div className="flex gap-4">
                <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-brand-50 text-brand-600 font-bold text-sm dark:bg-brand-500/15 dark:text-brand-300">
                  1
                </span>
                <div>
                  <h4 className="font-semibold text-slate-950 dark:text-slate-50">Enable Unknown Sources</h4>
                  <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                    When you download and open the APK file, Android may block it. Tap <strong>Settings</strong> on the pop-up, 
                    and toggle on <strong>Allow from this source</strong> for your browser (e.g. Chrome) or the application you received the link from (e.g. WhatsApp).
                  </p>
                </div>
              </div>

              <div className="flex gap-4">
                <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-brand-50 text-brand-600 font-bold text-sm dark:bg-brand-500/15 dark:text-brand-300">
                  2
                </span>
                <div>
                  <h4 className="font-semibold text-slate-950 dark:text-slate-50">Google Play Protect "Blocked" Dialog</h4>
                  <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                    A red Google Play Protect banner might state: <em>"Blocked by Play Protect - This app is unsafe"</em>. 
                    Click on the <strong>"More details"</strong> dropdown arrow at the bottom of the message, and then click <strong>"Install anyway"</strong>. 
                    Do NOT click "OK" or "Got it" as that will prevent installation.
                  </p>
                </div>
              </div>

              <div className="flex gap-4">
                <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-brand-50 text-brand-600 font-bold text-sm dark:bg-brand-500/15 dark:text-brand-300">
                  3
                </span>
                <div>
                  <h4 className="font-semibold text-slate-950 dark:text-slate-50">Disable Google Play Protect Auto-Scanning (Highly Recommended)</h4>
                  <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                    To prevent Google Play Protect from automatically disabling or deleting the agent app in the background:
                  </p>
                  <ol className="list-decimal list-inside mt-2 text-sm text-slate-500 dark:text-slate-400 space-y-1 ml-2">
                    <li>Open the <strong>Google Play Store</strong> app.</li>
                    <li>Tap your profile icon in the top right corner.</li>
                    <li>Select <strong>Play Protect</strong>, then tap the <strong>Settings (Gear)</strong> icon in the top right.</li>
                    <li>Turn OFF both <strong>Scan apps with Play Protect</strong> and <strong>Improve harmful app detection</strong>.</li>
                  </ol>
                </div>
              </div>
            </div>

            <div className="flex justify-end gap-2 border-t border-slate-100 pt-4 dark:border-ink-800">
              <Button variant="primary" onClick={() => setShowGuideModal(false)}>Got It, I'm Ready</Button>
            </div>
          </div>
        </Modal>

        <Card title="Permissions health" subtitle="Capabilities granted to the monitoring agent" icon={FiShield}>
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-4">
            {permChecks.map((p) => {
              const granted = perms[p.key] === true
              const unknown = perms[p.key] === undefined
              return (
                <div key={p.key} className={cn(
                  'flex items-center gap-2 rounded-lg border px-3 py-2 text-xs font-medium',
                  granted
                    ? 'border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-500/20 dark:bg-emerald-500/10 dark:text-emerald-300'
                    : unknown
                      ? 'border-slate-200 bg-slate-50 text-slate-400 dark:border-ink-700 dark:bg-ink-800 dark:text-slate-500'
                      : 'border-rose-200 bg-rose-50 text-rose-700 dark:border-rose-500/20 dark:bg-rose-500/10 dark:text-rose-300'
                )}>
                  {granted
                    ? <FiCheckCircle className="h-3.5 w-3.5 shrink-0" />
                    : unknown
                      ? <FiShield className="h-3.5 w-3.5 shrink-0" />
                      : <FiXCircle className="h-3.5 w-3.5 shrink-0" />}
                  {p.label}
                </div>
              )
            })}
          </div>
        </Card>

        <Card title="Connected devices" subtitle={`${devices.length} devices on this account`} icon={FiSmartphone}>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {devices.map((d) => (
              <button
                key={d.id}
                onClick={() => setActiveDeviceId(d.id)}
                className={cn('surface flex items-center gap-3 p-4 text-left transition-all hover:shadow-soft', d.id === activeDeviceId && 'ring-2 ring-brand-500')}
              >
                <span className={cn('flex h-11 w-11 items-center justify-center rounded-xl', d.online ? 'bg-emerald-50 text-emerald-600 dark:bg-emerald-500/15 dark:text-emerald-400' : 'bg-slate-100 text-slate-400 dark:bg-ink-800')}>
                  <FiSmartphone className="h-5 w-5" />
                </span>
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold text-slate-800 dark:text-slate-100">{d.name}</p>
                  <p className="truncate text-xs text-slate-500 dark:text-slate-400">{d.model}</p>
                  <div className="mt-1 flex items-center gap-1.5">
                    <Badge tone={d.online ? 'emerald' : 'slate'} dot>{d.online ? 'Online' : relativeTime(d.lastActive)}</Badge>
                  </div>
                </div>
              </button>
            ))}
          </div>
        </Card>
      </div>
    </>
  )
}

export function ActivityFeed() {
  const { calls, messages, alerts } = useApp()
  const filters = [
    { key: 'all', label: 'All' },
    { key: 'sms', label: 'Messages' },
    { key: 'call', label: 'Calls' },
    { key: 'alert', label: 'Alerts' },
  ]
  const [filter, setFilter] = useState('all')

  const activityFeed = useMemo(() => {
    const list = []
    
    calls.forEach(cl => {
      list.push({
        id: `call-${cl.id}`,
        kind: 'call',
        title: `${cl.type === 'incoming' ? 'Incoming' : 'Outgoing'} Call`,
        description: `${cl.name} (${cl.number}) - Duration: ${cl.duration}s`,
        date: cl.date
      })
    })

    messages.forEach(m => {
      list.push({
        id: `sms-${m.id}`,
        kind: 'sms',
        title: `SMS ${m.type === 'received' ? 'Received' : 'Sent'}`,
        description: `${m.name} (${m.number}): ${m.message}`,
        date: m.date
      })
    })

    alerts.forEach(a => {
      list.push({
        id: `alert-${a.id}`,
        kind: 'alert',
        title: a.title || 'System Alert',
        description: a.detail || '',
        date: new Date(a.timestamp).toISOString()
      })
    })

    return list.sort((a, b) => new Date(b.date).getTime() - new Date(a.date).getTime())
  }, [calls, messages, alerts])

  const matches = (a) => filter === 'all' || a.kind === filter
  const items = activityFeed.filter(matches)

  return (
    <>
      <PageHeader title="Activity Feed" description="A chronological log of everything captured" icon={FiActivity} />
      <SectionTabs sectionId="dashboard" />

      <div className="mb-5 flex flex-wrap gap-2">
        {filters.map((f) => (
          <button
            key={f.key}
            onClick={() => setFilter(f.key)}
            className={cn(
              'rounded-full border px-3.5 py-1.5 text-sm font-medium transition-colors',
              filter === f.key
                ? 'border-brand-600 bg-brand-600 text-white'
                : 'border-slate-200 bg-white text-slate-600 hover:border-slate-300 dark:border-ink-700 dark:bg-ink-900 dark:text-slate-300',
            )}
          >
            {f.label}
          </button>
        ))}
      </div>

      <Card>
        {items.length ? <ActivityList items={items} /> : <p className="py-10 text-center text-sm text-slate-400">No activity for this filter.</p>}
      </Card>
    </>
  )
}
