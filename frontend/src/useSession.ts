import { useCallback, useEffect, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { logout, readSession, withdrawAccount } from '@/auth'

const sessionKey = ['session'] as const

export function useSession() {
  const client = useQueryClient()
  const [params, setParams] = useSearchParams()
  const [loginResult, setLoginResult] = useState(() => params.get('login'))
  const dismissWelcome = useCallback(() => setLoginResult(null), [])
  const [loggingOut, setLoggingOut] = useState(false)
  const [withdrawing, setWithdrawing] = useState(false)
  const [withdrawalMessage, setWithdrawalMessage] = useState('')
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
    const result = params.get('login')
    if (result !== 'failed' && result !== 'created') return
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
    setLoginResult(null)
    setNotice('')
  }, [clearAccount, client])

  async function refreshSession(message: string) {
    setLoginResult(null)
    clearAccount()
    const refreshed = await session.refetch()
    if (refreshed.isSuccess && refreshed.data) setNotice(message)
  }

  async function signOut() {
    if (!session.data || loggingOut) return
    setLoginResult(null)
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

  async function withdraw() {
    if (!session.data || loggingOut || withdrawing) return
    setLoginResult(null)
    setWithdrawing(true)
    setNotice('')
    try {
      const result = await withdrawAccount(session.data.csrfToken)
      if (result === 'refresh') {
        await refreshSession('로그인 정보를 다시 확인했어요. 탈퇴하려면 계정 메뉴에서 다시 확인해 주세요.')
      } else {
        endSession()
        setWithdrawalMessage(result === 'completed'
          ? '입던 회원 탈퇴가 완료됐어요. 같은 소셜 계정으로 다시 로그인하면 바로 새로 가입되고 빈 옷장으로 시작해요.'
          : '로그인이 만료되어 탈퇴 여부를 확인할 수 없어요.')
      }
    } catch {
      const message = '탈퇴 완료 여부를 확인하지 못했어요. 요청을 다시 보내기 전에 계정 상태를 확인해 주세요.'
      setWithdrawalMessage(message)
      await refreshSession(message)
    } finally {
      setWithdrawing(false)
    }
  }

  const checking = session.isPending || session.isFetching
  const current = checking || session.isError ? null : session.data
  const message = session.isError ? '로그인 상태를 확인하지 못했어요. 카카오 또는 구글을 다시 선택해 주세요.'
    : loginResult === 'failed' ? '로그인에 실패했어요. 다시 시도해 주세요.' : undefined

  useEffect(() => {
    if (!current) clearAccount()
  }, [clearAccount, current])

  const welcome = !!current && loginResult === 'created'
  return { withdraw, withdrawing, withdrawalMessage, current, checking, message, notice, loggingOut, signOut, endSession, refreshSession, welcome, dismissWelcome }
}
