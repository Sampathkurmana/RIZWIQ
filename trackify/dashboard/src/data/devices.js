import { minutesAgo, hoursAgo } from './seed'

// Devices monitored by this account. The active device is chosen in the navbar.
export const devices = [
  {
    id: 'dev-001',
    name: "Aria's Pixel 8",
    owner: 'Aria Patel',
    model: 'Google Pixel 8 Pro',
    os: 'Android',
    osVersion: 'Android 14',
    phone: '+1 (415) 555-0142',
    imei: '35-209900-176148-1',
    carrier: 'Verizon',
    ipAddress: '192.168.1.47',
    online: true,
    rooted: false,
    lastActive: minutesAgo(2),
    batteryLevel: 78,
    charging: false,
    signal: 4,
    networkType: 'Wi-Fi',
    temperature: 31.4,
    storage: { used: 96.4, total: 256 },
    ram: { used: 7.1, total: 12 },
    location: 'San Francisco, CA',
    summary: { sms: 1284, mms: 96, calls: 342, pictures: 1820, contacts: 268, apps: 142, files: 5310, alerts: 7 },
  },
  {
    id: 'dev-002',
    name: 'Work Galaxy',
    owner: 'Aria Patel',
    model: 'Samsung Galaxy S23',
    os: 'Android',
    osVersion: 'Android 13',
    phone: '+1 (415) 555-0190',
    imei: '35-417700-882241-9',
    carrier: 'AT&T',
    ipAddress: '10.0.4.18',
    online: false,
    rooted: false,
    lastActive: hoursAgo(9),
    batteryLevel: 12,
    charging: false,
    signal: 2,
    networkType: '4G LTE',
    temperature: 28.9,
    storage: { used: 142.0, total: 256 },
    ram: { used: 5.4, total: 8 },
    location: 'Oakland, CA',
    summary: { sms: 642, mms: 31, calls: 188, pictures: 540, contacts: 154, apps: 98, files: 2870, alerts: 3 },
  },
  {
    id: 'dev-003',
    name: "Liam's iPhone",
    owner: 'Liam Patel',
    model: 'Apple iPhone 14',
    os: 'iOS',
    osVersion: 'iOS 17.4',
    phone: '+1 (415) 555-0177',
    imei: '35-660800-451209-3',
    carrier: 'T-Mobile',
    ipAddress: '192.168.1.51',
    online: true,
    rooted: false,
    lastActive: minutesAgo(11),
    batteryLevel: 53,
    charging: true,
    signal: 3,
    networkType: '5G',
    temperature: 33.2,
    storage: { used: 73.2, total: 128 },
    ram: { used: 3.8, total: 6 },
    location: 'Berkeley, CA',
    summary: { sms: 904, mms: 58, calls: 211, pictures: 1130, contacts: 198, apps: 76, files: 3120, alerts: 2 },
  },
]

export function getDevice(id) {
  return devices.find((d) => d.id === id) ?? devices[0]
}

// Quick status tiles derived from a device.
export function quickStatus(device) {
  return [
    { key: 'battery', label: 'Battery', value: `${device.batteryLevel}%`, sub: device.charging ? 'Charging' : 'Discharging', tone: device.batteryLevel < 20 ? 'rose' : device.batteryLevel < 50 ? 'amber' : 'emerald' },
    { key: 'signal', label: 'Signal', value: `${device.signal}/4`, sub: device.networkType, tone: device.signal <= 1 ? 'rose' : device.signal === 2 ? 'amber' : 'sky' },
    { key: 'storage', label: 'Storage', value: `${Math.round((device.storage.used / device.storage.total) * 100)}%`, sub: `${device.storage.used} / ${device.storage.total} GB`, tone: 'violet' },
    { key: 'ram', label: 'Memory', value: `${Math.round((device.ram.used / device.ram.total) * 100)}%`, sub: `${device.ram.used} / ${device.ram.total} GB`, tone: 'blue' },
    { key: 'network', label: 'Network', value: device.networkType, sub: device.carrier, tone: 'teal' },
    { key: 'temp', label: 'Temperature', value: `${device.temperature}°C`, sub: device.temperature > 40 ? 'High' : 'Normal', tone: device.temperature > 40 ? 'rose' : 'orange' },
  ]
}

export default devices
