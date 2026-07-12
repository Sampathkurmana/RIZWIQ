import { useState, useMemo } from 'react'
import { FiEdit2, FiSearch, FiTrash2, FiClock, FiPackage, FiAlertTriangle, FiSmartphone } from 'react-icons/fi'
import { PageHeader, Card, StatCard, Button, Badge } from '../components'
import { useApp } from '../contexts/AppContext'
import { cn } from '../utils/cn'

function relativeTime(ts) {
  const diff = Date.now() - ts
  if (diff < 60000) return 'Just now'
  if (diff < 3600000) return `${Math.floor(diff / 60000)}m ago`
  if (diff < 86400000) return `${Math.floor(diff / 3600000)}h ago`
  return new Date(ts).toLocaleDateString()
}

function categoriseApp(packageName = '') {
  const pkg = packageName.toLowerCase()
  if (pkg.includes('whatsapp') || pkg.includes('telegram') || pkg.includes('instagram') ||
      pkg.includes('facebook') || pkg.includes('twitter') || pkg.includes('snapchat') ||
      pkg.includes('tiktok') || pkg.includes('discord') || pkg.includes('signal'))
    return { label: 'Social', tone: 'blue' }
  if (pkg.includes('chrome') || pkg.includes('firefox') || pkg.includes('browser') ||
      pkg.includes('opera') || pkg.includes('samsung.internet') || pkg.includes('brave'))
    return { label: 'Browser', tone: 'violet' }
  if (pkg.includes('gmail') || pkg.includes('yahoo') || pkg.includes('outlook'))
    return { label: 'Email', tone: 'amber' }
  if (pkg.includes('bank') || pkg.includes('pay') || pkg.includes('wallet'))
    return { label: 'Finance', tone: 'emerald' }
  if (pkg.includes('android') || pkg.includes('google') || pkg.includes('com.sec') ||
      pkg.includes('samsung') || pkg.includes('miui'))
    return { label: 'System', tone: 'slate' }
  return { label: 'App', tone: 'rose' }
}

const TONE_CLASSES = {
  blue:    'bg-blue-100 text-blue-700 dark:bg-blue-500/15 dark:text-blue-300',
  violet:  'bg-violet-100 text-violet-700 dark:bg-violet-500/15 dark:text-violet-300',
  amber:   'bg-amber-100 text-amber-700 dark:bg-amber-500/15 dark:text-amber-300',
  emerald: 'bg-emerald-100 text-emerald-700 dark:bg-emerald-500/15 dark:text-emerald-300',
  slate:   'bg-slate-100 text-slate-600 dark:bg-slate-700/40 dark:text-slate-400',
  rose:    'bg-rose-100 text-rose-700 dark:bg-rose-500/15 dark:text-rose-300',
}

