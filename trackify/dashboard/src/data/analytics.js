// Datasets for Recharts visualizations on the dashboard and Statistics pages.

export const dailyActivity = [
  { day: 'Mon', sms: 42, calls: 12, web: 64, apps: 88 },
  { day: 'Tue', sms: 38, calls: 18, web: 52, apps: 102 },
  { day: 'Wed', sms: 51, calls: 9, web: 71, apps: 76 },
  { day: 'Thu', sms: 33, calls: 21, web: 48, apps: 121 },
  { day: 'Fri', sms: 64, calls: 24, web: 92, apps: 142 },
  { day: 'Sat', sms: 72, calls: 16, web: 110, apps: 168 },
  { day: 'Sun', sms: 48, calls: 11, web: 78, apps: 134 },
]

export const screenTimeTrend = [
  { day: 'Mon', minutes: 312 },
  { day: 'Tue', minutes: 286 },
  { day: 'Wed', minutes: 344 },
  { day: 'Thu', minutes: 268 },
  { day: 'Fri', minutes: 402 },
  { day: 'Sat', minutes: 461 },
  { day: 'Sun', minutes: 388 },
]

// 24-hour battery curve.
export const batteryTrend = [
  { time: '12a', level: 84 }, { time: '3a', level: 80 }, { time: '6a', level: 76 },
  { time: '9a', level: 58 }, { time: '12p', level: 41 }, { time: '3p', level: 88 },
  { time: '6p', level: 72 }, { time: '9p', level: 61 }, { time: 'Now', level: 78 },
]

export const activityDistribution = [
  { name: 'Social', value: 38, color: '#6366f1' },
  { name: 'Entertainment', value: 27, color: '#0ea5e9' },
  { name: 'Education', value: 14, color: '#22c55e' },
  { name: 'Games', value: 12, color: '#f59e0b' },
  { name: 'Other', value: 9, color: '#94a3b8' },
]

export const networkUsage = [
  { day: 'Mon', wifi: 1240, mobile: 320 },
  { day: 'Tue', wifi: 980, mobile: 410 },
  { day: 'Wed', wifi: 1510, mobile: 280 },
  { day: 'Thu', wifi: 1120, mobile: 520 },
  { day: 'Fri', wifi: 1840, mobile: 610 },
  { day: 'Sat', wifi: 2110, mobile: 740 },
  { day: 'Sun', wifi: 1620, mobile: 480 },
]

export const monthlyTrend = [
  { month: 'Jan', messages: 980, calls: 240, screenTime: 8200 },
  { month: 'Feb', messages: 1120, calls: 268, screenTime: 7800 },
  { month: 'Mar', messages: 1340, calls: 312, screenTime: 9100 },
  { month: 'Apr', messages: 1210, calls: 298, screenTime: 8600 },
  { month: 'May', messages: 1480, calls: 342, screenTime: 9800 },
  { month: 'Jun', messages: 1284, calls: 322, screenTime: 9200 },
]

// Radial gauges for the device-health section.
export const deviceHealth = [
  { label: 'Storage', value: 38, color: '#6366f1' },
  { label: 'Memory', value: 59, color: '#0ea5e9' },
  { label: 'Battery', value: 78, color: '#22c55e' },
  { label: 'CPU', value: 24, color: '#f59e0b' },
]

export const reports = [
  { id: 'rep-01', name: 'Weekly Activity Summary', period: 'May 26 – Jun 1, 2026', generated: 'Jun 2, 2026', size: '1.2 MB', format: 'PDF' },
  { id: 'rep-02', name: 'Monthly Usage Report', period: 'May 2026', generated: 'Jun 1, 2026', size: '2.8 MB', format: 'PDF' },
  { id: 'rep-03', name: 'Location History Export', period: 'May 2026', generated: 'Jun 1, 2026', size: '640 KB', format: 'CSV' },
  { id: 'rep-04', name: 'App Permissions Audit', period: 'Jun 2026', generated: 'Jun 3, 2026', size: '410 KB', format: 'PDF' },
  { id: 'rep-05', name: 'Call & Message Log', period: 'May 2026', generated: 'Jun 1, 2026', size: '980 KB', format: 'CSV' },
]

export default { dailyActivity, screenTimeTrend, batteryTrend, activityDistribution, networkUsage, monthlyTrend, deviceHealth, reports }
