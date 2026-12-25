export type Category = 'TOP' | 'BOTTOM'

export type Clothing = {
  id: number
  name: string
  category: Category
  sizeLabel: string | null
  fitStatus: 'UNRATED' | 'LIKE' | 'DISLIKE'
  imageUrl: string | null
  measurements: Record<string, number>
}

export async function readClothes(signal: AbortSignal): Promise<Clothing[] | null> {
  const response = await fetch('/api/v1/clothes', {
    cache: 'no-store',
    signal: AbortSignal.any([signal, AbortSignal.timeout(5000)]),
  })
  if (response.status === 401) return null
  if (response.status !== 200) throw new Error('옷장 조회 실패')

  const { items } = await response.json()
  if (!Array.isArray(items)) throw new Error('옷장 응답 오류')
  return items
}
