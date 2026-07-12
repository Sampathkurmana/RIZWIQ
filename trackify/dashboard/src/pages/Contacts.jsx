import { useState } from 'react'
import { FiUsers, FiStar, FiPhone, FiMessageSquare, FiSlash, FiMail, FiUserCheck, FiUserX, FiHeart } from 'react-icons/fi'
import { PageHeader, SectionTabs, DataTable, Card, Badge, Avatar, Button, StatCard, EmptyState } from '../components'
import { useApp } from '../contexts/AppContext'
import { contacts as mockContacts } from '../data/contacts'
import { relativeTime } from '../utils/format'
import { cn } from '../utils/cn'

export function ContactList() {
  const { contacts, blockNumber, addToast } = useApp()
  const [favs, setFavs] = useState(new Set())
  const toggleFav = (c) => {
    setFavs((prev) => { const n = new Set(prev); n.has(c.id) ? n.delete(c.id) : n.add(c.id); return n })
  }
  const data = contacts.filter((c) => !c.blocked)
  const columns = [
    { key: 'name', header: 'Name', sortable: true, render: (c) => (
      <div className="flex items-center gap-2.5">
        <Avatar name={c.name} size="sm" />
        <div className="min-w-0">
          <p className="truncate font-medium text-slate-800 dark:text-slate-100">{c.name}</p>
          <p className="truncate text-xs text-slate-400">{c.company || '—'}</p>
        </div>
      </div>
    ) },
    { key: 'number', header: 'Number', render: (c) => <span className="text-slate-600 dark:text-slate-300">{c.number}</span> },
    { key: 'email', header: 'Email', render: (c) => <span className="text-slate-500 dark:text-slate-400">{c.email || '—'}</span> },
    { key: 'calls', header: 'Calls', align: 'center', sortable: true, render: (c) => <span className="text-slate-600 dark:text-slate-300">{c.calls}</span> },
    { key: 'messages', header: 'Messages', align: 'center', sortable: true, render: (c) => <span className="text-slate-600 dark:text-slate-300">{c.messages}</span> },
    { key: 'lastContacted', header: 'Last contacted', align: 'right', sortable: true, sortValue: (c) => c.lastContacted ? new Date(c.lastContacted).getTime() : 0, render: (c) => <span className="whitespace-nowrap text-slate-500 dark:text-slate-400">{c.lastContacted ? relativeTime(c.lastContacted) : '—'}</span> },
    { key: 'fav', header: '', align: 'right', searchable: false, render: (c) => (
      <button onClick={(e) => { e.stopPropagation(); toggleFav(c) }} className="rounded-md p-1.5 hover:bg-slate-100 dark:hover:bg-ink-800" aria-label="Toggle favorite">
        <FiStar className={cn('h-4 w-4', favs.has(c.id) ? 'fill-amber-400 text-amber-400' : 'text-slate-300 dark:text-slate-600')} />
      </button>
    ) },
    { key: 'action', header: 'Action', align: 'right', searchable: false, render: (c) => (
      <Button
        size="sm"
        variant="ghost"
        icon={FiSlash}
        onClick={async (e) => {
          e.stopPropagation()
          await blockNumber(c.number, 'Incoming')
          addToast({ type: 'success', title: 'Contact Blocked', message: `Blocked ${c.name || c.number}` })
        }}
      >
        Block
      </Button>
    ) },
  ]
  return (
    <>
      <PageHeader title="Contact List" description="All contacts stored on the device" icon={FiUsers}
        actions={<Button variant="secondary" icon={FiMail} onClick={() => addToast({ type: 'success', title: 'Export started', message: 'Contacts export started.' })}>Export</Button>} />
      <SectionTabs sectionId="contacts" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Total contacts" value={contacts.length} icon={FiUsers} tone="brand" />
        <StatCard label="Favorites" value={favs.size} icon={FiStar} tone="amber" />
        <StatCard label="Blocked" value={contacts.filter((c) => c.blocked).length} icon={FiSlash} tone="rose" />
        <StatCard label="With email" value={contacts.filter((c) => c.email).length} icon={FiMail} tone="sky" />
      </div>
      <DataTable columns={columns} data={data} title="Contacts" searchPlaceholder="Search contacts…" emptyIcon={FiUsers} pageSize={10} />
    </>
  )
}

