import { cn } from '../utils/cn'

// Card sized for a Recharts <ResponsiveContainer> (which needs an explicit height).
export default function ChartCard({ title, subtitle, icon: Icon, action, height = 280, children, className, bodyClassName }) {
  return (
    <section className={cn('surface flex flex-col animate-fade-in', className)}>
      {(title || action) && (
        <header className="flex items-start justify-between gap-3 px-5 pt-4">
          <div className="flex items-center gap-2.5">
            {Icon && (
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-brand-50 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300">
                <Icon className="h-4 w-4" />
              </span>
            )}
            <div>
              {title && <h3 className="text-sm font-semibold text-slate-900 dark:text-white">{title}</h3>}
              {subtitle && <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">{subtitle}</p>}
            </div>
          </div>
          {action}
        </header>
      )}
      <div className={cn('px-2 pb-2 pt-4', bodyClassName)} style={{ height }}>
        {children}
      </div>
    </section>
  )
}
