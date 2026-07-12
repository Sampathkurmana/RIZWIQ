import { FiCheckCircle, FiAlertCircle, FiAlertTriangle, FiInfo, FiX } from 'react-icons/fi'
import { useApp } from '../contexts/AppContext'
import { cn } from '../utils/cn'

const TYPES = {
  success: { icon: FiCheckCircle, tone: 'text-emerald-500' },
  error: { icon: FiAlertCircle, tone: 'text-rose-500' },
  warning: { icon: FiAlertTriangle, tone: 'text-amber-500' },
  info: { icon: FiInfo, tone: 'text-brand-500' },
}

export default function Toaster() {
  const { toasts, removeToast } = useApp()
  return (
    <div className="pointer-events-none fixed bottom-4 right-4 z-[60] flex w-full max-w-sm flex-col gap-2">
      {toasts.map((t) => {
        const meta = TYPES[t.type] || TYPES.info
        const Icon = meta.icon
        return (
          <div key={t.id} className="surface pointer-events-auto flex animate-scale-in items-start gap-3 p-3.5 shadow-soft">
            <Icon className={cn('mt-0.5 h-5 w-5 shrink-0', meta.tone)} />
            <div className="flex-1">
              {t.title && <p className="text-sm font-semibold text-slate-900 dark:text-white">{t.title}</p>}
              {t.message && <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">{t.message}</p>}
            </div>
            <button onClick={() => removeToast(t.id)} aria-label="Dismiss" className="rounded p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600 dark:hover:bg-ink-800">
              <FiX className="h-4 w-4" />
            </button>
          </div>
        )
      })}
    </div>
  )
}
