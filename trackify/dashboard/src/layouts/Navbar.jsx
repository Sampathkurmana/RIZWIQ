import { Link, useNavigate } from 'react-router-dom'
import {
  FiMenu, FiSearch, FiBell, FiSettings, FiSun, FiMoon, FiSmartphone,
  FiChevronDown, FiCheck, FiLogOut, FiUser, FiCreditCard, FiZap, FiCommand,
} from 'react-icons/fi'
import { useApp } from '../contexts/AppContext'
import { cn } from '../utils/cn'
import { relativeTime } from '../utils/format'
import { Dropdown, Avatar, Badge } from '../components'
import { devices as mockDevices } from '../data/devices'
import { alerts, alertTypeMeta } from '../data/alerts'
import { profile } from '../data/account'

function ThemeToggle() {
  const { theme, toggleTheme } = useApp()
  return (
    <button
      onClick={toggleTheme}
      aria-label="Toggle theme"
      title="Toggle theme"
      className="focus-ring flex h-9 w-9 items-center justify-center rounded-lg text-slate-500 transition-colors hover:bg-slate-100 dark:text-slate-400 dark:hover:bg-ink-800"
    >
      {theme === 'dark' ? <FiSun className="h-[18px] w-[18px]" /> : <FiMoon className="h-[18px] w-[18px]" />}
    </button>
  )
}

function DeviceSelector() {
  const { activeDeviceId, setActiveDeviceId, devices: realDevices, deviceStatus, addToast } = useApp()
  
  const devicesList = realDevices.length > 0 ? realDevices.map(d => ({
    ...d,
    online: d.id === activeDeviceId ? (deviceStatus?.state === 'online') : (Date.now() - d.lastActive < 120000)
  })) : mockDevices

  const active = devicesList.find(d => d.id === activeDeviceId) || devicesList[0] || {
    id: activeDeviceId,
    name: 'Loading device...',
    model: 'Android Device',
    online: deviceStatus?.state === 'online',
    lastActive: Date.now()
  }

  return (
    <Dropdown
      width="w-72"
      trigger={
        <span className="flex items-center gap-2 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-sm dark:border-ink-700 dark:bg-ink-800">
          <FiSmartphone className="h-4 w-4 text-brand-500" />
          <span className="hidden max-w-[120px] truncate font-medium text-slate-700 dark:text-slate-200 sm:block">{active.name}</span>
          <span className={cn('h-2 w-2 rounded-full', active.online ? 'bg-emerald-500' : 'bg-slate-400')} />
          <FiChevronDown className="h-4 w-4 text-slate-400" />
        </span>
      }
    >
      {(close) => (
        <div>
          <p className="px-2 py-1.5 text-xs font-semibold uppercase tracking-wide text-slate-400">Switch device</p>
          {devicesList.map((d) => (
            <button
              key={d.id}
              onClick={() => { setActiveDeviceId(d.id); addToast({ type: 'success', title: 'Device switched', message: d.name }); close() }}
              className="flex w-full items-center gap-3 rounded-lg px-2 py-2 text-left text-sm hover:bg-slate-100 dark:hover:bg-ink-800"
            >
              <span className={cn('flex h-9 w-9 items-center justify-center rounded-lg', d.online ? 'bg-emerald-50 text-emerald-600 dark:bg-emerald-500/15 dark:text-emerald-400' : 'bg-slate-100 text-slate-400 dark:bg-ink-700')}>
                <FiSmartphone className="h-5 w-5" />
              </span>
              <span className="flex-1">
                <span className="block font-medium text-slate-800 dark:text-slate-100">{d.name}</span>
                <span className="block text-xs text-slate-500 dark:text-slate-400">{d.model} · {d.online ? 'Online' : `Last seen ${relativeTime(d.lastActive)}`}</span>
              </span>
              {d.id === activeDeviceId && <FiCheck className="h-4 w-4 text-brand-600" />}
            </button>
          ))}
        </div>
      )}
    </Dropdown>
  )
}

