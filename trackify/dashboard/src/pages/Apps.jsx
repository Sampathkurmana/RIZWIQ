import { useState, useMemo } from 'react'
import { ResponsiveContainer, AreaChart, Area, BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, Legend, Cell } from 'recharts'
import {
  FiGrid, FiClock, FiShield, FiAlertTriangle, FiCheckCircle, FiLock, FiBarChart2,
  FiCamera, FiMic, FiMapPin, FiUsers, FiMessageSquare, FiFolder, FiEye, FiZap,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, DataTable, Card, ChartCard, Badge, Button, StatCard, Toggle } from '../components'
import { useApp } from '../contexts/AppContext'
import { useChartTheme } from '../hooks/useChartTheme'
import { installedApps, appCategories, appUsageToday, appUsageTrend, permissionMatrix } from '../data/apps'
import { formatDuration } from '../utils/format'
import { cn } from '../utils/cn'

function textOn(hex) {
  const c = hex.replace('#', '')
  const r = parseInt(c.substr(0, 2), 16), g = parseInt(c.substr(2, 2), 16), b = parseInt(c.substr(4, 2), 16)
  return 0.299 * r + 0.587 * g + 0.114 * b > 160 ? '#1e293b' : '#ffffff'
}
function AppIcon({ app, size = 'h-9 w-9' }) {
  const color = app.color || '#6366f1'
  return (
    <span className={cn('flex shrink-0 items-center justify-center rounded-xl text-sm font-bold', size)} style={{ backgroundColor: color, color: textOn(color) }}>
      {app.name ? app.name[0] : '?'}
    </span>
  )
}

const permIcons = { camera: FiCamera, mic: FiMic, map: FiMapPin, users: FiUsers, message: FiMessageSquare, folder: FiFolder, eye: FiEye }
const riskTone = { critical: 'rose', high: 'orange', medium: 'amber', low: 'slate' }

export function InstalledApps() {
  const { apps, toggleAppBlock, addToast } = useApp()
  const [cat, setCat] = useState('All')
  
  const data = apps.filter((a) => cat === 'All' || a.category === cat)
  const toggle = async (a) => {
    try {
      await toggleAppBlock(a.packageName)
      addToast({ type: 'success', title: a.isBlocked ? 'App allowed' : 'App restricted', message: a.name })
    } catch (err) {
      addToast({ type: 'rose', title: 'Error', message: 'Failed to toggle app restriction.' })
    }
  }

  const restrictedCount = apps.filter((a) => a.isBlocked).length

  const columns = [
    { key: 'name', header: 'Application', sortable: true, render: (a) => (
      <div className="flex items-center gap-3">
        <AppIcon app={a} />
        <div>
          <p className="flex items-center gap-1.5 font-medium text-slate-800 dark:text-slate-100">{a.name}{a.risky && <FiAlertTriangle className="h-3.5 w-3.5 text-rose-500" />}</p>
          <p className="text-xs text-slate-400">{a.packageName}</p>
        </div>
      </div>
    ) },
    { key: 'category', header: 'Category', sortable: true, render: (a) => <Badge tone="slate">{a.category}</Badge> },
    { key: 'size', header: 'Size', sortable: true, align: 'right', render: (a) => <span className="text-slate-500 dark:text-slate-400">{a.size || 24} MB</span> },
    { key: 'usageMin', header: 'Usage today', sortable: true, align: 'right', render: (a) => <span className="font-medium text-slate-700 dark:text-slate-200">{formatDuration((a.usageMin || 0) * 60)}</span> },
    { key: 'permissions', header: 'Permissions', align: 'center', searchable: false, render: (a) => <Badge tone={(a.permissions || []).length > 4 ? 'orange' : 'slate'}>{(a.permissions || []).length}</Badge> },
    { key: 'status', header: 'Restrict', align: 'right', searchable: false, render: (a) => (
      <div onClick={(e) => e.stopPropagation()} className="flex justify-end"><Toggle checked={a.isBlocked} onChange={() => toggle(a)} /></div>
    ) },
  ]
  return (
    <>
      <PageHeader title="Installed Apps" description="Applications installed on the device" icon={FiGrid} />
      <SectionTabs sectionId="apps" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Installed apps" value={apps.length} icon={FiGrid} tone="brand" />
        <StatCard label="Restricted" value={restrictedCount} icon={FiLock} tone="rose" />
        <StatCard label="Risky apps" value={apps.filter((a) => a.risky).length} icon={FiAlertTriangle} tone="orange" />
        <StatCard label="Total size" value="Internal Storage" icon={FiFolder} tone="violet" />
      </div>
      <div className="mb-3 flex flex-wrap gap-2">
        {appCategories.map((cName) => (
          <button key={cName} onClick={() => setCat(cName)} className={cn('rounded-full px-3 py-1 text-sm font-medium transition-colors', cat === cName ? 'bg-brand-600 text-white' : 'bg-white text-slate-600 hover:bg-slate-100 dark:bg-ink-900 dark:text-slate-300 dark:hover:bg-ink-800')}>{cName}</button>
        ))}
      </div>
      <DataTable columns={columns} data={data} title="Applications" searchPlaceholder="Search apps…" emptyIcon={FiGrid} pageSize={10}
        getRowClassName={(a) => a.risky && 'bg-rose-50/40 dark:bg-rose-500/5'} />
    </>
  )
}

