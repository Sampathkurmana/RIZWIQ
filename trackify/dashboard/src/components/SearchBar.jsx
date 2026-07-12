import { FiSearch, FiX } from 'react-icons/fi'
import { cn } from '../utils/cn'

export default function SearchBar({ value, onChange, placeholder = 'Search…', className, size = 'md' }) {
  return (
    <div className={cn('relative', className)}>
      <FiSearch className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
      <input
        type="text"
        value={value}
        onChange={(e) => onChange?.(e.target.value)}
        placeholder={placeholder}
        className={cn(
          'focus-ring w-full rounded-lg border border-slate-200 bg-white pl-9 pr-8 text-slate-700 placeholder:text-slate-400 dark:border-ink-700 dark:bg-ink-800 dark:text-slate-200',
          size === 'sm' ? 'h-8 text-xs' : 'h-9 text-sm',
        )}
      />
      {value && (
        <button
          onClick={() => onChange?.('')}
          aria-label="Clear search"
          className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-1 text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
        >
          <FiX className="h-3.5 w-3.5" />
        </button>
      )}
    </div>
  )
}
