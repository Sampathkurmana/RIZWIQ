import { useEffect, useRef, useState } from 'react'
import { cn } from '../utils/cn'

// Lightweight popover/dropdown. `children` may be a node or a (close) => node render fn.
export default function Dropdown({ trigger, children, align = 'right', width = 'w-72', panelClassName, className }) {
  const [open, setOpen] = useState(false)
  const ref = useRef(null)

  useEffect(() => {
    if (!open) return
    const onClick = (e) => {
      if (ref.current && !ref.current.contains(e.target)) setOpen(false)
    }
    const onKey = (e) => e.key === 'Escape' && setOpen(false)
    document.addEventListener('mousedown', onClick)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('mousedown', onClick)
      document.removeEventListener('keydown', onKey)
    }
  }, [open])

  const close = () => setOpen(false)

  return (
    <div ref={ref} className={cn('relative', className)}>
      <button type="button" onClick={() => setOpen((v) => !v)} className="focus-ring rounded-lg">
        {typeof trigger === 'function' ? trigger(open) : trigger}
      </button>
      {open && (
        <div
          className={cn(
            'surface absolute z-40 mt-2 animate-scale-in overflow-hidden p-1 shadow-soft',
            align === 'right' ? 'right-0' : 'left-0',
            width,
            panelClassName,
          )}
        >
          {typeof children === 'function' ? children(close) : children}
        </div>
      )}
    </div>
  )
}
