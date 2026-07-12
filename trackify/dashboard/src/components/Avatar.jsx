import { cn } from '../utils/cn'
import { initials, colorFromString } from '../utils/format'

const SIZES = {
  xs: 'h-7 w-7 text-[10px]',
  sm: 'h-9 w-9 text-xs',
  md: 'h-10 w-10 text-sm',
  lg: 'h-12 w-12 text-base',
}

export default function Avatar({ name = '', color, size = 'md', online, className }) {
  return (
    <span className={cn('relative inline-flex shrink-0', className)}>
      <span
        className={cn(
          'inline-flex items-center justify-center rounded-full font-semibold text-white ring-2 ring-white dark:ring-ink-900',
          SIZES[size],
          color || colorFromString(name),
        )}
      >
        {initials(name) || '?'}
      </span>
      {online != null && (
        <span
          className={cn(
            'absolute -bottom-0.5 -right-0.5 h-3 w-3 rounded-full border-2 border-white dark:border-ink-900',
            online ? 'bg-emerald-500' : 'bg-slate-400',
          )}
        />
      )}
    </span>
  )
}
