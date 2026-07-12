import { useLocation } from 'react-router-dom'
import { cn } from '../utils/cn'
import Breadcrumbs from './Breadcrumbs'
import { navigation, flatNav, sectionIndexPath } from '../config/navigation'

// Builds breadcrumbs from the current path: Trackify / <Section> / <Page>
function useAutoCrumbs() {
  const { pathname } = useLocation()
  const entry = flatNav.find((n) => n.to === pathname)
  const crumbs = [{ label: 'RIZWIQ', to: '/dashboard' }]
  if (entry) {
    const section = navigation.find((s) => s.id === entry.sectionId)
    crumbs.push({ label: entry.section, to: section ? sectionIndexPath(section) : undefined })
    crumbs.push({ label: entry.label })
  }
  return crumbs
}

const SECTION_COLORS = {
  dashboard: '#00E5FF',
  messages: '#3B82F6',
  calls: '#3B82F6',
  locations: '#22C55E',
  pictures: '#8B5CF6',
  apps: '#8B5CF6',
  calendar: '#FB923C',
  contacts: '#64748B',
  browser: '#38BDF8',
  screenshots: '#38BDF8',
  remote: '#EF4444',
  files: '#06B6D4',
  restrictions: '#F59E0B',
  commands: '#EF4444',
  alerts: '#FB923C',
  statistics: '#38BDF8',
  account: '#64748B',
  keylogger: '#EF4444',
  voice: '#06B6D4',
}

export default function PageHeader({ title, description, icon: Icon, actions, breadcrumbs, children, className }) {
  const auto = useAutoCrumbs()
  const crumbs = breadcrumbs || auto

  const currentSection = auto.find(c => c.to === window.location.pathname)
  const currentSectionId = currentSection?.sectionId || 'dashboard'
  const sectionColor = SECTION_COLORS[currentSectionId] || '#00E5FF'

  const r = parseInt(sectionColor.slice(1, 3), 16) || 0
  const g = parseInt(sectionColor.slice(3, 5), 16) || 229
  const b = parseInt(sectionColor.slice(5, 7), 16) || 255

  return (
    <div className={cn('mb-6', className)}>
      <Breadcrumbs items={crumbs} className="mb-3" />
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-3">
          {Icon && (
            <span
              className="flex h-11 w-11 items-center justify-center rounded-xl shadow-soft"
              style={{
                backgroundColor: `rgba(${r}, ${g}, ${b}, 0.12)`,
                color: sectionColor,
                border: `1px solid rgba(${r}, ${g}, ${b}, 0.3)`
              }}
            >
              <Icon className="h-6 w-6" />
            </span>
          )}
          <div>
            <h1 className="text-xl font-bold tracking-tight text-slate-900 dark:text-white sm:text-2xl">{title}</h1>
            {description && <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">{description}</p>}
          </div>
        </div>
        {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
      </div>
      {children}
    </div>
  )
}
