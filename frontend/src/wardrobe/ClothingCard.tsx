import { ClothingPhoto } from './ClothingPhoto'
import type { Clothing } from './clothes'

const fitLabels = { UNRATED: '미평가', LIKE: '마음에 들어요', DISLIKE: '마음에 안 들어요' }

export function ClothingCard({ item, onSelect }: { item: Clothing, onSelect: (id: number) => void }) {
  const top = item.category === 'TOP'
  return (
    <li className="relative flex items-center gap-4 rounded-2xl border border-border bg-white p-4 hover:border-primary focus-within:ring-2 focus-within:ring-primary">
      <ClothingPhoto url={item.imageUrl} category={item.category} className="size-20 shrink-0 rounded-xl bg-background" />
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
