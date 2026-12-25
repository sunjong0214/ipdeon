import { useEffect, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { logout, readSession } from '@/auth'
import kakao from '@/assets/kakao-login.svg'
import google from '@/assets/google-login.png'

const sessionKey = ['session'] as const

function LoginButtons({ message }: { message?: string }) {
  const button = 'flex h-13 items-center justify-center rounded-lg transition hover:brightness-95 focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-ring'
  return (
    <div className="grid gap-3">
      {message && <p role="alert" className="text-sm font-medium leading-6 text-red-800">{message}</p>}
      <a className={`${button} bg-[#fee500]`} href="/oauth2/authorization/kakao">
        <img className="h-full" src={kakao} alt="카카오 로그인" />
      </a>
      <a className={`${button} gap-2.5 border border-[#747775] bg-white text-[15px] font-medium text-[#1f1f1f]`} href="/oauth2/authorization/google">
        <span aria-hidden="true" className="grid size-5 place-content-center overflow-hidden">
          <img className="w-10 max-w-none" src={google} alt="" />
        </span>
        Google로 로그인
      </a>
      <p className="mt-1 text-center text-sm leading-5 text-muted-foreground">
        이메일이 같아도 카카오와 구글의 옷장은 따로 관리돼요.
      </p>
    </div>
  )
}

export function Account() {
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

  useEffect(() => {
    if (session.data === null || session.isError) {
      client.removeQueries({ predicate: ({ queryKey }) => queryKey[0] !== 'health' && queryKey[0] !== 'session' })
    }
  }, [client, session.data, session.isError])

  async function signOut() {
    if (!session.data || loggingOut) return
    setLoggingOut(true)
    setLoginFailed(false)
    setNotice('')
    try {
      const result = await logout(session.data.csrfToken)
      if (result === 'refresh') {
        const refreshed = await session.refetch()
        if (refreshed.isSuccess && refreshed.data) setNotice('로그인 상태를 다시 확인했어요. 로그아웃을 다시 눌러 주세요.')
      } else {
        client.setQueryData(sessionKey, null)
      }
    } catch {
      setNotice('로그아웃을 확인하지 못했어요. 다시 시도해 주세요.')
    } finally {
      setLoggingOut(false)
    }
  }

  if (session.isPending || session.isFetching) {
    return <p role="status" className="text-muted-foreground">로그인 상태를 확인하고 있어요.</p>
  }
  if (session.isError) {
    return <LoginButtons message="로그인 상태를 확인하지 못했어요. 카카오 또는 구글을 다시 선택해 주세요." />
  }
  if (!session.data) {
    return <LoginButtons message={loginFailed ? '로그인에 실패했어요. 다시 시도해 주세요.' : undefined} />
  }
  return (
    <div className="grid gap-3">
      <p role="status" className="font-bold">
        {session.data.provider === 'KAKAO' ? '카카오' : '구글'} 계정으로 로그인했어요.
      </p>
      {notice && <p role="alert" className="text-sm text-red-800">{notice}</p>}
      <button type="button" disabled={loggingOut} onClick={signOut}
        className="h-12 cursor-pointer rounded-lg border border-primary bg-white font-semibold text-primary hover:bg-muted focus-visible:outline-2 focus-visible:outline-ring disabled:opacity-60">
        {loggingOut ? '로그아웃 중…' : '로그아웃'}
      </button>
    </div>
  )
}
