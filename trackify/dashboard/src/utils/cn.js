// Tiny classNames helper — joins truthy class fragments.
// Avoids pulling in clsx/tailwind-merge to keep deps minimal.
export function cn(...args) {
  return args.flat(Infinity).filter(Boolean).join(' ').trim()
}

export default cn
