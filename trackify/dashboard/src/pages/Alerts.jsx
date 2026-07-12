import { useState } from 'react'
import {
  FiBell, FiAlertOctagon, FiAlertTriangle, FiInfo, FiBattery, FiWifiOff, FiMessageSquare,
  FiSettings, FiPlus, FiX, FiSliders, FiSmartphone, FiCheckCircle,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, DataTable, Card, Badge, Button, StatCard, Modal, Toggle } from '../components'
import { useApp } from '../contexts/AppContext'
import { alerts as mockAlerts, alertSettings, alertTypeMeta } from '../data/alerts'
import { devices as mockDevices } from '../data/devices'
import { relativeTime } from '../utils/format'
import { cn } from '../utils/cn'

const sevMeta = {
  critical: { icon: FiAlertOctagon, tone: 'rose' },
  warning: { icon: FiAlertTriangle, tone: 'amber' },
  info: { icon: FiInfo, tone: 'sky' },
}
const channelTone = { push: 'brand', email: 'sky', sms: 'violet' }

function AlertSettingsModal({ open, onClose }) {
  const { addToast } = useApp()
  const [settings, setSettings] = useState(alertSettings)
  const toggle = (id) => setSettings((s) => s.map((x) => (x.id === id ? { ...x, enabled: !x.enabled } : x)))
  return (
    <Modal open={open} onClose={onClose} title="Alert settings" description="Choose which alerts to receive and how" icon={FiSettings} size="lg"
      footer={<><Button variant="secondary" onClick={onClose}>Cancel</Button><Button onClick={() => { addToast({ type: 'success', title: 'Saved', message: 'Alert preferences updated (demo).' }); onClose() }}>Save changes</Button></>}>
      <div className="space-y-1">
        {settings.map((s) => (
          <div key={s.id} className="flex items-center justify-between gap-4 rounded-lg p-2.5 hover:bg-slate-50 dark:hover:bg-ink-800/50">
            <div className="min-w-0">
              <div className="flex items-center gap-2"><p className="text-sm font-medium text-slate-800 dark:text-slate-100">{s.label}</p><Badge tone={channelTone[s.channel]}>{s.channel}</Badge></div>
              <p className="text-xs text-slate-400">{s.description}</p>
            </div>
            <Toggle checked={s.enabled} onChange={() => toggle(s.id)} />
          </div>
        ))}
      </div>
    </Modal>
  )
}

function AlertHistoryTable({ data, title }) {
  const columns = [
    { key: 'severity', header: 'Severity', sortable: true, render: (a) => {
      const m = sevMeta[a.severity] || sevMeta.info
      return <Badge tone={m.tone} icon={m.icon}>{a.severity}</Badge>
    } },
    { key: 'title', header: 'Alert', render: (a) => (
      <div className="min-w-0">
        <p className={cn('truncate font-medium text-slate-800 dark:text-slate-100', !a.read && 'flex items-center gap-1.5')}>
          {!a.read && <span className="h-1.5 w-1.5 rounded-full bg-brand-500" />}
          {a.title}
        </p>
        <p className="truncate text-xs text-slate-400">{a.detail || a.message}</p>
      </div>
    ) },
    { key: 'type', header: 'Type', sortable: true, render: (a) => <Badge tone={alertTypeMeta[a.type]?.tone || 'slate'}>{alertTypeMeta[a.type]?.label || a.type}</Badge> },
    { key: 'date', header: 'When', align: 'right', sortable: true, sortValue: (a) => a.timestamp || 0, render: (a) => <span className="whitespace-nowrap text-slate-500 dark:text-slate-400">{relativeTime(a.timestamp || a.date)}</span> },
  ]
  return <DataTable columns={columns} data={data} title={title} selectable searchPlaceholder="Search alerts…" emptyIcon={FiBell} emptyTitle="No alerts" emptyMessage="No alerts in this category." getRowClassName={(a) => !a.read && 'bg-brand-50/40 dark:bg-brand-500/5'} />
}

function AlertStats({ scoped }) {
  const { alerts } = useApp()
  return (
    <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
      <StatCard label="In this view" value={scoped.length} icon={FiBell} tone="brand" />
      <StatCard label="Unread" value={scoped.filter((a) => !a.read).length} icon={FiInfo} tone="sky" />
      <StatCard label="Critical" value={scoped.filter((a) => a.severity === 'critical').length} icon={FiAlertOctagon} tone="rose" />
      <StatCard label="All alerts" value={alerts.length} icon={FiBell} tone="violet" />
    </div>
  )
}

