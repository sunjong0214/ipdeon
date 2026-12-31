import type { FieldErrors } from './clothes'
import type { Request } from './comparison'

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
  const response = await fetch('/api/v1/saved-products', {
    method: 'POST', headers, body, signal: AbortSignal.timeout(photo ? 30000 : 5000),
  })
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
  if (response.status !== 201) throw new Error('상품 저장 실패')
  const product = await response.json()
  if (!product?.id) throw new Error('상품 저장 응답 오류')
  return { status: 'saved', name: input.name } as const
}
