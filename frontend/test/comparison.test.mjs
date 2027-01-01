import assert from 'node:assert/strict'
import test from 'node:test'
import { parseMeasurements, valueText, waistMode } from '../src/wardrobe/measurements.ts'
import { clothingChanges } from '../src/wardrobe/clothingChanges.ts'
import { compare, rangeText, selectReference } from '../src/wardrobe/comparison.ts'

test('F01 일반·밴딩 전환은 기존 값만 지우고 다른 부위는 유지한다', () => {
  const fields = waistMode({ waistWidthCm: '38', lengthCm: '100' }, true)
  assert.deepEqual(fields, { waistMinCm: '', waistMaxCm: '', lengthCm: '100' })
  const measurements = parseMeasurements({ ...fields, waistMinCm: '32', waistMaxCm: '45' }, {})
  const a = { measurements: { waistWidthCm: 38, lengthCm: 100 } }
  const b = { measurements }
  assert.deepEqual(clothingChanges(a, b).measurements, { waistWidthCm: null, waistMinCm: 32, waistMaxCm: 45 })
  assert.deepEqual(clothingChanges(b, a).measurements, { waistWidthCm: 38, waistMinCm: null, waistMaxCm: null })
  assert.deepEqual(waistMode(fields, false), { lengthCm: '100' })
  assert.equal(valueText(measurements, 'waistWidthCm'), '32 ~ 45 cm')
})

test('F02 반쪽 범위와 역전, 잘못된 정밀도를 차단한다', () => {
  for (const max of ['', '31', '45.01']) {
    const errors = {}
    parseMeasurements({ waistMinCm: '32', waistMaxCm: max }, errors)
    assert.ok(errors['measurements.waistMaxCm'])
  }
})

test('F03 경계와 범위 밖 간격을 구별하고 판정 전용 결과에 점수를 추가하지 않는다', async t => {
  assert.equal(rangeText({ status: 'TOUCHING' }), '경계 접촉')
  assert.equal(rangeText({ status: 'OUTSIDE', gapCm: 2 }), '범위 밖 · 2 cm 차이')
  const row = { status: 'RANGE_ONLY', matches: [], rangeNotices: [{ waistRange: { status: 'INCLUDED' } }] }
  t.mock.method(globalThis, 'fetch', async () => Response.json({ results: [row], recommendedIndexes: [] }))
  const response = await compare({}, 'csrf', new AbortController().signal)
  assert.deepEqual(response.result.results, [row])
  assert.deepEqual(response.result.recommendedIndexes, [])
})

test('F04 기준 옷 변경·자동 복귀 때 원래 실측과 순서를 보존한다', async t => {
  const draft = { category: 'BOTTOM', sizes: [{ measurements: { waistMinCm: 32, waistMaxCm: 45 } }, { measurements: {} }] }
  const selected = selectReference(draft, 7)
  const auto = selectReference(selected)
  assert.deepEqual(auto, draft)
  t.mock.method(globalThis, 'fetch', async (url, init) => {
    assert.equal(url, '/api/v1/comparisons')
    assert.equal(init.headers['X-CSRF-TOKEN'], 'csrf')
    assert.deepEqual(JSON.parse(init.body), { ...draft, referenceClothingId: 7 })
    return new Response(null, { status: 401 })
  })
  assert.equal((await compare(selected, 'csrf', new AbortController().signal)).status, 'expired')
})

test('저장 상품 재비교는 상품 ID와 선택한 기준 옷 ID만 전송한다', async t => {
  const calls = []
  t.mock.method(globalThis, 'fetch', async (path, init) => {
    assert.equal(path, '/api/v1/comparisons')
    assert.equal(init.method, 'POST')
    assert.equal(init.headers['X-CSRF-TOKEN'], 'csrf')
    assert.equal(init.cache, 'no-store')
    calls.push(JSON.parse(init.body))
    return Response.json({ category: 'TOP', mode: 'AUTO', results: [], recommendedIndexes: [] })
  })
  const signal = new AbortController().signal
  for (const referenceClothingId of [undefined, 11, undefined]) {
    const response = await compare({ savedProductId: 21, referenceClothingId }, 'csrf', signal)
    assert.equal(response.status, 'ready')
    assert.deepEqual(response.result.results, [])
  }
  assert.deepEqual(calls, [{ savedProductId: 21 }, { savedProductId: 21, referenceClothingId: 11 }, { savedProductId: 21 }])
})
