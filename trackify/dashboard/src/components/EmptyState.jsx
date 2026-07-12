import { FiInbox } from 'react-icons/fi'
import { cn } from '../utils/cn'

export default function EmptyState({ icon: Icon = FiInbox, title = 'No data', message, action, className }) {
  return (
    <div className={cn('flex flex-col items-center justify-center px-6 py-14 text-center', className)}>
      <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-slate-100 text-slate-400 dark:bg-ink-800 dark:text-slate-500">
        <Icon className="h-7 w-7" />
      </span>
      <h3 className="mt-4 text-sm font-semibold text-slate-700 dark:text-slate-200">{title}</h3>
      {message && <p className="mt-1 max-w-sm text-sm text-slate-500 dark:text-slate-400">{message}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  )
}
