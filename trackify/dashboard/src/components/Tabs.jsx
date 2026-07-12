import { NavLink } from 'react-router-dom'
import { cn } from '../utils/cn'
import { navigation } from '../config/navigation'

// Controlled pill tabs (in-page state).
export function Tabs({ tabs, value, onChange, className }) {
  return (
    <div className={cn('inline-flex items-center gap-1 rounded-xl bg-slate-100 p-1 dark:bg-ink-800', className)}>
      {tabs.map((tab) => {
        const active = tab.key === value
        const Icon = tab.icon
        return (
          <button
            key={tab.key}
            onClick={() => onChange(tab.key)}
            className={cn(
              'inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-sm font-medium transition-colors',
              active ? 'bg-white text-brand-700 shadow-sm dark:bg-ink-700 dark:text-white' : 'text-slate-500 hover:text-slate-700 dark:text-slate-400 dark:hover:text-slate-200',
            )}
          >
            {Icon && <Icon className="h-4 w-4" />}
            {tab.label}
            {tab.count != null && (
              <span className={cn('rounded-full px-1.5 py-0.5 text-xs', active ? 'bg-brand-100 text-brand-700 dark:bg-brand-500/20 dark:text-brand-300' : 'bg-slate-200 text-slate-600 dark:bg-ink-700 dark:text-slate-300')}>
                {tab.count}
              </span>
            )}
          </button>
        )
      })}
    </div>
  )
}

// Route-based sub-navigation for a section (links to sibling sub-pages).
export function SectionTabs({ sectionId, className }) {
  const section = navigation.find((s) => s.id === sectionId)
  if (!section) return null
  return (
    <div className={cn('mb-6 flex items-center gap-1 overflow-x-auto border-b border-slate-200 dark:border-ink-800', className)}>
      {section.children.map((child) => (
        <NavLink
          key={child.to}
          to={child.to}
          end
          className={({ isActive }) =>
            cn(
              'whitespace-nowrap border-b-2 px-3 py-2.5 text-sm font-medium transition-colors',
              isActive
                ? 'border-brand-600 text-brand-700 dark:border-brand-400 dark:text-brand-300'
                : 'border-transparent text-slate-500 hover:border-slate-300 hover:text-slate-700 dark:text-slate-400 dark:hover:text-slate-200',
            )
          }
        >
          {child.label}
        </NavLink>
      ))}
    </div>
  )
}

export default Tabs
