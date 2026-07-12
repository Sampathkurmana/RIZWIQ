import { useState } from 'react'
import { ResponsiveContainer, BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, Cell, ReferenceLine } from 'recharts'
import {
  FiLock, FiGlobe, FiClock, FiCalendar, FiPlus, FiTrash2, FiSmartphone, FiSlash,
  FiShield, FiCheckCircle, FiMoon, FiAlertTriangle,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, Card, ChartCard, Badge, Button, StatCard, Toggle, SearchBar } from '../components'
import { useApp } from '../contexts/AppContext'
import { useChartTheme } from '../hooks/useChartTheme'
import { screenTimeTrend } from '../data/analytics'
import { cn } from '../utils/cn'

function textOn(hex) {
  const c = hex.replace('#', '')
  const r = parseInt(c.substr(0, 2), 16), g = parseInt(c.substr(2, 2), 16), b = parseInt(c.substr(4, 2), 16)
  return 0.299 * r + 0.587 * g + 0.114 * b > 160 ? '#1e293b' : '#ffffff'
}

export function AppRestrictions() {
  const { apps, toggleAppBlock } = useApp()
  const blockedAppsList = apps.filter(a => a.isBlocked)
  const allowedAppsList = apps.filter(a => !a.isBlocked)

  return (
    <>
      <PageHeader title="App Restrictions" description="Block or limit access to specific apps" icon={FiSmartphone} />
      <SectionTabs sectionId="restrictions" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Apps" value={apps.length} icon={FiSmartphone} tone="brand" />
        <StatCard label="Blocked" value={blockedAppsList.length} icon={FiLock} tone="rose" />
        <StatCard label="Allowed" value={allowedAppsList.length} icon={FiCheckCircle} tone="emerald" />
        <StatCard label="Live Sync" value="Firestore" icon={FiShield} tone="emerald" />
      </div>
      <Card title="Applications" icon={FiSmartphone}>
        {apps.length ? (
          <div className="space-y-1">
            {apps.map((a) => (
              <div key={a.packageName} className="flex items-center gap-3 rounded-lg p-2.5 transition-colors hover:bg-slate-50 dark:hover:bg-ink-800/50">
                <span className="flex h-9 w-9 items-center justify-center rounded-lg text-sm font-bold bg-brand-500 text-white">{a.name[0] || 'A'}</span>
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-medium text-slate-800 dark:text-slate-100">{a.name}</p>
                  <p className="text-xs text-slate-400">{a.packageName} · {a.category}</p>
                </div>
                {a.isBlocked && <Badge tone="rose" icon={FiSlash}>Blocked</Badge>}
                <Toggle checked={a.isBlocked} onChange={() => toggleAppBlock(a.packageName)} />
              </div>
            ))}
          </div>
        ) : (
          <div className="py-8 text-center text-slate-400 dark:text-slate-500">No applications fetched yet.</div>
        )}
      </Card>
    </>
  )
}

