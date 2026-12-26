import { useCallback, useEffect, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { logout, readSession } from '@/auth'

const sessionKey = ['session'] as const

export function useSession() {
  const client = useQueryClient()
  const [params, setParams] = useSearchParams()
  const [loginFailed, setLoginFailed] = useState(() => params.get('login') === 'failed')
  const [loggingOut, setLoggingOut] = useState(false)
  const [notice, setNotice] = useState('')
  const session = useQuery({
    queryKey: sessionKey,
    queryFn: ({ signal }) => readSession(signal),
    retry: false,
    networkMode: 'always',
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })

  useEffect(() => {
    if (params.get('login') !== 'failed') return
    const clean = new URLSearchParams(params)
    clean.delete('login')
    setParams(clean, { replace: true })
  }, [params, setParams])

  const clearAccount = useCallback(() => {
    // 쿼리를 제거할 때 진행 중인 요청도 취소해 이전 계정의 응답을 버린다.
    client.removeQueries({ predicate: ({ queryKey }) => queryKey[0] !== 'health' && queryKey[0] !== 'session' })
  }, [client])

  const endSession = useCallback(() => {
    clearAccount()
    client.setQueryData(sessionKey, null)
    setLoginFailed(false)
    setNotice('')
  }, [clearAccount, client])

  async function refreshSession(message: string) {
    clearAccount()
    const refreshed = await session.refetch()
    if (refreshed.isSuccess && refreshed.data) setNotice(message)
  }

  async function signOut() {
    if (!session.data || loggingOut) return
    setLoggingOut(true)
    setNotice('')
    try {
      const result = await logout(session.data.csrfToken)
      if (result === 'refresh') {
        await refreshSession('로그인 상태를 다시 확인했어요. 로그아웃을 다시 눌러 주세요.')
      } else {
        endSession()
      }
    } catch {
      setNotice('로그아웃을 확인하지 못했어요. 다시 시도해 주세요.')
    } finally {
      setLoggingOut(false)
    }
  }

  const checking = session.isPending || session.isFetching
  const current = checking || session.isError ? null : session.data
  const message = session.isError ? '로그인 상태를 확인하지 못했어요. 카카오 또는 구글을 다시 선택해 주세요.'
    : loginFailed ? '로그인에 실패했어요. 다시 시도해 주세요.' : undefined

  useEffect(() => {
    if (!current) clearAccount()
  }, [clearAccount, current])

  return { current, checking, message, notice, loggingOut, signOut, endSession, refreshSession }
}
