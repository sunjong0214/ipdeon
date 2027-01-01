import { useState, type FormEvent } from 'react'
import type { Category, FieldErrors } from './clothes'
import { ClothingPhotoField, type PhotoChoice } from './ClothingPhoto'
import { MeasurementFields } from './MeasurementFields'
import { ProductInfoFields } from './ProductInfoFields'
import { editRows, productChanges, type EditRow } from './productChanges'
import type { ProductAction, ProductDetail } from './savedProduct'

type Props = {
  product: ProductDetail
  pending: boolean
  message: string
  onCancel: () => void
  onClearError: () => void
  onSave: (action: ProductAction) => Promise<FieldErrors | void>
}

export function ProductEditForm({ product, pending, message, onCancel, onClearError, onSave }: Props) {
  const [fields, setFields] = useState({
    name: product.name, brand: product.brand ?? '', price: product.price?.toString() ?? '', productUrl: product.productUrl ?? '',
  })
  const [category, setCategory] = useState(product.category)
  const [rows, setRows] = useState(() => editRows(product))
  const [photo, setPhoto] = useState<PhotoChoice>('keep')
  const [submitted, setSubmitted] = useState(false)
  const [server, setServer] = useState<FieldErrors>({})
  const { patch, errors, rowErrors, indexes } = productChanges(product, fields, category, rows, photo === 'remove')
  const invalid = Object.keys(errors).length > 0 || rowErrors.some(error => Object.keys(error).length)
  const changed = photo instanceof File || Object.keys(patch).length > 0 || invalid

  function clearErrors() {
    if (message) onClearError()
    if (Object.keys(server).length) setServer({})
  }

  function changeCategory(next: Category) {
    if (category === next) return
    if (!window.confirm('대분류를 변경하면 모든 사이즈의 실측이 지워져요. 사이즈 표기는 유지돼요. 변경할까요?')) return
    clearErrors()
    setCategory(next)
    setRows(rows.map(row => ({ ...row, values: {} })))
  }

  function update(i: number, next: EditRow) {
    clearErrors()
    setRows(rows.map((row, index) => index === i ? next : row))
  }

  function remove(i: number) {
    const row = rows[i]
    const label = row.sizeLabel.trim() || '사이즈 ' + (i + 1)
    if (row.id && !window.confirm('‘' + label + '’ 사이즈와 실측을 삭제할까요? 수정 완료 후에는 복구할 수 없어요. 상품과 사진은 유지돼요.')) return
    clearErrors()
    setRows(rows.filter((_, index) => index !== i))
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!changed || pending) return
    setSubmitted(true)
    if (invalid) return
    const failures = await onSave({ patch, photo: photo instanceof File ? photo : undefined })
    if (!failures) return
    const mapped: FieldErrors = {}
    for (const [field, value] of Object.entries(failures)) {
      const key = field.replace(/^sizes\[(\d+)\]/, (_, i) => 'sizes[' + indexes[Number(i)] + ']')
      mapped[key] = value
    }
    setServer(mapped)
  }

  return (
    <form className="mx-auto max-w-3xl" noValidate onSubmit={submit}>
      <h1 className="text-3xl font-bold tracking-tight">상품 수정</h1>
      <fieldset disabled={pending} className="mt-6 grid min-w-0 gap-5">
        <div className="grid min-w-0 grid-cols-2 gap-4">
          <ProductInfoFields values={fields} errors={{ ...server, ...(submitted ? errors : {}) }}
            onChange={(key, value) => { clearErrors(); setFields({ ...fields, [key]: value }) }} />
        </div>
        <ClothingPhotoField title="상품 사진" category={category} current={product.imageUrl} choice={photo}
          onChange={choice => { clearErrors(); setPhoto(choice) }} error={server.image} />
        <div role="group" aria-label="상품 대분류" className="flex gap-2">
          {(['TOP', 'BOTTOM'] as const).map(key => (
            <button type="button" key={key} aria-pressed={category === key} onClick={() => changeCategory(key)}
              className="min-h-12 flex-1 cursor-pointer rounded-xl border border-border bg-white font-semibold aria-pressed:border-primary aria-pressed:bg-muted aria-pressed:text-primary">
              {key === 'TOP' ? '상의' : '하의'}
            </button>
          ))}
        </div>
        <h2 className="text-xl font-bold">사이즈별 실측 <span className="text-primary">{rows.length}</span></h2>
        {!rows.length && <p className="text-sm text-muted-foreground">사이즈 없이도 상품을 유지할 수 있어요.</p>}
        {rows.map((row, i) => {
          const prefix = 'sizes[' + i + '].'
          const failures: FieldErrors = { ...(submitted ? rowErrors[i] : {}) }
          for (const [key, value] of Object.entries(server)) {
            if (key.startsWith(prefix)) failures[key.slice(prefix.length)] = value
          }
          return (
            <section key={row.id ?? 'new-' + i} aria-label={'사이즈 ' + (i + 1)}
              className="min-w-0 rounded-2xl border border-border bg-white p-5 sm:p-7">
              <div className="flex items-center justify-between gap-2">
                <label className="flex min-w-0 items-center gap-3 font-bold">
                  <span className="shrink-0">사이즈 {i + 1}</span>
                  <input name="sizeLabel" placeholder="예시 M, L · 롱" value={row.sizeLabel}
                    className="h-11 min-w-0 rounded-xl border border-border px-3 font-normal outline-primary sm:w-56"
                    aria-invalid={!!failures.sizeLabel} onChange={e => update(i, { ...row, sizeLabel: e.target.value })} />
                </label>
                <button type="button" className="shrink-0 cursor-pointer p-2 text-sm text-red-800"
                  onClick={() => remove(i)}>삭제</button>
              </div>
              {failures.sizeLabel && <p className="mt-1 text-sm text-red-800">{failures.sizeLabel}</p>}
              <MeasurementFields category={category} values={row.values} errors={failures}
                onChange={values => update(i, { ...row, values })} />
            </section>
          )
        })}
        <button type="button" className="cursor-pointer rounded-xl border border-dashed border-primary py-3 font-bold text-primary"
          onClick={() => { clearErrors(); setRows([...rows, { sizeLabel: '', values: {} }]) }}>＋ 사이즈 추가</button>
        <div className="sticky bottom-0 flex flex-wrap gap-3 border-t border-border bg-background py-4">
          {submitted && invalid ? <p className="w-full text-sm text-red-800" role="alert">표시된 항목을 확인해 주세요.</p> :
            message && <p className="w-full text-sm text-red-800" role="alert">{message}</p>}
          <button type="button" className="cursor-pointer rounded-xl border border-border bg-white px-6 py-3 font-semibold"
            onClick={onCancel}>취소</button>
          <button type="submit" disabled={!changed || pending}
            className="flex-1 cursor-pointer rounded-xl bg-primary px-4 py-3 font-bold text-white disabled:cursor-default disabled:opacity-50">
            {pending ? '저장 중…' : '수정 완료'}
          </button>
        </div>
      </fieldset>
    </form>
  )
}
