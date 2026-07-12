import { useState, useMemo } from 'react'
import {
  FiMessageSquare, FiSend, FiSearch, FiCalendar, FiClock,
  FiChevronRight, FiUser, FiInfo, FiTrendingUp, FiFilter, FiDownload, FiRotateCcw
} from 'react-icons/fi'
import {
  FaWhatsapp, FaInstagram, FaSnapchat, FaLinkedin, FaTelegram,
  FaFacebookMessenger, FaSignal, FaDiscord, FaSms, FaEnvelope, FaGlobe, FaComments
} from 'react-icons/fa'
import { PageHeader, SectionTabs, Card, Badge, Button, StatCard, Avatar, ChartCard } from '../components'
import { useApp } from '../contexts/AppContext'
import { relativeTime, formatDateTime } from '../utils/format'
import { cn } from '../utils/cn'
import { useChartTheme } from '../hooks/useChartTheme'
import { ResponsiveContainer, BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, Cell } from 'recharts'

// List of Categories whitelisted and prioritized
const APP_CATEGORIES = [
  { name: 'WhatsApp', packageIds: ['com.whatsapp', 'com.whatsapp.w4b'], icon: FaWhatsapp, tint: '#25D366' },
  { name: 'Gmail & Mails', packageIds: ['com.google.android.gm', 'com.microsoft.office.outlook', 'com.yahoo.mobile.client.android.mail'], icon: FaEnvelope, tint: '#D9534F' },
  { name: 'Instagram', packageIds: ['com.instagram.android'], icon: FaInstagram, tint: '#E1306C' },
  { name: 'Snapchat', packageIds: ['com.snapchat.android'], icon: FaSnapchat, tint: '#FFCC00' },
  { name: 'LinkedIn', packageIds: ['com.linkedin.android'], icon: FaLinkedin, tint: '#0077B5' },
  { name: 'Telegram', packageIds: ['org.telegram.messenger', 'org.telegram.plus', 'org.telegram.messenger.web'], icon: FaTelegram, tint: '#229ED9' },
  { name: 'Facebook Messenger', packageIds: ['com.facebook.orca', 'com.facebook.mlite'], icon: FaFacebookMessenger, tint: '#0099FF' },
  { name: 'Signal', packageIds: ['org.thoughtcrime.securesms'], icon: FaSignal, tint: '#2C6BED' },
  { name: 'Browser Notification', packageIds: ['com.android.chrome', 'com.sec.android.app.sbrowser', 'org.mozilla.firefox', 'com.microsoft.emmx'], icon: FaGlobe, tint: '#00A8B5' },
  { name: 'SMS & Messages', packageIds: ['com.android.phone', 'com.samsung.android.messaging', 'com.google.android.apps.messaging'], icon: FaSms, tint: '#607D8B' },
  { name: 'Discord', packageIds: ['com.discord'], icon: FaDiscord, tint: '#5865F2' },
  { name: 'Other Notifications', packageIds: [], icon: FaComments, tint: '#78909C' }
]

function getMessageCategory(msg) {
  const pkg = (msg.packageName || '').toLowerCase()
  const appName = (msg.appName || '').toLowerCase()
  
  const found = APP_CATEGORIES.find(cat => 
    cat.packageIds.some(id => pkg.includes(id))
  )
  if (found) return found

  if (pkg.includes('mail') || pkg.includes('email') || appName.includes('mail') || appName.includes('email')) {
    return APP_CATEGORIES.find(cat => cat.name === 'Gmail & Mails')
  }
  if (pkg.includes('browser') || pkg.includes('chrome') || pkg.includes('firefox') || pkg.includes('opera') || pkg.includes('sbrowser')) {
    return APP_CATEGORIES.find(cat => cat.name === 'Browser Notification')
  }
  return APP_CATEGORIES[APP_CATEGORIES.length - 1] // Other
}

function isChildName(name) {
  const lower = (name || '').trim().toLowerCase()
  return lower === 'me' || lower === 'you' || lower === 'me (child)' || lower === 'child' || lower.startsWith('me (child)')
}

