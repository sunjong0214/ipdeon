import type { Category } from './clothes'

export const filters = { ALL: '전체', TOP: '상의', BOTTOM: '하의' } as const
export type Filter = keyof typeof filters

type Props = {
  items: { category: Category }[]
  filter: Filter
  onChange: (filter: Filter) => void
  label: string
}

export function CategoryFilters({ items, filter, onChange, label }: Props) {
  const tops = items.filter(item => item.category === 'TOP').length
  const counts = { ALL: items.length, TOP: tops, BOTTOM: items.length - tops }
  return (
    <div role="group" aria-label={label} className="mt-6 flex flex-wrap gap-2">
      {(Object.keys(filters) as Filter[]).map(key => (
        <button key={key} type="button" aria-pressed={filter === key} onClick={() => onChange(key)}
          className="cursor-pointer rounded-full border border-border bg-white px-4 py-2.5 text-sm font-semibold aria-pressed:border-primary aria-pressed:bg-primary aria-pressed:text-white">
          {filters[key]} {counts[key]}
        </button>
      ))}
    </div>
  )
}
