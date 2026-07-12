import { useState } from 'react'
import {
  FiUser, FiZap, FiCreditCard, FiSettings, FiCheck, FiMail, FiPhone, FiClock,
  FiShield, FiBell, FiMonitor, FiSmartphone, FiSun, FiMoon, FiLogOut, FiTrash2,
  FiDownload, FiEdit2, FiGlobe, FiLock, FiCheckCircle, FiTerminal, FiHardDrive,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, DataTable, Card, Badge, Button, StatCard, Toggle, Tabs, Avatar } from '../components'
import { useApp } from '../contexts/AppContext'
import { profile, subscription, plans, invoices, paymentMethod } from '../data/account'
import { devices } from '../data/devices'
import { relativeTime } from '../utils/format'
import { cn } from '../utils/cn'

function Field({ label, value, type = 'text', full }) {
  return (
    <label className={cn('block', full && 'sm:col-span-2')}>
      <span className="mb-1 block text-xs font-medium text-slate-500 dark:text-slate-400">{label}</span>
      <input defaultValue={value} type={type} className="focus-ring h-9 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-800 dark:border-ink-700 dark:bg-ink-800 dark:text-slate-200" />
    </label>
  )
}

export function Profile() {
  const { addToast } = useApp()
  return (
    <>
      <PageHeader title="Profile" description="Your account details" icon={FiUser} />
      <SectionTabs sectionId="account" />
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card className="lg:col-span-1">
          <div className="flex flex-col items-center text-center">
            <Avatar name={profile.name} color={profile.avatarColor} size="lg" className="!h-20 !w-20" />
            <h3 className="mt-3 text-lg font-bold text-slate-900 dark:text-white">{profile.name}</h3>
            <p className="text-sm text-slate-500 dark:text-slate-400">{profile.email}</p>
            <Badge tone="brand" className="mt-2">{profile.role}</Badge>
            <div className="mt-4 w-full space-y-2 border-t border-slate-100 pt-4 text-sm dark:border-ink-800">
              <div className="flex items-center justify-between"><span className="text-slate-500 dark:text-slate-400">Member since</span><span className="font-medium text-slate-800 dark:text-slate-100">{profile.joined}</span></div>
              <div className="flex items-center justify-between"><span className="text-slate-500 dark:text-slate-400">Plan</span><Badge tone="emerald">{subscription.plan}</Badge></div>
              <div className="flex items-center justify-between"><span className="text-slate-500 dark:text-slate-400">2FA</span><Badge tone={profile.twoFactor ? 'emerald' : 'rose'}>{profile.twoFactor ? 'Enabled' : 'Off'}</Badge></div>
            </div>
          </div>
        </Card>
        <Card title="Personal information" icon={FiUser} className="lg:col-span-2"
          action={<Button size="sm" variant="ghost" icon={FiEdit2}>Edit</Button>}>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Field label="Full name" value={profile.name} />
            <Field label="Email" value={profile.email} type="email" />
            <Field label="Phone" value={profile.phone} />
            <Field label="Timezone" value="America/Los_Angeles" />
            <Field label="Role" value={profile.role} full />
          </div>
          <div className="mt-4 flex justify-end">
            <Button onClick={() => addToast({ type: 'success', title: 'Saved', message: 'Profile updated (demo).' })}>Save changes</Button>
          </div>
        </Card>
      </div>
    </>
  )
}

