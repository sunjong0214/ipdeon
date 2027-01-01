import test from 'node:test'
import assert from 'node:assert/strict'
import { changeProduct, priceText, productInput, readProducts, saveProduct } from '../src/wardrobe/savedProduct.ts'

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
  assert.deepEqual(await saveProduct(request, fields, 'token', image), { status: 'saved', id: 42, name: '데님' })
  assert.equal(fetch.mock.callCount(), 1)
})

test('저장 목록과 상세는 캐시 없이 읽고 표기 순서와 밴딩 범위를 유지한다', async t => {
  const signal = new AbortController().signal
  const item = { id: 42, sizeLabels: [null, 'M · 롱'] }
  const product = { id: 42, sizes: request.sizes }
  t.mock.method(globalThis, 'fetch', async (path, options) => {
    assert.equal(options.cache, 'no-store')
    if (path === '/api/v1/saved-products') return Response.json({ items: [item] })
    assert.equal(path, '/api/v1/saved-products/42')
    return Response.json(product)
  })
  assert.deepEqual(await readProducts(undefined, signal), { status: 'list', items: [item] })
  assert.deepEqual(await readProducts(42, signal), { status: 'detail', product })
  assert.equal(priceText(null), '가격 미입력')
  assert.equal(priceText(0), '0원')
})

test('상세 404와 세션 만료를 구분하고 잘못된 응답은 표시하지 않는다', async t => {
  const signal = new AbortController().signal
  const fetch = t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 404 }))
  assert.equal((await readProducts(42, signal)).status, 'missing')
  await assert.rejects(readProducts(undefined, signal))
  fetch.mock.mockImplementation(async () => new Response(null, { status: 401 }))
  for (const id of [undefined, 42]) assert.equal((await readProducts(id, signal)).status, 'expired')
  fetch.mock.mockImplementation(async () => Response.json({ id: 43, sizes: [] }))
  await assert.rejects(readProducts(42, signal))
  await assert.rejects(readProducts(undefined, signal))
})

test('상품 수정은 사진과 변경분을 한 요청에 담고 수정한 상세를 반환한다', async t => {
  const patch = { price: 0, sizes: [{ id: 21, measurements: { waistWidthCm: null, waistMinCm: 32, waistMaxCm: 45 } }], deletedSizeIds: [22] }
  const photo = new File(['image'], 'pants.png', { type: 'image/png' })
  const product = { id: 42, sizes: request.sizes }
  t.mock.method(globalThis, 'fetch', async (path, options) => {
    assert.equal(options.method, 'PATCH')
    assert.equal(path, '/api/v1/saved-products/42')
    assert.equal(options.headers.get('X-CSRF-TOKEN'), 'token')
    assert.equal(options.body.get('image').name, photo.name)
    assert.deepEqual(JSON.parse(await options.body.get('data').text()), patch)
    return Response.json(product)
  })
  assert.deepEqual(await changeProduct(42, 'token', { patch, photo }), { status: 'updated', product })
})

test('상품 삭제는 204만 성공으로 처리하고 실패해도 자동으로 재전송하지 않는다', async t => {
  const responses = [204, 401, 403, 404, 500]
  const fetch = t.mock.method(globalThis, 'fetch', async (path, options) => {
    assert.equal(options.method, 'DELETE')
    assert.equal(path, '/api/v1/saved-products/42')
    assert.equal(new Headers(options.headers).get('X-CSRF-TOKEN'), 'token')
    return new Response(null, { status: responses.shift() })
  })
  for (const status of ['deleted', 'expired', 'refresh', 'missing']) {
    assert.equal((await changeProduct(42, 'token', 'delete')).status, status)
  }
  await assert.rejects(changeProduct(42, 'token', 'delete'))
  assert.equal(fetch.mock.callCount(), 5)
})
