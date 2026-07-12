import { Link } from 'react-router-dom'
import { FiCompass, FiHome, FiArrowLeft } from 'react-icons/fi'

export default function NotFound() {
  return (
    <div className="flex min-h-[60vh] flex-col items-center justify-center text-center">
      <span className="flex h-20 w-20 items-center justify-center rounded-3xl bg-gradient-to-br from-brand-500 to-violet-500 text-white shadow-soft">
        <FiCompass className="h-10 w-10" />
      </span>
      <p className="mt-6 text-5xl font-black tracking-tight text-slate-900 dark:text-white">404</p>
      <h1 className="mt-2 text-lg font-semibold text-slate-700 dark:text-slate-200">Page not found</h1>
      <p className="mt-1 max-w-sm text-sm text-slate-500 dark:text-slate-400">
        The page you’re looking for doesn’t exist or has moved. Let’s get you back to the dashboard.
      </p>
      <div className="mt-6 flex items-center gap-3">
        <button onClick={() => window.history.back()} className="focus-ring inline-flex h-10 items-center gap-2 rounded-lg border border-slate-200 bg-white px-4 text-sm font-semibold text-slate-700 hover:bg-slate-50 dark:border-ink-700 dark:bg-ink-800 dark:text-slate-200">
          <FiArrowLeft className="h-4 w-4" /> Go back
        </button>
        <Link to="/dashboard" className="focus-ring inline-flex h-10 items-center gap-2 rounded-lg bg-brand-600 px-4 text-sm font-semibold text-white hover:bg-brand-700">
          <FiHome className="h-4 w-4" /> Dashboard
        </Link>
      </div>
    </div>
  )
}
