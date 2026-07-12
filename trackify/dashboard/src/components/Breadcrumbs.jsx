import { Link } from 'react-router-dom'
import { FiChevronRight } from 'react-icons/fi'
import { cn } from '../utils/cn'

export default function Breadcrumbs({ items = [], className }) {
  return (
    <nav className={cn('flex items-center gap-1.5 text-xs text-slate-500 dark:text-slate-400', className)} aria-label="Breadcrumb">
      {items.map((item, i) => {
        const last = i === items.length - 1
        return (
          <span key={`${item.label}-${i}`} className="flex items-center gap-1.5">
            {item.to && !last ? (
              <Link to={item.to} className="transition-colors hover:text-brand-600 dark:hover:text-brand-300">
                {item.label}
              </Link>
            ) : (
              <span className={cn(last && 'font-medium text-slate-700 dark:text-slate-200')}>{item.label}</span>
            )}
            {!last && <FiChevronRight className="h-3.5 w-3.5 text-slate-300 dark:text-slate-600" />}
          </span>
        )
      })}
    </nav>
  )
}
