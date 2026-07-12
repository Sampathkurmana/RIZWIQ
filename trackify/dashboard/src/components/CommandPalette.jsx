import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { FiSearch, FiCornerDownLeft, FiArrowRight, FiSun, FiMoon, FiSettings, FiBell } from 'react-icons/fi'
import { useApp } from '../contexts/AppContext'
import { flatNav } from '../config/navigation'
import { cn } from '../utils/cn'

export default function CommandPalette() {
  const { commandPaletteOpen, setCommandPaletteOpen, toggleTheme } = useApp()
  const navigate = useNavigate()
  const [query, setQuery] = useState('')
  const [active, setActive] = useState(0)
  const inputRef = useRef(null)
  const listRef = useRef(null)

  const actions = useMemo(
    () => [
      { id: 'act-theme', label: 'Toggle light / dark theme', hint: 'Action', icon: FiSun, iconAlt: FiMoon, run: () => toggleTheme() },
      { id: 'act-settings', label: 'Open Settings', hint: 'Action', icon: FiSettings, run: () => navigate('/account/settings') },
      { id: 'act-alerts', label: 'View all Alerts', hint: 'Action', icon: FiBell, run: () => navigate('/alerts/sms') },
    ],
    [navigate, toggleTheme],
  )

  const results = useMemo(() => {
    const q = query.trim().toLowerCase()
    const nav = flatNav.map((n) => ({ id: n.to, label: n.label, hint: n.section, icon: n.icon, run: () => navigate(n.to) }))
    const all = [...actions, ...nav]
    if (!q) return all.slice(0, 9)
    return all.filter((r) => r.label.toLowerCase().includes(q) || r.hint.toLowerCase().includes(q)).slice(0, 12)
  }, [query, actions, navigate])

  useEffect(() => {
    if (commandPaletteOpen) {
      setQuery('')
      setActive(0)
      setTimeout(() => inputRef.current?.focus(), 30)
    }
  }, [commandPaletteOpen])

  useEffect(() => { setActive(0) }, [query])

  useEffect(() => {
    const el = listRef.current?.querySelector(`[data-idx="${active}"]`)
    el?.scrollIntoView({ block: 'nearest' })
  }, [active])

  if (!commandPaletteOpen) return null

  const run = (item) => { item?.run(); setCommandPaletteOpen(false) }

  function onKeyDown(e) {
    if (e.key === 'ArrowDown') { e.preventDefault(); setActive((a) => Math.min(a + 1, results.length - 1)) }
    else if (e.key === 'ArrowUp') { e.preventDefault(); setActive((a) => Math.max(a - 1, 0)) }
    else if (e.key === 'Enter') { e.preventDefault(); run(results[active]) }
    else if (e.key === 'Escape') setCommandPaletteOpen(false)
  }

  return (
    <div className="fixed inset-0 z-[55] flex items-start justify-center p-4">
      <div className="absolute inset-0 bg-slate-900/50 backdrop-blur-sm animate-fade-in" onClick={() => setCommandPaletteOpen(false)} />
      <div className="surface relative z-10 mt-[12vh] w-full max-w-xl animate-scale-in overflow-hidden">
        <div className="flex items-center gap-3 border-b border-slate-100 px-4 dark:border-ink-800">
          <FiSearch className="h-5 w-5 text-slate-400" />
          <input
            ref={inputRef}
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={onKeyDown}
            placeholder="Search pages, data and actions…"
            className="h-14 flex-1 bg-transparent text-sm text-slate-800 outline-none placeholder:text-slate-400 dark:text-slate-100"
          />
          <kbd className="rounded border border-slate-200 px-1.5 py-0.5 text-[10px] text-slate-400 dark:border-ink-700">ESC</kbd>
        </div>
        <div ref={listRef} className="max-h-80 overflow-y-auto p-2">
          {results.length === 0 && <p className="px-3 py-8 text-center text-sm text-slate-400">No matches for “{query}”.</p>}
          {results.map((r, i) => {
            const Icon = r.icon
            return (
              <button
                key={r.id}
                data-idx={i}
                onMouseEnter={() => setActive(i)}
                onClick={() => run(r)}
                className={cn('flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-left text-sm transition-colors', i === active ? 'bg-brand-50 dark:bg-brand-500/15' : 'hover:bg-slate-50 dark:hover:bg-ink-800')}
              >
                <span className={cn('flex h-8 w-8 items-center justify-center rounded-lg', i === active ? 'bg-brand-600 text-white' : 'bg-slate-100 text-slate-500 dark:bg-ink-800 dark:text-slate-400')}>
                  <Icon className="h-4 w-4" />
                </span>
                <span className="flex-1 font-medium text-slate-700 dark:text-slate-200">{r.label}</span>
                <span className="text-xs text-slate-400">{r.hint}</span>
                {i === active && <FiArrowRight className="h-4 w-4 text-brand-500" />}
              </button>
            )
          })}
        </div>
        <div className="flex items-center gap-4 border-t border-slate-100 px-4 py-2.5 text-[11px] text-slate-400 dark:border-ink-800">
          <span className="flex items-center gap-1"><kbd className="rounded border border-slate-200 px-1 dark:border-ink-700">↑↓</kbd> navigate</span>
          <span className="flex items-center gap-1"><FiCornerDownLeft className="h-3 w-3" /> open</span>
          <span className="ml-auto">RIZWIQ demo — frontend only</span>
        </div>
      </div>
    </div>
  )
}
