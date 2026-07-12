import { FiArrowUpRight, FiArrowDownRight } from 'react-icons/fi'
import { cn } from '../utils/cn'
import { toneOf } from '../utils/tones'

// Light stat tile: icon chip + label + value + optional trend delta.
export function StatCard({ icon: Icon, label, value, sub, delta, tone = 'brand', className, onClick }) {
  const t = toneOf(tone)
  const up = delta?.direction !== 'down'
  const Comp = onClick ? 'button' : 'div'
  return (
    <Comp
      onClick={onClick}
      className={cn(
        'surface flex items-start justify-between p-4 text-left transition-shadow',
        onClick && 'focus-ring hover:shadow-soft',
        className,
      )}
    >
      <div className="min-w-0">
        <p className="truncate text-xs font-medium text-slate-500 dark:text-slate-400">{label}</p>
        <p className="mt-1 text-2xl font-bold tracking-tight text-slate-900 dark:text-white animate-hacker-glitch">{value}</p>
        {(sub || delta) && (
          <div className="mt-1 flex items-center gap-1.5 text-xs">
            {delta && (
              <span className={cn('inline-flex items-center gap-0.5 font-semibold', up ? 'text-emerald-600 dark:text-emerald-400' : 'text-rose-600 dark:text-rose-400')}>
                {up ? <FiArrowUpRight className="h-3.5 w-3.5" /> : <FiArrowDownRight className="h-3.5 w-3.5" />}
                {delta.value}
              </span>
            )}
            {sub && <span className="truncate text-slate-400 dark:text-slate-500">{sub}</span>}
          </div>
        )}
      </div>
      {Icon && (
        <span className={cn('flex h-11 w-11 shrink-0 items-center justify-center rounded-xl', t.soft)}>
          <Icon className="h-5 w-5" />
        </span>
      )}
    </Comp>
  )
}

// Vivid gradient tile (used for live device status).
export function GradientCard({ icon: Icon, label, value, sub, tone = 'brand', className }) {
  const t = toneOf(tone)
  return (
    <div className={cn('relative overflow-hidden rounded-xl bg-gradient-to-br p-4 text-white shadow-soft', t.gradient, className)}>
      <div className="absolute -right-4 -top-4 h-20 w-20 rounded-full bg-white/10" />
      <div className="absolute -bottom-6 -left-2 h-16 w-16 rounded-full bg-white/10" />
      <div className="relative flex items-start justify-between">
        <div>
          <p className="text-xs font-medium uppercase tracking-wide text-white/80">{label}</p>
          <p className="mt-1 text-2xl font-bold">{value}</p>
          {sub && <p className="mt-0.5 text-xs text-white/80">{sub}</p>}
        </div>
        {Icon && (
          <span className="flex h-10 w-10 items-center justify-center rounded-lg bg-white/20 backdrop-blur">
            <Icon className="h-5 w-5" />
          </span>
        )}
      </div>
    </div>
  )
}

export default StatCard
