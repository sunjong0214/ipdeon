import test from 'node:test'
import assert from 'node:assert/strict'
import { productInput, saveProduct } from '../src/wardrobe/savedProduct.ts'

const request = {
  category: 'BOTTOM',
  referenceClothingId: 12,
  sizes: [
    { sizeLabel: 'M · 숏', measurements: { waistMinCm: 32, waistMaxCm: 45, lengthCm: 98 } },
    { sizeLabel: 'M · 롱', measurements: { waistMinCm: 32, waistMaxCm: 45, lengthCm: 103 } },
  ],
}
const fields = { name: ' 데님 ', brand: '', productUrl: '', price: '' }

test('F01 추천 기준을 제외하고 실측 전체와 선택값을 저장한다', () => {
  const { input } = productInput(request, fields)
  assert.deepEqual(input, {
    name: '데님', category: 'BOTTOM', sizes: request.sizes, price: null, productUrl: null, brand: null,
  })
  assert.equal(productInput(request, { ...fields, price: '0' }).input.price, 0)
  for (const price of ['-1', '12.5', '1e2', '2147483648']) {
    assert.ok(productInput(request, { ...fields, price }).errors.price)
  }
})

test('F03 실패 시 재전송하지 않고 입력을 보존한다', async t => {
  const original = structuredClone(request)
  const fetch = t.mock.method(globalThis, 'fetch', async () => Response.json({
    errors: [{ field: 'name', message: '상품명을 확인해 주세요.' }],
  }, { status: 400 }))
  const result = await saveProduct(request, fields, 'token')
  assert.equal(fetch.mock.callCount(), 1)
  assert.equal(result.errors.name, '상품명을 확인해 주세요.')
  assert.deepEqual(request, original)
})

test('F04 사진과 상품 정보는 한 요청으로 보내고 201 응답을 확인한다', async t => {
  const image = new File(['image'], 'shirt.jpg', { type: 'image/jpeg' })
  const fetch = t.mock.method(globalThis, 'fetch', async (path, options) => {
    assert.equal(path, '/api/v1/saved-products')
    assert.equal(options.headers.get('X-CSRF-TOKEN'), 'token')
    assert.equal(options.body.get('image').name, image.name)
    assert.equal(options.body.get('data').type, 'application/json')
    assert.deepEqual(JSON.parse(await options.body.get('data').text()), productInput(request, fields).input)
    return Response.json({ id: 42 }, { status: 201 })
  })
  assert.deepEqual(await saveProduct(request, fields, 'token', image), { status: 'saved', name: '데님' })
  assert.equal(fetch.mock.callCount(), 1)
})
