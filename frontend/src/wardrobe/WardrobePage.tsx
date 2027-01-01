import { useState } from 'react'
import type { Clothing } from './clothes'
import { ClothingCard } from './ClothingCard'
import { CategoryFilters, filters, type Filter } from './CategoryFilters'

type Props = { items: Clothing[], onCreate: () => void, onSelect: (id: number) => void }

export function WardrobePage({ items, onCreate, onSelect }: Props) {
  const [filter, setFilter] = useState<Filter>('ALL')
  const visible = filter === 'ALL' ? items : items.filter(item => item.category === filter)

  return (
    <section>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-bold tracking-tight">내 옷장</h1>
        <button type="button" onClick={onCreate} className="cursor-pointer rounded-xl bg-primary px-4 py-3 text-sm font-bold text-white">
          <span aria-hidden="true">＋ </span>내 옷 등록하기
        </button>
      </div>
      {items.length > 0 && (
        <CategoryFilters label="옷 종류" items={items} filter={filter} onChange={setFilter} />
      )}
      {visible.length ? (
        <ul className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {visible.map(item => <ClothingCard key={item.id} item={item} onSelect={onSelect} />)}
        </ul>
      ) : (
        <p role="status" className="mt-6 rounded-2xl border border-border bg-white px-6 py-16 text-center text-muted-foreground">
          {items.length ? `등록한 ${filters[filter]}가 없어요.` : '옷장이 비어 있어요. 평소 잘 입는 옷 한 벌을 등록해 보세요.'}
        </p>
      )}
    </section>
  )
}