export function Subscription() {
  const { addToast } = useApp()
  return (
    <>
      <PageHeader title="Subscription" description="Manage your plan and features" icon={FiZap} />
      <SectionTabs sectionId="account" />
      <Card className="mb-4 overflow-hidden" noPadding>
        <div className="flex flex-col gap-4 bg-gradient-to-r from-brand-600 to-violet-600 p-5 text-white sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2"><h3 className="text-xl font-bold">{subscription.plan}</h3><Badge className="!bg-white/20 !text-white">Active</Badge></div>
            <p className="mt-1 text-sm text-white/80">${subscription.price}/{subscription.cycle} · renews {subscription.renews}</p>
          </div>
          <div className="text-right">
            <p className="text-sm text-white/80">{subscription.devicesUsed} of {subscription.devices} devices</p>
            <div className="mt-1.5 h-2 w-40 overflow-hidden rounded-full bg-white/20"><div className="h-full rounded-full bg-white" style={{ width: `${(subscription.devicesUsed / subscription.devices) * 100}%` }} /></div>
          </div>
        </div>
        <div className="grid grid-cols-1 gap-x-6 gap-y-2 p-5 sm:grid-cols-2">
          {subscription.features.map((f) => (
            <div key={f.name} className="flex items-center gap-2 text-sm"><FiCheckCircle className="h-4 w-4 text-emerald-500" /><span className="text-slate-700 dark:text-slate-300">{f.name}</span></div>
          ))}
        </div>
      </Card>

      <h3 className="mb-3 text-sm font-semibold text-slate-500 dark:text-slate-400">Compare plans</h3>
      <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
        {plans.map((p) => (
          <div key={p.name} className={cn('surface relative flex flex-col p-5', p.highlight && 'ring-2 ring-brand-500')}>
            {p.highlight && <span className="absolute -top-2.5 left-1/2 -translate-x-1/2 rounded-full bg-brand-600 px-2.5 py-0.5 text-xs font-semibold text-white">Most popular</span>}
            <p className="font-semibold text-slate-800 dark:text-slate-100">{p.name}</p>
            <p className="mt-1"><span className="text-2xl font-bold text-slate-900 dark:text-white">${p.price}</span><span className="text-sm text-slate-400">/{p.cycle}</span></p>
            <ul className="mt-4 flex-1 space-y-2">
              {p.features.map((f) => <li key={f} className="flex items-start gap-2 text-sm text-slate-600 dark:text-slate-300"><FiCheck className="mt-0.5 h-4 w-4 shrink-0 text-emerald-500" />{f}</li>)}
            </ul>
            <Button className="mt-4 w-full" variant={p.current ? 'secondary' : 'primary'} disabled={p.current}
              onClick={() => addToast({ type: 'success', title: 'Plan change', message: `Switching to ${p.name} (demo).` })}>
              {p.current ? 'Current plan' : `Choose ${p.name}`}
            </Button>
          </div>
        ))}
      </div>
    </>
  )
}

export function Billing() {
  const { addToast } = useApp()
  const columns = [
    { key: 'id', header: 'Invoice', sortable: true, render: (i) => <span className="font-mono text-xs font-medium text-slate-700 dark:text-slate-200">{i.id}</span> },
    { key: 'plan', header: 'Plan', render: (i) => <span className="text-slate-600 dark:text-slate-300">{i.plan}</span> },
    { key: 'date', header: 'Date', sortable: true, render: (i) => <span className="text-slate-500 dark:text-slate-400">{i.date}</span> },
    { key: 'amount', header: 'Amount', align: 'right', sortable: true, render: (i) => <span className="font-medium text-slate-800 dark:text-slate-100">${i.amount.toFixed(2)}</span> },
    { key: 'status', header: 'Status', align: 'center', render: (i) => <Badge tone="emerald" icon={FiCheck}>{i.status}</Badge> },
    { key: 'a', header: '', align: 'right', searchable: false, render: (i) => <Button size="sm" variant="ghost" icon={FiDownload} onClick={(e) => { e.stopPropagation(); addToast({ type: 'success', title: 'Downloading', message: i.id }) }}>PDF</Button> },
  ]
  return (
    <>
      <PageHeader title="Billing" description="Payment method and invoice history" icon={FiCreditCard} />
      <SectionTabs sectionId="account" />
      <div className="mb-4 grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card title="Payment method" icon={FiCreditCard} className="lg:col-span-2">
          <div className="flex items-center justify-between rounded-xl border border-slate-100 p-4 dark:border-ink-800">
            <div className="flex items-center gap-3">
              <span className="flex h-10 w-14 items-center justify-center rounded-lg bg-gradient-to-br from-slate-700 to-slate-900 text-xs font-bold text-white">{paymentMethod.brand}</span>
              <div><p className="text-sm font-medium text-slate-800 dark:text-slate-100">•••• •••• •••• {paymentMethod.last4}</p><p className="text-xs text-slate-400">Expires {paymentMethod.expiry}</p></div>
            </div>
            <Button variant="secondary" size="sm" onClick={() => addToast({ type: 'info', title: 'Update card', message: 'Card management is disabled in this demo.' })}>Update</Button>
          </div>
        </Card>
        <Card title="Next payment" icon={FiClock}>
          <p className="text-2xl font-bold text-slate-900 dark:text-white">${subscription.price}</p>
          <p className="text-sm text-slate-400">due {subscription.renews}</p>
          <Button variant="soft" className="mt-3 w-full" onClick={() => addToast({ type: 'info', title: 'Manage billing', message: 'Demo only.' })}>Manage billing</Button>
        </Card>
      </div>
      <DataTable columns={columns} data={invoices} title="Invoices" searchable={false} emptyIcon={FiCreditCard} />
    </>
  )
}

