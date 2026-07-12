import { minutesAgo, hoursAgo, daysAgo } from './seed'

// type: sms | battery | offline | geofence | sim | app | location
// severity: critical | warning | info
export const alerts = [
  { id: 'al-01', type: 'app', severity: 'critical', title: 'Suspicious app installed', message: '“Unknown APK” requested SMS, Contacts and Accessibility permissions.', date: minutesAgo(180), read: false, device: "Aria's Pixel 8" },
  { id: 'al-02', type: 'geofence', severity: 'warning', title: 'Entered restricted zone', message: 'Device entered “Downtown Nightlife” geofence.', date: minutesAgo(40), read: false, device: "Aria's Pixel 8" },
  { id: 'al-03', type: 'sms', severity: 'warning', title: 'Flagged keyword in SMS', message: 'A message contained a suspicious link from an unknown number.', date: daysAgo(2), read: false, device: "Aria's Pixel 8" },
  { id: 'al-04', type: 'battery', severity: 'warning', title: 'Low battery', message: 'Work Galaxy battery dropped to 12%.', date: hoursAgo(9), read: true, device: 'Work Galaxy' },
  { id: 'al-05', type: 'offline', severity: 'info', title: 'Device went offline', message: 'Work Galaxy has been offline for 9 hours.', date: hoursAgo(9), read: true, device: 'Work Galaxy' },
  { id: 'al-06', type: 'sim', severity: 'critical', title: 'SIM card changed', message: 'A SIM change was detected and reported automatically.', date: daysAgo(5), read: true, device: 'Work Galaxy' },
  { id: 'al-07', type: 'location', severity: 'info', title: 'Arrived at School', message: 'Device entered the “School” safe zone at 8:02 AM.', date: hoursAgo(6), read: true, device: "Aria's Pixel 8" },
  { id: 'al-08', type: 'app', severity: 'warning', title: 'Screen time exceeded', message: 'TikTok exceeded the 60-minute daily limit.', date: hoursAgo(3), read: false, device: "Aria's Pixel 8" },
]

export const alertSettings = [
  { id: 'as-01', label: 'SMS keyword alerts', description: 'Notify when flagged keywords appear in messages', channel: 'push', enabled: true },
  { id: 'as-02', label: 'Low battery', description: 'Alert when battery drops below 15%', channel: 'push', enabled: true },
  { id: 'as-03', label: 'Device offline', description: 'Alert when a device is unreachable for 30+ minutes', channel: 'email', enabled: true },
  { id: 'as-04', label: 'Geofence breach', description: 'Alert on entering restricted or leaving safe zones', channel: 'push', enabled: true },
  { id: 'as-05', label: 'SIM card change', description: 'Immediate alert if the SIM is swapped', channel: 'sms', enabled: true },
  { id: 'as-06', label: 'New app installed', description: 'Alert when a new application is installed', channel: 'push', enabled: true },
  { id: 'as-07', label: 'Screen time limits', description: 'Alert when app or screen-time limits are exceeded', channel: 'push', enabled: false },
  { id: 'as-08', label: 'Weekly summary', description: 'Email a digest of activity every Sunday', channel: 'email', enabled: true },
]

export const alertTypeMeta = {
  sms: { label: 'SMS', tone: 'sky' },
  battery: { label: 'Battery', tone: 'amber' },
  offline: { label: 'Offline', tone: 'slate' },
  geofence: { label: 'Geofence', tone: 'violet' },
  sim: { label: 'SIM', tone: 'rose' },
  app: { label: 'App', tone: 'indigo' },
  location: { label: 'Location', tone: 'emerald' },
}

export default alerts
