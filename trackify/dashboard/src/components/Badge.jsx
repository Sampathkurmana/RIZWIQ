import { cn } from '../utils/cn'
import { toneOf } from '../utils/tones'

export default function Badge({ tone = 'slate', children, dot = false, icon: Icon, size = 'sm', className }) {
  const t = toneOf(tone)
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1.5 rounded-full font-medium',
        size === 'sm' ? 'px-2.5 py-0.5 text-xs' : 'px-3 py-1 text-sm',
        t.soft,
        className,
      )}
    >
      {dot && <span className={cn('h-1.5 w-1.5 rounded-full', t.dot)} />}
      {Icon && <Icon className="h-3.5 w-3.5" />}
      {children}
    </span>
  )
}
