import { useRef, useState, type FormEvent } from 'react'
import { fits, reasons, type Category, type ClothingInput, type PurchaseInput, type ClothingDetails, type FieldErrors, type Reason } from './clothes'
import type { useWriteClothing } from './useClothes'
import { clothingChanges } from './clothingChanges'
import { MeasurementFields } from './MeasurementFields'
import { parseMeasurements } from './measurements'
import { ClothingPhotoField, type PhotoChoice } from './ClothingPhoto'

type Props = {
  original?: ClothingDetails
  purchase?: PurchaseInput
  onMissing: () => void
  write: ReturnType<typeof useWriteClothing>
  onCancel: () => void
  onSaved: (item: ClothingDetails) => void
  onExpired: () => void
  onRefresh: () => Promise<void>
}

const section = 'rounded-2xl border border-border bg-white p-5 sm:p-7'
const input = 'mt-2 block h-12 w-full rounded-xl border border-border bg-white px-3 text-base font-normal outline-primary aria-invalid:border-red-700'
const choice = 'min-h-12 flex-1 cursor-pointer rounded-xl border border-border p-2 text-sm font-semibold aria-pressed:border-primary aria-pressed:bg-muted aria-pressed:text-primary'

export function ClothingForm({ original, purchase, onMissing, write, onCancel, onSaved, onExpired, onRefresh }: Props) {
  const initial = original ?? purchase
  const [photo, setPhoto] = useState<PhotoChoice>('keep')
  const [category, setCategory] = useState<Category | undefined>(initial?.category)
  const [cm, setCm] = useState<Record<string, string>>(() =>
    Object.fromEntries(Object.entries(initial?.measurements ?? {}).map(([key, value]) => [key, String(value)])))
  const [fit, setFit] = useState<ClothingInput['fitStatus']>(initial?.fitStatus ?? 'UNRATED')
  const [reason, setReason] = useState<Reason | null>(initial?.dissatisfactionReason ?? null)
  const [fields, setFields] = useState({
    name: initial?.name ?? '', brand: initial?.brand ?? '',
    sizeLabel: initial?.sizeLabel ?? '', productUrl: initial?.productUrl ?? '',
  })
  const [errors, setErrors] = useState<FieldErrors>({})
  const [notice, setNotice] = useState('')
  const submitting = useRef(false)

  function chooseCategory(next: Category) {
    if (next === category) return
    if (category && !window.confirm('대분류를 바꾸면 총장과 밑단 단면을 포함한 모든 실측이 지워져요. 변경할까요?')) return
    setCategory(next)
    setCm({})
    setErrors(current => Object.fromEntries(Object.entries(current)
      .filter(([key]) => key !== 'category' && !key.startsWith('measurements.'))))
  }

  function fieldError(key: string) {
    return errors[key] && <span className="mt-1 block text-sm text-red-800">{errors[key]}</span>
  }

  function textField(key: keyof typeof fields) {
    return {
      name: key, value: fields[key],
      onChange: (event: React.ChangeEvent<HTMLInputElement>) => setFields({ ...fields, [key]: event.target.value }),
    }
  }

  function draft() {
    const text = (key: keyof typeof fields) => fields[key] === original?.[key] ? fields[key] : fields[key].trim()
    const name = text('name')
    const invalid: FieldErrors = {}
    if (!name) invalid.name = '옷 이름을 입력해 주세요.'
    if (purchase && [...name].length > 100) invalid.name = '옷 이름을 100자 이내로 입력해 주세요.'
    if (!category) invalid.category = '상의 또는 하의를 선택해 주세요.'
    const measurements = parseMeasurements(cm, invalid)
    const input: ClothingInput | undefined = category && {
      name, category, measurements, fitStatus: fit, dissatisfactionReason: reason,
      brand: text('brand') || null, sizeLabel: text('sizeLabel') || null, productUrl: text('productUrl') || null,
    }
    return { input, invalid }
  }

  const { input: values, invalid } = draft()
  const patch = original && values && clothingChanges(original, values, photo === 'remove')
  const image = photo instanceof File ? photo : undefined
  const unchanged = patch && !image && !Object.keys(patch).length && !Object.keys(invalid).length

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitting.current || write.isPending || unchanged) return
    setErrors(invalid)
    if (!values || Object.keys(invalid).length) {
      setNotice('표시된 항목을 확인해 주세요.')
      return
    }
    submitting.current = true
    setNotice('')
    try {
      const result = await write.mutateAsync(original && patch
        ? { method: 'PATCH', id: original.id, input: patch, image }
        : { method: 'POST', input: purchase ? { ...values, source: purchase.source } : values, image })
      switch (result.status) {
        case 'saved': onSaved(result.item); break
        case 'missing': onMissing(); break
        case 'expired': onExpired(); break
        case 'refresh': await onRefresh(); break
        case 'invalid':
          setErrors(result.errors)
          if (result.errors.image) setPhoto('keep')
          setNotice(result.errors.image ? '' : Object.values(result.errors)[0] ?? '저장할 정보를 확인해 주세요.')
      }
    } catch {
      setNotice(original ? '수정 결과를 확인하지 못했어요. 입력한 내용은 유지돼요.' : '저장 여부를 확인하지 못했어요. 다시 등록하기 전에 내 옷장을 확인해 주세요.')
    } finally {
      submitting.current = false
    }
  }

  return (
    <form onSubmit={submit} noValidate className="mx-auto max-w-3xl">
      <h1 className="text-3xl font-bold">{original ? '내 옷 수정' : '내 옷 등록'}</h1>
      <p className="mt-2 text-sm text-muted-foreground">
        {purchase ? '구매한 사이즈의 정보를 불러왔어요. 수정해도 저장한 상품은 그대로예요.'
          : original ? '바꾼 항목만 저장돼요.' : '옷 이름과 대분류만 입력해도 저장할 수 있어요.'}
      </p>
      <fieldset disabled={write.isPending} className="mt-6 grid min-w-0 gap-5">
        <section className={section}>
          <h2 className="text-lg font-bold">기본 정보</h2>
          <label className="mt-5 block text-sm font-semibold">옷 이름 <span className="text-primary">(필수)</span>
            <input {...textField('name')} required placeholder="예: 회색 출근 니트" className={input} aria-invalid={!!errors.name} />
            {purchase?.name === '' && !fields.name && <span className="mt-2 block font-normal text-muted-foreground">
              상품명이 100자를 넘어요. 옷 이름을 100자 이내로 입력해 주세요.
            </span>}
            {fieldError('name')}
          </label>
          <fieldset className="mt-5">
            <legend className="text-sm font-semibold">대분류 <span className="text-primary">(필수)</span></legend>
            <div className="mt-2 flex gap-3">
              <button type="button" className={choice} aria-pressed={category === 'TOP'} onClick={() => chooseCategory('TOP')}>상의</button>
              <button type="button" className={choice} aria-pressed={category === 'BOTTOM'} onClick={() => chooseCategory('BOTTOM')}>하의</button>
            </div>
            {fieldError('category')}
          </fieldset>
          <div className="mt-5 grid gap-4 sm:grid-cols-2">
            <label className="text-sm font-semibold">브랜드
              <input {...textField('brand')} className={input} aria-invalid={!!errors.brand} />
              {fieldError('brand')}
            </label>
            <label className="text-sm font-semibold">표기 사이즈
              <input {...textField('sizeLabel')} placeholder="예: M, 30, Free" className={input} aria-invalid={!!errors.sizeLabel} />
              {fieldError('sizeLabel')}
            </label>
          </div>
        </section>
        <ClothingPhotoField current={original?.imageUrl ?? null} choice={photo} category={category}
          error={errors.image} onChange={value => {
            setPhoto(value)
            setErrors(current => ({ ...current, image: '' }))
          }} />
        <section className={section}>
          <h2 className="text-lg font-bold">부위별 실측</h2>
          <p className="mt-1 text-sm text-muted-foreground">
            {category ? '알고 있는 부위만 cm 단위로 입력해 주세요.' : '대분류를 고르면 실측 항목이 나타나요.'}
          </p>
          {category && <MeasurementFields category={category} values={cm} errors={errors} onChange={setCm} />}
        </section>
        <section className={section}>
          <h2 className="text-lg font-bold">핏은 어떤가요?</h2>
          <div className="mt-4 flex gap-2">
            {(Object.keys(fits) as (keyof typeof fits)[]).map(key => (
              <button key={key} type="button" className={choice} aria-pressed={fit === key} onClick={() => {
                setFit(key)
                if (key !== 'DISLIKE') setReason(null)
              }}>
                {fits[key]}
              </button>
            ))}
          </div>
          {fieldError('fitStatus')}
          {fit === 'DISLIKE' && (
            <label className="mt-5 block text-sm font-semibold">불만족 사유
              <select name="dissatisfactionReason" value={reason ?? ''} className={input}
                onChange={event => setReason((event.target.value || null) as Reason | null)}>
                <option value="">선택 안 함</option>
                {Object.entries(reasons).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
              </select>
              {fieldError('dissatisfactionReason')}
            </label>
          )}
          <label className="mt-5 block text-sm font-semibold">구매 상품 URL
            <input {...textField('productUrl')} type="url" placeholder="https://" className={input} aria-invalid={!!errors.productUrl} />
            {fieldError('productUrl')}
          </label>
        </section>
        {notice && <p role="alert" className="text-sm font-semibold text-red-800">{notice}</p>}
        <div className="flex gap-3">
          <button type="button" onClick={onCancel} className="min-h-12 flex-1 cursor-pointer rounded-xl border border-border bg-white font-semibold">취소</button>
          <button type="submit" disabled={unchanged} className="min-h-12 flex-2 cursor-pointer rounded-xl bg-primary font-bold text-white disabled:opacity-60">
            {write.isPending ? '저장 중…' : original ? '수정 완료' : '등록하기'}
          </button>
        </div>
      </fieldset>
    </form>
  )
}
