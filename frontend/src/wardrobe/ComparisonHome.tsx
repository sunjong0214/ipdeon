import { useState, type FormEvent } from 'react'
import { SizeChartInput } from './SizeChartInput'
import { SavedProducts } from './SavedProducts'
import { ComparisonResults } from './ComparisonResults'
import { MeasurementFields } from './MeasurementFields'
import { parseMeasurements } from './measurements'
import type { Category, Clothing, FieldErrors } from './clothes'
import type { Draft, DraftSize } from './comparison'

export type ComparisonProps = {
  items: Clothing[]
  draft: Draft
  setDraft: (draft: Draft) => void
  csrfToken: string
  onExpired: () => void
  onRefresh: () => Promise<void>
  onPurchased: (id: number) => void
  onManagingProduct: (active: boolean) => void
  onOpenProducts: () => void
  openWardrobe: () => void
  onCreate: () => void
}

export function ComparisonHome(props: ComparisonProps) {
  const [products, setProducts] = useState<'list' | number>()
  function navigate(next?: 'list' | number) {
    if (next !== undefined) props.onOpenProducts()
    setProducts(next)
    window.scrollTo(0, 0)
  }

  return (
    <>
      <div hidden={products !== undefined}>
        <ComparisonContent {...props} openProducts={id => navigate(id ?? 'list')} />
      </div>
      {products !== undefined && (
        <SavedProducts initialId={products === 'list' ? undefined : products} onExpired={props.onExpired}
          csrfToken={props.csrfToken} onRefresh={props.onRefresh} onManaging={props.onManagingProduct} onPurchased={props.onPurchased}
          onBack={() => navigate()} onChange={(id, name) => {
            if (props.draft.savedProduct?.id === id) {
              props.setDraft({ ...props.draft, savedProduct: name ? { id, name } : undefined })
            }
          }} />
      )}
    </>
  )
}

export type ContentProps = ComparisonProps & { openProducts: (id?: number) => void }

