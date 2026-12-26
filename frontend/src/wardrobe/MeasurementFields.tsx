import type { Category, FieldErrors } from './clothes'

export const parts = {
  TOP: {
    lengthCm: '총장', shoulderWidthCm: '어깨너비', chestWidthCm: '가슴 단면',
    sleeveLengthCm: '소매 길이', armholeCm: '암홀', hemWidthCm: '밑단 단면',
  },
  BOTTOM: {
    lengthCm: '총장', waistWidthCm: '허리 단면', hipWidthCm: '엉덩이 단면',
    thighWidthCm: '허벅지 단면', riseCm: '밑위', hemWidthCm: '밑단 단면',
  },
}

type Props = {
  category: Category
  values: Record<string, string>
  onChange: (key: string, value: string) => void
  errors: FieldErrors
}

export function MeasurementFields({ category, values, onChange, errors }: Props) {
  return (
    <div className="mt-5 grid grid-cols-2 gap-4 sm:grid-cols-3">
      {Object.entries(parts[category]).map(([key, label]) => {
        const field = `measurements.${key}`
        return (
          <label key={key} className="min-w-0 text-sm font-semibold">
            {label}
            <span className="relative mt-2 block">
              <input name={field} inputMode="decimal" value={values[key] ?? ''} placeholder="—"
                onChange={event => onChange(key, event.target.value)} aria-invalid={!!errors[field]}
                className="h-12 w-full rounded-xl border border-border bg-white pr-10 pl-3 text-base font-normal outline-primary aria-invalid:border-red-700" />
              <span aria-hidden="true" className="absolute top-3.5 right-3 font-normal text-muted-foreground">cm</span>
            </span>
            {errors[field] && <span className="mt-1 block text-red-800">{errors[field]}</span>}
          </label>
        )
      })}
    </div>
  )
}
