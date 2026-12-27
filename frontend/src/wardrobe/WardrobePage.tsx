import { useState } from 'react'
import type { Category, Clothing } from './clothes'
import { ClothingCard } from './ClothingCard'

const filters = { ALL: '전체', TOP: '상의', BOTTOM: '하의' } as const

type Props = { items: Clothing[], onCreate: () => void, onSelect: (id: number) => void }

export function WardrobePage({ items, onCreate, onSelect }: Props) {
  const [filter, setFilter] = useState<Category | 'ALL'>('ALL')
  const tops = items.filter(item => item.category === 'TOP').length
  const counts = { ALL: items.length, TOP: tops, BOTTOM: items.length - tops }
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
        <div role="group" aria-label="옷 종류" className="mt-6 flex flex-wrap gap-2">
          {(Object.keys(filters) as (keyof typeof filters)[]).map(key => (
            <button key={key} type="button" aria-pressed={filter === key} onClick={() => setFilter(key)}
              className="cursor-pointer rounded-full border border-border bg-white px-4 py-2.5 text-sm font-semibold aria-pressed:border-primary aria-pressed:bg-primary aria-pressed:text-white">
              {filters[key]} {counts[key]}
            </button>
          ))}
        </div>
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
