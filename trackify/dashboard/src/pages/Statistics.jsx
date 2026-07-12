import {
  ResponsiveContainer, LineChart, Line, AreaChart, Area, BarChart, Bar, PieChart, Pie, Cell,
  RadialBarChart, RadialBar, XAxis, YAxis, CartesianGrid, Tooltip, Legend,
} from 'recharts'
import {
  FiPieChart, FiBarChart2, FiTrendingUp, FiMessageSquare, FiPhone, FiClock, FiWifi,
  FiDownload, FiFileText, FiSmartphone, FiHardDrive, FiBattery, FiActivity, FiFile,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, DataTable, Card, ChartCard, Badge, Button, StatCard } from '../components'
import { useApp } from '../contexts/AppContext'
import { useChartTheme } from '../hooks/useChartTheme'
import {
  dailyActivity, activityDistribution, networkUsage, monthlyTrend, deviceHealth, batteryTrend, reports,
} from '../data/analytics'
import { storageBreakdown } from '../data/files'
import { formatNumber } from '../utils/format'

export function UsageAnalytics() {
  const { addToast, messages, calls, alerts, pictures } = useApp()
  const c = useChartTheme()
  return (
    <>
      <PageHeader title="Usage Analytics" description="Trends across messages, calls and data" icon={FiBarChart2}
        actions={<Button variant="secondary" icon={FiDownload} onClick={() => addToast({ type: 'success', title: 'Export started', message: 'Analytics export (demo).' })}>Export</Button>} />
      <SectionTabs sectionId="statistics" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Messages" value={formatNumber(messages.length)} icon={FiMessageSquare} tone="sky" />
        <StatCard label="Calls" value={formatNumber(calls.length)} icon={FiPhone} tone="emerald" />
        <StatCard label="Alerts triggered" value={formatNumber(alerts.length)} icon={FiActivity} tone="violet" />
        <StatCard label="Screenshots" value={formatNumber(pictures.length)} icon={FiFile} tone="amber" />
      </div>

      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <ChartCard title="Monthly trend" subtitle="Messages vs calls" icon={FiTrendingUp} className="lg:col-span-2" height={300}>
          <ResponsiveContainer width="100%" height="100%">
            <LineChart data={monthlyTrend} margin={{ top: 10, right: 12, left: -16, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
              <XAxis dataKey="month" tick={c.tickStyle} axisLine={false} tickLine={false} />
              <YAxis tick={c.tickStyle} axisLine={false} tickLine={false} />
              <Tooltip contentStyle={c.tooltip} />
              <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
              <Line type="monotone" dataKey="messages" stroke="#6366f1" strokeWidth={2.5} dot={{ r: 3 }} />
              <Line type="monotone" dataKey="calls" stroke="#22c55e" strokeWidth={2.5} dot={{ r: 3 }} />
            </LineChart>
          </ResponsiveContainer>
        </ChartCard>
        <ChartCard title="Usage by category" icon={FiPieChart} height={300}>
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

      <div className="mt-4 grid grid-cols-1 gap-4 lg:grid-cols-2">
        <ChartCard title="Daily activity" subtitle="Last 7 days" icon={FiBarChart2} height={280}>
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={dailyActivity} margin={{ top: 10, right: 12, left: -16, bottom: 0 }}>
              <defs><linearGradient id="s-apps" x1="0" y1="0" x2="0" y2="1"><stop offset="5%" stopColor="#6366f1" stopOpacity={0.35} /><stop offset="95%" stopColor="#6366f1" stopOpacity={0} /></linearGradient></defs>
              <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
              <XAxis dataKey="day" tick={c.tickStyle} axisLine={false} tickLine={false} />
              <YAxis tick={c.tickStyle} axisLine={false} tickLine={false} />
              <Tooltip contentStyle={c.tooltip} />
              <Area type="monotone" dataKey="apps" name="App opens" stroke="#6366f1" strokeWidth={2} fill="url(#s-apps)" />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>
        <ChartCard title="Network usage" subtitle="Wi-Fi vs mobile (MB)" icon={FiWifi} height={280}>
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={networkUsage} margin={{ top: 10, right: 12, left: -16, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
              <XAxis dataKey="day" tick={c.tickStyle} axisLine={false} tickLine={false} />
              <YAxis tick={c.tickStyle} axisLine={false} tickLine={false} />
              <Tooltip contentStyle={c.tooltip} cursor={{ fill: c.grid, opacity: 0.3 }} />
              <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
              <Bar dataKey="wifi" stackId="n" fill="#0ea5e9" barSize={24} />
              <Bar dataKey="mobile" stackId="n" fill="#f59e0b" radius={[4, 4, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>
      </div>
    </>
  )
}

export function DeviceAnalytics() {
  const c = useChartTheme()
  const { devices, deviceStatus, messages, calls, apps, pictures } = useApp()
  const compare = devices.map((d) => ({
    name: (d.name || d.id).split(' ')[0],
    messages: messages.length,
    calls: calls.length,
    apps: apps.length
  }))
  return (
    <>
      <PageHeader title="Device Analytics" description="Hardware and per-device insights" icon={FiSmartphone} />
      <SectionTabs sectionId="statistics" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Devices" value={devices.length} icon={FiSmartphone} tone="brand" />
        <StatCard label="Online" value={devices.filter((d) => d.online).length} icon={FiActivity} tone="emerald" />
        <StatCard label="Battery" value={deviceStatus ? `${deviceStatus.batteryLevel}%` : 'N/A'} icon={FiBattery} tone="amber" />
        <StatCard label="Screenshots" value={formatNumber(pictures.length)} icon={FiFile} tone="violet" />
      </div>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <ChartCard title="Device comparison" subtitle="Activity by device" icon={FiBarChart2} className="lg:col-span-2" height={300}>
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={compare} margin={{ top: 10, right: 12, left: -16, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
              <XAxis dataKey="name" tick={c.tickStyle} axisLine={false} tickLine={false} />
              <YAxis tick={c.tickStyle} axisLine={false} tickLine={false} />
              <Tooltip contentStyle={c.tooltip} cursor={{ fill: c.grid, opacity: 0.3 }} />
              <Legend iconType="circle" wrapperStyle={{ fontSize: 12 }} />
              <Bar dataKey="messages" fill="#6366f1" radius={[4, 4, 0, 0]} barSize={18} />
              <Bar dataKey="calls" fill="#22c55e" radius={[4, 4, 0, 0]} barSize={18} />
              <Bar dataKey="apps" fill="#f59e0b" radius={[4, 4, 0, 0]} barSize={18} />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>
        <ChartCard title="Health score" icon={FiActivity} height={300}>
          <ResponsiveContainer width="100%" height="100%">
            <RadialBarChart innerRadius="25%" outerRadius="100%" data={deviceHealth} startAngle={90} endAngle={-270}>
              <RadialBar background dataKey="value" cornerRadius={8}>{deviceHealth.map((e) => <Cell key={e.label} fill={e.color} />)}</RadialBar>
              <Tooltip contentStyle={c.tooltip} formatter={(v, n, p) => [`${v}%`, p.payload.label]} />
            </RadialBarChart>
          </ResponsiveContainer>
        </ChartCard>
      </div>
      <div className="mt-4 grid grid-cols-1 gap-4 lg:grid-cols-2">
        <ChartCard title="Battery (24h)" icon={FiBattery} height={260}>
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={batteryTrend} margin={{ top: 10, right: 12, left: -16, bottom: 0 }}>
              <defs><linearGradient id="d-batt" x1="0" y1="0" x2="0" y2="1"><stop offset="5%" stopColor="#22c55e" stopOpacity={0.4} /><stop offset="95%" stopColor="#22c55e" stopOpacity={0} /></linearGradient></defs>
              <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
              <XAxis dataKey="time" tick={c.tickStyle} axisLine={false} tickLine={false} />
              <YAxis domain={[0, 100]} tick={c.tickStyle} axisLine={false} tickLine={false} />
              <Tooltip contentStyle={c.tooltip} formatter={(v) => `${v}%`} />
              <Area type="monotone" dataKey="level" stroke="#22c55e" strokeWidth={2} fill="url(#d-batt)" />
            </AreaChart>
          </ResponsiveContainer>
        </ChartCard>
        <ChartCard title="Storage breakdown" icon={FiHardDrive} height={260}>
          <ResponsiveContainer width="100%" height="100%">
            <PieChart>
              <Pie data={storageBreakdown} dataKey="value" nameKey="label" cx="50%" cy="50%" outerRadius={85}>{storageBreakdown.map((e) => <Cell key={e.label} fill={e.color} stroke="none" />)}</Pie>
              <Tooltip contentStyle={c.tooltip} formatter={(v) => `${v} GB`} />
              <Legend iconType="circle" wrapperStyle={{ fontSize: 11 }} />
            </PieChart>
          </ResponsiveContainer>
        </ChartCard>
      </div>
    </>
  )
}

export function Reports() {
  const { addToast } = useApp()
  const columns = [
    { key: 'name', header: 'Report', sortable: true, render: (r) => (
      <div className="flex items-center gap-2.5"><span className="flex h-9 w-9 items-center justify-center rounded-lg bg-brand-50 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300"><FiFileText className="h-4 w-4" /></span><div><p className="font-medium text-slate-800 dark:text-slate-100">{r.name}</p><p className="text-xs text-slate-400">{r.period}</p></div></div>
    ) },
    { key: 'format', header: 'Format', render: (r) => <Badge tone={r.format === 'PDF' ? 'rose' : 'emerald'}>{r.format}</Badge> },
    { key: 'size', header: 'Size', align: 'right', render: (r) => <span className="text-slate-500 dark:text-slate-400">{r.size}</span> },
    { key: 'generated', header: 'Generated', align: 'right', render: (r) => <span className="text-slate-500 dark:text-slate-400">{r.generated}</span> },
    { key: 'a', header: '', align: 'right', searchable: false, render: (r) => <Button size="sm" variant="ghost" icon={FiDownload} onClick={(e) => { e.stopPropagation(); addToast({ type: 'success', title: 'Downloading', message: r.name }) }}>Download</Button> },
  ]
  return (
    <>
      <PageHeader title="Reports" description="Generated activity and audit reports" icon={FiFileText}
        actions={<Button icon={FiFileText} onClick={() => addToast({ type: 'success', title: 'Generating report', message: 'Your report will be ready shortly (demo).' })}>Generate report</Button>} />
      <SectionTabs sectionId="statistics" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Reports" value={reports.length} icon={FiFileText} tone="brand" />
        <StatCard label="PDF" value={reports.filter((r) => r.format === 'PDF').length} icon={FiFile} tone="rose" />
        <StatCard label="CSV" value={reports.filter((r) => r.format === 'CSV').length} icon={FiFile} tone="emerald" />
        <StatCard label="Scheduled" value="Weekly" icon={FiClock} tone="violet" />
      </div>
      <DataTable columns={columns} data={reports} title="Available reports" searchPlaceholder="Search reports…" emptyIcon={FiFileText} searchable={false} />
    </>
  )
}
