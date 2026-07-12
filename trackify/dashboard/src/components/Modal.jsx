import { useEffect } from 'react'
import { FiX } from 'react-icons/fi'
import { cn } from '../utils/cn'

const SIZES = { sm: 'max-w-md', md: 'max-w-lg', lg: 'max-w-2xl', xl: 'max-w-4xl' }

export default function Modal({ open, onClose, title, description, icon: Icon, children, footer, size = 'md' }) {
  useEffect(() => {
    if (!open) return
    const onKey = (e) => e.key === 'Escape' && onClose?.()
    document.addEventListener('keydown', onKey)
    document.body.style.overflow = 'hidden'
    return () => {
      document.removeEventListener('keydown', onKey)
      document.body.style.overflow = ''
    }
  }, [open, onClose])

  if (!open) return null

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
      <div className="absolute inset-0 bg-slate-900/50 backdrop-blur-sm animate-fade-in" onClick={onClose} />
      <div className={cn('surface relative z-10 w-full animate-scale-in overflow-hidden', SIZES[size])}>
        {(title || Icon) && (
          <header className="flex items-start gap-3 border-b border-slate-100 px-5 py-4 dark:border-ink-800">
            {Icon && (
              <span className="flex h-9 w-9 items-center justify-center rounded-lg bg-brand-50 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300">
                <Icon className="h-5 w-5" />
              </span>
            )}
            <div className="flex-1">
              {title && <h3 className="text-base font-semibold text-slate-900 dark:text-white">{title}</h3>}
              {description && <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">{description}</p>}
            </div>
            <button onClick={onClose} aria-label="Close" className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600 dark:hover:bg-ink-800">
              <FiX className="h-5 w-5" />
            </button>
          </header>
        )}
        <div className="max-h-[70vh] overflow-y-auto px-5 py-4">{children}</div>
        {footer && <footer className="flex items-center justify-end gap-2 border-t border-slate-100 px-5 py-3 dark:border-ink-800">{footer}</footer>}
      </div>
    </div>
  )
}
