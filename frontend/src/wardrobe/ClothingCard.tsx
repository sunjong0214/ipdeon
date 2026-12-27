import type { Clothing } from './clothes'

const fitLabels = { UNRATED: '미평가', LIKE: '마음에 들어요', DISLIKE: '마음에 안 들어요' }

export function ClothingCard({ item, onSelect }: { item: Clothing, onSelect: (id: number) => void }) {
  const top = item.category === 'TOP'
  return (
    <li className="relative flex items-center gap-4 rounded-2xl border border-border bg-white p-4 hover:border-primary focus-within:ring-2 focus-within:ring-primary">
      <div className={`grid size-20 shrink-0 place-items-center rounded-xl ${top ? 'bg-muted' : 'bg-[#e8edf5]'}`}>
        <svg aria-hidden="true" viewBox="0 0 64 64" className="size-14" strokeWidth="1.6" strokeLinejoin="round">
          {top ? (
            <g stroke="#426e60" fill="#b7d8c8">
              <path d="M23 9 12 14 3 31l11 6 4-8v25h28V29l4 8 11-6-9-17-11-5c-1 9-17 9-18 0Z" />
              <path fill="none" d="M19 11c3 12 23 12 26 0M18 49h28M6 27l10 6m32 0 10-6" />
            </g>
          ) : (
            <g stroke="#475f7b" fill="#b2c4da">
              <path d="M17 6h30l4 52H36l-4-32-4 32H13Z" />
              <path fill="none" d="M17 12h30M32 12v12m-16-2q10-2 10-10m22 10q-10-2-10-10M14 53h14m8 0h14" />
            </g>
          )}
        </svg>
      </div>
      <div className="min-w-0">
        <p className="text-sm font-medium text-muted-foreground wrap-anywhere">
          {top ? '상의' : '하의'}{item.sizeLabel && ` · ${item.sizeLabel}`}
        </p>
        <h2 className="my-1 text-lg font-bold leading-snug wrap-anywhere">
          <button type="button" className="cursor-pointer text-left outline-none after:absolute after:inset-0"
            onClick={() => onSelect(item.id)}>{item.name}</button>
        </h2>
        <p className={item.fitStatus === 'LIKE' ? 'text-sm font-semibold text-primary' : 'text-sm text-muted-foreground'}>
          {fitLabels[item.fitStatus]}
        </p>
      </div>
    </li>
  )
}
