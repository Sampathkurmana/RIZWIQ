import { cn } from '../utils/cn'

const VARIANTS = {
  primary: 'bg-gradient-to-r from-[#39FF14] to-[#00E5FF] text-slate-950 font-bold hover:brightness-110 hover:shadow-[0_0_15px_rgba(0,229,255,0.4)] transition-all duration-300',
  secondary:
    'bg-transparent text-cyan-400 border border-cyan-500/40 hover:bg-cyan-500/10 hover:border-cyan-400/80 transition-all duration-300',
  ghost: 'text-slate-300 hover:bg-slate-800/40 dark:text-slate-300 dark:hover:bg-ink-800/40',
  danger: 'bg-[#EF4444] text-white hover:bg-[#D32F2F] hover:shadow-[0_0_15px_rgba(239,68,68,0.3)] transition-all duration-300',
  success: 'bg-[#22C55E] text-white hover:bg-[#1B9E4B] hover:shadow-[0_0_15px_rgba(34,197,94,0.3)] transition-all duration-300',
  soft: 'bg-cyan-500/10 text-cyan-300 hover:bg-cyan-500/20 transition-all duration-300',
}

const SIZES = {
  sm: 'h-8 px-3 text-xs gap-1.5',
  md: 'h-9 px-4 text-sm gap-2',
  lg: 'h-11 px-5 text-sm gap-2',
}

export function Button({ variant = 'primary', size = 'md', icon: Icon, iconRight: IconRight, children, className, ...props }) {
  return (
    <button
      className={cn(
        'focus-ring inline-flex items-center justify-center rounded-lg font-semibold transition-colors disabled:cursor-not-allowed disabled:opacity-50',
        VARIANTS[variant],
        SIZES[size],
        className,
      )}
      {...props}
    >
      {Icon && <Icon className={cn(size === 'sm' ? 'h-4 w-4' : 'h-4 w-4')} />}
      {children}
      {IconRight && <IconRight className="h-4 w-4" />}
    </button>
  )
}

export function IconButton({ icon: Icon, label, variant = 'ghost', size = 'md', className, ...props }) {
  const dims = size === 'sm' ? 'h-8 w-8' : 'h-9 w-9' 
  return (
    <button
      aria-label={label}
      title={label}
      className={cn(
        'focus-ring inline-flex items-center justify-center rounded-lg transition-colors disabled:opacity-50',
        VARIANTS[variant],
        dims,
        className,
      )}
      {...props}
    >
      <Icon className="h-[18px] w-[18px]" />
    </button>
  )
}

export default Button
