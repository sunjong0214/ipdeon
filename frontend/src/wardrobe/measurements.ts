import type { FieldErrors } from './clothes'

export type Fields = Record<string, string>
export type Measurements = Record<string, number>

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

export function waistMode(values: Fields, band: boolean): Fields {
  if (('waistMinCm' in values) === band) return values
  const next = { ...values }
  delete next.waistWidthCm
  delete next.waistMinCm
  delete next.waistMaxCm
  return band ? { ...next, waistMinCm: '', waistMaxCm: '' } : next
}

export function parseMeasurements(values: Fields, invalid: FieldErrors): Measurements {
  const measurements: Measurements = {}
  for (const [key, value] of Object.entries(values)) {
    const raw = value.trim()
    if (!raw) {
      if (key === 'waistMinCm' || key === 'waistMaxCm') invalid['measurements.' + key] = '최소와 최대를 모두 입력해 주세요.'
      continue
    }
    if (!/^(?:\d+(?:\.\d)?|\.\d)$/.test(raw) || Number(raw) < 0.1 || Number(raw) > 300) {
      invalid['measurements.' + key] = '0.1~300cm 사이에서 소수점 첫째 자리까지 입력해 주세요.'
    } else {
      measurements[key] = Number(raw)
    }
  }
  if (measurements.waistMinCm > measurements.waistMaxCm) {
    invalid['measurements.waistMaxCm'] = '최대는 최소 이상이어야 해요.'
  }
  return measurements
}

export function valueText(values: Measurements, key: string) {
  if (key === 'waistWidthCm' && values.waistMinCm != null) {
    return values.waistMinCm + ' ~ ' + values.waistMaxCm + ' cm'
  }
  return values[key] == null ? '미입력' : values[key] + ' cm'
}
