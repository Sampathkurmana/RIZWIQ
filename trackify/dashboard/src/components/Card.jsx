import { cn } from '../utils/cn'

// Generic surface card with an optional header (title / subtitle / icon / action).
export default function Card({ title, subtitle, icon: Icon, iconTone, action, children, className, bodyClassName, noPadding = false }) {
  const hasHeader = title || subtitle || action
  return (
    <section className={cn('surface animate-fade-in', className)}>
      {hasHeader && (
        <header className="flex items-start justify-between gap-3 border-b border-slate-100 px-5 py-4 dark:border-ink-800">
          <div className="flex items-center gap-3">
            {Icon && (
              <span className={cn('flex h-9 w-9 items-center justify-center rounded-lg', iconTone || 'bg-brand-50 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300')}>
                <Icon className="h-5 w-5" />
              </span>
            )}
            <div>
              {title && <h3 className="text-sm font-semibold text-slate-900 dark:text-white">{title}</h3>}
              {subtitle && <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">{subtitle}</p>}
            </div>
          </div>
          {action && <div className="shrink-0">{action}</div>}
        </header>
      )}
      <div className={cn(!noPadding && 'p-5', bodyClassName)}>{children}</div>
    </section>
  )
}
