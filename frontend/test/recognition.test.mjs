import assert from 'node:assert/strict'
import test from 'node:test'
import { imageWarning, recognizedRows, canReplace, recognize } from '../src/wardrobe/recognition.ts'

test('F01 전송 전에 800px 미만만 경고한다', () => {
  assert.match(imageWarning(799), /800px/)
  assert.equal(imageWarning(800), '')
})

test('F02 기장별 허리 범위와 원문을 편집할 수 있다', () => {
  const measurements = { waistMinCm: 32, waistMaxCm: 45 }
  const sizes = ['숏', '롱'].map((label, i) => ({
    sizeLabel: 'M · ' + label, measurements: { ...measurements, lengthCm: 98 + i * 5 }, review: ['힙 40/42'],
  }))
  const rows = recognizedRows({ sizes, warnings: [] })
  assert.deepEqual(rows[0].values, { waistMinCm: '32', waistMaxCm: '45', lengthCm: '98' })
  assert.equal(rows[1].values.lengthCm, '103')
  assert.deepEqual(rows[1].review, ['힙 40/42'])
})

test('F03 직접 수정한 값이 있으면 교체 취소 가능', () => {
  const rows = [{ sizeLabel: '', values: { lengthCm: '97' } }]
  assert.equal(canReplace(rows, () => false), false)
  assert.equal(rows[0].values.lengthCm, '97')
  assert.equal(canReplace([{ sizeLabel: '', values: {} }], () => assert.fail()), true)
})

test('F04 실패해도 자동 재시도 없이 직접 입력으로 돌아간다', async t => {
  const file = new File(['png'], 'chart.png', { type: 'image/png' })
  const fetch = t.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.equal(url, '/api/v1/size-charts/recognitions')
    assert.equal(options.headers['X-CSRF-TOKEN'], 'test')
    assert.equal(options.body.get('image').name, 'chart.png')
    assert.equal(options.body.get('category'), 'BOTTOM')
    return new Response(null, { status: 429 })
  })
  const result = await recognize(file, 'BOTTOM', 'test', new AbortController().signal)
  assert.equal(result.status, 'failed')
  assert.match(result.message, /20장/)
  assert.equal(fetch.mock.callCount(), 1)
})
