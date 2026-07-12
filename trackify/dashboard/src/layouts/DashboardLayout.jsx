import { useEffect } from 'react'
import { Outlet, useLocation } from 'react-router-dom'
import { useApp } from '../contexts/AppContext'
import { cn } from '../utils/cn'
import Sidebar from './Sidebar'
import Navbar from './Navbar'
import { Toaster } from '../components'
import CommandPalette from '../components/CommandPalette'
import ErrorBoundary from '../components/ErrorBoundary'

export default function DashboardLayout() {
  const { sidebarCollapsed } = useApp()
  const { pathname } = useLocation()

  // Scroll to top on route change.
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [pathname])

  return (
    <div className="min-h-screen bg-slate-100 dark:bg-ink-950 hacker-scanlines">
      <Sidebar />
      <div className={cn('flex min-h-screen flex-col transition-[padding] duration-200', sidebarCollapsed ? 'lg:pl-[76px]' : 'lg:pl-64')}>
        <Navbar />
        <main className="mx-auto w-full max-w-[1600px] flex-1 px-4 py-6 sm:px-6">
          <ErrorBoundary key={pathname}>
            <Outlet />
          </ErrorBoundary>
        </main>
        <footer className="border-t border-slate-200 px-6 py-4 text-center text-xs text-slate-400 dark:border-ink-800">
          RIZWIQ · Cyber Defense Platform — a frontend-only educational demo. No real device data is collected.
        </footer>
      </div>
      <Toaster />
      <CommandPalette />
    </div>
  )
}
