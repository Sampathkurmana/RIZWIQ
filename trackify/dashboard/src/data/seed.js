// Shared seed helpers for dummy data.
// `now` is captured once at module load so relative timestamps stay stable per session.
export const now = Date.now()

export const minutesAgo = (m) => new Date(now - m * 60_000).toISOString()
export const hoursAgo = (h) => new Date(now - h * 3_600_000).toISOString()
export const daysAgo = (d) => new Date(now - d * 86_400_000).toISOString()
export const daysFromNow = (d) => new Date(now + d * 86_400_000).toISOString()
export const hoursFromNow = (h) => new Date(now + h * 3_600_000).toISOString()

// A consistent cast of contacts reused across SMS, calls, contacts, etc.
export const people = [
  { name: 'Mom', number: '+1 (415) 555-0101' },
  { name: 'Dad', number: '+1 (415) 555-0102' },
  { name: 'Alex Carter', number: '+1 (628) 555-0148' },
  { name: 'Priya Nair', number: '+1 (408) 555-0173' },
  { name: 'Jordan Lee', number: '+1 (510) 555-0192' },
  { name: 'Sofia Garcia', number: '+1 (650) 555-0120' },
  { name: 'Coach Dan', number: '+1 (415) 555-0166' },
  { name: 'Emma Brooks', number: '+1 (415) 555-0188' },
  { name: 'Noah Kim', number: '+1 (669) 555-0134' },
  { name: 'Chase Bank', number: '24273' },
  { name: 'DoorDash', number: '+1 (855) 555-0431' },
  { name: 'Lyft', number: '+1 (855) 555-0199' },
]

export default { now, minutesAgo, hoursAgo, daysAgo, daysFromNow, people }
