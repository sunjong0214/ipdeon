import type { Category, Clothing } from './clothes'
import type { Fields, Measurements } from './measurements'

export type DraftSize = { sizeLabel: string, values: Fields, review?: string[] }
export type Size = { sizeLabel: string | null, measurements: Measurements }
export type Request = { category: Category, sizes: Size[], referenceClothingId?: number }
export type SavedRequest = { savedProductId: number, referenceClothingId?: number }
export type Draft = { category: Category, rows: DraftSize[], request?: Request, warnings?: string[], savedProduct?: { id: number, name: string } }
export type Range = {
  status: 'INCLUDED' | 'OVERLAP' | 'TOUCHING' | 'OUTSIDE'
  gapCm: number
  waistDifferenceCm: number | null
}
export type Match = {
  clothing: Clothing
  waistRange: Range | null
  differences: Measurements
  comparedCount: number
  meanDifferenceCm: number
}
export type SizeResult = Size & {
  sizeIndex: number
  sizeId: number | null
  status: 'MATCHED' | 'NO_INPUT' | 'NO_CLOTHES' | 'NO_COMMON_MEASUREMENTS' | 'RANGE_ONLY'
  matches: Match[]
  rangeNotices: { clothing: Clothing, waistRange: Range }[]
}
export type Comparison = {
  category: Category
  mode: 'AUTO' | 'REFERENCE'
  results: SizeResult[]
  recommendedIndexes: number[]
}

export function rangeText(range: Range) {
  switch (range.status) {
    case 'INCLUDED': return '범위 포함'
    case 'OVERLAP': return '범위 겹침'
    case 'TOUCHING': return '경계 접촉'
    case 'OUTSIDE': return '범위 밖 · ' + range.gapCm + ' cm 차이'
  }
}

export function selectReference(request: Request, id?: number): Request {
  const { category, sizes } = request
  return id ? { category, sizes, referenceClothingId: id } : { category, sizes }
}

export async function compare(request: Request | SavedRequest, csrf: string, signal: AbortSignal) {
  const response = await fetch('/api/v1/comparisons', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': csrf },
    body: JSON.stringify(request),
    signal: AbortSignal.any([signal, AbortSignal.timeout(10000)]),
    cache: 'no-store',
  })
  if (response.status === 401) return { status: 'expired' } as const
  if (response.status === 403) return { status: 'refresh' } as const
  if (response.status === 404) return { status: 'missing' } as const
  if (response.status === 400 || response.status === 409) {
    const problem = await response.json()
    return { status: 'invalid', message: problem.errors?.[0]?.message ?? '입력한 사이즈를 확인해 주세요.' } as const
  }
  if (!response.ok) throw new Error('비교 요청 실패')
  const result: Comparison = await response.json()
  if (!Array.isArray(result?.results) || !Array.isArray(result?.recommendedIndexes)) throw new Error('비교 응답 오류')
  return { status: 'ready', result } as const
}
