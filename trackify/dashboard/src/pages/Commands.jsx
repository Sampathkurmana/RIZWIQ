import { useState } from 'react'
import {
  FiTerminal, FiSend, FiMapPin, FiBell, FiLock, FiCamera, FiMic, FiCpu, FiTrash2,
  FiClock, FiCheckCircle, FiAlertTriangle, FiZap, FiSmartphone,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, DataTable, Card, Badge, Button, StatCard } from '../components'
import { useApp } from '../contexts/AppContext'
import { getDevice, devices as mockDevices } from '../data/devices'
import { availableCommands, commandHistory, commandStatusMeta } from '../data/commands'
import { relativeTime, formatDateTime } from '../utils/format'
import { cn } from '../utils/cn'

const cmdIcon = { map: FiMapPin, bell: FiBell, lock: FiLock, camera: FiCamera, mic: FiMic, cpu: FiCpu, trash: FiTrash2 }

export function SendCommand() {
  const { activeDeviceId, devices: realDevices, addToast } = useApp()
  
  const devicesList = realDevices.length > 0 ? realDevices : mockDevices
  const device = devicesList.find(d => d.id === activeDeviceId) || devicesList[0] || {
    id: activeDeviceId,
    name: 'Loading device...',
    phone: 'N/A'
  }

  const [selected, setSelected] = useState(availableCommands[0])
  const [sent, setSent] = useState([])
  const send = () => {
    addToast({ type: selected.danger ? 'warning' : 'success', title: 'Command sent', message: `${selected.code} → ${device.name}` })
    setSent((s) => [{ id: Date.now(), code: selected.code, name: selected.name, at: new Date().toISOString() }, ...s].slice(0, 5))
  }
  return (
    <>
      <PageHeader title="Send Command" description="Control the device by SMS command" icon={FiSend} />
      <SectionTabs sectionId="commands" />
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <div className="lg:col-span-2">
          <Card title="Choose a command" icon={FiTerminal}>
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              {availableCommands.map((cmd) => {
                const Icon = cmdIcon[cmd.icon] || FiZap
                const isSel = selected.id === cmd.id
                return (
                  <button key={cmd.id} onClick={() => setSelected(cmd)} className={cn('flex items-center gap-3 rounded-xl border p-3 text-left transition-all', isSel ? 'border-brand-500 ring-1 ring-brand-500' : 'border-slate-100 hover:border-slate-300 dark:border-ink-800', cmd.danger && !isSel && 'border-rose-200 dark:border-rose-500/30')}>
                    <span className={cn('flex h-10 w-10 items-center justify-center rounded-lg', cmd.danger ? 'bg-rose-50 text-rose-600 dark:bg-rose-500/15 dark:text-rose-400' : 'bg-brand-50 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300')}><Icon className="h-5 w-5" /></span>
                    <div className="min-w-0"><p className="truncate text-sm font-semibold text-slate-800 dark:text-slate-100">{cmd.name}</p><p className="truncate text-xs text-slate-400">{cmd.description}</p></div>
                  </button>
                )
              })}
            </div>
          </Card>
        </div>
        <div className="space-y-4">
          <Card title="Compose" icon={FiSend}>
            <div className="space-y-3 text-sm">
              <div>
                <p className="mb-1 text-xs font-medium text-slate-400">Target device</p>
                <div className="flex items-center gap-2 rounded-lg border border-slate-200 px-3 py-2 dark:border-ink-700"><FiSmartphone className="h-4 w-4 text-brand-500" /><span className="font-medium text-slate-800 dark:text-slate-100">{device.name}</span></div>
              </div>
              <div>
                <p className="mb-1 text-xs font-medium text-slate-400">SMS command</p>
                <code className="block rounded-lg bg-slate-900 px-3 py-2.5 font-mono text-sm text-emerald-400 dark:bg-black">{selected.code}</code>
              </div>
              <p className="text-xs text-slate-400">This message would be sent silently to {device.phone}.</p>
              <Button className="w-full" variant={selected.danger ? 'danger' : 'primary'} icon={FiSend} onClick={send}>Send command</Button>
            </div>
          </Card>
          {sent.length > 0 && (
            <Card title="Just sent" icon={FiClock}>
              <div className="space-y-2">
                {sent.map((s) => (
                  <div key={s.id} className="flex items-center gap-2 text-sm">
                    <FiCheckCircle className="h-4 w-4 text-emerald-500" />
                    <span className="font-mono text-xs text-slate-600 dark:text-slate-300">{s.code}</span>
                    <span className="ml-auto text-xs text-slate-400">just now</span>
                  </div>
                ))}
              </div>
            </Card>
          )}
        </div>
      </div>
    </>
  )
}

export function CommandHistory() {
  const columns = [
    { key: 'command', header: 'Command', sortable: true, render: (h) => (
      <div className="flex items-center gap-2.5">
        <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-slate-100 text-slate-500 dark:bg-ink-800 dark:text-slate-300"><FiTerminal className="h-4 w-4" /></span>
        <div><p className="font-medium text-slate-800 dark:text-slate-100">{h.command}</p><p className="font-mono text-xs text-slate-400">{h.code}</p></div>
      </div>
    ) },
    { key: 'response', header: 'Response', render: (h) => <span className="line-clamp-1 max-w-md text-slate-500 dark:text-slate-400">{h.response}</span> },
    { key: 'status', header: 'Status', render: (h) => {
      const m = commandStatusMeta[h.status]
      const Icon = h.status === 'failed' ? FiAlertTriangle : h.status === 'pending' ? FiClock : FiCheckCircle
      return <Badge tone={m.tone} icon={Icon}>{m.label}</Badge>
    } },
    { key: 'sentAt', header: 'Sent', align: 'right', sortable: true, sortValue: (h) => new Date(h.sentAt).getTime(), render: (h) => <span className="whitespace-nowrap text-slate-500 dark:text-slate-400" title={formatDateTime(h.sentAt)}>{relativeTime(h.sentAt)}</span> },
  ]
  return (
    <>
      <PageHeader title="Command History" description="Log of commands sent to devices" icon={FiClock} />
      <SectionTabs sectionId="commands" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Total sent" value={commandHistory.length} icon={FiTerminal} tone="brand" />
        <StatCard label="Delivered" value={commandHistory.filter((h) => h.status === 'delivered').length} icon={FiCheckCircle} tone="emerald" />
        <StatCard label="Pending" value={commandHistory.filter((h) => h.status === 'pending').length} icon={FiClock} tone="amber" />
        <StatCard label="Failed" value={commandHistory.filter((h) => h.status === 'failed').length} icon={FiAlertTriangle} tone="rose" />
      </div>
      <DataTable columns={columns} data={commandHistory} title="Sent commands" searchPlaceholder="Search commands…" emptyIcon={FiTerminal} />
    </>
  )
}
