import { useEffect, useRef, useState, type FormEvent } from 'react'
import { ClothingPhotoField, type PhotoChoice } from './ClothingPhoto'
import type { ComparisonProps } from './ComparisonHome'
import type { FieldErrors } from './clothes'
import type { Request } from './comparison'
import { saveProduct, type ProductFields } from './savedProduct'

type Props = Pick<ComparisonProps, 'csrfToken' | 'onRefresh' | 'onExpired'> & {
  request: Request
  onClose: (savedProduct?: { id: number, name: string }) => void
}

const fields = [
  ['name', '상품명', '예시 와이드 데님 팬츠'],
  ['brand', '브랜드', '브랜드명'],
  ['price', '가격(원)', '예시 59000'],
  ['productUrl', '상품 URL', 'https://'],
] as const

export function SaveProductDialog({ request, csrfToken, onRefresh, onExpired, onClose }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const sending = useRef(false)
  const [pending, setPending] = useState(false)
  const [values, setValues] = useState<ProductFields>({ name: '', brand: '', price: '', productUrl: '' })
  const [photo, setPhoto] = useState<PhotoChoice>('keep')
  const [errors, setErrors] = useState<FieldErrors>({})
  const [message, setMessage] = useState('')

  useEffect(() => {
    const element = dialog.current!
    element.showModal()
    return () => element.close()
  }, [])

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (sending.current) return
    sending.current = true
    setPending(true)
    setMessage('')
    setErrors({})
    try {
      const result = await saveProduct(request, values, csrfToken, photo instanceof File ? photo : undefined)
      if (result.status === 'expired') return onExpired()
      if (result.status === 'refresh') {
        await onRefresh()
        setMessage('로그인 정보를 다시 확인했어요. 다시 저장해 주세요.')
      } else if (result.status === 'invalid') {
        setErrors(result.errors)
        const sizeError = Object.keys(result.errors).find(key => key.startsWith('sizes'))
        setMessage(sizeError ? result.errors[sizeError] + ' 취소 후 입력 수정에서 확인해 주세요.' : '입력한 정보를 확인해 주세요.')
      } else onClose({ id: result.id, name: result.name })
    } catch {
      setMessage('저장 결과를 확인하지 못했어요. 입력한 내용은 유지했어요.')
    } finally {
      sending.current = false
      setPending(false)
    }
  }

  return (
    <dialog ref={dialog} aria-labelledby="save-title" className="m-auto max-h-[92dvh] w-[min(34rem,94vw)] rounded-3xl bg-background text-foreground shadow-xl backdrop:bg-black/40"
      onCancel={event => { event.preventDefault(); if (!pending) onClose() }}>
      <form noValidate onSubmit={submit} className="px-5 pt-5 sm:px-7 sm:pt-7">
        <h2 id="save-title" className="text-2xl font-bold">상품 저장</h2>
        <p className="mt-2 text-sm text-muted-foreground">비교한 모든 사이즈와 실측을 저장해요. 내 옷장에는 추가되지 않아요.</p>
        <div className="mt-4 rounded-xl bg-muted p-4 text-sm">
          <strong>{request.category === 'TOP' ? '상의' : '하의'} · 사이즈 {request.sizes.length}개</strong>
          <p className="mt-1 wrap-anywhere">{request.sizes.map(size => size.sizeLabel || '미입력').join(' / ')}</p>
        </div>
        <fieldset disabled={pending} className="mt-5 grid min-w-0 grid-cols-2 gap-4">
          {fields.map(([key, label, placeholder]) => (
            <label key={key} className={`min-w-0 text-sm font-semibold ${key === 'name' || key === 'productUrl' ? 'col-span-2' : ''}`}>{label} <span className="font-normal text-muted-foreground">{key === 'name' ? '(필수)' : '(선택)'}</span>
              <input className="mt-1 block h-11 w-full rounded-xl border border-border bg-white px-3 font-normal outline-primary"
                name={key} required={key === 'name'} placeholder={placeholder} value={values[key]}
                inputMode={key === 'price' ? 'numeric' : key === 'productUrl' ? 'url' : 'text'}
                aria-invalid={!!errors[key]} onChange={event => {
                  setValues({ ...values, [key]: event.target.value })
                  setErrors({ ...errors, [key]: '' })
                  setMessage('')
                }} />
              {errors[key] && <span className="mt-1 block text-red-800">{errors[key]}</span>}
            </label>
          ))}
          <div className="col-span-2">
            <ClothingPhotoField title="상품 사진" category={request.category} current={null} choice={photo}
              onChange={choice => { setPhoto(choice); setErrors({ ...errors, image: '' }); setMessage('') }} error={errors.image} />
          </div>
          <div className="sticky bottom-0 col-span-2 flex flex-wrap gap-3 border-t border-border bg-background py-4">
            {message && <p className="w-full text-sm text-red-800" role="alert">{message}</p>}
            <button type="button" className="cursor-pointer rounded-xl border border-border bg-white px-6 py-3 font-semibold"
              onClick={() => onClose()}>취소</button>
            <button type="submit" className="flex-1 cursor-pointer rounded-xl bg-primary px-4 py-3 font-bold text-white disabled:opacity-60">
              {pending ? '저장 중…' : '상품 저장'}
            </button>
          </div>
        </fieldset>
      </form>
    </dialog>
  )
}