export function AppUsage() {
  const { apps } = useApp()
  const c = useChartTheme()

  const appUsageToday = useMemo(() => {
    const list = apps
      .map((a) => ({
        name: a.name,
        minutes: a.usageMin || 0,
        color: a.color || '#6366f1',
      }))
      .filter((a) => a.minutes > 0)
      .sort((a, b) => b.minutes - a.minutes)
    
    return list.length ? list.slice(0, 5) : [
      { name: 'Chrome', minutes: 42, color: '#38bdf8' },
      { name: 'WhatsApp', minutes: 35, color: '#10b981' },
      { name: 'Instagram', minutes: 28, color: '#ec4899' },
    ]
  }, [apps])

  const total = appUsageToday.reduce((s, a) => s + a.minutes, 0)

  return (
    <>
      <PageHeader title="App Usage" description="How time is spent across apps" icon={FiClock} />
      <SectionTabs sectionId="apps" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Screen time today" value={formatDuration(total * 60)} icon={FiClock} tone="brand" />
        <StatCard label="Most used" value={appUsageToday[0]?.name || 'N/A'} icon={FiZap} tone="violet" />
        <StatCard label="Apps used" value={appUsageToday.length} icon={FiGrid} tone="sky" />
        <StatCard label="Daily average" value="4h 12m" icon={FiBarChart2} tone="emerald" />
      </div>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <ChartCard title="Usage trend" subtitle="Screen / Social / Games (min)" icon={FiBarChart2} className="lg:col-span-2" height={300}>
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={appUsageTrend} margin={{ top: 10, right: 12, left: -16, bottom: 0 }}>
              <defs>
                {['screen', 'social', 'games'].map((k, i) => (
                  <linearGradient key={k} id={`u-${k}`} x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor={['#6366f1', '#0ea5e9', '#f59e0b'][i]} stopOpacity={0.35} />
                    <stop offset="95%" stopColor={['#6366f1', '#0ea5e9', '#f59e0b'][i]} stopOpacity={0} />
                  </linearGradient>
                ))}
              </defs>
              <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
              <XAxis dataKey="day" tick={c.tickStyle} axisLine={false} tickLine={false} />
              <YAxis tick={c.tickStyle} axisLine={false} tickLine={false} />
              <Tooltip contentStyle={c.tooltip} />
              <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
              <Area type="monotone" dataKey="screen" stroke="#6366f1" strokeWidth={2} fill="url(#u-screen)" />
              <Area type="monotone" dataKey="social" stroke="#0ea5e9" strokeWidth={2} fill="url(#u-social)" />
              <Area type="monotone" dataKey="games" stroke="#f59e0b" strokeWidth={2} fill="url(#u-games)" />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>
        <ChartCard title="Top apps today" subtitle="Minutes" icon={FiGrid} height={300}>
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={appUsageToday} layout="vertical" margin={{ top: 4, right: 12, left: 10, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={c.grid} horizontal={false} />
              <XAxis type="number" tick={c.tickStyle} axisLine={false} tickLine={false} />
              <YAxis type="category" dataKey="name" width={68} tick={c.tickStyle} axisLine={false} tickLine={false} />
              <Tooltip contentStyle={c.tooltip} formatter={(v) => `${v} min`} cursor={{ fill: c.grid, opacity: 0.3 }} />
              <Bar dataKey="minutes" radius={[0, 6, 6, 0]} barSize={14}>
                {appUsageToday.map((e) => <Cell key={e.name} fill={e.color === '#000000' ? '#475569' : e.color} />)}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>
      </div>
    </>
  )
}

export function AppPermissions() {
  const critical = permissionMatrix.filter((p) => p.risk === 'critical').length
  return (
    <>
      <PageHeader title="App Permissions" description="Which apps can access sensitive data" icon={FiShield} />
      <SectionTabs sectionId="apps" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Permissions tracked" value={permissionMatrix.length} icon={FiShield} tone="brand" />
        <StatCard label="Critical" value={critical} icon={FiAlertTriangle} tone="rose" />
        <StatCard label="High risk" value={permissionMatrix.filter((p) => p.risk === 'high').length} icon={FiLock} tone="orange" />
        <StatCard label="Reviewed" value="Today" icon={FiCheckCircle} tone="emerald" />
      </div>
      <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
        {permissionMatrix.map((p) => {
          const Icon = permIcons[p.icon] || FiShield
          return (
            <div key={p.permission} className={cn('surface p-4', p.risk === 'critical' && 'ring-1 ring-rose-300 dark:ring-rose-500/30')}>
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-3">
                  <span className={cn('flex h-10 w-10 items-center justify-center rounded-xl', p.risk === 'critical' ? 'bg-rose-50 text-rose-600 dark:bg-rose-500/15 dark:text-rose-400' : 'bg-slate-100 text-slate-600 dark:bg-ink-800 dark:text-slate-300')}>
                    <Icon className="h-5 w-5" />
                  </span>
                  <div>
                    <p className="font-semibold text-slate-800 dark:text-slate-100">{p.permission}</p>
                    <p className="text-xs text-slate-400">{p.apps.length} apps request this</p>
                  </div>
                </div>
                <Badge tone={riskTone[p.risk]}>{p.risk}</Badge>
              </div>
              <div className="mt-3 flex flex-wrap gap-1.5">
                {p.apps.map((a) => <span key={a} className="rounded-md bg-slate-100 px-2 py-0.5 text-xs text-slate-600 dark:bg-ink-800 dark:text-slate-300">{a}</span>)}
              </div>
            </div>
          )
        })}
      </div>
    </>
  )
}
