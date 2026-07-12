import { useState } from 'react'
import {
  FiMessageSquare, FiArrowDownLeft, FiArrowUpRight, FiAlertTriangle, FiDownload,
  FiImage, FiVideo, FiMic, FiEdit, FiRotateCcw, FiMail, FiInbox, FiTrash2, FiSend,
} from 'react-icons/fi'
import { PageHeader, SectionTabs, DataTable, Card, Badge, Avatar, Button, Modal, StatCard } from '../components'
import { useApp } from '../contexts/AppContext'
import { relativeTime, formatDateTime } from '../utils/format'
import { cn } from '../utils/cn'

function AgentCapabilityNote({ icon: Icon, title, detail }) {
  return (
    <div className="flex flex-col items-center gap-4 py-16 text-center">
      <span className="flex h-14 w-14 items-center justify-center rounded-2xl bg-slate-100 dark:bg-ink-800">
        <Icon className="h-7 w-7 text-slate-400" />
      </span>
      <div>
        <p className="text-sm font-semibold text-slate-600 dark:text-slate-300">{title}</p>
        <p className="mt-1 max-w-sm text-xs text-slate-400 dark:text-slate-500">{detail}</p>
      </div>
    </div>
  )
}

function DirBadge({ type }) {
  if (type === 'sent') return <Badge tone="sky" icon={FiArrowUpRight}>Sent</Badge>
  if (type === 'draft') return <Badge tone="slate" icon={FiEdit}>Draft</Badge>
  return <Badge tone="emerald" icon={FiArrowDownLeft}>Received</Badge>
}

function ContactCell({ name, number }) {
  return (
    <div className="flex items-center gap-2.5">
      <Avatar name={name} size="sm" />
      <div className="min-w-0">
        <p className="truncate font-medium text-slate-800 dark:text-slate-100">{name}</p>
        <p className="truncate text-xs text-slate-400">{number}</p>
      </div>
    </div>
  )
}

const contentIcon = { image: FiImage, video: FiVideo, audio: FiMic }

function useExport() {
  const { addToast } = useApp()
  return () => addToast({ type: 'success', title: 'Export started', message: 'Your data export will download shortly (demo).' })
}

function ConversationModal({ open, onClose, contact }) {
  const { messages: sms } = useApp()
  const thread = contact ? sms.filter((m) => m.number === contact.number) : []
  const items = thread.length ? thread : contact ? [contact] : []
  return (
    <Modal open={open} onClose={onClose} title={contact?.name} description={contact?.number} icon={FiMessageSquare} size="md">
      <div className="space-y-3">
        {items.map((m) => (
          <div key={m.id} className={cn('flex', m.type === 'sent' ? 'justify-end' : 'justify-start')}>
            <div className={cn('max-w-[78%] rounded-2xl px-3.5 py-2 text-sm', m.type === 'sent' ? 'rounded-br-sm bg-brand-600 text-white' : 'rounded-bl-sm bg-slate-100 text-slate-700 dark:bg-ink-800 dark:text-slate-200')}>
              <p>{m.message}</p>
              <p className={cn('mt-1 text-[10px]', m.type === 'sent' ? 'text-white/70' : 'text-slate-400')}>{formatDateTime(m.date)}</p>
            </div>
          </div>
        ))}
      </div>
    </Modal>
  )
}

export function Sms() {
  const { messages: sms } = useApp()
  const exportData = useExport()
  const [active, setActive] = useState(null)
  const received = sms.filter((m) => m.type === 'received').length
  const sent = sms.filter((m) => m.type === 'sent').length
  const unread = sms.filter((m) => m.unread).length

  const columns = [
    { key: 'type', header: 'Type', sortable: true, render: (r) => <DirBadge type={r.type} />, width: '120px' },
    { key: 'name', header: 'Contact', sortable: true, render: (r) => <ContactCell name={r.name} number={r.number} /> },
    { key: 'message', header: 'Message', render: (r) => (
      <span className="flex items-center gap-1.5">
        {r.flagged && <FiAlertTriangle className="h-3.5 w-3.5 shrink-0 text-rose-500" />}
        <span className="line-clamp-1 max-w-md text-slate-600 dark:text-slate-300">{r.message}</span>
      </span>
    ) },
    { key: 'date', header: 'Date', sortable: true, align: 'right', sortValue: (r) => new Date(r.date).getTime(), render: (r) => <span className="whitespace-nowrap text-slate-500 dark:text-slate-400">{relativeTime(r.date)}</span> },
    { key: 'status', header: 'Status', align: 'right', render: (r) => (r.unread ? <Badge tone="rose" dot>Unread</Badge> : <Badge tone="slate">Read</Badge>) },
  ]

  return (
    <>
      <PageHeader title="SMS" description="Text messages sent and received" icon={FiMessageSquare}
        actions={<Button variant="secondary" icon={FiDownload} onClick={exportData}>Export</Button>} />
      <SectionTabs sectionId="messages" />
      <div className="mb-4 grid grid-cols-2 gap-3 lg:grid-cols-4">
        <StatCard label="Total messages" value={sms.length} icon={FiMessageSquare} tone="sky" />
        <StatCard label="Received" value={received} icon={FiArrowDownLeft} tone="emerald" />
        <StatCard label="Sent" value={sent} icon={FiArrowUpRight} tone="violet" />
        <StatCard label="Unread" value={unread} icon={FiMail} tone="rose" />
      </div>
      <DataTable
        columns={columns}
        data={sms}
        title="Messages"
        searchPlaceholder="Search messages…"
        selectable
        onRowClick={(r) => setActive(r)}
        getRowClassName={(r) => r.flagged && 'bg-rose-50/40 dark:bg-rose-500/5'}
        emptyIcon={FiMessageSquare}
      />
      <ConversationModal open={!!active} onClose={() => setActive(null)} contact={active} />
    </>
  )
}

export function Mms() {
  return (
    <>
      <PageHeader title="MMS" description="Multimedia messages with photos, video and audio" icon={FiImage} />
      <SectionTabs sectionId="messages" />
      <Card>
        <AgentCapabilityNote
          icon={FiImage}
          title="MMS data is not synced"
          detail="The device monitoring agent syncs SMS text messages only. MMS multimedia messages (images, video, audio) are not captured by the agent and cannot be displayed here."
        />
      </Card>
    </>
  )
}

export function Drafts() {
  return (
    <>
      <PageHeader title="Draft Messages" description="Unsent messages saved on the device" icon={FiEdit} />
      <SectionTabs sectionId="messages" />
      <Card>
        <AgentCapabilityNote
          icon={FiEdit}
          title="Draft messages are not synced"
          detail="Draft SMS messages stored on the device are not captured by the monitoring agent. Only sent and received messages appear in the SMS section."
        />
      </Card>
    </>
  )
}

export function Deleted() {
  return (
    <>
      <PageHeader title="Deleted Messages" description="Recovered messages removed from the device" icon={FiTrash2} />
      <SectionTabs sectionId="messages" />
      <Card>
        <AgentCapabilityNote
          icon={FiTrash2}
          title="Deleted messages are not recoverable"
          detail="The device monitoring agent captures messages as they are sent or received in real time. Deleted messages that were captured before deletion remain in the SMS log. Messages deleted before being captured cannot be recovered."
        />
      </Card>
    </>
  )
}