export function Settings() {
  const { 
    theme, 
    setTheme, 
    addToast,
    retentionSettings,
    cleanupLogs,
    isCleaningUp,
    cleanupStatus,
    updateRetentionSettings,
    runDataCleanup,
    devices
  } = useApp()
  const [tab, setTab] = useState('general')
  const [notif, setNotif] = useState({ push: true, email: true, weekly: true, sms: false })
  const tabs = [
    { key: 'general', label: 'General', icon: FiSettings },
    { key: 'notifications', label: 'Notifications', icon: FiBell },
    { key: 'appearance', label: 'Appearance', icon: FiMonitor },
    { key: 'security', label: 'Security', icon: FiShield },
    { key: 'devices', label: 'Devices', icon: FiSmartphone },
    { key: 'retention', label: 'Data Retention', icon: FiTrash2 },
  ]
  return (
    <>
      <PageHeader title="Settings" description="Configure your RIZWIQ account" icon={FiSettings} />
      <SectionTabs sectionId="account" />
      <Tabs tabs={tabs} value={tab} onChange={setTab} className="mb-4" />

      {tab === 'general' && (
        <Card title="General" icon={FiSettings}>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Field label="Display name" value={profile.name} />
            <Field label="Email" value={profile.email} type="email" />
            <label className="block"><span className="mb-1 block text-xs font-medium text-slate-500 dark:text-slate-400">Language</span>
              <select className="focus-ring h-9 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-800 dark:border-ink-700 dark:bg-ink-800 dark:text-slate-200"><option>English (US)</option><option>Español</option><option>Français</option></select>
            </label>
            <label className="block"><span className="mb-1 block text-xs font-medium text-slate-500 dark:text-slate-400">Timezone</span>
              <select className="focus-ring h-9 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-800 dark:border-ink-700 dark:bg-ink-800 dark:text-slate-200"><option>America/Los_Angeles</option><option>America/New_York</option><option>UTC</option></select>
            </label>
          </div>
          <div className="mt-4 flex justify-end"><Button onClick={() => addToast({ type: 'success', title: 'Saved', message: 'Settings updated (demo).' })}>Save</Button></div>
        </Card>
      )}

      {tab === 'notifications' && (
        <Card title="Notifications" icon={FiBell}>
          <div className="space-y-1">
            <Toggle label="Push notifications" description="Alerts on your devices" checked={notif.push} onChange={(v) => setNotif((n) => ({ ...n, push: v }))} className="rounded-lg p-2.5 hover:bg-slate-50 dark:hover:bg-ink-800/50" />
            <Toggle label="Email notifications" description="Summaries and critical alerts by email" checked={notif.email} onChange={(v) => setNotif((n) => ({ ...n, email: v }))} className="rounded-lg p-2.5 hover:bg-slate-50 dark:hover:bg-ink-800/50" />
            <Toggle label="SMS notifications" description="Critical alerts by text message" checked={notif.sms} onChange={(v) => setNotif((n) => ({ ...n, sms: v }))} className="rounded-lg p-2.5 hover:bg-slate-50 dark:hover:bg-ink-800/50" />
            <Toggle label="Weekly digest" description="A summary every Sunday" checked={notif.weekly} onChange={(v) => setNotif((n) => ({ ...n, weekly: v }))} className="rounded-lg p-2.5 hover:bg-slate-50 dark:hover:bg-ink-800/50" />
          </div>
        </Card>
      )}

      {tab === 'appearance' && (
        <Card title="Appearance" icon={FiMonitor}>
          <p className="mb-2 text-sm font-medium text-slate-700 dark:text-slate-200">Theme</p>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3 sm:max-w-xl">
            {[
              { k: 'cyber', label: 'RIZWIQ Cyber', icon: FiShield },
              { k: 'hacker', label: 'Matrix Hacker', icon: FiTerminal },
              { k: 'dark', label: 'Classic Dark', icon: FiMoon }
            ].map((o) => (
              <button key={o.k} onClick={() => setTheme(o.k)} className={cn('flex items-center gap-3 rounded-xl border p-4 transition-all', theme === o.k ? 'border-cyan-500 ring-1 ring-cyan-500' : 'border-slate-200 hover:border-slate-300 dark:border-ink-700')}>
                <span className={cn('flex h-10 w-10 items-center justify-center rounded-lg', theme === o.k ? 'bg-gradient-to-r from-[#39FF14] to-[#00E5FF] text-slate-950 font-bold' : 'bg-slate-100 text-slate-500 dark:bg-ink-800')}><o.icon className="h-5 w-5" /></span>
                <span className="text-sm font-medium text-slate-800 dark:text-slate-100">{o.label}</span>
                {theme === o.k && <FiCheck className="ml-auto h-4 w-4 text-cyan-500" />}
              </button>
            ))}
          </div>
          <p className="mt-5 text-xs text-slate-400">The theme preference is saved to your browser.</p>
        </Card>
      )}

      {tab === 'security' && (
        <div className="space-y-4">
          <Card title="Two-factor authentication" icon={FiShield}>
            <Toggle label="Enable 2FA" description="Require a verification code at sign-in" checked={profile.twoFactor} onChange={() => addToast({ type: 'info', title: 'Security', message: '2FA settings are disabled in this demo.' })} />
          </Card>
          <Card title="Password" icon={FiLock}>
            <div className="flex items-center justify-between"><p className="text-sm text-slate-500 dark:text-slate-400">Last changed 3 months ago</p><Button variant="secondary" size="sm" onClick={() => addToast({ type: 'info', title: 'Password', message: 'Demo only.' })}>Change password</Button></div>
          </Card>
          <Card title="Active sessions" icon={FiGlobe}>
            <div className="space-y-2">
              {[{ d: 'Chrome · macOS', loc: 'San Francisco, CA', now: true }, { d: 'RIZWIQ App · iPhone', loc: 'San Francisco, CA', now: false }].map((s) => (
                <div key={s.d} className="flex items-center justify-between rounded-lg border border-slate-100 p-3 dark:border-ink-800">
                  <div><p className="text-sm font-medium text-slate-800 dark:text-slate-100">{s.d}</p><p className="text-xs text-slate-400">{s.loc}</p></div>
                  {s.now ? <Badge tone="emerald" dot>This device</Badge> : <Button size="sm" variant="ghost" icon={FiLogOut} onClick={() => addToast({ type: 'success', title: 'Signed out', message: s.d })}>Sign out</Button>}
                </div>
              ))}
            </div>
          </Card>
        </div>
      )}

      {tab === 'devices' && (
        <Card title="Connected devices" icon={FiSmartphone}>
          <div className="space-y-2">
            {devices.map((d) => (
              <div key={d.id} className="flex items-center gap-3 rounded-lg border border-slate-100 p-3 dark:border-ink-800">
                <span className={cn('flex h-10 w-10 items-center justify-center rounded-xl', d.online ? 'bg-emerald-50 text-emerald-600 dark:bg-emerald-500/15 dark:text-emerald-400' : 'bg-slate-100 text-slate-400 dark:bg-ink-800')}><FiSmartphone className="h-5 w-5" /></span>
                <div className="min-w-0 flex-1"><p className="truncate text-sm font-medium text-slate-800 dark:text-slate-100">{d.name}</p><p className="text-xs text-slate-400">{d.model} · {d.online ? 'Online' : relativeTime(d.lastActive)}</p></div>
                <Button size="sm" variant="ghost" icon={FiTrash2} onClick={() => addToast({ type: 'info', title: 'Remove device', message: 'Disabled in this demo.' })}>Remove</Button>
              </div>
            ))}
          </div>
        </Card>
      )}

      {tab === 'retention' && (
        <div className="space-y-4">
          <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
            <Card title="Retention Policy" icon={FiClock} className="lg:col-span-1">
              <p className="mb-4 text-xs text-slate-500 dark:text-slate-400 font-medium">
                Configure how long telemetry and media data collected from monitored devices should be kept. Expired data will be automatically pruned.
              </p>
              <label className="block">
                <span className="mb-2 block text-xs font-semibold text-slate-700 dark:text-slate-300">Retention Period</span>
                <select 
                  value={retentionSettings.period} 
                  onChange={(e) => updateRetentionSettings(e.target.value)}
                  disabled={isCleaningUp}
                  className="focus-ring h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-800 dark:border-ink-700 dark:bg-ink-800 dark:text-slate-200"
                >
                  <option value="1">1 Day</option>
                  <option value="3">3 Days (Default)</option>
                  <option value="7">7 Days</option>
                  <option value="15">15 Days</option>
                  <option value="30">30 Days</option>
                  <option value="never">Never (Keep Forever)</option>
                </select>
              </label>
              <div className="mt-6 flex justify-end">
                <Button 
                  onClick={runDataCleanup} 
                  loading={isCleaningUp} 
                  variant="primary" 
                  icon={FiTrash2}
                  className="w-full shadow-lg shadow-rose-500/10 hover:shadow-rose-500/20"
                >
                  Run Cleanup Now
                </Button>
              </div>
            </Card>

            <Card title="Cleanup Statistics" icon={FiHardDrive} className="lg:col-span-2">
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="rounded-xl border border-slate-100 bg-slate-50/50 p-4 dark:border-ink-800 dark:bg-ink-900/50">
                  <p className="text-xs font-medium text-slate-400">Last Cleanup Time</p>
                  <p className="mt-1 text-sm font-bold text-slate-800 dark:text-white">
                    {retentionSettings.lastCleanup > 0 
                      ? new Date(retentionSettings.lastCleanup).toLocaleString() 
                      : 'Never'}
                  </p>
                </div>
                <div className="rounded-xl border border-slate-100 bg-slate-50/50 p-4 dark:border-ink-800 dark:bg-ink-900/50">
                  <p className="text-xs font-medium text-slate-400">Next Scheduled Run</p>
                  <p className="mt-1 text-sm font-bold text-slate-800 dark:text-white">
                    {retentionSettings.period === 'never' 
                      ? 'Disabled' 
                      : (retentionSettings.nextCleanup > 0 
                        ? new Date(retentionSettings.nextCleanup).toLocaleString() 
                        : 'Scheduled')}
                  </p>
                </div>
                <div className="rounded-xl border border-slate-100 bg-slate-50/50 p-4 dark:border-ink-800 dark:bg-ink-900/50">
                  <p className="text-xs font-medium text-slate-400">Storage Currently Used</p>
                  <p className="mt-1 text-lg font-black text-cyan-500">
                    {retentionSettings.storageUsedHuman}
                  </p>
                  <p className="text-[10px] text-slate-400">Hostinger uploads dir</p>
                </div>
                <div className="rounded-xl border border-slate-100 bg-slate-50/50 p-4 dark:border-ink-800 dark:bg-ink-900/50">
                  <p className="text-xs font-medium text-slate-400">Records Scheduled for Deletion</p>
                  <p className="mt-1 text-lg font-black text-rose-500">
                    {retentionSettings.expiredRecordsCount}
                  </p>
                  <p className="text-[10px] text-slate-400">Across Hostinger & Firebase</p>
                </div>
              </div>
              
              {retentionSettings.expiredRecordsCount > 0 && retentionSettings.period !== 'never' && (
                <div className="mt-4 rounded-lg bg-amber-50 p-3 text-xs text-amber-800 border border-amber-200 dark:bg-amber-950/20 dark:text-amber-300 dark:border-amber-900/50">
                  <strong>Notice:</strong> There are {retentionSettings.expiredRecordsCount} expired records. Running cleanup will permanently delete them and reclaim server space.
                </div>
              )}
            </Card>
          </div>

          {(cleanupLogs.length > 0 || isCleaningUp) && (
            <Card title="Live Execution Log" icon={FiTerminal} className="w-full">
              <div className="relative overflow-hidden rounded-xl border border-emerald-500/20 bg-black/95 p-4 shadow-2xl">
                <div className="absolute right-4 top-4 flex gap-1.5 items-center">
                  <span className={`h-2.5 w-2.5 rounded-full ${cleanupStatus === 'cleaning' ? 'bg-amber-400 animate-pulse' : (cleanupStatus === 'success' ? 'bg-emerald-500' : (cleanupStatus === 'error' ? 'bg-rose-500' : 'bg-slate-500'))}`} />
                  <span className="text-[10px] font-bold font-mono text-slate-500 uppercase">{cleanupStatus}</span>
                </div>
                <div className="h-60 overflow-y-auto font-mono text-xs text-emerald-400 space-y-1.5 scrollbar-thin scrollbar-thumb-emerald-500/20 scrollbar-track-transparent pr-2">
                  {cleanupLogs.map((log, idx) => (
                    <div key={idx} className="whitespace-pre-wrap leading-relaxed">
                      {log.startsWith('CRITICAL') || log.startsWith('ERROR') || log.includes('Failed') ? (
                        <span className="text-rose-500">{log}</span>
                      ) : (log.startsWith('WARNING') || log.includes('warning') ? (
                        <span className="text-amber-400">{log}</span>
                      ) : log)}
                    </div>
                  ))}
                  {cleanupStatus === 'cleaning' && (
                    <div className="flex items-center gap-1.5 text-emerald-500 font-bold animate-pulse">
                      <span className="inline-block h-3.5 w-2 bg-emerald-500" />
                      <span>Optimizing data stores...</span>
                    </div>
                  )}
                </div>
              </div>
            </Card>
          )}
        </div>
      )}
    </>
  )
}
