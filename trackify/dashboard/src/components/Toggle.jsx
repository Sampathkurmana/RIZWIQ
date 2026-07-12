import { cn } from '../utils/cn'

export default function Toggle({ checked, onChange, label, description, disabled, className }) {
  const control = (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      disabled={disabled}
      onClick={() => onChange?.(!checked)}
      className={cn(
        'focus-ring relative inline-flex h-6 w-11 shrink-0 items-center rounded-full transition-colors disabled:opacity-50',
        checked ? 'bg-brand-600' : 'bg-slate-300 dark:bg-ink-700',
      )}
    >
      <span className={cn('inline-block h-5 w-5 transform rounded-full bg-white shadow transition-transform', checked ? 'translate-x-[22px]' : 'translate-x-0.5')} />
    </button>
  )

  if (!label && !description) return <span className={className}>{control}</span>

  return (
    <label className={cn('flex cursor-pointer items-center justify-between gap-4', className)}>
      <span>
        {label && <span className="block text-sm font-medium text-slate-800 dark:text-slate-200">{label}</span>}
        {description && <span className="mt-0.5 block text-xs text-slate-500 dark:text-slate-400">{description}</span>}
      </span>
      {control}
    </label>
  )
}