function ComparisonContent(props: ContentProps) {
  const { items, draft, setDraft, onCreate, openWardrobe, openProducts } = props
  const { category, rows, request } = draft
  const [errors, setErrors] = useState<FieldErrors[]>([])
  const [message, setMessage] = useState('')
  const [pending, setPending] = useState(false)
  const [checked, setChecked] = useState(false)
  const count = items.filter(item => item.category === category).length

  if (request) return <ComparisonResults {...props} request={request} />

  function changeCategory(next: Category) {
    if (category === next) return
    if (rows.some(row => Object.values(row.values).some(value => value.trim())) &&
        !window.confirm('대분류를 변경하면 모든 사이즈의 실측이 지워져요. 변경할까요?')) return
    setDraft({ category: next, rows: rows.map(row => ({ sizeLabel: row.sizeLabel, values: {} })) })
    setErrors([])
    setMessage('')
  }

  function update(index: number, next: DraftSize) {
    setDraft({ ...draft, savedProduct: undefined, rows: rows.map((row, i) => i === index ? next : row) })
    setErrors(errors.map((error, i) => i === index ? {} : error))
    setMessage('')
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    if (pending) return
    if (draft.warnings && !checked) {
      setMessage('원본과 실측을 확인한 뒤 확인란을 선택해 주세요.')
      return
    }
    const invalid = rows.map((): FieldErrors => ({}))
    const labels = new Set<string>()
    const sizes = rows.map((row, i) => {
      const sizeLabel = row.sizeLabel.trim() || null
      if (sizeLabel && [...sizeLabel].length > 30) invalid[i].sizeLabel = '사이즈는 30자 이내로 입력해 주세요.'
      if (sizeLabel) {
        const key = sizeLabel.toUpperCase()
        if (labels.has(key)) invalid[i].sizeLabel = '같은 표기가 있어요. 기장 등으로 구분해 주세요.'
        labels.add(key)
      }
      return { sizeLabel, measurements: parseMeasurements(row.values, invalid[i]) }
    })
    setErrors(invalid)
    if (invalid.some(error => Object.keys(error).length)) {
      setMessage('표시된 항목을 확인해 주세요.')
      return
    }
    if (!sizes.some(size => Object.keys(size.measurements).length)) {
      setMessage('비교할 실측을 한 곳 이상 입력해 주세요.')
      return
    }
    setMessage('')
    setDraft({ ...draft, request: { category, sizes } })
    window.scrollTo(0, 0)
  }

  return (
    <form className="mx-auto max-w-3xl" onSubmit={submit} noValidate>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-bold tracking-tight">사이즈 비교</h1>
        <button type="button" className="cursor-pointer rounded-xl border border-border bg-white px-4 py-3 text-sm font-semibold"
          onClick={() => openProducts()}>저장한 상품</button>
      </div>
      <p className="mt-2 text-muted-foreground">새 상품의 실측을 입력하면 사이즈마다 가장 비슷한 내 옷을 찾아요.</p>
      <fieldset disabled={pending} className="min-w-0">
        <div className="mt-6 flex gap-2" role="group" aria-label="상품 대분류">
          {(['TOP', 'BOTTOM'] as const).map(key => (
            <button key={key} type="button" aria-pressed={category === key} onClick={() => changeCategory(key)}
              className="min-h-12 flex-1 cursor-pointer rounded-xl border border-border bg-white font-semibold aria-pressed:border-primary aria-pressed:bg-muted aria-pressed:text-primary">
              {key === 'TOP' ? '상의' : '하의'}
            </button>
          ))}
        </div>
        <div className="my-4 flex flex-wrap items-center justify-between gap-2 text-sm">
          <span className="text-muted-foreground">{count ? '비교할 내 옷 ' + count + '벌' : '같은 대분류의 옷을 먼저 등록해 주세요.'}</span>
          <div className="flex gap-4">
            {items.length > 0 && <button type="button" onClick={openWardrobe}
              className="cursor-pointer py-2 font-semibold text-primary">내 옷장 보기 →</button>}
            {!count && <button type="button" onClick={onCreate}
              className="cursor-pointer py-2 font-semibold text-primary">내 옷 등록하기 →</button>}
          </div>
        </div>
        <SizeChartInput {...props} pending={pending} setPending={setPending} apply={(rows, warnings) => {
          setDraft({ category, rows, warnings })
          setChecked(false)
          setErrors([])
          setMessage('')
        }} />
        <h2 className="mt-7 mb-3 text-lg font-bold">{draft.warnings ? '인식한 실측 확인 · 수정' : '직접 입력'}</h2>
        {draft.warnings && <div className="mb-4 rounded-xl bg-muted p-4 text-sm leading-6" role="status">
          {draft.warnings.map(warning => <p key={warning}>{warning}</p>)}
          <p>확인이 필요한 원문은 아래에 표시했어요. 빈칸은 비교에서 빠져요.</p>
        </div>}
        <div className="grid gap-4">
          {rows.map((row, i) => (
            <section key={i} aria-label={'사이즈 ' + (i + 1)} className="min-w-0 rounded-2xl border border-border bg-white p-5 sm:p-7">
              <div className="flex items-center justify-between gap-2">
                <label className="flex min-w-0 items-center gap-3 font-bold">
                  <span className="shrink-0">사이즈 {i + 1}</span>
                  <input placeholder="예시 M, 30, L · 롱" value={row.sizeLabel}
                    className="h-11 min-w-0 rounded-xl border border-border px-3 font-normal outline-primary sm:w-56"
                    onChange={e => update(i, { ...row, sizeLabel: e.target.value })} />
                </label>
                {rows.length > 1 && <button type="button" className="shrink-0 cursor-pointer p-2 text-sm text-red-800"
                  onClick={() => {
                    setDraft({ ...draft, savedProduct: undefined, rows: rows.filter((_, j) => i !== j) })
                    setErrors(errors.filter((_, j) => i !== j))
                    setMessage('')
                  }}>삭제</button>}
              </div>
              {errors[i]?.sizeLabel && <p className="mt-2 text-sm text-red-800">{errors[i].sizeLabel}</p>}
              {!!row.review?.length && <div className="mt-3 rounded-lg bg-amber-50 p-3 text-sm text-amber-950">
                <p className="font-semibold">원문 확인 필요</p>
                <p className="mt-1 wrap-anywhere">{row.review.join(' · ')}</p>
              </div>}
              <MeasurementFields category={category} values={row.values} errors={errors[i] ?? {}}
                onChange={values => update(i, { ...row, values })} />
            </section>
          ))}
        </div>
        <button type="button" className="mt-4 w-full cursor-pointer rounded-xl border border-dashed border-primary py-3 font-bold text-primary"
          onClick={() => setDraft({ ...draft, savedProduct: undefined, rows: [...rows, { sizeLabel: '', values: {} }] })}>＋ 사이즈 추가</button>
        {draft.warnings && <label className="mt-5 flex items-center gap-2 text-sm font-semibold">
          <input type="checkbox" checked={checked} className="size-5" onChange={e => { setChecked(e.target.checked); setMessage('') }} />
          원본과 사이즈, 실측값, 단위(cm)와 단면 기준을 확인했어요.
        </label>}
        {message && <p className="mt-4 text-red-800" role="alert">{message}</p>}
        <button type="submit" className="mt-5 w-full cursor-pointer rounded-xl bg-primary py-4 font-bold text-white">비교하기</button>
      </fieldset>
    </form>
  )
}