export function WebsiteRestrictions() {
  const { addToast } = useApp()
  const [sites, setSites] = useState([
    { id: 1, url: 'free-stream-hd.ru', category: 'Flagged', blocked: true },
    { id: 2, url: 'tiktok.com', category: 'Social', blocked: true },
    { id: 3, url: 'reddit.com', category: 'Social', blocked: false },
    { id: 4, url: 'twitch.tv', category: 'Entertainment', blocked: false },
  ])
  const [cats, setCats] = useState([
    { id: 'adult', label: 'Adult content', blocked: true },
    { id: 'gambling', label: 'Gambling', blocked: true },
    { id: 'violence', label: 'Violence', blocked: true },
    { id: 'social', label: 'Social networks', blocked: false },
    { id: 'gaming', label: 'Online gaming', blocked: false },
  ])
  const [input, setInput] = useState('')
  const addSite = () => {
    if (!input.trim()) return
    setSites((s) => [{ id: Date.now(), url: input.trim(), category: 'Custom', blocked: true }, ...s])
    addToast({ type: 'success', title: 'Website blocked', message: input.trim() })
    setInput('')
  }
  return (
    <>
      <PageHeader title="Website Restrictions" description="Block websites and content categories" icon={FiGlobe} />
      <SectionTabs sectionId="restrictions" />
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card title="Blocked websites" icon={FiSlash} className="lg:col-span-2">
          <div className="mb-3 flex gap-2">
            <div className="flex-1"><SearchBar value={input} onChange={setInput} placeholder="Enter a website to block…" /></div>
            <Button icon={FiPlus} onClick={addSite}>Add</Button>
          </div>
          <div className="space-y-1.5">
            {sites.map((s) => (
              <div key={s.id} className="flex items-center gap-3 rounded-lg border border-slate-100 p-2.5 dark:border-ink-800">
                <span className={cn('flex h-9 w-9 items-center justify-center rounded-lg', s.blocked ? 'bg-rose-50 text-rose-500 dark:bg-rose-500/15' : 'bg-slate-100 text-slate-400 dark:bg-ink-800')}><FiGlobe className="h-4 w-4" /></span>
                <div className="min-w-0 flex-1"><p className="truncate text-sm font-medium text-slate-800 dark:text-slate-100">{s.url}</p><p className="text-xs text-slate-400">{s.category}</p></div>
                <Toggle checked={s.blocked} onChange={() => setSites((list) => list.map((x) => x.id === s.id ? { ...x, blocked: !x.blocked } : x))} />
                <button onClick={() => setSites((list) => list.filter((x) => x.id !== s.id))} className="rounded-md p-1.5 text-slate-400 hover:bg-slate-100 hover:text-rose-500 dark:hover:bg-ink-800" aria-label="Remove"><FiTrash2 className="h-4 w-4" /></button>
              </div>
            ))}
          </div>
        </Card>
        <Card title="Content categories" icon={FiShield}>
          <div className="space-y-3">
            {cats.map((c) => (
              <Toggle key={c.id} label={c.label} checked={c.blocked} onChange={() => setCats((list) => list.map((x) => x.id === c.id ? { ...x, blocked: !x.blocked } : x))} />
            ))}
          </div>
        </Card>
      </div>
    </>
  )
}

export function ScheduleRestrictions() {
  const { addToast } = useApp()
  const days = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
  const [rules, setRules] = useState([
    { id: 1, name: 'School hours', days: ['Mon', 'Tue', 'Wed', 'Thu', 'Fri'], from: '08:00', to: '15:00', action: 'Block all except education', enabled: true },
    { id: 2, name: 'Bedtime', days: days, from: '22:00', to: '06:30', action: 'Lock device', enabled: true },
    { id: 3, name: 'Homework time', days: ['Mon', 'Tue', 'Wed', 'Thu'], from: '17:00', to: '18:30', action: 'Block games & social', enabled: true },
    { id: 4, name: 'Dinner', days: days, from: '19:00', to: '19:45', action: 'Lock device', enabled: false },
  ])
  const toggle = (id) => setRules((r) => r.map((x) => x.id === id ? { ...x, enabled: !x.enabled } : x))
  // weekly grid: hours 0-23 → blocked if within any enabled rule for that day
  const isBlocked = (day, hour) => rules.some((r) => {
    if (!r.enabled || !r.days.includes(day)) return false
    const f = parseInt(r.from), t = parseInt(r.to)
    return f <= t ? hour >= f && hour < t : hour >= f || hour < t
  })
  return (
    <>
      <PageHeader title="Schedule Restrictions" description="Define when the device can be used" icon={FiCalendar}
        actions={<Button icon={FiPlus} onClick={() => addToast({ type: 'info', title: 'Add schedule', message: 'Creating schedules is disabled in this demo.' })}>Add rule</Button>} />
      <SectionTabs sectionId="restrictions" />
      <Card title="Weekly schedule" subtitle="Shaded blocks are restricted hours" icon={FiClock} className="mb-4">
        <div className="overflow-x-auto">
          <div className="min-w-[640px]">
            <div className="flex">
              <div className="w-12 shrink-0" />
              {Array.from({ length: 24 }).map((_, h) => <div key={h} className="flex-1 text-center text-[9px] text-slate-400">{h % 3 === 0 ? `${h}` : ''}</div>)}
            </div>
            {days.map((d) => (
              <div key={d} className="mt-1 flex items-center">
                <div className="w-12 shrink-0 text-xs font-medium text-slate-500 dark:text-slate-400">{d}</div>
                {Array.from({ length: 24 }).map((_, h) => (
                  <div key={h} className={cn('mx-px h-5 flex-1 rounded-sm', isBlocked(d, h) ? 'bg-brand-500/80' : 'bg-slate-100 dark:bg-ink-800')} title={`${d} ${h}:00 — ${isBlocked(d, h) ? 'Restricted' : 'Allowed'}`} />
                ))}
              </div>
            ))}
          </div>
        </div>
      </Card>
      <Card title="Restriction rules" icon={FiCalendar}>
        <div className="space-y-2">
          {rules.map((r) => (
            <div key={r.id} className="flex flex-col gap-2 rounded-xl border border-slate-100 p-3 dark:border-ink-800 sm:flex-row sm:items-center">
              <div className="flex-1">
                <div className="flex items-center gap-2"><p className="font-semibold text-slate-800 dark:text-slate-100">{r.name}</p><Badge tone="brand">{r.from}–{r.to}</Badge></div>
                <p className="mt-0.5 text-xs text-slate-400">{r.action} · {r.days.length === 7 ? 'Every day' : r.days.join(', ')}</p>
              </div>
              <Toggle checked={r.enabled} onChange={() => toggle(r.id)} />
            </div>
          ))}
        </div>
      </Card>
    </>
  )
}

