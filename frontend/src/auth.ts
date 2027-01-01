export type Session = {
  provider: 'KAKAO' | 'GOOGLE'
  csrfToken: string
}

export async function readSession(signal: AbortSignal): Promise<Session | null> {
  const response = await fetch('/api/v1/me', {
    cache: 'no-store',
    signal: AbortSignal.any([signal, AbortSignal.timeout(5000)]),
  })
  if (response.status === 401) return null
  if (response.status !== 200) throw new Error('세션 조회 실패')

  const { provider, csrfToken } = await response.json()
  if ((provider !== 'KAKAO' && provider !== 'GOOGLE') || typeof csrfToken !== 'string' || !csrfToken) {
    throw new Error('세션 응답 오류')
  }
  return { provider, csrfToken }
}

export async function logout(csrfToken: string) {
  const response = await fetch('/api/v1/logout', {
    method: 'POST',
    headers: { 'X-CSRF-TOKEN': csrfToken },
    signal: AbortSignal.timeout(5000),
  })
  if (response.status === 204 || response.status === 401) return 'signed-out'
  if (response.status === 403) return 'refresh'
  throw new Error('로그아웃 실패')
}

export async function withdrawAccount(csrfToken: string) {
  const response = await fetch('/api/v1/me', {
    method: 'DELETE',
    headers: { 'X-CSRF-TOKEN': csrfToken },
    signal: AbortSignal.timeout(30000),
  })
  if (response.status === 204) return 'completed'
  if (response.status === 401) return 'expired'
  if (response.status === 403) return 'refresh'
  throw new Error('회원 탈퇴 결과 확인 실패')
}
