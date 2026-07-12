import { useState } from 'react'
import {
  FiCalendar, FiClock, FiMapPin, FiBookOpen, FiActivity, FiHeart, FiStar,
  FiBell, FiCheckSquare, FiSquare, FiCheckCircle, FiRepeat, FiFlag, FiUsers,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, Card, Badge, StatCard } from '../components'
import { events, reminders as seedReminders, tasks as seedTasks } from '../data/calendar'
import { formatDate, formatTime, relativeTime } from '../utils/format'
import { cn } from '../utils/cn'

const typeMeta = {
  school: { icon: FiBookOpen, tone: 'sky', label: 'School' },
  sports: { icon: FiActivity, tone: 'emerald', label: 'Sports' },
  health: { icon: FiHeart, tone: 'rose', label: 'Health' },
  personal: { icon: FiStar, tone: 'violet', label: 'Personal' },
}
const prioTone = { high: 'rose', medium: 'amber', low: 'slate' }

export function Events() {
  return (
    <>
      <PageHeader title="Events" description="Upcoming calendar events on the device" icon={FiCalendar} />
      <SectionTabs sectionId="calendar" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Upcoming events" value={events.length} icon={FiCalendar} tone="brand" />
        <StatCard label="This week" value={events.filter((e) => new Date(e.date).getTime() < Date.now() + 7 * 86400000).length} icon={FiClock} tone="violet" />
        <StatCard label="Reminders" value={seedReminders.filter((r) => !r.done).length} icon={FiBell} tone="amber" />
        <StatCard label="Open tasks" value={seedTasks.filter((t) => !t.done).length} icon={FiCheckSquare} tone="emerald" />
      </div>
      <Card title="Agenda" subtitle="Next 7 days" icon={FiCalendar}>
        <div className="space-y-2.5">
          {events.map((e) => {
            const m = typeMeta[e.type]
            const Icon = m.icon
            const d = new Date(e.date)
            return (
              <div key={e.id} className="flex items-center gap-4 rounded-xl border border-slate-100 p-3 transition-colors hover:bg-slate-50 dark:border-ink-800 dark:hover:bg-ink-800/50">
                <div className="flex h-14 w-14 shrink-0 flex-col items-center justify-center rounded-xl bg-slate-100 dark:bg-ink-800">
                  <span className="text-lg font-bold leading-none text-slate-800 dark:text-slate-100">{d.getDate()}</span>
                  <span className="text-[10px] font-medium uppercase text-slate-400">{d.toLocaleDateString('en-US', { month: 'short' })}</span>
                </div>
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <p className="truncate font-semibold text-slate-800 dark:text-slate-100">{e.title}</p>
                    <Badge tone={m.tone} icon={Icon}>{m.label}</Badge>
                  </div>
                  <div className="mt-1 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-500 dark:text-slate-400">
                    <span className="flex items-center gap-1"><FiClock className="h-3.5 w-3.5" /> {e.time}</span>
                    <span className="flex items-center gap-1"><FiMapPin className="h-3.5 w-3.5" /> {e.location}</span>
                    <span className="flex items-center gap-1"><FiUsers className="h-3.5 w-3.5" /> {e.attendees}</span>
                  </div>
                </div>
              </div>
            )
          })}
        </div>
      </Card>
    </>
  )
}

export function Reminders() {
  const [list, setList] = useState(seedReminders)
  const toggle = (id) => setList((l) => l.map((r) => (r.id === id ? { ...r, done: !r.done } : r)))
  return (
    <>
      <PageHeader title="Reminders" description="Scheduled reminders set on the device" icon={FiBell} />
      <SectionTabs sectionId="calendar" />
      <Card title="Reminders" subtitle={`${list.filter((r) => !r.done).length} active`} icon={FiBell}>
        <div className="space-y-1.5">
          {list.map((r) => (
            <div key={r.id} className="flex items-center gap-3 rounded-lg p-2.5 transition-colors hover:bg-slate-50 dark:hover:bg-ink-800/50">
              <button onClick={() => toggle(r.id)} className="text-slate-400 hover:text-brand-600">
                {r.done ? <FiCheckCircle className="h-5 w-5 text-emerald-500" /> : <FiSquare className="h-5 w-5" />}
              </button>
              <div className="min-w-0 flex-1">
                <p className={cn('text-sm font-medium', r.done ? 'text-slate-400 line-through' : 'text-slate-800 dark:text-slate-100')}>{r.title}</p>
                <p className="text-xs text-slate-400">{relativeTime(r.date)}</p>
              </div>
              <Badge tone="slate" icon={FiRepeat}>{r.repeat}</Badge>
              <span className={cn('h-2 w-2 rounded-full', r.priority === 'high' ? 'bg-rose-500' : r.priority === 'medium' ? 'bg-amber-500' : 'bg-slate-300')} title={`${r.priority} priority`} />
            </div>
          ))}
        </div>
      </Card>
    </>
  )
}

export function Tasks() {
  const [list, setList] = useState(seedTasks)
  const toggle = (id) => setList((l) => l.map((t) => (t.id === id ? { ...t, done: !t.done } : t)))
  const pending = list.filter((t) => !t.done)
  const done = list.filter((t) => t.done)
  const Row = (t) => (
    <div key={t.id} className="flex items-center gap-3 rounded-lg p-2.5 transition-colors hover:bg-slate-50 dark:hover:bg-ink-800/50">
      <button onClick={() => toggle(t.id)} className="text-slate-400 hover:text-brand-600">
        {t.done ? <FiCheckSquare className="h-5 w-5 text-emerald-500" /> : <FiSquare className="h-5 w-5" />}
      </button>
      <div className="min-w-0 flex-1">
        <p className={cn('text-sm font-medium', t.done ? 'text-slate-400 line-through' : 'text-slate-800 dark:text-slate-100')}>{t.title}</p>
        <p className="text-xs text-slate-400">Due {relativeTime(t.due)} · {t.list}</p>
      </div>
      <Badge tone={prioTone[t.priority]} icon={FiFlag}>{t.priority}</Badge>
    </div>
  )
  return (
    <>
      <PageHeader title="Tasks" description="To-do items tracked on the device" icon={FiCheckSquare} />
      <SectionTabs sectionId="calendar" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Total tasks" value={list.length} icon={FiCheckSquare} tone="brand" />
        <StatCard label="Pending" value={pending.length} icon={FiSquare} tone="amber" />
        <StatCard label="Completed" value={done.length} icon={FiCheckCircle} tone="emerald" />
        <StatCard label="High priority" value={list.filter((t) => t.priority === 'high' && !t.done).length} icon={FiFlag} tone="rose" />
      </div>
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <Card title="Pending" subtitle={`${pending.length} tasks`} icon={FiSquare}>
          <div className="space-y-1.5">{pending.length ? pending.map(Row) : <p className="py-6 text-center text-sm text-slate-400">All caught up! 🎉</p>}</div>
        </Card>
        <Card title="Completed" subtitle={`${done.length} tasks`} icon={FiCheckCircle}>
          <div className="space-y-1.5">{done.length ? done.map(Row) : <p className="py-6 text-center text-sm text-slate-400">No completed tasks yet.</p>}</div>
        </Card>
      </div>
    </>
  )
}