export function SmsAlerts() {
  const { alerts, addToast } = useApp()
  const [open, setOpen] = useState(false)
  const [keywords, setKeywords] = useState(['win', 'free', 'prize', 'click here', 'verify', 'urgent'])
  const [kw, setKw] = useState('')
  const scoped = alerts.filter((a) => a.type === 'sms' || a.type === 'app')
  const addKw = () => { if (kw.trim()) { setKeywords((k) => [...new Set([...k, kw.trim().toLowerCase()])]); addToast({ type: 'success', title: 'Keyword added', message: kw.trim() }); setKw('') } }
  return (
    <>
      <PageHeader title="SMS Alerts" description="Get notified about flagged messages and keywords" icon={FiMessageSquare}
        actions={<Button variant="secondary" icon={FiSettings} onClick={() => setOpen(true)}>Settings</Button>} />
      <SectionTabs sectionId="alerts" />
      <AlertStats scoped={scoped} />
      <Card title="Flagged keywords" subtitle="Trigger an alert when these appear in messages" icon={FiSliders} className="mb-4">
        <div className="mb-3 flex gap-2">
          <input value={kw} onChange={(e) => setKw(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && addKw()} placeholder="Add a keyword…" className="focus-ring h-9 flex-1 rounded-lg border border-slate-200 bg-white px-3 text-sm dark:border-ink-700 dark:bg-ink-800 dark:text-slate-200" />
          <Button icon={FiPlus} onClick={addKw}>Add</Button>
        </div>
        <div className="flex flex-wrap gap-2">
          {keywords.map((k) => (
            <span key={k} className="inline-flex items-center gap-1.5 rounded-full bg-rose-50 px-3 py-1 text-sm font-medium text-rose-600 dark:bg-rose-500/15 dark:text-rose-400">
              {k}
              <button onClick={() => setKeywords((list) => list.filter((x) => x !== k))} aria-label={`Remove ${k}`}><FiX className="h-3.5 w-3.5" /></button>
            </span>
          ))}
        </div>
      </Card>
      <AlertHistoryTable data={scoped} title="Message alerts" />
      <AlertSettingsModal open={open} onClose={() => setOpen(false)} />
    </>
  )
}

export function BatteryAlerts() {
  const { alerts, devices, addToast } = useApp()
  const [open, setOpen] = useState(false)
  const [threshold, setThreshold] = useState(15)
  const scoped = alerts.filter((a) => a.type === 'battery')
  return (
    <>
      <PageHeader title="Battery Alerts" description="Get notified when battery runs low" icon={FiBattery}
        actions={<Button variant="secondary" icon={FiSettings} onClick={() => setOpen(true)}>Settings</Button>} />
      <SectionTabs sectionId="alerts" />
      <AlertStats scoped={scoped} />
      <div className="mb-4 grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card title="Low-battery threshold" icon={FiSliders}>
          <p className="mb-3 text-sm text-slate-500 dark:text-slate-400">Alert me when battery drops below <span className="font-semibold text-slate-800 dark:text-slate-100">{threshold}%</span></p>
          <input type="range" min="5" max="50" step="5" value={threshold} onChange={(e) => setThreshold(+e.target.value)} className="w-full accent-brand-600" />
          <Button variant="soft" className="mt-3 w-full" onClick={() => addToast({ type: 'success', title: 'Saved', message: `Threshold set to ${threshold}%` })}>Save</Button>
        </Card>
        <Card title="Device battery" icon={FiBattery} className="lg:col-span-2">
          <div className="space-y-3">
            {devices.map((d) => (
              <div key={d.id} className="flex items-center gap-3">
                <FiSmartphone className="h-4 w-4 text-slate-400" />
                <span className="w-40 truncate text-sm font-medium text-slate-700 dark:text-slate-200">{d.name}</span>
                <div className="h-2.5 flex-1 overflow-hidden rounded-full bg-slate-100 dark:bg-ink-800"><div className={cn('h-full rounded-full', d.batteryLevel < 20 ? 'bg-rose-500' : d.batteryLevel < 50 ? 'bg-amber-500' : 'bg-emerald-500')} style={{ width: `${d.batteryLevel || 50}%` }} /></div>
                <span className="w-10 text-right text-sm font-semibold text-slate-700 dark:text-slate-200">{d.batteryLevel || 50}%</span>
              </div>
            ))}
          </div>
        </Card>
      </div>
      <AlertHistoryTable data={scoped} title="Battery alerts" />
      <AlertSettingsModal open={open} onClose={() => setOpen(false)} />
    </>
  )
}

export function DeviceOfflineAlerts() {
  const { alerts, devices } = useApp()
  const [open, setOpen] = useState(false)
  const scoped = alerts.filter((a) => a.type === 'offline')
  return (
    <>
      <PageHeader title="Device Offline Alerts" description="Know when a device goes offline" icon={FiWifiOff}
        actions={<Button variant="secondary" icon={FiSettings} onClick={() => setOpen(true)}>Settings</Button>} />
      <SectionTabs sectionId="alerts" />
      <AlertStats scoped={scoped} />
      <Card title="Device connectivity" icon={FiSmartphone} className="mb-4">
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
          {devices.map((d) => (
            <div key={d.id} className="surface flex items-center gap-3 p-3">
              <span className={cn('flex h-10 w-10 items-center justify-center rounded-xl', d.online ? 'bg-emerald-50 text-emerald-600 dark:bg-emerald-500/15 dark:text-emerald-400' : 'bg-rose-50 text-rose-600 dark:bg-rose-500/15 dark:text-rose-400')}>{d.online ? <FiCheckCircle className="h-5 w-5" /> : <FiWifiOff className="h-5 w-5" />}</span>
              <div className="min-w-0"><p className="truncate text-sm font-semibold text-slate-800 dark:text-slate-100">{d.name}</p><p className="text-xs text-slate-400">{d.online ? 'Online now' : `Offline · ${relativeTime(d.lastActive)}`}</p></div>
            </div>
          ))}
        </div>
      </Card>
      <AlertHistoryTable data={scoped} title="Offline alerts" />
      <AlertSettingsModal open={open} onClose={() => setOpen(false)} />
    </>
  )
}
