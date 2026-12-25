import assert from 'node:assert/strict'
import test from 'node:test'
import { readClothes } from '../src/wardrobe/clothes.ts'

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
