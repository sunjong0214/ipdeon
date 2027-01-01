import type { Category, FieldErrors } from './clothes'
import type { Request, Size } from './comparison'

export type ProductFields = { name: string, brand: string, productUrl: string, price: string }

export function productInput(request: Request, fields: ProductFields) {
  const errors: FieldErrors = {}
  const name = fields.name.trim()
  const brand = fields.brand.trim() || null
  const productUrl = fields.productUrl.trim() || null
  const amount = fields.price.trim()
  const price = amount ? Number(amount) : null
  if (!name || [...name].length > 200) errors.name = '상품명을 1~200자로 입력해 주세요.'
  if (brand && [...brand].length > 100) errors.brand = '브랜드는 100자 이내로 입력해 주세요.'
  if (productUrl && ([...productUrl].length > 2048 || !/^https?:\/\/\S+$/.test(productUrl) || !URL.canParse(productUrl))) {
    errors.productUrl = 'http:// 또는 https://로 시작하는 주소를 2,048자 이내로 입력해 주세요.'
  }
  if (price !== null && (!/^\d+$/.test(amount) || price > 2147483647)) {
    errors.price = '0~2,147,483,647원 사이의 정수를 입력해 주세요.'
  }
  const input = { name, category: request.category, sizes: request.sizes, brand, productUrl, price }
  return { errors, input }
}

export async function saveProduct(request: Request, fields: ProductFields, csrfToken: string, photo?: File) {
  const { errors, input } = productInput(request, fields)
  if (Object.keys(errors).length) return { status: 'invalid', errors } as const
  const response = await sendProduct('/api/v1/saved-products', 'POST', input, csrfToken, photo)
  const failure = await writeError(response)
  if (failure) return failure
  if (response.status !== 201) throw new Error('상품 저장 실패')
  const product = await response.json()
  if (!Number.isSafeInteger(product?.id) || product.id < 1) throw new Error('상품 저장 응답 오류')
  return { status: 'saved', id: product.id as number, name: input.name } as const
}

function sendProduct(path: string, method: 'POST' | 'PATCH', input: object, csrfToken: string, photo?: File) {
  const headers = new Headers({ 'X-CSRF-TOKEN': csrfToken })
  const data = JSON.stringify(input)
  let body: string | FormData
  if (photo) {
    body = new FormData()
    body.set('data', new Blob([data], { type: 'application/json' }))
    body.set('image', photo)
  } else {
    headers.set('Content-Type', 'application/json')
    body = data
  }
  return fetch(path, { method, headers, body, signal: AbortSignal.timeout(photo ? 30000 : 5000) })
}

async function writeError(response: Response) {
  const errors: FieldErrors = {}
  if (response.status === 401) return { status: 'expired' } as const
  if (response.status === 403) return { status: 'refresh' } as const
  if (response.status === 413 || response.status === 415) {
    errors.image = response.status === 413 ? '5MB 이하의 사진을 선택해 주세요.' : 'JPEG, PNG, WebP 사진을 선택해 주세요.'
    return { status: 'invalid', errors } as const
  }
  if (response.status === 400 || response.status === 409) {
    const problem = await response.json()
    for (const { field, message } of problem.errors ?? []) errors[field] = message
    return { status: 'invalid', errors } as const
  }
}

type Product = {
  id: number
  name: string
  category: Category
  brand: string | null
  price: number | null
  imageUrl: string | null
}
export type ProductSummary = Product & { sizeLabels: (string | null)[] }
export type ProductDetail = Product & { productUrl: string | null, sizes: (Size & { id: number })[] }

export function priceText(price: number | null) {
  return price == null ? '가격 미입력' : price.toLocaleString('ko-KR') + '원'
}

export async function readProducts(id: number | undefined, signal: AbortSignal) {
  const path = '/api/v1/saved-products' + (id === undefined ? '' : '/' + id)
  const response = await fetch(path, {
    cache: 'no-store', signal: AbortSignal.any([signal, AbortSignal.timeout(5000)]),
  })
  if (response.status === 401) return { status: 'expired' } as const
  if (id !== undefined && response.status === 404) return { status: 'missing' } as const
  if (response.status !== 200) throw new Error('저장 상품 조회 실패')
  const data = await response.json()
  if (id === undefined) {
    if (!Array.isArray(data?.items) || !data.items.every((p: ProductSummary) => Array.isArray(p?.sizeLabels))) {
      throw new Error('저장 상품 목록 응답 오류')
    }
    return { status: 'list', items: data.items as ProductSummary[] } as const
  }
  return { status: 'detail', product: checkedDetail(id, data) } as const
}

function checkedDetail(id: number, data: ProductDetail) {
  if (data?.id !== id || !Array.isArray(data.sizes) || !data.sizes.every((s: Size) => s?.measurements)) {
    throw new Error('저장 상품 상세 응답 오류')
  }
  return data
}

export type ProductAction = { patch: object, photo?: File } | 'delete'

export async function changeProduct(id: number, csrfToken: string, edit: ProductAction) {
  const path = '/api/v1/saved-products/' + id
  const response = edit !== 'delete'
    ? await sendProduct(path, 'PATCH', edit.patch, csrfToken, edit.photo)
    : await fetch(path, { method: 'DELETE', headers: { 'X-CSRF-TOKEN': csrfToken }, signal: AbortSignal.timeout(5000) })
  if (response.status === 404) return { status: 'missing' } as const
  const failure = await writeError(response)
  if (failure) return failure
  if (edit === 'delete' && response.status === 204) return { status: 'deleted' } as const
  if (edit === 'delete' || response.status !== 200) throw new Error('상품 변경 실패')
  return { status: 'updated', product: checkedDetail(id, await response.json()) } as const
}