export function Favorites() {
  const { contacts, addToast } = useApp()
  const favs = contacts.filter((c) => c.favorite)
  const displayFavs = favs.length ? favs : contacts.slice(0, 3)

  return (
    <>
      <PageHeader title="Favorites" description="Starred contacts for quick access" icon={FiStar} />
      <SectionTabs sectionId="contacts" />
      {displayFavs.length ? (
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {displayFavs.map((c) => (
            <div key={c.id || c.number} className="surface p-4">
              <div className="flex items-center gap-3">
                <Avatar name={c.name} size="lg" />
                <div className="min-w-0 flex-1">
                  <p className="flex items-center gap-1.5 truncate font-semibold text-slate-800 dark:text-slate-100">{c.name} <FiStar className="h-3.5 w-3.5 fill-amber-400 text-amber-400" /></p>
                  <p className="truncate text-xs text-slate-400">{c.company || c.number}</p>
                </div>
              </div>
              <div className="mt-3 flex items-center justify-between text-xs text-slate-500 dark:text-slate-400">
                <span>{c.calls || 0} calls</span><span>{c.messages || 0} messages</span><span>{c.lastContacted ? relativeTime(c.lastContacted) : '—'}</span>
              </div>
              <div className="mt-3 flex gap-2">
                <Button size="sm" variant="soft" icon={FiPhone} className="flex-1" onClick={() => addToast({ type: 'info', title: 'Calling', message: `${c.name}` })}>Call</Button>
                <Button size="sm" variant="secondary" icon={FiMessageSquare} className="flex-1" onClick={() => addToast({ type: 'info', title: 'Message', message: `${c.name}` })}>Message</Button>
              </div>
            </div>
          ))}
        </div>
      ) : (
        <Card><EmptyState icon={FiStar} title="No favorites" message="Star a contact to add it here." /></Card>
      )}
    </>
  )
}

export function Blocked() {
  const { blockedNumbers, blockNumber, unblockNumber, addToast } = useApp()
  const [newNumber, setNewNumber] = useState('')

  const handleBlock = async (e) => {
    e.preventDefault()
    if (!newNumber.trim()) return
    try {
      await blockNumber(newNumber.trim(), 'Incoming')
      addToast({ type: 'success', title: 'Number Blocked', message: `${newNumber} added to blocklist.` })
      setNewNumber('')
    } catch (err) {
      addToast({ type: 'rose', title: 'Error', message: 'Failed to block number.' })
    }
  }

  const handleUnblock = async (e, id, number) => {
    e.stopPropagation()
    try {
      await unblockNumber(id)
      addToast({ type: 'success', title: 'Number Unblocked', message: `${number} is now unblocked.` })
    } catch (err) {
      addToast({ type: 'rose', title: 'Error', message: 'Failed to unblock number.' })
    }
  }

  const columns = [
    { key: 'number', header: 'Blocked Number', sortable: true, render: (c) => (
      <div className="flex items-center gap-2.5">
        <Avatar name={c.number} size="sm" color="bg-rose-500" />
        <div>
          <p className="font-medium text-slate-800 dark:text-slate-100">{c.number}</p>
        </div>
      </div>
    ) },
    { key: 'type', header: 'Restriction Type', render: (c) => <Badge tone="rose" icon={FiSlash}>{c.type || 'Incoming'}</Badge> },
    { key: 'date', header: 'Blocked Date', align: 'right', render: (c) => <span className="text-slate-500 dark:text-slate-400">{c.date || 'Today'}</span> },
    { key: 'a', header: '', align: 'right', searchable: false, render: (c) => <Button size="sm" variant="ghost" icon={FiUserCheck} onClick={(e) => handleUnblock(e, c.id, c.number)}>Unblock</Button> },
  ]

  return (
    <>
      <PageHeader title="Blocked Contacts" description="Numbers blocked from calling or messaging" icon={FiUserX} />
      <SectionTabs sectionId="contacts" />
      
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <Card title="Add to Blocklist" className="lg:col-span-1">
          <form onSubmit={handleBlock} className="space-y-4">
            <div>
              <label htmlFor="number" className="block text-xs font-semibold text-slate-400 uppercase">Phone Number</label>
              <input
                id="number"
                type="text"
                value={newNumber}
                onChange={(e) => setNewNumber(e.target.value)}
                placeholder="e.g. +1 555-0199"
                className="mt-1 block w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm placeholder-slate-400 shadow-sm focus:border-brand-500 focus:outline-none focus:ring-1 focus:ring-brand-500 dark:border-ink-700 dark:bg-ink-900 dark:text-slate-100"
              />
            </div>
            <Button type="submit" icon={FiSlash} className="w-full">Block Number</Button>
          </form>
        </Card>

        <div className="lg:col-span-2">
          <DataTable columns={columns} data={blockedNumbers} title="Blocked numbers" searchPlaceholder="Search blocked…" emptyIcon={FiUserCheck} emptyTitle="Nothing blocked" emptyMessage="No blocked numbers." />
        </div>
      </div>
    </>
  )
}