export function ScreenTime() {
  const c = useChartTheme()
  const { addToast } = useApp()
  const [limits, setLimits] = useState([
    { id: 'social', label: 'Social', used: 142, limit: 60, color: '#0ea5e9' },
    { id: 'games', label: 'Games', used: 72, limit: 90, color: '#f59e0b' },
    { id: 'entertainment', label: 'Entertainment', used: 88, limit: 120, color: '#a855f7' },
    { id: 'education', label: 'Education', used: 46, limit: 0, color: '#22c55e' },
  ])
  const totalUsed = limits.reduce((s, l) => s + l.used, 0)
  return (
    <>
      <PageHeader title="Screen Time" description="Daily limits and downtime" icon={FiClock} />
      <SectionTabs sectionId="restrictions" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Screen time today" value={`${Math.floor(totalUsed / 60)}h ${totalUsed % 60}m`} icon={FiClock} tone="brand" />
        <StatCard label="Daily limit" value="6h 0m" icon={FiShield} tone="violet" />
        <StatCard label="Over limit" value={limits.filter((l) => l.limit && l.used > l.limit).length} icon={FiAlertTriangle} tone="rose" />
        <StatCard label="Downtime" value="22:00–06:30" icon={FiMoon} tone="indigo" />
      </div>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <ChartCard title="Screen time this week" subtitle="Daily minutes · limit 360" icon={FiClock} className="lg:col-span-2" height={300}>
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={screenTimeTrend} margin={{ top: 10, right: 12, left: -16, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
              <XAxis dataKey="day" tick={c.tickStyle} axisLine={false} tickLine={false} />
              <YAxis tick={c.tickStyle} axisLine={false} tickLine={false} />
              <Tooltip contentStyle={c.tooltip} formatter={(v) => `${v} min`} cursor={{ fill: c.grid, opacity: 0.3 }} />
              <ReferenceLine y={360} stroke="#f43f5e" strokeDasharray="4 4" />
              <Bar dataKey="minutes" radius={[6, 6, 0, 0]} barSize={26}>
                {screenTimeTrend.map((e) => <Cell key={e.day} fill={e.minutes > 360 ? '#f43f5e' : '#6366f1'} />)}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>
        <Card title="Category limits" subtitle="Daily" icon={FiShield}>
          <div className="space-y-4">
            {limits.map((l) => {
              const over = l.limit && l.used > l.limit
              const pct = l.limit ? Math.min(100, (l.used / l.limit) * 100) : 100
              return (
                <div key={l.id}>
                  <div className="mb-1 flex items-center justify-between text-sm">
                    <span className="font-medium text-slate-700 dark:text-slate-200">{l.label}</span>
                    <span className={cn(over ? 'font-semibold text-rose-500' : 'text-slate-400')}>{l.used}m{l.limit ? ` / ${l.limit}m` : ' · No limit'}</span>
                  </div>
                  <div className="h-2 overflow-hidden rounded-full bg-slate-100 dark:bg-ink-800">
                    <div className="h-full rounded-full" style={{ width: `${pct}%`, backgroundColor: over ? '#f43f5e' : l.color }} />
                  </div>
                </div>
              )
            })}
            <Button variant="soft" className="w-full" onClick={() => addToast({ type: 'success', title: 'Saved', message: 'Screen-time limits updated (demo).' })}>Save limits</Button>
          </div>
        </Card>
      </div>
    </>
  )
}
