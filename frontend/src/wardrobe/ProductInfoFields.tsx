import type { FieldErrors } from './clothes'
import type { ProductFields } from './savedProduct'

const fields = [
  ['name', '상품명', '예시 와이드 데님 팬츠'],
  ['brand', '브랜드', '브랜드명'],
  ['price', '가격(원)', '예시 59000'],
  ['productUrl', '상품 URL', 'https://'],
] as const

type Props = {
  values: ProductFields
  errors: FieldErrors
  onChange: (key: keyof ProductFields, value: string) => void
}

export function ProductInfoFields({ values, errors, onChange }: Props) {
  return (
    <>
      {fields.map(([key, label, placeholder]) => (
        <label key={key} className={`min-w-0 text-sm font-semibold ${key === 'name' || key === 'productUrl' ? 'col-span-2' : ''}`}>{label} <span className="font-normal text-muted-foreground">{key === 'name' ? '(필수)' : '(선택)'}</span>
          <input className="mt-1 block h-11 w-full rounded-xl border border-border bg-white px-3 font-normal outline-primary"
            name={key} required={key === 'name'} placeholder={placeholder} value={values[key]}
            inputMode={key === 'price' ? 'numeric' : key === 'productUrl' ? 'url' : 'text'}
            aria-invalid={!!errors[key]} onChange={event => onChange(key, event.target.value)} />
          {errors[key] && <span className="mt-1 block text-red-800">{errors[key]}</span>}
        </label>
      ))}
    </>
  )
}
