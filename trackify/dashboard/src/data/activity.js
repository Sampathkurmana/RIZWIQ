import { minutesAgo, hoursAgo } from './seed'

// Recent activity feed. `kind` selects the icon + tone in the UI.
export const activityFeed = [
  { id: 'act-01', kind: 'sms', title: 'New SMS received', description: 'From Mom — “Are you coming home for dinner…”', date: minutesAgo(18), device: "Aria's Pixel 8" },
  { id: 'act-02', kind: 'location', title: 'Location updated', description: 'Now at 450 Mission St, San Francisco', date: minutesAgo(1), device: "Aria's Pixel 8" },
  { id: 'act-03', kind: 'alert', title: 'Geofence alert', description: 'Entered restricted zone “Downtown Nightlife”', date: minutesAgo(40), device: "Aria's Pixel 8" },
  { id: 'act-04', kind: 'call', title: 'Call recorded', description: 'Incoming · Mom · 6m 52s', date: minutesAgo(35), device: "Aria's Pixel 8" },
  { id: 'act-05', kind: 'app', title: 'App installed', description: '“Unknown APK” was installed', date: hoursAgo(3), device: "Aria's Pixel 8" },
  { id: 'act-06', kind: 'photo', title: 'New photo captured', description: 'Sunset at the pier added to gallery', date: hoursAgo(2), device: "Aria's Pixel 8" },
  { id: 'act-07', kind: 'screenshot', title: 'Screenshot captured', description: 'Instagram screen captured', date: hoursAgo(1), device: "Aria's Pixel 8" },
  { id: 'act-08', kind: 'web', title: 'Website visited', description: 'Flagged: free-stream-hd.ru', date: hoursAgo(7), device: "Aria's Pixel 8" },
  { id: 'act-09', kind: 'call', title: 'Missed call', description: 'Unknown · +1 (315) 555-7741', date: hoursAgo(2), device: "Aria's Pixel 8" },
  { id: 'act-10', kind: 'battery', title: 'Battery low', description: 'Work Galaxy dropped to 12%', date: hoursAgo(9), device: 'Work Galaxy' },
]

export default activityFeed
