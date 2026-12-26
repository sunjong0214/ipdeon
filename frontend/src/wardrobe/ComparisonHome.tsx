import shirt from '@/assets/shirt.svg'
import type { Clothing } from './clothes'

type Props = { items: Clothing[], openWardrobe: () => void, onCreate: () => void }

export function ComparisonHome({ items, openWardrobe, onCreate }: Props) {
  const tops = items.filter(item => item.category === 'TOP').length
  return (
    <section className="grid items-center gap-6 rounded-3xl border border-border bg-white p-7 sm:p-12 md:grid-cols-[3fr_2fr]">
      <div>
        <h1 className="font-bold text-primary">사이즈 비교</h1>
        <p className="mt-4 text-3xl leading-tight font-bold tracking-tight sm:text-4xl">
          {items.length ? <>내 옷장에 <span className="text-primary">{items.length}벌</span>이 있어요.</>
            : <>평소 잘 입는 옷 한 벌을<br />등록해 보세요.</>}
        </p>
        <p className="mt-4 leading-relaxed text-muted-foreground">
          {items.length ? `상의 ${tops}벌 · 하의 ${items.length - tops}벌` : '같은 부위의 치수가 하나만 있어도 비교할 수 있어요.'}
        </p>
        <button type="button" onClick={items.length ? openWardrobe : onCreate}
          className="mt-7 cursor-pointer rounded-xl bg-primary px-5 py-3 font-semibold text-white">
          {items.length ? '내 옷장 보기' : '내 옷 등록하기'} <span aria-hidden="true">→</span>
        </button>
      </div>
      <img className="mx-auto w-full max-w-60 md:max-w-80" src={shirt} alt="맨투맨의 가슴 단면과 총장 측정 예시" />
    </section>
  )
}
