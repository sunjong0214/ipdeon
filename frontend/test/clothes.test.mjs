import assert from 'node:assert/strict'
import test from 'node:test'
import { purchaseInput, readClothes, writeClothing } from '../src/wardrobe/clothes.ts'

test('빈 옷장과 세션 만료, 조회 실패를 구분한다', async t => {
  const responses = [Response.json({ items: [] }), new Response(null, { status: 401 }),
    new Response(null, { status: 500 }), Response.json({})]
  t.mock.method(globalThis, 'fetch', async () => responses.shift())
  const { signal } = new AbortController()
  assert.deepEqual(await readClothes(signal), [])
  assert.equal(await readClothes(signal), null)
  await assert.rejects(readClothes(signal))
  await assert.rejects(readClothes(signal))
})

test('구매한 사이즈만 가져오고 긴 상품명과 가격·사진은 옮기지 않는다', () => {
  const size = { id: 22, sizeLabel: null, measurements: { waistMinCm: 32, waistMaxCm: 45 } }
  const product = { id: 4, name: '👖'.repeat(100), category: 'BOTTOM', brand: '입던',
    price: 49000, imageUrl: '/image', productUrl: 'https://example.org', sizes: [size] }
  const input = purchaseInput(product, size)
  assert.deepEqual(input, {
    name: product.name, category: 'BOTTOM', brand: '입던', productUrl: product.productUrl,
    sizeLabel: null, measurements: { waistMinCm: 32, waistMaxCm: 45 },
    fitStatus: 'UNRATED', dissatisfactionReason: null, source: { savedProductId: 4, sizeId: 22 },
  })
  input.measurements.waistMaxCm = 44
  assert.equal(size.measurements.waistMaxCm, 45)
  assert.equal(purchaseInput({ ...product, name: product.name + '옷' }, size).name, '')
})

test('구매 등록에 새 사진을 첨부해도 원본 ID를 보내고 원본 삭제를 구분한다', async t => {
  const input = { name: '셔츠', category: 'TOP', measurements: {}, sizeLabel: null, source: { savedProductId: 4, sizeId: 22 } }
  const image = new File(['photo'], 'new.png', { type: 'image/png' })
  t.mock.method(globalThis, 'fetch', async (path, { body, headers }) => {
    assert.equal(path, '/api/v1/clothes')
    assert.equal(headers.get('X-CSRF-TOKEN'), 'token')
    assert.deepEqual(JSON.parse(await body.get('data').text()), input)
    assert.equal(body.get('image').name, 'new.png')
    return new Response(null, { status: 404 })
  })
  assert.deepEqual(await writeClothing({ method: 'POST', input, image }, 'token'), { status: 'missing' })
})
