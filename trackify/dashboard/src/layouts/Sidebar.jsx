import { useEffect, useState } from 'react'
import { Link, NavLink, useLocation } from 'react-router-dom'
import { FiChevronDown, FiChevronsLeft, FiChevronsRight, FiShield, FiX, FiArrowRight } from 'react-icons/fi'
import { useApp } from '../contexts/AppContext'
import { navigation, sectionIndexPath } from '../config/navigation'
import { cn } from '../utils/cn'

function Logo({ collapsed }) {
  const { theme } = useApp()
  const logoSrc = theme === 'hacker' ? '/rizwiq_hacker_logo.png' : '/rizwiq_logo.png'
  return (
    <Link to="/dashboard" className="flex items-center gap-2.5">
      <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl overflow-hidden shadow-lg border border-slate-700/50">
        <img src={logoSrc} alt="Logo" className="h-full w-full object-cover" />
      </span>
      {!collapsed && (
        <span className="flex flex-col leading-none">
          <span className="text-base font-bold text-white">RIZWIQ</span>
          <span className="text-[10px] font-medium uppercase tracking-wider text-slate-400">Cyber Defense</span>
        </span>
      )}
    </Link>
  )
}

const SECTION_COLORS = {
  dashboard: 'text-[#00FF66]',      // Hacker Green
  messages: 'text-[#00FF66]',
  calls: 'text-[#00FF66]',
  locations: 'text-[#00FF66]',
  pictures: 'text-[#00FF66]',
  apps: 'text-[#00FF66]',
  calendar: 'text-[#00FF66]',
  contacts: 'text-[#00FF66]',
  browser: 'text-[#00FF66]',
  screenshots: 'text-[#00FF66]',
  remote: 'text-[#00FF66]',
  files: 'text-[#00FF66]',
  restrictions: 'text-[#00FF66]',
  commands: 'text-[#00FF66]',
  alerts: 'text-[#00FF66]',
  statistics: 'text-[#00FF66]',
  account: 'text-[#00FF66]',
  keylogger: 'text-[#00FF66]',
  voice: 'text-[#00FF66]',
}

export default function Sidebar() {
  const { sidebarCollapsed, toggleSidebar, mobileNavOpen, setMobileNavOpen } = useApp()
  const { pathname } = useLocation()
  const activeSection = navigation.find((s) => s.children.some((c) => c.to === pathname))
  const [open, setOpen] = useState(() => new Set(activeSection ? [activeSection.id] : ['dashboard']))

  // Keep the section containing the active route expanded.
  useEffect(() => {
    if (activeSection) setOpen((prev) => new Set(prev).add(activeSection.id))
  }, [activeSection])

  const collapsed = sidebarCollapsed
  const toggleGroup = (id) => setOpen((prev) => {
    const next = new Set(prev)
    next.has(id) ? next.delete(id) : next.add(id)
    return next
  })
  const closeMobile = () => setMobileNavOpen(false)

  return (
    <>
      {/* Mobile backdrop */}
      {mobileNavOpen && <div className="fixed inset-0 z-40 bg-slate-900/60 backdrop-blur-sm lg:hidden" onClick={closeMobile} />}

      <aside
        className={cn(
          'fixed left-0 top-0 z-50 flex h-screen flex-col border-r border-ink-800 bg-ink-950 transition-[width,transform] duration-200',
          collapsed ? 'w-[76px]' : 'w-64',
          mobileNavOpen ? 'translate-x-0' : '-translate-x-full lg:translate-x-0',
        )}
      >
        {/* Header */}
        <div className={cn('flex h-16 shrink-0 items-center border-b border-ink-800/70 px-4', collapsed ? 'justify-center' : 'justify-between')}>
          <Logo collapsed={collapsed} />
          <button onClick={closeMobile} className="rounded-lg p-1.5 text-slate-400 hover:bg-ink-800 hover:text-white lg:hidden" aria-label="Close menu">
            <FiX className="h-5 w-5" />
          </button>
        </div>

        {/* Nav */}
        <nav className="scrollbar-thin flex-1 space-y-0.5 overflow-y-auto px-3 py-4">
          {navigation.map((section) => {
            const Icon = section.icon
            const isOpen = open.has(section.id)
            const sectionActive = section.children.some((c) => c.to === pathname)

            if (collapsed) {
              return (
                <Link
                  key={section.id}
                  to={sectionIndexPath(section)}
                  title={section.label}
                  onClick={closeMobile}
                  className={cn(
                    'flex items-center justify-center rounded-lg p-2.5 transition-colors',
                    sectionActive ? 'bg-gradient-to-r from-[#00FF66] to-[#00CC52] text-slate-950 font-bold' : 'text-slate-400 hover:bg-ink-800 hover:text-white',
                  )}
                >
                  <Icon className={cn("h-5 w-5", sectionActive ? "text-slate-950" : SECTION_COLORS[section.id] || "text-slate-400")} />
                </Link>
              )
            }

            return (
              <div key={section.id}>
                <button
                  onClick={() => toggleGroup(section.id)}
                  className={cn(
                    'flex w-full items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors',
                    sectionActive ? 'text-white bg-white/5' : 'text-slate-300 hover:bg-ink-800 hover:text-white',
                  )}
                >
                  <Icon className={cn('h-5 w-5 shrink-0 transition-colors', SECTION_COLORS[section.id] || 'text-brand-400')} />
                  <span className="flex-1 text-left">{section.label}</span>
                  <FiChevronDown className={cn('h-4 w-4 text-slate-500 transition-transform', isOpen && 'rotate-180')} />
                </button>
                {isOpen && (
                  <div className="mb-1 ml-[22px] mt-0.5 space-y-0.5 border-l border-ink-800 pl-3">
                    {section.children.map((child) => (
                      <NavLink
                        key={child.to}
                        to={child.to}
                        end
                        onClick={closeMobile}
                        className={({ isActive }) =>
                          cn(
                            'block rounded-md px-3 py-1.5 text-sm transition-colors',
                            isActive ? 'bg-brand-600/90 font-medium text-white' : 'text-slate-400 hover:bg-ink-800 hover:text-white',
                          )
                        }
                      >
                        {child.label}
                      </NavLink>
                    ))}
                  </div>
                )}
              </div>
            )
          })}
        </nav>

        {/* Footer */}
        <div className="shrink-0 border-t border-ink-800/70 p-3">
          <button
            onClick={toggleSidebar}
            className={cn('hidden w-full items-center gap-3 rounded-lg px-3 py-2 text-sm text-slate-400 transition-colors hover:bg-ink-800 hover:text-white lg:flex', collapsed && 'justify-center')}
          >
            {collapsed ? <FiChevronsRight className="h-5 w-5" /> : <><FiChevronsLeft className="h-5 w-5" /> <span>Collapse</span></>}
          </button>
        </div>
      </aside>
    </>
  )
}
