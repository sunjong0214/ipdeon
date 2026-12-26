import type { Session } from '@/auth'
import kakao from '@/assets/kakao-login.svg'
import google from '@/assets/google-login.png'

export function LoginButtons({ message }: { message?: string }) {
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

type AccountProps = {
  provider: Session['provider']
  loggingOut: boolean
  disabled: boolean
  signOut: () => void
}

export function Account({ provider, loggingOut, signOut, disabled }: AccountProps) {
  return (
    <div className="flex items-center gap-3 text-sm">
      <span className="font-semibold">{provider === 'KAKAO' ? '카카오' : '구글'} 계정</span>
      <button type="button" disabled={loggingOut || disabled} onClick={signOut}
        className="cursor-pointer rounded-lg border border-border bg-white px-3 py-2 font-semibold text-primary hover:bg-muted disabled:opacity-60">
        {loggingOut ? '로그아웃 중…' : '로그아웃'}
      </button>
    </div>
  )
}
