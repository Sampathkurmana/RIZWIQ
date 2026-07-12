import { useMemo } from 'react'
import {
  ResponsiveContainer, BarChart, Bar, PieChart, Pie, Cell, XAxis, YAxis, CartesianGrid, Tooltip, Legend,
} from 'recharts'
import {
  FiPhone, FiPhoneIncoming, FiPhoneOutgoing, FiPhoneMissed, FiPhoneOff, FiClock,
  FiBarChart2, FiAlertTriangle, FiDownload, FiPhoneCall,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, DataTable, Card, ChartCard, Badge, Avatar, Button, StatCard } from '../components'
import { useApp } from '../contexts/AppContext'
import { useChartTheme } from '../hooks/useChartTheme'
import { calls as mockCalls, callStats as mockCallStats } from '../data/calls'
import { formatDuration, relativeTime, formatNumber } from '../utils/format'

const typeBadge = {
  incoming: { icon: FiPhoneIncoming, tone: 'emerald', label: 'Incoming' },
  outgoing: { icon: FiPhoneOutgoing, tone: 'sky', label: 'Outgoing' },
  missed: { icon: FiPhoneMissed, tone: 'rose', label: 'Missed' },
  rejected: { icon: FiPhoneOff, tone: 'slate', label: 'Rejected' },
}

function CallTypeBadge({ type }) {
  const m = typeBadge[type] || typeBadge.incoming
  return <Badge tone={m.tone} icon={m.icon}>{m.label}</Badge>
}

function CallLog({ variant, title, description, icon, tone }) {
  const { calls, blockNumber, addToast } = useApp()
  const data = variant === 'all' ? calls : calls.filter((c) => c.type === variant)
  const totalDuration = data.reduce((s, c) => s + c.duration, 0)
  const avg = data.length ? Math.round(totalDuration / data.filter((c) => c.duration > 0).length || 0) : 0
  const today = data.filter((c) => new Date(c.date).getTime() > Date.now() - 86_400_000).length

  const columns = [
    { key: 'type', header: 'Type', sortable: true, render: (r) => <CallTypeBadge type={r.type} />, width: '130px' },
    { key: 'name', header: 'Contact', sortable: true, render: (r) => (
      <div className="flex items-center gap-2.5">
        <Avatar name={r.name} size="sm" />
        <div className="min-w-0">
          <p className="flex items-center gap-1.5 truncate font-medium text-slate-800 dark:text-slate-100">
            {r.flagged && <FiAlertTriangle className="h-3.5 w-3.5 text-rose-500" />}{r.name}
          </p>
          <p className="truncate text-xs text-slate-400">{r.number}</p>
        </div>
      </div>
    ) },
    { key: 'duration', header: 'Duration', sortable: true, render: (r) => (r.duration ? <span className="font-medium text-slate-700 dark:text-slate-200">{formatDuration(r.duration)}</span> : <span className="text-slate-400">—</span>) },
    { key: 'address', header: 'Location', render: (r) => <span className="text-slate-500 dark:text-slate-400">{r.address}</span> },
    { key: 'date', header: 'Date', align: 'right', sortable: true, sortValue: (r) => new Date(r.date).getTime(), render: (r) => <span className="whitespace-nowrap text-slate-500 dark:text-slate-400">{relativeTime(r.date)}</span> },
    { key: 'action', header: 'Action', align: 'right', render: (r) => (
      <Button
        size="sm"
        variant="ghost"
        icon={FiPhoneOff}
        onClick={(e) => {
          e.stopPropagation()
          blockNumber(r.number, 'Incoming')
          addToast({ type: 'success', title: 'Number Blocked', message: `Blocked ${r.name || r.number}` })
        }}
      >
        Block
      </Button>
    ) },
  ]

  return (
    <>
      <PageHeader title={title} description={description} icon={icon}
        actions={<Button variant="secondary" icon={FiDownload} onClick={() => addToast({ type: 'success', title: 'Export started', message: 'Call log export will download shortly (demo).' })}>Export</Button>} />
      <SectionTabs sectionId="calls" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label={`${title}`} value={data.length} icon={icon} tone={tone} />
        <StatCard label="Total talk time" value={formatDuration(totalDuration)} icon={FiClock} tone="violet" />
        <StatCard label="Avg duration" value={avg ? formatDuration(avg) : '—'} icon={FiPhoneCall} tone="blue" />
        <StatCard label="Last 24 hours" value={today} icon={FiPhone} tone="amber" />
      </div>
      <DataTable columns={columns} data={data} title={`${title} log`} selectable searchPlaceholder="Search calls…" emptyIcon={icon}
        getRowClassName={(r) => r.flagged && 'bg-rose-50/40 dark:bg-rose-500/5'} />
    </>
  )
}

export const Incoming = () => <CallLog variant="incoming" title="Incoming Calls" description="Calls received on this device" icon={FiPhoneIncoming} tone="emerald" />
export const Outgoing = () => <CallLog variant="outgoing" title="Outgoing Calls" description="Calls made from this device" icon={FiPhoneOutgoing} tone="sky" />
export const Missed = () => <CallLog variant="missed" title="Missed Calls" description="Calls that were not answered" icon={FiPhoneMissed} tone="rose" />