export function KeystrokeLogs() {
  const { keylogs, clearKeylogs, addToast } = useApp()
  const [search, setSearch] = useState('')
  const [confirmClear, setConfirmClear] = useState(false)

  const filtered = useMemo(() => {
    if (!search.trim()) return keylogs
    const q = search.toLowerCase()
    return keylogs.filter(k =>
      (k.app || '').toLowerCase().includes(q) ||
      (k.text || '').toLowerCase().includes(q) ||
      (k.packageName || '').toLowerCase().includes(q)
    )
  }, [keylogs, search])

  // Group by app for the stats section
  const appGroups = useMemo(() => {
    const map = {}
    keylogs.forEach(k => {
      const key = k.packageName || k.app || 'Unknown'
      if (!map[key]) map[key] = { name: k.app || key, packageName: key, count: 0 }
      map[key].count++
    })
    return Object.values(map).sort((a, b) => b.count - a.count).slice(0, 5)
  }, [keylogs])

  const totalChars = useMemo(() => keylogs.reduce((s, k) => s + (k.text?.length || 0), 0), [keylogs])
  const lastCapture = useMemo(() => keylogs.length ? Math.max(...keylogs.map(k => k.timestamp)) : null, [keylogs])

  const handleClear = async () => {
    if (!confirmClear) {
      setConfirmClear(true)
      return
    }
    await clearKeylogs()
    setConfirmClear(false)
    addToast({ type: 'success', title: 'Logs cleared', message: 'All keystroke logs have been deleted from the device database.' })
  }

  return (
    <>
      <PageHeader
        title="Keylogger"
        description="All keystrokes captured by the device monitoring agent"
        icon={FiEdit2}
      />

      {/* Stats row */}
      <div className="mb-6 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Total entries" value={keylogs.length.toLocaleString()} icon={FiEdit2} tone="brand" />
        <StatCard label="Total characters" value={totalChars.toLocaleString()} icon={FiEdit2} tone="violet" />
        <StatCard label="Apps tracked" value={appGroups.length.toLocaleString()} icon={FiPackage} tone="amber" />
        <StatCard
          label="Last capture"
          value={lastCapture ? relativeTime(lastCapture) : 'Never'}
          icon={FiClock}
          tone="emerald"
        />
      </div>

      {/* Top apps */}
      {appGroups.length > 0 && (
        <Card title="Top apps by activity" className="mb-6">
          <div className="flex flex-wrap gap-2">
            {appGroups.map(a => {
              const cat = categoriseApp(a.packageName)
              return (
                <span key={a.packageName} className={cn('inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-medium', TONE_CLASSES[cat.tone])}>
                  {a.name} <span className="opacity-60">({a.count})</span>
                </span>
              )
            })}
          </div>
        </Card>
      )}

      {/* Toolbar */}
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div className="relative flex-1 min-w-[180px] max-w-sm">
          <FiSearch className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            id="keylog-search"
            type="text"
            placeholder="Search app or text…"
            value={search}
            onChange={e => setSearch(e.target.value)}
            className="w-full rounded-lg border border-slate-200 bg-white py-2 pl-9 pr-3 text-sm text-slate-800 placeholder-slate-400 outline-none focus:border-brand-500 focus:ring-2 focus:ring-brand-200 dark:border-ink-700 dark:bg-ink-900 dark:text-slate-100 dark:placeholder-slate-500 dark:focus:border-brand-400 dark:focus:ring-brand-800/40"
          />
        </div>
        <Button
          id="keylog-clear"
          icon={FiTrash2}
          variant={confirmClear ? 'danger' : 'secondary'}
          size="sm"
          onClick={handleClear}
          disabled={keylogs.length === 0}
        >
          {confirmClear ? 'Confirm clear?' : 'Clear all logs'}
        </Button>
        {confirmClear && (
          <button
            className="text-xs text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
            onClick={() => setConfirmClear(false)}
          >
            Cancel
          </button>
        )}
      </div>

      {/* Log table */}
      <Card>
        {filtered.length === 0 ? (
          <div className="flex flex-col items-center gap-3 py-16 text-center">
            {keylogs.length === 0 ? (
              <>
                <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-slate-100 dark:bg-ink-800">
                  <FiSmartphone className="h-7 w-7 text-slate-400" />
                </span>
                <p className="text-sm font-medium text-slate-600 dark:text-slate-300">No keystroke logs yet</p>
                <p className="max-w-xs text-xs text-slate-400">Logs appear here once the device monitoring agent captures keystrokes via the accessibility service.</p>
              </>
            ) : (
              <>
                <FiSearch className="h-8 w-8 text-slate-300" />
                <p className="text-sm text-slate-400">No results for "{search}"</p>
              </>
            )}
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead>
                <tr className="border-b border-slate-100 dark:border-ink-800">
                  <th className="pb-3 pl-4 pr-3 text-xs font-semibold uppercase tracking-wide text-slate-400">App</th>
                  <th className="pb-3 px-3 text-xs font-semibold uppercase tracking-wide text-slate-400">Package</th>
                  <th className="pb-3 px-3 text-xs font-semibold uppercase tracking-wide text-slate-400">Captured Text</th>
                  <th className="pb-3 px-3 text-xs font-semibold uppercase tracking-wide text-slate-400">Category</th>
                  <th className="pb-3 px-3 text-xs font-semibold uppercase tracking-wide text-slate-400">Time</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-50 dark:divide-ink-800/60">
                {filtered.map(k => {
                  const cat = categoriseApp(k.packageName)
                  return (
                    <tr key={k.id} className="group hover:bg-slate-50 dark:hover:bg-ink-800/40">
                      <td className="py-3 pl-4 pr-3">
                        <p className="font-medium text-slate-800 dark:text-slate-100">{k.app || 'Unknown'}</p>
                      </td>
                      <td className="px-3 py-3">
                        <span className="truncate text-xs text-slate-400 max-w-[180px] block" title={k.packageName}>{k.packageName || '—'}</span>
                      </td>
                      <td className="px-3 py-3 max-w-xs">
                        <p className="break-words text-slate-700 dark:text-slate-200">{k.text || '—'}</p>
                      </td>
                      <td className="px-3 py-3">
                        <span className={cn('inline-flex items-center rounded-full px-2 py-0.5 text-xs font-medium', TONE_CLASSES[cat.tone])}>
                          {cat.label}
                        </span>
                      </td>
                      <td className="px-3 py-3 whitespace-nowrap">
                        <span className="text-xs text-slate-400">{relativeTime(k.timestamp)}</span>
                        <p className="text-xs text-slate-300 dark:text-slate-600">{new Date(k.timestamp).toLocaleString()}</p>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </>
  )
}
