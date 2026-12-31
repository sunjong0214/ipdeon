import type { Category, FieldErrors } from './clothes'
import { parts, waistMode, type Fields } from './measurements'

type Props = {
  category: Category
  values: Fields
  onChange: (values: Fields) => void
  errors: FieldErrors
}

export function MeasurementFields({ category, values, onChange, errors }: Props) {
  const band = 'waistMinCm' in values

  function input(key: string, label: string) {
    const field = 'measurements.' + key
    return (
      <label key={key} className="min-w-0 text-sm font-semibold">
        {label}
        <span className="relative mt-2 block">
          <input name={field} inputMode="decimal" value={values[key] ?? ''} placeholder="—"
            onChange={event => onChange({ ...values, [key]: event.target.value })} aria-invalid={!!errors[field]}
            className="h-12 w-full rounded-xl border border-border bg-white pr-9 pl-3 text-base font-normal outline-primary aria-invalid:border-red-700" />
          <span aria-hidden="true" className="absolute top-3.5 right-3 font-normal text-muted-foreground">cm</span>
        </span>
        {errors[field] && <span className="mt-1 block text-red-800">{errors[field]}</span>}
      </label>
    )
  }

  return (
    <div className="mt-5 grid grid-cols-2 gap-4 sm:grid-cols-3">
      {category === 'BOTTOM' && (
        <div className="col-span-full rounded-xl bg-background p-4">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <span className="font-semibold">허리 단면</span>
            <div className="flex gap-1 rounded-xl border border-border bg-white p-1" role="group" aria-label="허리 측정 방식">
              {[false, true].map(mode => (
                <button key={String(mode)} type="button" aria-pressed={band === mode}
                  onClick={() => onChange(waistMode(values, mode))}
                  className="cursor-pointer rounded-lg px-4 py-2 text-sm font-semibold aria-pressed:bg-primary aria-pressed:text-white">
                  {mode ? '밴딩' : '일반'}
                </button>
              ))}
            </div>
          </div>
          {band ? <div className="grid grid-cols-2 gap-3">
            {input('waistMinCm', '최소')}{input('waistMaxCm', '최대')}
          </div> : <div className="grid">{input('waistWidthCm', '단면 길이')}</div>}
        </div>
      )}
      {Object.entries(parts[category]).filter(([key]) => key !== 'waistWidthCm')
        .map(([key, label]) => input(key, label))}
    </div>
  )
}