function Notifications() {
  const navigate = useNavigate()
  const unread = alerts.filter((a) => !a.read).length
  return (
    <Dropdown
      width="w-80"
      trigger={
        <span className="relative flex h-9 w-9 items-center justify-center rounded-lg text-slate-500 transition-colors hover:bg-slate-100 dark:text-slate-400 dark:hover:bg-ink-800">
          <FiBell className="h-[18px] w-[18px]" />
          {unread > 0 && <span className="absolute right-1.5 top-1.5 flex h-2 w-2"><span className="absolute inline-flex h-full w-full animate-ping-slow rounded-full bg-rose-400" /><span className="relative inline-flex h-2 w-2 rounded-full bg-rose-500" /></span>}
        </span>
      }
    >
      {(close) => (
        <div>
          <div className="flex items-center justify-between px-2 py-1.5">
            <p className="text-sm font-semibold text-slate-800 dark:text-slate-100">Notifications</p>
            <Badge tone="rose">{unread} new</Badge>
          </div>
          <div className="max-h-80 overflow-y-auto">
            {alerts.slice(0, 5).map((a) => (
              <div key={a.id} className={cn('rounded-lg px-2 py-2 text-sm', !a.read && 'bg-brand-50/50 dark:bg-brand-500/5')}>
                <div className="flex items-center justify-between gap-2">
                  <span className="font-medium text-slate-800 dark:text-slate-100">{a.title}</span>
                  <Badge tone={alertTypeMeta[a.type]?.tone}>{alertTypeMeta[a.type]?.label}</Badge>
                </div>
                <p className="mt-0.5 line-clamp-2 text-xs text-slate-500 dark:text-slate-400">{a.message}</p>
                <p className="mt-0.5 text-[11px] text-slate-400">{relativeTime(a.date)}</p>
              </div>
            ))}
          </div>
          <button onClick={() => { navigate('/alerts/sms'); close() }} className="mt-1 w-full rounded-lg bg-slate-100 px-2 py-2 text-center text-sm font-medium text-slate-600 hover:bg-slate-200 dark:bg-ink-800 dark:text-slate-300 dark:hover:bg-ink-700">
            View all alerts
          </button>
        </div>
      )}
    </Dropdown>
  )
}

function ProfileMenu() {
  const { addToast, logout } = useApp()
  const items = [
    { label: 'My Profile', icon: FiUser, to: '/account/profile' },
    { label: 'Subscription', icon: FiZap, to: '/account/subscription' },
    { label: 'Billing', icon: FiCreditCard, to: '/account/billing' },
    { label: 'Settings', icon: FiSettings, to: '/account/settings' },
  ]
  return (
    <Dropdown
      width="w-60"
      trigger={<span className="flex items-center gap-2"><Avatar name={profile.name} color={profile.avatarColor} size="sm" /><FiChevronDown className="hidden h-4 w-4 text-slate-400 sm:block" /></span>}
    >
      {(close) => (
        <div>
          <div className="border-b border-slate-100 px-2 pb-2.5 pt-1.5 dark:border-ink-800">
            <p className="text-sm font-semibold text-slate-800 dark:text-slate-100">{profile.name}</p>
            <p className="truncate text-xs text-slate-500 dark:text-slate-400">{profile.email}</p>
          </div>
          <div className="py-1">
            {items.map((it) => (
              <Link key={it.label} to={it.to} onClick={close} className="flex items-center gap-2.5 rounded-lg px-2 py-2 text-sm text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-ink-800">
                <it.icon className="h-4 w-4 text-slate-400" /> {it.label}
              </Link>
            ))}
          </div>
          <div className="border-t border-slate-100 pt-1 dark:border-ink-800">
            <button onClick={() => { logout(); close() }} className="flex w-full items-center gap-2.5 rounded-lg px-2 py-2 text-sm text-rose-600 hover:bg-rose-50 dark:text-rose-400 dark:hover:bg-rose-500/10">
              <FiLogOut className="h-4 w-4" /> Sign out
            </button>
          </div>
        </div>
      )}
    </Dropdown>
  )
}

export default function Navbar() {
  const { setMobileNavOpen, setCommandPaletteOpen } = useApp()
  return (
    <header className="sticky top-0 z-30 flex h-16 items-center gap-3 border-b border-slate-200 bg-white/80 px-4 backdrop-blur dark:border-ink-800 dark:bg-ink-900/80">
      <button onClick={() => setMobileNavOpen(true)} className="flex h-9 w-9 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-100 dark:text-slate-400 dark:hover:bg-ink-800 lg:hidden" aria-label="Open menu">
        <FiMenu className="h-5 w-5" />
      </button>

      {/* Global search → command palette */}
      <button
        onClick={() => setCommandPaletteOpen(true)}
        className="flex h-9 flex-1 items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 text-sm text-slate-400 transition-colors hover:border-slate-300 dark:border-ink-700 dark:bg-ink-800 dark:hover:border-ink-600 sm:max-w-xs"
      >
        <FiSearch className="h-4 w-4" />
        <span className="flex-1 text-left">Search pages & data…</span>
        <kbd className="hidden items-center gap-0.5 rounded border border-slate-200 bg-white px-1.5 py-0.5 text-[10px] font-medium text-slate-500 dark:border-ink-600 dark:bg-ink-700 sm:inline-flex">
          <FiCommand className="h-2.5 w-2.5" />K
        </kbd>
      </button>

      <div className="ml-auto flex items-center gap-1.5 sm:gap-2">
        <DeviceSelector />
        <Notifications />
        <ThemeToggle />
        <Link to="/account/settings" aria-label="Settings" className="hidden h-9 w-9 items-center justify-center rounded-lg text-slate-500 hover:bg-slate-100 dark:text-slate-400 dark:hover:bg-ink-800 sm:flex">
          <FiSettings className="h-[18px] w-[18px]" />
        </Link>
        <ProfileMenu />
      </div>
    </header>
  )
}
