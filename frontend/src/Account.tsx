import { useRef, useState } from 'react'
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
      <div className="mt-1 space-y-1 text-center text-sm leading-5 break-keep text-muted-foreground">
        <p>처음 로그인하면 입던 계정이 자동으로 생성돼요.</p>
        <p>이메일이 같아도 카카오와 구글의 옷장은 따로 관리돼요.</p>
      </div>
    </div>
  )
}

export function WelcomeBanner({ onDismiss }: { onDismiss: () => void }) {
  return (
    <div className="mx-auto mb-6 flex max-w-3xl items-center gap-3 rounded-2xl bg-muted py-4 pr-2 pl-4 sm:pl-5">
      <div role="status" className="flex-1 break-keep">
        <p className="font-bold text-primary">입던에 오신 걸 환영해요!</p>
        <p className="mt-1 text-sm leading-5">가입이 완료됐어요. 첫 번째 옷을 등록해 보세요.</p>
      </div>
      <button type="button" aria-label="환영 안내 닫기" onClick={onDismiss}
        className="grid size-11 cursor-pointer place-items-center rounded-full text-primary hover:bg-white/70 focus-visible:outline-2 focus-visible:outline-ring">
        <svg aria-hidden="true" viewBox="0 0 24 24" className="size-5 fill-none stroke-current stroke-2">
          <path d="m6 6 12 12M18 6 6 18" />
        </svg>
      </button>
    </div>
  )
}

type AccountProps = {
  provider: Session['provider']
  loggingOut: boolean
  disabled: boolean
  signOut: () => void
  withdraw: () => Promise<void>
  withdrawing: boolean
}

export function Account({ provider, loggingOut, signOut, disabled, withdraw, withdrawing }: AccountProps) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [confirming, setConfirming] = useState(false)
  const cancel = useRef<HTMLButtonElement>(null)
  const sending = useRef(false)
  const name = provider === 'KAKAO' ? '카카오' : '구글'
  const secondary = 'min-h-12 cursor-pointer rounded-xl border border-border bg-white px-4 font-semibold disabled:opacity-60'

  async function confirm() {
    if (sending.current || disabled || withdrawing) return
    sending.current = true
    try {
      await withdraw()
    } finally {
      sending.current = false
      dialog.current?.close()
    }
  }

  return (
    <div className="text-sm">
      <button type="button" aria-haspopup="dialog" disabled={disabled || loggingOut || withdrawing}
        className="flex min-h-11 cursor-pointer items-center gap-2 rounded-xl border border-border bg-white px-3 font-semibold hover:bg-muted disabled:opacity-60"
        onClick={() => dialog.current?.showModal()}>
        {loggingOut ? '로그아웃 중…' : name + ' 계정'}
        <svg aria-hidden="true" width="16" height="16" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="1.6">
          <path d="m3 6 5 5 5-5" />
        </svg>
      </button>
      <dialog ref={dialog} aria-labelledby="account-title"
        onCancel={event => { if (sending.current) event.preventDefault() }}
        onClose={() => setConfirming(false)}
        className="m-auto w-[min(26rem,92vw)] rounded-3xl bg-background p-6 text-foreground shadow-xl backdrop:bg-black/40">
        <h2 id="account-title" className="text-xl font-bold">{confirming ? '입던에서 탈퇴할까요?' : name + ' 계정'}</h2>
        {confirming ? (
          <>
            <p className="mt-4 text-base leading-7">
              <strong>{name}로 가입한 입던 계정</strong>과 모든 옷, 저장한 상품, 실측, 사진이 즉시 삭제돼요.
            </p>
            <p className="mt-3 font-semibold text-red-800">삭제한 데이터는 복구할 수 없어요.</p>
            <p className="mt-3 leading-6 text-muted-foreground">
              모든 기기에서 입던 로그인이 해제돼요. {name} 계정 자체와 다른 입던 계정의 데이터는 유지돼요.
            </p>
            <p className="mt-3 leading-6">
              같은 {name} 계정으로 다시 로그인하면 새 입던 계정이 생성돼요.
            </p>
          </>
        ) : (
          <div className="mt-5 grid gap-3">
            <button type="button" className={secondary} disabled={disabled} onClick={() => {
              dialog.current?.close()
              signOut()
            }}>로그아웃</button>
            <button type="button" className={secondary + ' text-red-800'} disabled={disabled} onClick={() => {
              setConfirming(true)
              cancel.current?.focus()
            }}>회원 탈퇴</button>
          </div>
        )}
        <div className="mt-6 flex gap-3">
          <button type="button" ref={cancel} className={secondary + ' flex-1'} disabled={withdrawing}
            onClick={() => dialog.current?.close()}>{confirming ? '취소' : '닫기'}</button>
          {confirming && <button type="button" disabled={withdrawing || disabled} onClick={confirm}
            className="min-h-12 flex-1 cursor-pointer rounded-xl bg-red-800 px-3 font-bold text-white disabled:opacity-60">
            {withdrawing ? '탈퇴 처리 중…' : '탈퇴하기'}
          </button>}
        </div>
      </dialog>
    </div>
  )
}
