export const profile = {
  name: 'Aria Patel',
  email: 'skillsuprise@gmail.com',
  role: 'Account Owner',
  phone: '+1 (415) 555-0190',
  timezone: 'America/Los_Angeles',
  joined: 'March 2025',
  twoFactor: true,
  avatarColor: 'bg-brand-500',
}

export const subscription = {
  plan: 'Premium',
  price: 24.99,
  cycle: 'month',
  renews: 'Jun 28, 2026',
  devices: 5,
  devicesUsed: 3,
  status: 'active',
  features: [
    { name: 'Unlimited message & call history', included: true },
    { name: '30-day data retention', included: true },
    { name: 'Live location & geofencing', included: true },
    { name: 'Remote camera & commands', included: true },
    { name: 'Screen recording', included: true },
    { name: 'Priority support', included: true },
  ],
}

export const plans = [
  {
    name: 'Free',
    price: 0,
    cycle: 'forever',
    highlight: false,
    current: false,
    features: ['Last 10 records per category', '3-day data retention', '1 device', 'Basic location'],
  },
  {
    name: 'Premium',
    price: 24.99,
    cycle: 'month',
    highlight: true,
    current: true,
    features: ['Unlimited history', '30-day retention', 'Up to 5 devices', 'Geofencing & alerts', 'Remote commands'],
  },
  {
    name: 'Family',
    price: 39.99,
    cycle: 'month',
    highlight: false,
    current: false,
    features: ['Everything in Premium', '90-day retention', 'Up to 15 devices', 'Family dashboard', 'Dedicated support'],
  },
]

export const invoices = [
  { id: 'INV-2026-006', date: 'May 28, 2026', amount: 24.99, status: 'paid', plan: 'Premium · Monthly' },
  { id: 'INV-2026-005', date: 'Apr 28, 2026', amount: 24.99, status: 'paid', plan: 'Premium · Monthly' },
  { id: 'INV-2026-004', date: 'Mar 28, 2026', amount: 24.99, status: 'paid', plan: 'Premium · Monthly' },
  { id: 'INV-2026-003', date: 'Feb 28, 2026', amount: 24.99, status: 'paid', plan: 'Premium · Monthly' },
  { id: 'INV-2026-002', date: 'Jan 28, 2026', amount: 19.99, status: 'paid', plan: 'Premium · Promo' },
]

export const paymentMethod = { brand: 'Visa', last4: '4471', expiry: '08 / 27' }

export default { profile, subscription, plans, invoices, paymentMethod }
