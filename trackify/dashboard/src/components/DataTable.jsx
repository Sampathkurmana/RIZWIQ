import { useMemo, useState } from 'react'
import { FiChevronUp, FiChevronDown, FiTrash2, FiX } from 'react-icons/fi'
import { cn } from '../utils/cn'
import SearchBar from './SearchBar'
import Pagination from './Pagination'
import EmptyState from './EmptyState'

const ALIGN = { left: 'text-left', right: 'text-right', center: 'text-center' }

/**
 * Flexible client-side table.
 * columns: [{ key, header, render?(row,i), sortable?, sortValue?(row), align?, className?, headerClassName?, searchable? }]
 */
export default function DataTable({
  columns,
  data,
  rowKey = (row, i) => row.id ?? i,
  title,
  subtitle,
  searchable = true,
  searchKeys,
  searchPlaceholder = 'Search…',
  pageSize = 8,
  selectable = false,
  onRowClick,
  onDeleteSelected,
  defaultSort,
  toolbar,
  emptyIcon,
  emptyTitle = 'No data found',
  emptyMessage = 'There are no records to display yet.',
  getRowClassName,
  dense = false,
  className,
}) {
  const [query, setQuery] = useState('')
  const [sort, setSort] = useState(defaultSort || null)
  const [page, setPage] = useState(1)
  const [selected, setSelected] = useState(() => new Set())

  const keys = useMemo(
    () => searchKeys || columns.filter((c) => c.searchable !== false && c.key).map((c) => c.key),
    [columns, searchKeys],
  )

  const filtered = useMemo(() => {
    let rows = data
    if (query.trim()) {
      const q = query.toLowerCase()
      rows = rows.filter((row) => keys.some((k) => String(row[k] ?? '').toLowerCase().includes(q)))
    }
    if (sort) {
      const col = columns.find((c) => c.key === sort.key)
      const accessor = col?.sortValue || ((row) => row[sort.key])
      rows = [...rows].sort((a, b) => {
        const av = accessor(a)
        const bv = accessor(b)
        if (av == null) return 1
        if (bv == null) return -1
        const cmp = typeof av === 'number' && typeof bv === 'number' ? av - bv : String(av).localeCompare(String(bv))
        return sort.dir === 'asc' ? cmp : -cmp
      })
    }
    return rows
  }, [data, query, sort, keys, columns])

  const pageCount = Math.max(1, Math.ceil(filtered.length / pageSize))
  const safePage = Math.min(page, pageCount)
  const pageRows = filtered.slice((safePage - 1) * pageSize, safePage * pageSize)

  function toggleSort(col) {
    if (!col.sortable) return
    setPage(1)
    setSort((s) =>
      !s || s.key !== col.key ? { key: col.key, dir: 'asc' } : s.dir === 'asc' ? { key: col.key, dir: 'desc' } : null,
    )
  }

  const allOnPageSelected = pageRows.length > 0 && pageRows.every((r, i) => selected.has(rowKey(r, i)))
  function toggleAll() {
    setSelected((prev) => {
      const next = new Set(prev)
      if (allOnPageSelected) pageRows.forEach((r, i) => next.delete(rowKey(r, i)))
      else pageRows.forEach((r, i) => next.add(rowKey(r, i)))
      return next
    })
  }
  function toggleRow(key) {
    setSelected((prev) => {
      const next = new Set(prev)
      next.has(key) ? next.delete(key) : next.add(key)
      return next
    })
  }

  const cellPad = dense ? 'px-4 py-2' : 'px-4 py-3'
  const start = filtered.length === 0 ? 0 : (safePage - 1) * pageSize + 1
  const end = Math.min(safePage * pageSize, filtered.length)

  return (
    <div className={cn('surface flex flex-col', className)}>
      {(title || searchable || toolbar) && (
        <div className="flex flex-col gap-3 border-b border-slate-100 p-4 dark:border-ink-800 sm:flex-row sm:items-center sm:justify-between">
          <div>
            {title && <h3 className="text-sm font-semibold text-slate-900 dark:text-white">{title}</h3>}
            {subtitle ? (
              <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">{subtitle}</p>
            ) : (
              title && <p className="mt-0.5 text-xs text-slate-500 dark:text-slate-400">{filtered.length} records</p>
            )}
          </div>
          <div className="flex items-center gap-2">
            {toolbar}
            {searchable && <SearchBar value={query} onChange={(v) => { setQuery(v); setPage(1) }} placeholder={searchPlaceholder} className="w-full sm:w-60" />}
          </div>
        </div>
      )}

      {selectable && selected.size > 0 && (
        <div className="flex items-center justify-between gap-3 border-b border-brand-100 bg-brand-50 px-4 py-2 text-sm dark:border-brand-500/20 dark:bg-brand-500/10">
          <span className="font-medium text-brand-700 dark:text-brand-300">{selected.size} selected</span>
          <div className="flex items-center gap-2">
            <button
              onClick={() => { onDeleteSelected?.([...selected]); setSelected(new Set()) }}
              className="inline-flex items-center gap-1.5 rounded-md px-2 py-1 text-xs font-semibold text-rose-600 hover:bg-rose-100 dark:text-rose-400 dark:hover:bg-rose-500/15"
            >
              <FiTrash2 className="h-3.5 w-3.5" /> Delete
            </button>
            <button onClick={() => setSelected(new Set())} className="rounded-md p-1 text-slate-500 hover:bg-white dark:hover:bg-ink-800" aria-label="Clear selection">
              <FiX className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      )}

      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="border-b border-slate-100 text-left dark:border-ink-800">
              {selectable && (
                <th className="w-10 px-4 py-3">
                  <input type="checkbox" checked={allOnPageSelected} onChange={toggleAll} className="h-4 w-4 cursor-pointer rounded border-slate-300 text-brand-600 accent-brand-600" />
                </th>
              )}
              {columns.map((col) => (
                <th
                  key={col.key || col.header}
                  className={cn(
                    'px-4 py-3 text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400',
                    ALIGN[col.align || 'left'],
                    col.sortable && 'cursor-pointer select-none hover:text-slate-700 dark:hover:text-slate-200',
                    col.headerClassName,
                  )}
                  style={col.width ? { width: col.width } : undefined}
                  onClick={() => toggleSort(col)}
                >
                  <span className={cn('inline-flex items-center gap-1', col.align === 'right' && 'flex-row-reverse')}>
                    {col.header}
                    {col.sortable && (
                      <span className="flex flex-col">
                        <FiChevronUp className={cn('h-3 w-3 -mb-1', sort?.key === col.key && sort.dir === 'asc' ? 'text-brand-600' : 'text-slate-300 dark:text-slate-600')} />
                        <FiChevronDown className={cn('h-3 w-3', sort?.key === col.key && sort.dir === 'desc' ? 'text-brand-600' : 'text-slate-300 dark:text-slate-600')} />
                      </span>
                    )}
                  </span>
                </th>
              ))}
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 dark:divide-ink-800">
            {pageRows.map((row, i) => {
              const key = rowKey(row, i)
              return (
                <tr
                  key={key}
                  onClick={onRowClick ? () => onRowClick(row) : undefined}
                  className={cn(
                    'transition-colors',
                    onRowClick && 'cursor-pointer',
                    'hover:bg-slate-50 dark:hover:bg-ink-800/50',
                    selected.has(key) && 'bg-brand-50/60 dark:bg-brand-500/10',
                    getRowClassName?.(row),
                  )}
                >
                  {selectable && (
                    <td className={cellPad} onClick={(e) => e.stopPropagation()}>
                      <input type="checkbox" checked={selected.has(key)} onChange={() => toggleRow(key)} className="h-4 w-4 cursor-pointer rounded border-slate-300 text-brand-600 accent-brand-600" />
                    </td>
                  )}
                  {columns.map((col) => (
                    <td key={col.key || col.header} className={cn(cellPad, ALIGN[col.align || 'left'], 'text-slate-700 dark:text-slate-300', col.className)}>
                      {col.render ? col.render(row, i) : row[col.key]}
                    </td>
                  ))}
                </tr>
              )
            })}
          </tbody>
        </table>

        {filtered.length === 0 && <EmptyState icon={emptyIcon} title={emptyTitle} message={query ? 'No results match your search.' : emptyMessage} />}
      </div>

      {filtered.length > 0 && (
        <div className="border-t border-slate-100 p-3 dark:border-ink-800">
          <Pagination page={safePage} pageCount={pageCount} onChange={setPage} label={`Showing ${start}–${end} of ${filtered.length}`} />
        </div>
      )}
    </div>
  )
}
