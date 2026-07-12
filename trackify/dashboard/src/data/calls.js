import { minutesAgo, hoursAgo, daysAgo } from './seed'

// Call log. `type` is incoming | outgoing | missed | rejected.
export const calls = [
  { id: 'call-01', type: 'incoming', name: 'Mom', number: '+1 (415) 555-0101', duration: 412, date: minutesAgo(35), address: 'San Francisco, CA' },
  { id: 'call-02', type: 'outgoing', name: 'Priya Nair', number: '+1 (408) 555-0173', duration: 1284, date: hoursAgo(1), address: 'San Francisco, CA' },
  { id: 'call-03', type: 'missed', name: 'Unknown', number: '+1 (315) 555-7741', duration: 0, date: hoursAgo(2), address: '—', flagged: true },
  { id: 'call-04', type: 'incoming', name: 'Coach Dan', number: '+1 (415) 555-0166', duration: 96, date: hoursAgo(4), address: 'San Francisco, CA' },
  { id: 'call-05', type: 'outgoing', name: 'Dad', number: '+1 (415) 555-0102', duration: 220, date: hoursAgo(6), address: 'San Francisco, CA' },
  { id: 'call-06', type: 'missed', name: 'Alex Carter', number: '+1 (628) 555-0148', duration: 0, date: hoursAgo(9), address: 'Oakland, CA' },
  { id: 'call-07', type: 'incoming', name: 'Emma Brooks', number: '+1 (415) 555-0188', duration: 540, date: daysAgo(1), address: 'San Francisco, CA' },
  { id: 'call-08', type: 'outgoing', name: 'Jordan Lee', number: '+1 (510) 555-0192', duration: 65, date: daysAgo(1), address: 'San Francisco, CA' },
  { id: 'call-09', type: 'rejected', name: 'Spam Risk', number: '+1 (202) 555-0119', duration: 0, date: daysAgo(2), address: '—', flagged: true },
  { id: 'call-10', type: 'incoming', name: 'Sofia Garcia', number: '+1 (650) 555-0120', duration: 833, date: daysAgo(2), address: 'San Francisco, CA' },
  { id: 'call-11', type: 'outgoing', name: 'Noah Kim', number: '+1 (669) 555-0134', duration: 187, date: daysAgo(3), address: 'San Francisco, CA' },
  { id: 'call-12', type: 'missed', name: 'Mom', number: '+1 (415) 555-0101', duration: 0, date: daysAgo(3), address: 'San Francisco, CA' },
  { id: 'call-13', type: 'incoming', name: 'DoorDash', number: '+1 (855) 555-0431', duration: 42, date: daysAgo(4), address: '—' },
  { id: 'call-14', type: 'outgoing', name: 'Dad', number: '+1 (415) 555-0102', duration: 311, date: daysAgo(5), address: 'San Francisco, CA' },
]

export const callTypeMeta = {
  incoming: { label: 'Incoming', tone: 'emerald' },
  outgoing: { label: 'Outgoing', tone: 'sky' },
  missed: { label: 'Missed', tone: 'rose' },
  rejected: { label: 'Rejected', tone: 'slate' },
}

// Aggregated stats for the Call Statistics page / charts.
export const callStats = {
  total: 342,
  incoming: 142,
  outgoing: 128,
  missed: 58,
  rejected: 14,
  avgDuration: 264, // seconds
  totalTalkTime: 90288, // seconds
  byDay: [
    { day: 'Mon', incoming: 9, outgoing: 7, missed: 3 },
    { day: 'Tue', incoming: 12, outgoing: 10, missed: 2 },
    { day: 'Wed', incoming: 7, outgoing: 6, missed: 4 },
    { day: 'Thu', incoming: 14, outgoing: 11, missed: 1 },
    { day: 'Fri', incoming: 18, outgoing: 15, missed: 5 },
    { day: 'Sat', incoming: 10, outgoing: 13, missed: 2 },
    { day: 'Sun', incoming: 6, outgoing: 5, missed: 3 },
  ],
  topContacts: [
    { name: 'Mom', calls: 48, minutes: 312 },
    { name: 'Priya Nair', calls: 31, minutes: 198 },
    { name: 'Dad', calls: 27, minutes: 141 },
    { name: 'Sofia Garcia', calls: 22, minutes: 176 },
    { name: 'Coach Dan', calls: 18, minutes: 54 },
  ],
}

export default calls
