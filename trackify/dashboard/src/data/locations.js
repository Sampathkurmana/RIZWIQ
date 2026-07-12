import { minutesAgo, hoursAgo, daysAgo } from './seed'

// Current live position. x/y are normalized (0–100) coordinates for the map placeholder.
export const currentLocation = {
  address: '450 Mission St, San Francisco, CA 94105',
  lat: 37.7897,
  lng: -122.3942,
  accuracy: 8,
  speed: 0,
  battery: 78,
  updatedAt: minutesAgo(1),
  x: 58,
  y: 44,
}

export const locationHistory = [
  { id: 'loc-01', address: '450 Mission St, San Francisco', lat: 37.7897, lng: -122.3942, date: minutesAgo(1), duration: 'Now', x: 58, y: 44, type: 'current' },
  { id: 'loc-02', address: 'Blue Bottle Coffee, 66 Mint St', lat: 37.782, lng: -122.407, date: hoursAgo(2), duration: '38 min', x: 49, y: 52, type: 'stop' },
  { id: 'loc-03', address: 'Lincoln High School, 24th Ave', lat: 37.747, lng: -122.481, date: hoursAgo(6), duration: '6h 10m', x: 22, y: 63, type: 'stop' },
  { id: 'loc-04', address: 'Home — 1820 Funston Ave', lat: 37.752, lng: -122.47, date: hoursAgo(9), duration: 'Overnight', x: 26, y: 60, type: 'home' },
  { id: 'loc-05', address: 'Golden Gate Park, Music Concourse', lat: 37.77, lng: -122.466, date: daysAgo(1), duration: '1h 24m', x: 30, y: 50, type: 'stop' },
  { id: 'loc-06', address: 'Westfield Mall, Market St', lat: 37.784, lng: -122.407, date: daysAgo(1), duration: '52 min', x: 50, y: 50, type: 'stop' },
  { id: 'loc-07', address: 'Ferry Building Marketplace', lat: 37.7955, lng: -122.3937, date: daysAgo(2), duration: '41 min', x: 62, y: 40, type: 'stop' },
]

export const geofences = [
  { id: 'gf-01', name: 'Home', type: 'safe', radius: 150, address: '1820 Funston Ave', status: 'outside', enabled: true, lastTrigger: hoursAgo(9), triggers: 28 },
  { id: 'gf-02', name: 'School', type: 'safe', radius: 200, address: 'Lincoln High School', status: 'outside', enabled: true, lastTrigger: hoursAgo(6), triggers: 41 },
  { id: 'gf-03', name: "Grandma's House", type: 'safe', radius: 120, address: '92 Hillcrest Rd', status: 'outside', enabled: true, lastTrigger: daysAgo(4), triggers: 9 },
  { id: 'gf-04', name: 'Downtown Nightlife', type: 'restricted', radius: 400, address: 'Mission & 6th St', status: 'inside', enabled: true, lastTrigger: minutesAgo(40), triggers: 3 },
  { id: 'gf-05', name: 'Highway 101', type: 'restricted', radius: 300, address: 'US-101 Corridor', status: 'outside', enabled: false, lastTrigger: daysAgo(6), triggers: 1 },
]

export const routes = [
  { id: 'rt-01', label: 'Morning commute', date: hoursAgo(9), distance: 6.4, duration: 27, avgSpeed: 14, maxSpeed: 38, stops: 2 },
  { id: 'rt-02', label: 'School → Coffee → Downtown', date: hoursAgo(2), distance: 9.1, duration: 41, avgSpeed: 13, maxSpeed: 44, stops: 3 },
  { id: 'rt-03', label: 'Weekend — Golden Gate Park', date: daysAgo(1), distance: 12.7, duration: 58, avgSpeed: 13, maxSpeed: 35, stops: 4 },
  { id: 'rt-04', label: 'Evening return home', date: daysAgo(1), distance: 7.2, duration: 31, avgSpeed: 14, maxSpeed: 41, stops: 1 },
]

export default { currentLocation, locationHistory, geofences, routes }
