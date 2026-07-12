// Centralized color tokens. Class strings are written literally so Tailwind's
// JIT scanner includes them (never build class names dynamically).
export const tones = {
  slate: { soft: 'bg-slate-100 text-slate-600 dark:bg-slate-500/15 dark:text-slate-300', text: 'text-slate-600 dark:text-slate-300', dot: 'bg-slate-400', solid: 'bg-slate-500', gradient: 'from-slate-500 to-slate-700' },
  brand: { soft: 'bg-brand-50 text-brand-600 dark:bg-brand-500/15 dark:text-brand-300', text: 'text-brand-600 dark:text-brand-300', dot: 'bg-brand-500', solid: 'bg-brand-500', gradient: 'from-brand-500 to-violet-500' },
  indigo: { soft: 'bg-indigo-50 text-indigo-600 dark:bg-indigo-500/15 dark:text-indigo-300', text: 'text-indigo-600 dark:text-indigo-300', dot: 'bg-indigo-500', solid: 'bg-indigo-500', gradient: 'from-indigo-500 to-blue-600' },
  violet: { soft: 'bg-violet-50 text-violet-600 dark:bg-violet-500/15 dark:text-violet-300', text: 'text-violet-600 dark:text-violet-300', dot: 'bg-violet-500', solid: 'bg-violet-500', gradient: 'from-violet-500 to-purple-500' },
  blue: { soft: 'bg-blue-50 text-blue-600 dark:bg-blue-500/15 dark:text-blue-300', text: 'text-blue-600 dark:text-blue-300', dot: 'bg-blue-500', solid: 'bg-blue-500', gradient: 'from-blue-500 to-indigo-500' },
  sky: { soft: 'bg-sky-50 text-sky-600 dark:bg-sky-500/15 dark:text-sky-300', text: 'text-sky-600 dark:text-sky-300', dot: 'bg-sky-500', solid: 'bg-sky-500', gradient: 'from-sky-500 to-blue-500' },
  cyan: { soft: 'bg-cyan-50 text-cyan-600 dark:bg-cyan-500/15 dark:text-cyan-300', text: 'text-cyan-600 dark:text-cyan-300', dot: 'bg-cyan-500', solid: 'bg-cyan-500', gradient: 'from-cyan-500 to-sky-500' },
  teal: { soft: 'bg-teal-50 text-teal-600 dark:bg-teal-500/15 dark:text-teal-300', text: 'text-teal-600 dark:text-teal-300', dot: 'bg-teal-500', solid: 'bg-teal-500', gradient: 'from-teal-500 to-cyan-500' },
  emerald: { soft: 'bg-emerald-50 text-emerald-600 dark:bg-emerald-500/15 dark:text-emerald-300', text: 'text-emerald-600 dark:text-emerald-300', dot: 'bg-emerald-500', solid: 'bg-emerald-500', gradient: 'from-emerald-500 to-teal-500' },
  green: { soft: 'bg-green-50 text-green-600 dark:bg-green-500/15 dark:text-green-300', text: 'text-green-600 dark:text-green-300', dot: 'bg-green-500', solid: 'bg-green-500', gradient: 'from-green-500 to-emerald-500' },
  amber: { soft: 'bg-amber-50 text-amber-600 dark:bg-amber-500/15 dark:text-amber-300', text: 'text-amber-600 dark:text-amber-300', dot: 'bg-amber-500', solid: 'bg-amber-500', gradient: 'from-amber-500 to-orange-500' },
  orange: { soft: 'bg-orange-50 text-orange-600 dark:bg-orange-500/15 dark:text-orange-300', text: 'text-orange-600 dark:text-orange-300', dot: 'bg-orange-500', solid: 'bg-orange-500', gradient: 'from-orange-500 to-amber-500' },
  red: { soft: 'bg-red-50 text-red-600 dark:bg-red-500/15 dark:text-red-300', text: 'text-red-600 dark:text-red-300', dot: 'bg-red-500', solid: 'bg-red-500', gradient: 'from-red-500 to-rose-500' },
  rose: { soft: 'bg-rose-50 text-rose-600 dark:bg-rose-500/15 dark:text-rose-300', text: 'text-rose-600 dark:text-rose-300', dot: 'bg-rose-500', solid: 'bg-rose-500', gradient: 'from-rose-500 to-pink-500' },
  pink: { soft: 'bg-pink-50 text-pink-600 dark:bg-pink-500/15 dark:text-pink-300', text: 'text-pink-600 dark:text-pink-300', dot: 'bg-pink-500', solid: 'bg-pink-500', gradient: 'from-pink-500 to-rose-500' },
  fuchsia: { soft: 'bg-fuchsia-50 text-fuchsia-600 dark:bg-fuchsia-500/15 dark:text-fuchsia-300', text: 'text-fuchsia-600 dark:text-fuchsia-300', dot: 'bg-fuchsia-500', solid: 'bg-fuchsia-500', gradient: 'from-fuchsia-500 to-pink-500' },
}

export function toneOf(name) {
  return tones[name] || tones.slate
}

export default tones
