import { fits, reasons, type CreatedClothing } from './clothes'
import { parts } from './MeasurementFields'

export function ClothingDetail({ item, onBack }: { item: CreatedClothing, onBack: () => void }) {
  const reason = item.dissatisfactionReason
  const fields = [
    ['대분류', item.category === 'TOP' ? '상의' : '하의'],
    ['브랜드', item.brand],
    ['표기 사이즈', item.sizeLabel],
    ['핏 평가', fits[item.fitStatus]],
    ['불만족 사유', reason && reasons[reason]],
  ]
  return (
    <section className="mx-auto max-w-2xl rounded-2xl border border-border bg-white p-6 sm:p-9">
      <p role="status" className="font-bold text-primary">내 옷장에 등록했어요.</p>
      <h1 className="mt-2 text-3xl font-bold wrap-anywhere">{item.name}</h1>
      <dl className="mt-6 grid grid-cols-[auto_1fr] gap-x-6 gap-y-3">
        {fields.map(([label, value]) => value && (
          <div key={label} className="contents">
            <dt className="text-muted-foreground">{label}</dt>
            <dd className="font-semibold wrap-anywhere">{value}</dd>
          </div>
        ))}
      </dl>
      <h2 className="mt-7 border-t border-border pt-6 text-lg font-bold">부위별 실측</h2>
      <dl className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3">
        {Object.entries(parts[item.category]).map(([key, label]) => (
          <div key={key} className="rounded-xl bg-background p-3">
            <dt className="text-sm text-muted-foreground">{label}</dt>
            <dd className="mt-1 font-semibold">{item.measurements[key] == null ? '미입력' : `${item.measurements[key]} cm`}</dd>
          </div>
        ))}
      </dl>
      {item.productUrl && (
        <a className="mt-6 inline-block text-primary underline" target="_blank" rel="noopener noreferrer" href={item.productUrl}>
          구매 상품 보기 ↗
        </a>
      )}
      <button type="button" className="mt-7 h-12 w-full cursor-pointer rounded-xl bg-primary font-bold text-white" onClick={onBack}>
        내 옷장으로 돌아가기
      </button>
    </section>
  )
}
