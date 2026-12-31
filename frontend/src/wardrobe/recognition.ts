import type { Category } from './clothes'
import type { DraftSize } from './comparison'
import type { Measurements } from './measurements'

export type Recognition = {
  sizes: { sizeLabel: string, measurements: Measurements, review: string[] }[]
  warnings: string[]
}

export function imageWarning(width: number) {
  return width < 800 ? '가로 800px 미만이라 숫자가 틀릴 수 있어요. 더 큰 원본을 권장해요.' : ''
}

export function recognizedRows(result: Recognition): DraftSize[] {
  if (!result.sizes?.length) throw new Error('빈 인식 결과')
  return result.sizes.map(({ sizeLabel, measurements, review }) => ({
    sizeLabel, review,
    values: Object.fromEntries(Object.entries(measurements).map(([key, value]) => [key, String(value)])),
  }))
}

export function canReplace(rows: DraftSize[], confirm: () => boolean) {
  return !rows.some(row => row.sizeLabel.trim() || Object.values(row.values).some(v => v.trim())) || confirm()
}

export async function recognize(file: File, category: Category, csrf: string, signal: AbortSignal) {
  const body = new FormData()
  body.set('category', category)
  body.set('image', file)
  const response = await fetch('/api/v1/size-charts/recognitions', {
    method: 'POST', headers: { 'X-CSRF-TOKEN': csrf }, body, cache: 'no-store',
    signal: AbortSignal.any([signal, AbortSignal.timeout(55000)]),
  })
  if (response.status === 401) return { status: 'expired' } as const
  if (response.status === 403) return { status: 'refresh' } as const
  if (!response.ok) {
    const messages: Record<number, string> = {
      413: '5MB 이하의 이미지를 선택해 주세요.',
      415: '파일 형식이나 손상 여부를 확인해 주세요.',
      429: '오늘의 20장을 모두 사용했어요. 한국 시간 자정부터 다시 이용할 수 있어요.',
      502: '표를 읽지 못했어요. 표 부분만 잘라 다시 시도해 주세요.',
      503: '지금은 사이즈표 인식을 사용할 수 없어요.',
      504: '인식 시간이 초과됐어요.',
    }
    return { status: 'failed', message: messages[response.status] ?? '인식에 실패했어요.' } as const
  }
  const result: Recognition = await response.json()
  return { status: 'ready', rows: recognizedRows(result), warnings: result.warnings } as const
}
