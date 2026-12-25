import assert from 'node:assert/strict'
import test from 'node:test'
import { logout, readSession } from '../src/auth.ts'

test('세션 조회는 제공자와 CSRF 토큰을 함께 확인하고 401만 비로그인으로 처리한다', async t => {
  const responses = [
    Response.json({ provider: 'KAKAO', csrfToken: 'first' }),
    new Response(null, { status: 401 }),
    Response.json({ provider: 'GOOGLE', csrfToken: 'second' }),
  ]
  const request = t.mock.method(globalThis, 'fetch', async () => responses.shift())
  const { signal } = new AbortController()
  assert.deepEqual(await readSession(signal), { provider: 'KAKAO', csrfToken: 'first' })
  assert.equal(await readSession(signal), null)
  assert.deepEqual(await readSession(signal), { provider: 'GOOGLE', csrfToken: 'second' })
  assert.deepEqual(request.mock.calls.map(call => call.arguments[0]), Array(3).fill('/api/v1/me'))
})

test('500과 시간 초과는 세션 확인 오류로 처리하고 추가 요청을 보내지 않는다', async t => {
  const request = t.mock.method(globalThis, 'fetch', async () => {
    throw new DOMException('timeout', 'TimeoutError')
  })
  request.mock.mockImplementationOnce(async () => new Response(null, { status: 500 }))
  const { signal } = new AbortController()
  await assert.rejects(readSession(signal))
  await assert.rejects(readSession(signal), { name: 'TimeoutError' })
  assert.equal(request.mock.callCount(), 2)
})

test('로그아웃은 CSRF 토큰을 보내고 403이면 재전송 없이 재조회가 필요함을 알린다', async t => {
  const request = t.mock.method(globalThis, 'fetch', async () => new Response(null, { status: 204 }))
  request.mock.mockImplementationOnce(async () => new Response(null, { status: 403 }))
  assert.equal(await logout('old'), 'refresh')
  assert.equal(request.mock.callCount(), 1)
  assert.equal(await logout('new'), 'signed-out')
  const calls = request.mock.calls.map(({ arguments: [path, options] }) =>
    [path, options.method, options.headers['X-CSRF-TOKEN']])
  assert.deepEqual(calls, [['/api/v1/logout', 'POST', 'old'], ['/api/v1/logout', 'POST', 'new']])
})
