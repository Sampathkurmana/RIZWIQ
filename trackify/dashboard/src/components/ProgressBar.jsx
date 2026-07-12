import { cn } from '../utils/cn'
import { toneOf } from '../utils/tones'

export default function ProgressBar({ value = 0, tone = 'brand', label, valueLabel, size = 'md', className }) {
  const pct = Math.max(0, Math.min(100, value))
  const t = toneOf(tone)
  return (
    <div className={cn('w-full', className)}>
      {(label || valueLabel) && (
        <div className="mb-1.5 flex items-center justify-between text-xs">
          {label && <span className="font-medium text-slate-600 dark:text-slate-300">{label}</span>}
          {valueLabel && <span className="text-slate-500 dark:text-slate-400">{valueLabel}</span>}
        </div>
      )}
      <div className={cn('w-full overflow-hidden rounded-full bg-slate-100 dark:bg-ink-800', size === 'sm' ? 'h-1.5' : 'h-2.5')}>
        <div className={cn('h-full rounded-full transition-all duration-500', t.solid)} style={{ width: `${pct}%` }} />
      </div>
    </div>
  )
}
