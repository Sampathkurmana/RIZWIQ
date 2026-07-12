import { daysAgo, minutesAgo } from './seed'

// Installed apps. `color` drives the letter-tile icon (no external image needed).
export const installedApps = [
  { id: 'app-01', name: 'Instagram', category: 'Social', version: '312.0', size: 248, installedAt: daysAgo(210), usageMin: 96, usageWeekMin: 612, status: 'restricted', risky: false, color: '#e1306c', permissions: ['Camera', 'Microphone', 'Location', 'Contacts', 'Storage'] },
  { id: 'app-02', name: 'TikTok', category: 'Entertainment', version: '34.1', size: 412, installedAt: daysAgo(160), usageMin: 142, usageWeekMin: 884, status: 'restricted', risky: true, color: '#000000', permissions: ['Camera', 'Microphone', 'Location', 'Storage', 'Contacts'] },
  { id: 'app-03', name: 'WhatsApp', category: 'Communication', version: '2.24.6', size: 186, installedAt: daysAgo(400), usageMin: 54, usageWeekMin: 378, status: 'active', risky: false, color: '#25d366', permissions: ['Camera', 'Microphone', 'Contacts', 'Storage'] },
  { id: 'app-04', name: 'YouTube', category: 'Entertainment', version: '19.16', size: 156, installedAt: daysAgo(500), usageMin: 88, usageWeekMin: 540, status: 'active', risky: false, color: '#ff0000', permissions: ['Microphone', 'Storage'] },
  { id: 'app-05', name: 'Snapchat', category: 'Social', version: '12.71', size: 298, installedAt: daysAgo(120), usageMin: 61, usageWeekMin: 402, status: 'active', risky: true, color: '#fffc00', permissions: ['Camera', 'Microphone', 'Location', 'Contacts'] },
  { id: 'app-06', name: 'Chrome', category: 'Productivity', version: '125.0', size: 220, installedAt: daysAgo(500), usageMin: 33, usageWeekMin: 210, status: 'active', risky: false, color: '#4285f4', permissions: ['Location', 'Storage'] },
  { id: 'app-07', name: 'Spotify', category: 'Music', version: '8.9', size: 132, installedAt: daysAgo(300), usageMin: 47, usageWeekMin: 330, status: 'active', risky: false, color: '#1db954', permissions: ['Microphone', 'Storage'] },
  { id: 'app-08', name: 'Discord', category: 'Communication', version: '224.0', size: 174, installedAt: daysAgo(90), usageMin: 39, usageWeekMin: 273, status: 'active', risky: false, color: '#5865f2', permissions: ['Microphone', 'Camera', 'Storage'] },
  { id: 'app-09', name: 'Roblox', category: 'Games', version: '2.621', size: 356, installedAt: daysAgo(140), usageMin: 72, usageWeekMin: 458, status: 'restricted', risky: false, color: '#e2231a', permissions: ['Microphone', 'Storage'] },
  { id: 'app-10', name: 'Photos', category: 'Tools', version: '6.84', size: 88, installedAt: daysAgo(500), usageMin: 12, usageWeekMin: 70, status: 'active', risky: false, color: '#f4b400', permissions: ['Storage', 'Location'] },
  { id: 'app-11', name: 'Maps', category: 'Navigation', version: '11.124', size: 210, installedAt: daysAgo(500), usageMin: 18, usageWeekMin: 96, status: 'active', risky: false, color: '#34a853', permissions: ['Location', 'Microphone'] },
  { id: 'app-12', name: 'Unknown APK', category: 'Unknown', version: '1.0', size: 14, installedAt: minutesAgo(180), usageMin: 4, usageWeekMin: 4, status: 'restricted', risky: true, color: '#6b7280', permissions: ['SMS', 'Contacts', 'Location', 'Storage', 'Accessibility'] },
]

export const appCategories = ['All', 'Social', 'Entertainment', 'Communication', 'Games', 'Music', 'Productivity', 'Navigation', 'Tools', 'Unknown']

// Top apps by usage for charts.
export const appUsageToday = installedApps
  .map((a) => ({ name: a.name, minutes: a.usageMin, color: a.color }))
  .sort((a, b) => b.minutes - a.minutes)
  .slice(0, 6)

export const appUsageTrend = [
  { day: 'Mon', screen: 312, social: 121, games: 64 },
  { day: 'Tue', screen: 286, social: 98, games: 72 },
  { day: 'Wed', screen: 344, social: 142, games: 51 },
  { day: 'Thu', screen: 268, social: 88, games: 90 },
  { day: 'Fri', screen: 402, social: 168, games: 112 },
  { day: 'Sat', screen: 461, social: 201, games: 134 },
  { day: 'Sun', screen: 388, social: 152, games: 96 },
]

// Permission → which apps request it.
export const permissionMatrix = [
  { permission: 'Camera', icon: 'camera', apps: ['Instagram', 'TikTok', 'WhatsApp', 'Snapchat', 'Discord'], risk: 'medium' },
  { permission: 'Microphone', icon: 'mic', apps: ['Instagram', 'TikTok', 'WhatsApp', 'YouTube', 'Snapchat', 'Spotify', 'Discord'], risk: 'medium' },
  { permission: 'Location', icon: 'map', apps: ['Instagram', 'TikTok', 'Snapchat', 'Chrome', 'Maps', 'Unknown APK'], risk: 'high' },
  { permission: 'Contacts', icon: 'users', apps: ['Instagram', 'TikTok', 'WhatsApp', 'Snapchat', 'Unknown APK'], risk: 'high' },
  { permission: 'SMS', icon: 'message', apps: ['Unknown APK'], risk: 'critical' },
  { permission: 'Storage', icon: 'folder', apps: ['Instagram', 'TikTok', 'WhatsApp', 'YouTube', 'Chrome', 'Spotify', 'Discord', 'Roblox'], risk: 'low' },
  { permission: 'Accessibility', icon: 'eye', apps: ['Unknown APK'], risk: 'critical' },
]

export default installedApps
