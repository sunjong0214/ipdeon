import type { ProductDetail } from './savedProduct'
import type { ClothingPatch } from './clothingChanges'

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

export type Reason = 'TOO_BIG' | 'TOO_SMALL' | 'TOO_LONG' | 'TOO_SHORT'
export const reasons: Record<Reason, string> = {
  TOO_BIG: '너무 큼', TOO_SMALL: '너무 작음', TOO_LONG: '기장이 김', TOO_SHORT: '기장이 짧음',
}
export const fits = { UNRATED: '미평가', LIKE: '마음에 들어요', DISLIKE: '마음에 안 들어요' }

export type ClothingInput = Omit<Clothing, 'id' | 'imageUrl'> & {
  brand: string | null
  productUrl: string | null
  dissatisfactionReason: Reason | null
}
export type ClothingDetails = Clothing & ClothingInput
export type FieldErrors = Record<string, string>

export async function readClothing(id: number, signal: AbortSignal) {
  const response = await fetch(`/api/v1/clothes/${id}`, {
    cache: 'no-store',
    signal: AbortSignal.any([signal, AbortSignal.timeout(5000)]),
  })
  if (response.status === 401) return { status: 'expired' } as const
  if (response.status === 404) return { status: 'missing' } as const
  if (response.status !== 200) throw new Error('옷 상세 조회 실패')
  const item: ClothingDetails = await response.json()
  if (item?.id !== id) throw new Error('상세 응답 오류')
  return { status: 'ready', item } as const
}

export type PurchaseInput = ClothingInput & { source: { savedProductId: number, sizeId: number } }

export function purchaseInput(product: ProductDetail, size: ProductDetail['sizes'][number]): PurchaseInput {
  return {
    name: [...product.name].length <= 100 ? product.name : '',
    category: product.category, brand: product.brand, productUrl: product.productUrl,
    sizeLabel: size.sizeLabel, measurements: { ...size.measurements },
    fitStatus: 'UNRATED', dissatisfactionReason: null,
    source: { savedProductId: product.id, sizeId: size.id },
  }
}

export type ClothingCommand =
  | { method: 'POST', input: ClothingInput | PurchaseInput, image?: File }
  | { method: 'PATCH', id: number, input: ClothingPatch, image?: File }
  | { method: 'DELETE', id: number }

export async function writeClothing(command: ClothingCommand, csrfToken: string) {
  const { method } = command
  const path = method === 'POST' ? '/api/v1/clothes' : `/api/v1/clothes/${command.id}`
  const headers = new Headers({ 'X-CSRF-TOKEN': csrfToken })
  let body: FormData | string | undefined
  if (method !== 'DELETE') {
    const data = JSON.stringify(command.input)
    if (command.image) {
      body = new FormData()
      body.set('data', new Blob([data], { type: 'application/json' }))
      body.set('image', command.image)
    } else {
      headers.set('Content-Type', 'application/json')
      body = data
    }
  }
  const response = await fetch(path, {
    method, headers, body,
    signal: AbortSignal.timeout(body instanceof FormData ? 30000 : 5000),
  })
  if (response.status === 401) return { status: 'expired' } as const
  if (response.status === 403) return { status: 'refresh' } as const
  if (response.status === 404 && (method !== 'POST' || 'source' in command.input)) return { status: 'missing' } as const
  if (response.status === 413 || response.status === 415) {
    const image = response.status === 413 ? '5MB 이하의 사진을 선택해 주세요.' : '올바른 JPEG, PNG, WebP 사진을 선택해 주세요.'
    return { status: 'invalid', errors: { image } } as const
  }
  if (response.status === 400) {
    const problem = await response.json()
    const errors: FieldErrors = Object.fromEntries(
      problem.errors.map(({ field, message }: { field: string, message: string }) => [field, message]),
    )
    return { status: 'invalid', errors } as const
  }
  if (method === 'DELETE') {
    if (response.status !== 204) throw new Error('삭제 결과 확인 실패')
    return { status: 'deleted' } as const
  }
  if (response.status !== (method === 'POST' ? 201 : 200)) throw new Error('저장 결과 확인 실패')
  const item: ClothingDetails = await response.json()
  if (!item?.id || (method === 'PATCH' && item.id !== command.id)) throw new Error('저장 응답 오류')
  return { status: 'saved', item } as const
}