export function CallStatistics() {
  const { calls: realCalls } = useApp()
  const c = useChartTheme()

  const calls = realCalls.length > 0 ? realCalls : mockCalls

  const stats = useMemo(() => {
    const incoming = calls.filter(cl => cl.type?.toLowerCase() === 'incoming').length
    const outgoing = calls.filter(cl => cl.type?.toLowerCase() === 'outgoing').length
    const missed = calls.filter(cl => cl.type?.toLowerCase() === 'missed').length
    const rejected = calls.filter(cl => cl.type?.toLowerCase() === 'rejected').length
    const total = calls.length

    const days = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat']
    const byDayMap = {}
    days.forEach(d => {
      byDayMap[d] = { day: d, incoming: 0, outgoing: 0, missed: 0 }
    })

    calls.forEach(cl => {
      const dateVal = new Date(cl.date)
      if (isNaN(dateVal.getTime())) return
      const dName = days[dateVal.getDay()]
      if (byDayMap[dName]) {
        const typeLower = cl.type?.toLowerCase()
        if (typeLower === 'incoming') byDayMap[dName].incoming++
        else if (typeLower === 'outgoing') byDayMap[dName].outgoing++
        else if (typeLower === 'missed') byDayMap[dName].missed++
      }
    })

    const byDay = Object.values(byDayMap)

    const contactsMap = {}
    calls.forEach(cl => {
      const key = cl.name || cl.number || 'Unknown'
      if (!contactsMap[key]) {
        contactsMap[key] = { name: key, calls: 0, minutes: 0 }
      }
      contactsMap[key].calls++
      contactsMap[key].minutes += Math.round((cl.duration || 0) / 60)
    })

    const topContacts = Object.values(contactsMap)
      .sort((a, b) => b.calls - a.calls)
      .slice(0, 5)

    return {
      total,
      incoming,
      outgoing,
      missed,
      rejected,
      byDay,
      topContacts
    }
  }, [calls])

  const typeData = [
    { name: 'Incoming', value: stats.incoming, color: '#22c55e' },
    { name: 'Outgoing', value: stats.outgoing, color: '#0ea5e9' },
    { name: 'Missed', value: stats.missed, color: '#f43f5e' },
    { name: 'Rejected', value: stats.rejected, color: '#94a3b8' },
  ]

  return (
    <>
      <PageHeader title="Call Statistics" description="Aggregated insights across all calls" icon={FiBarChart2} />
      <SectionTabs sectionId="calls" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Total calls" value={formatNumber(stats.total)} icon={FiPhone} tone="brand" />
        <StatCard label="Incoming" value={stats.incoming} icon={FiPhoneIncoming} tone="emerald" />
        <StatCard label="Outgoing" value={stats.outgoing} icon={FiPhoneOutgoing} tone="sky" />
        <StatCard label="Missed" value={stats.missed} icon={FiPhoneMissed} tone="rose" />
      </div>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <ChartCard title="Calls by day" subtitle="This week" icon={FiBarChart2} className="lg:col-span-2" height={300}>
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={stats.byDay} margin={{ top: 10, right: 12, left: -16, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
              <XAxis dataKey="day" tick={c.tickStyle} axisLine={false} tickLine={false} />
              <YAxis tick={c.tickStyle} axisLine={false} tickLine={false} />
              <Tooltip contentStyle={c.tooltip} cursor={{ fill: c.grid, opacity: 0.3 }} />
              <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
              <Bar dataKey="incoming" stackId="a" fill="#22c55e" radius={[0, 0, 0, 0]} barSize={26} />
              <Bar dataKey="outgoing" stackId="a" fill="#0ea5e9" />
              <Bar dataKey="missed" stackId="a" fill="#f43f5e" radius={[4, 4, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard title="Call distribution" subtitle="By type" icon={FiPhone} height={300}>
          <ResponsiveContainer width="100%" height="100%">
            <PieChart>
              <Pie data={typeData} dataKey="value" nameKey="name" cx="50%" cy="50%" innerRadius={55} outerRadius={85} paddingAngle={3}>
                {typeData.map((e) => <Cell key={e.name} fill={e.color} stroke="none" />)}
              </Pie>
              <Tooltip contentStyle={c.tooltip} />
              <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
            </PieChart>
          </ResponsiveContainer>
        </ChartCard>
      </div>

      <div className="mt-4">
        <Card title="Top contacts by call volume" icon={FiPhoneCall}>
          <div className="space-y-3">
            {stats.topContacts.map((t, i) => {
              const max = stats.topContacts[0]?.calls || 1
              return (
                <div key={t.name} className="flex items-center gap-3">
                  <span className="w-5 text-sm font-semibold text-slate-400">{i + 1}</span>
                  <Avatar name={t.name} size="sm" />
                  <div className="flex-1">
                    <div className="flex items-center justify-between text-sm">
                      <span className="font-medium text-slate-700 dark:text-slate-200">{t.name}</span>
                      <span className="text-slate-400">{t.calls} calls · {t.minutes} min</span>
                    </div>
                    <div className="mt-1 h-2 overflow-hidden rounded-full bg-slate-100 dark:bg-ink-800">
                      <div className="h-full rounded-full bg-gradient-to-r from-brand-500 to-violet-500" style={{ width: `${(t.calls / max) * 100}%` }} />
                    </div>
                  </div>
                </div>
              )
            })}
            {!stats.topContacts.length && (
              <p className="py-6 text-center text-sm text-slate-400">No call volume statistics available.</p>
            )}
          </div>
        </Card>
      </div>
    </>
  )
}