function getConversationKey(msg) {
  const title = (msg.title || '').trim()
  const sender = (msg.sender || '').trim()
  if (title && !isChildName(title)) return title
  if (sender && !isChildName(sender)) return sender
  return 'Discussion'
}

function isMessageFromChild(msg) {
  const senderLower = (msg.sender || '').toLowerCase().trim()
  const textLower = (msg.text || '').toLowerCase().trim()
  return senderLower === 'me' || 
         senderLower === 'you' || 
         senderLower === 'me (child)' || 
         senderLower === 'child' ||
         senderLower.startsWith('me (child)') ||
         textLower.startsWith('you:') || 
         textLower.startsWith('me:')
}

export function InstantMessages() {
  const { instantMessages } = useApp()
  const c = useChartTheme()
  
  const [activeTab, setActiveTab] = useState('messages') // 'messages' | 'analytics'
  const [selectedApp, setSelectedApp] = useState(APP_CATEGORIES[0])
  const [selectedContact, setSelectedContact] = useState(null)
  
  // Search & Filter state
  const [searchQuery, setSearchQuery] = useState('')
  const [dateFilter, setDateFilter] = useState('')
  const [contactSearch, setContactSearch] = useState('')

  // Export demo handler
  const handleExport = () => {
    alert("Exporting chat conversation to PDF...")
  }

  // Filter messages belonging to the selected app category
  const appMessages = useMemo(() => {
    return instantMessages.filter(msg => {
      const cat = getMessageCategory(msg)
      return cat.name === selectedApp.name
    })
  }, [instantMessages, selectedApp])

  // Group messages by contact key
  const groupedContacts = useMemo(() => {
    const groups = {}
    appMessages.forEach(msg => {
      const key = getConversationKey(msg)
      if (!groups[key]) {
        groups[key] = {
          name: key,
          messages: [],
          lastMessage: null,
          lastTimestamp: 0
        }
      }
      groups[key].messages.push(msg)
      if (msg.timestamp > groups[key].lastTimestamp) {
        groups[key].lastTimestamp = msg.timestamp
        groups[key].lastMessage = msg
      }
    })

    return Object.values(groups)
      .filter(contact => 
        contact.name.toLowerCase().includes(contactSearch.toLowerCase())
      )
      .sort((a, b) => b.lastTimestamp - a.lastTimestamp)
  }, [appMessages, contactSearch])

  // Auto-select first contact when category or device changes
  useMemo(() => {
    if (groupedContacts.length > 0) {
      // Keep selected contact if still present in group, else select first
      const exists = groupedContacts.find(c => c.name === selectedContact)
      if (!exists) {
        setSelectedContact(groupedContacts[0].name)
      }
    } else {
      setSelectedContact(null)
    }
  }, [groupedContacts])

  // Filter chat timeline based on selected contact, search, and date filters
  const chatTimeline = useMemo(() => {
    if (!selectedContact) return []
    const contactObj = groupedContacts.find(c => c.name === selectedContact)
    if (!contactObj) return []

    return contactObj.messages
      .filter(msg => {
        const textMatch = searchQuery === '' || (msg.text || '').toLowerCase().includes(searchQuery.toLowerCase())
        let dateMatch = true
        if (dateFilter) {
          const msgDate = new Date(msg.timestamp).toISOString().split('T')[0]
          dateMatch = msgDate === dateFilter
        }
        return textMatch && dateMatch
      })
      .sort((a, b) => a.timestamp - b.timestamp)
  }, [selectedContact, groupedContacts, searchQuery, dateFilter])

  // Analytics Helpers
  const totalCount = instantMessages.length
  
  const topContacts = useMemo(() => {
    const counts = {}
    instantMessages.forEach(msg => {
      const contact = getConversationKey(msg)
      counts[contact] = (counts[contact] || 0) + 1
    })
    return Object.entries(counts)
      .map(([name, count]) => ({ name, count }))
      .sort((a, b) => b.count - a.count)
      .slice(0, 5)
  }, [instantMessages])

  const hourlyChartData = useMemo(() => {
    const buckets = Array.from({ length: 24 }, (_, i) => ({ hour: `${i}:00`, count: 0 }))
    instantMessages.forEach(msg => {
      const dateObj = new Date(msg.timestamp)
      const hour = dateObj.getHours()
      buckets[hour].count++
    })
    return buckets
  }, [instantMessages])

  const mostActiveApp = useMemo(() => {
    const counts = {}
    instantMessages.forEach(msg => {
      const cat = getMessageCategory(msg)
      counts[cat.name] = (counts[cat.name] || 0) + 1
    })
    return Object.entries(counts).sort((a, b) => b[1] - a[1])[0]?.[0] || 'None'
  }, [instantMessages])

  return (
    <div className="flex h-[calc(100vh-100px)] flex-col">
      <PageHeader
        title="Instant Messages"
        description="Monitor notifications from social media networks and messaging apps"
        icon={FiMessageSquare}
        actions={
          <div className="flex items-center gap-2">
            <Button variant="secondary" icon={FiDownload} onClick={handleExport}>
              Export Chat
            </Button>
          </div>
        }
      />
      
      <SectionTabs sectionId="messages" />

      {/* Internal Tabs Selectors */}
      <div className="mb-4 flex items-center justify-between border-b border-slate-200 pb-3 dark:border-ink-800">
        <div className="inline-flex items-center gap-1 rounded-xl bg-slate-100 p-1 dark:bg-ink-800">
          <button
            onClick={() => setActiveTab('messages')}
            className={cn(
              "inline-flex items-center gap-1.5 rounded-lg px-4 py-2 text-sm font-medium transition-colors",
              activeTab === 'messages'
                ? "bg-white text-brand-700 shadow-sm dark:bg-ink-700 dark:text-white"
                : "text-slate-500 hover:text-slate-700 dark:text-slate-400 dark:hover:text-slate-200"
            )}
          >
            <FiMessageSquare className="h-4 w-4" />
            Social Chats
          </button>
          <button
            onClick={() => setActiveTab('analytics')}
            className={cn(
              "inline-flex items-center gap-1.5 rounded-lg px-4 py-2 text-sm font-medium transition-colors",
              activeTab === 'analytics'
                ? "bg-white text-brand-700 shadow-sm dark:bg-ink-700 dark:text-white"
                : "text-slate-500 hover:text-slate-700 dark:text-slate-400 dark:hover:text-slate-200"
            )}
          >
            <FiTrendingUp className="h-4 w-4" />
            Analytics
          </button>
        </div>
      </div>

      {activeTab === 'messages' ? (
        /* Social Messaging split layout */
        <div className="grid flex-1 grid-cols-1 overflow-hidden rounded-2xl border border-slate-200 bg-white dark:border-ink-800 dark:bg-ink-900 md:grid-cols-12">
          
          {/* 1. Left Sidebar: Apps (4 cols on medium) */}
          <div className="border-r border-slate-200 dark:border-ink-800 md:col-span-3 flex flex-col h-full overflow-hidden">
            <div className="bg-slate-50/50 p-3.5 border-b border-slate-200 dark:bg-ink-950/20 dark:border-ink-800">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-400">Applications</h3>
            </div>
            
            <div className="flex-1 overflow-y-auto divide-y divide-slate-100 dark:divide-ink-800/40 p-2 space-y-1">
              {APP_CATEGORIES.map(app => {
                const count = instantMessages.filter(m => getMessageCategory(m).name === app.name).length
                const active = selectedApp.name === app.name
                const AppIcon = app.icon
                
                return (
                  <button
                    key={app.name}
                    onClick={() => {
                      setSelectedApp(app)
                      setContactSearch('')
                    }}
                    className={cn(
                      "flex w-full items-center justify-between rounded-xl px-3 py-2.5 text-left text-sm transition-all duration-200",
                      active
                        ? "bg-brand-500/10 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300 font-semibold"
                        : "text-slate-600 hover:bg-slate-50 hover:text-slate-800 dark:text-slate-400 dark:hover:bg-ink-800/60 dark:hover:text-slate-200"
                    )}
                  >
                    <div className="flex items-center gap-3">
                      <span
                        className="flex h-9 w-9 items-center justify-center rounded-xl text-white shadow-sm transition-transform group-hover:scale-105"
                        style={{ backgroundColor: app.tint }}
                      >
                        <AppIcon className="h-4.5 w-4.5" />
                      </span>
                      <div>
                        <p className="truncate">{app.name}</p>
                      </div>
                    </div>
                    
                    {count > 0 && (
                      <span className={cn(
                        "rounded-full px-2 py-0.5 text-xs font-bold",
                        active ? "bg-brand-500 text-white" : "bg-slate-100 text-slate-500 dark:bg-ink-800 dark:text-slate-400"
                      )}>
                        {count}
                      </span>
                    )}
                  </button>
                )
              })}
            </div>
          </div>

          {/* 2. Middle Pane: Conversations List (4 cols on medium) */}
          <div className="border-r border-slate-200 dark:border-ink-800 md:col-span-4 flex flex-col h-full overflow-hidden">
            <div className="p-3 border-b border-slate-200 dark:border-ink-800 bg-slate-50/50 dark:bg-ink-950/20">
              <div className="relative">
                <FiSearch className="absolute top-2.5 left-2.5 h-4 w-4 text-slate-400" />
                <input
                  type="text"
                  placeholder="Search contacts…"
                  value={contactSearch}
                  onChange={(e) => setContactSearch(e.target.value)}
                  className="w-full rounded-xl border border-slate-200 bg-white py-1.5 pr-3 pl-8 text-xs outline-none focus:border-brand-500 dark:border-ink-800 dark:bg-ink-950 dark:text-slate-200"
                />
              </div>
            </div>

            <div className="flex-1 overflow-y-auto p-2 space-y-1">
              {groupedContacts.length > 0 ? (
                groupedContacts.map(contact => {
                  const active = selectedContact === contact.name
                  return (
                    <button
                      key={contact.name}
                      onClick={() => setSelectedContact(contact.name)}
                      className={cn(
                        "flex w-full items-center gap-3 rounded-xl p-3 text-left text-sm transition-all duration-200",
                        active
                          ? "bg-slate-100 dark:bg-ink-800/80 shadow-sm border border-slate-200/50 dark:border-ink-700/30"
                          : "hover:bg-slate-50/70 dark:hover:bg-ink-800/40 border border-transparent"
                      )}
                    >
                      <Avatar name={contact.name} size="sm" />
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center justify-between">
                          <p className="truncate font-semibold text-slate-800 dark:text-slate-100">{contact.name}</p>
                          <p className="text-[10px] text-slate-400 whitespace-nowrap">
                            {relativeTime(contact.lastTimestamp)}
                          </p>
                        </div>
                        <p className="truncate text-xs text-slate-400 mt-0.5">
                          {contact.lastMessage?.text || ''}
                        </p>
                      </div>
                      <FiChevronRight className="h-4 w-4 text-slate-300" />
                    </button>
                  )
                })
              ) : (
                <div className="flex flex-col items-center justify-center h-full py-16 text-center text-slate-400">
                  <FiUser className="h-8 w-8 mb-2 opacity-50" />
                  <p className="text-xs">No active chats in this application.</p>
                </div>
              )}
            </div>
          </div>

          {/* 3. Right Pane: Chat Window (5 cols on medium) */}
          <div className="md:col-span-5 flex flex-col h-full overflow-hidden bg-slate-50/20 dark:bg-ink-950/5">
            {selectedContact ? (
              <>
                {/* Chat Header and Search Filters */}
                <div className="border-b border-slate-200 p-3.5 bg-white dark:border-ink-800 dark:bg-ink-900">
                  <div className="flex items-center justify-between mb-3">
                    <div className="flex items-center gap-2">
                      <Avatar name={selectedContact} size="sm" />
                      <div>
                        <p className="font-bold text-slate-800 dark:text-slate-100">{selectedContact}</p>
                        <p className="text-[10px] text-slate-400">Synchronized via {selectedApp.name}</p>
                      </div>
                    </div>
                  </div>
                  
                  {/* Inline filters */}
                  <div className="flex items-center gap-2">
                    <div className="relative flex-1">
                      <FiSearch className="absolute top-2.5 left-2.5 h-3.5 w-3.5 text-slate-400" />
                      <input
                        type="text"
                        placeholder="Search conversation..."
                        value={searchQuery}
                        onChange={(e) => setSearchQuery(e.target.value)}
                        className="w-full rounded-lg border border-slate-200 bg-slate-50 py-1.5 pr-2.5 pl-8 text-xs outline-none focus:border-brand-500 dark:border-ink-800 dark:bg-ink-950 dark:text-slate-200"
                      />
                    </div>
                    <div className="relative w-32 shrink-0">
                      <FiCalendar className="absolute top-2.5 left-2.5 h-3.5 w-3.5 text-slate-400 pointer-events-none" />
                      <input
                        type="date"
                        value={dateFilter}
                        onChange={(e) => setDateFilter(e.target.value)}
                        className="w-full rounded-lg border border-slate-200 bg-slate-50 py-1.5 pr-2.5 pl-8 text-xs outline-none focus:border-brand-500 dark:border-ink-800 dark:bg-ink-950 dark:text-slate-200 [color-scheme:dark]"
                      />
                    </div>
                    {(searchQuery || dateFilter) && (
                      <button
                        onClick={() => { setSearchQuery(''); setDateFilter(''); }}
                        className="rounded-lg bg-slate-100 p-1.5 text-slate-400 hover:bg-slate-200 hover:text-slate-600 dark:bg-ink-800 dark:hover:bg-ink-700"
                        title="Clear filters"
                      >
                        <FiRotateCcw className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                </div>

                {/* Chat Timeline list */}
                <div className="flex-1 overflow-y-auto p-4 space-y-3.5">
                  {chatTimeline.length > 0 ? (
                    chatTimeline.map(msg => {
                      const child = isMessageFromChild(msg)
                      return (
                        <div key={msg.id} className={cn("flex", child ? "justify-end" : "justify-start")}>
                          <div className={cn("max-w-[82%]", child ? "items-end" : "items-start")}>
                            <div className="flex items-center gap-1.5 mb-1 px-1">
                              <span className="text-[10px] font-bold text-slate-500 dark:text-slate-400">
                                {child ? "Child" : msg.sender || msg.title}
                              </span>
                              <span className="text-[9px] text-slate-400">
                                {formatDateTime(msg.timestamp)}
                              </span>
                            </div>
                            <div className={cn(
                              "rounded-2xl px-4 py-2.5 text-sm shadow-sm",
                              child 
                                ? "rounded-tr-none bg-brand-600 text-white font-medium"
                                : "rounded-tl-none bg-white text-slate-800 dark:bg-ink-800 dark:text-slate-100 border border-slate-200/50 dark:border-ink-700/40"
                            )}>
                              <p className="leading-relaxed break-words">{msg.text}</p>
                            </div>
                          </div>
                        </div>
                      )
                    })
                  ) : (
                    <div className="flex flex-col items-center justify-center h-full text-slate-400">
                      <FiMessageSquare className="h-8 w-8 mb-2 opacity-50" />
                      <p className="text-xs">No messages matching filters in this thread.</p>
                    </div>
                  )}
                </div>
              </>
            ) : (
              <div className="flex flex-col items-center justify-center h-full py-16 text-center text-slate-400">
                <FiMessageSquare className="h-12 w-12 mb-3 opacity-50 text-slate-300" />
                <h4 className="font-semibold text-slate-700 dark:text-slate-300">No Chat Selected</h4>
                <p className="text-xs mt-1 max-w-xs">Select an application and a conversation from the lists to view the message history.</p>
              </div>
            )}
          </div>

        </div>
      ) : (
        /* Analytics View */
        <div className="flex-1 overflow-y-auto space-y-4">
          <div className="grid grid-cols-2 gap-3 lg:grid-cols-4">
            <StatCard label="Total notifications" value={totalCount} icon={FiMessageSquare} tone="brand" />
            <StatCard label="WhatsApp logs" value={instantMessages.filter(m => getMessageCategory(m).name === 'WhatsApp').length} icon={FaWhatsapp} tone="emerald" />
            <StatCard label="Instagram logs" value={instantMessages.filter(m => getMessageCategory(m).name === 'Instagram').length} icon={FaInstagram} tone="rose" />
            <StatCard label="LinkedIn logs" value={instantMessages.filter(m => getMessageCategory(m).name === 'LinkedIn').length} icon={FaLinkedin} tone="sky" />
          </div>

          <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
            {/* Recharts chart */}
            <ChartCard title="Messaging Hourly Pattern" subtitle="Total captured notification event volume by hour" icon={FiClock} className="lg:col-span-2" height={320}>
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={hourlyChartData} margin={{ top: 10, right: 12, left: -22, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke={c.grid} vertical={false} />
                  <XAxis dataKey="hour" tick={c.tickStyle} axisLine={false} tickLine={false} />
                  <YAxis tick={c.tickStyle} axisLine={false} tickLine={false} />
                  <Tooltip contentStyle={c.tooltip} formatter={(v) => `${v} events`} cursor={{ fill: c.grid, opacity: 0.3 }} />
                  <Bar dataKey="count" fill="#4f46e5" radius={[4, 4, 0, 0]} barSize={18}>
                    {hourlyChartData.map((e, index) => (
                      <Cell key={`cell-${index}`} fill={e.count > 0 ? '#6366f1' : '#cbd5e1'} />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </ChartCard>

            {/* App Distribution */}
            <Card title="Application Distribution" subtitle="Share of notifications by platform" icon={FiInfo}>
              <div className="space-y-4">
                {APP_CATEGORIES.map(cat => {
                  const count = instantMessages.filter(m => getMessageCategory(m).name === cat.name).length
                  if (count === 0) return null
                  const pct = Math.round((count / totalCount) * 100)
                  return (
                    <div key={cat.name}>
                      <div className="mb-1 flex items-center justify-between text-xs font-semibold">
                        <span className="text-slate-600 dark:text-slate-300">{cat.name}</span>
                        <span className="text-slate-400">{count} ({pct}%)</span>
                      </div>
                      <div className="h-2.5 overflow-hidden rounded-full bg-slate-100 dark:bg-ink-800">
                        <div className="h-full rounded-full" style={{ width: `${pct}%`, backgroundColor: cat.tint }} />
                      </div>
                    </div>
                  )
                })}
              </div>
            </Card>
          </div>

          {/* Top Active Contacts */}
          <Card title="Top Active Contacts" icon={FiUser}>
            {topContacts.length > 0 ? (
              <div className="divide-y divide-slate-100 dark:divide-ink-800/40">
                {topContacts.map((item, idx) => (
                  <div key={item.name} className="flex items-center justify-between py-3">
                    <div className="flex items-center gap-3">
                      <span className="flex h-7 w-7 items-center justify-center rounded-lg bg-slate-100 text-xs font-bold text-slate-500 dark:bg-ink-850 dark:text-slate-400">
                        {idx + 1}
                      </span>
                      <Avatar name={item.name} size="sm" />
                      <span className="text-sm font-semibold text-slate-800 dark:text-slate-100">{item.name}</span>
                    </div>
                    <Badge tone="brand">{item.count} events</Badge>
                  </div>
                ))}
              </div>
            ) : (
              <div className="py-8 text-center text-slate-400">No messaging activities observed yet.</div>
            )}
          </Card>
        </div>
      )}
    </div>
  )
}
