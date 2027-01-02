import { useQuery } from '@tanstack/react-query'
import { useCallback, useEffect, useState } from 'react'
import { Account, LoginButtons, WelcomeBanner } from '@/Account'
import { useSession } from '@/useSession'
import { useClothes, useClothing, useDiscardClothing, useWriteClothing } from '@/wardrobe/useClothes'
import type { ClothingDetails } from '@/wardrobe/clothes'
import type { Session } from '@/auth'
import { ClothingForm } from '@/wardrobe/ClothingForm'
import { ClothingDetail } from '@/wardrobe/ClothingDetail'
import { ComparisonHome } from '@/wardrobe/ComparisonHome'
import type { Draft } from '@/wardrobe/comparison'
import { WardrobePage } from '@/wardrobe/WardrobePage'
import { cn } from '@/lib/utils'
import shirt from '@/assets/shirt.svg'

async function checkServer({ signal }: { signal: AbortSignal }) {
  const response = await fetch('/actuator/health', {
    cache: 'no-store',
    credentials: 'omit',
    signal: AbortSignal.any([signal, AbortSignal.timeout(5000)]),
  })
  if (!response.ok || (await response.json()).status !== 'UP') {
    throw new Error('서버 연결 실패')
  }
  return true
}

function ServerStatus() {
  const { isFetching, isSuccess, refetch } = useQuery({
    queryKey: ['health'],
    queryFn: checkServer,
    retry: false,
    networkMode: 'always',
  })
  const label = isFetching ? '서버 확인 중' : isSuccess ? '서버 연결됨' : '서버 연결 실패'

  return (
    <div className="flex items-center gap-2 text-sm font-medium">
      <span className={cn('size-2 rounded-full', isFetching ? 'bg-amber-500' : isSuccess ? 'bg-primary' : 'bg-red-600')} />
      <span role="status">{label}</span>
      <button
        className="grid size-10 cursor-pointer place-items-center rounded-full border border-border bg-white text-primary hover:bg-muted focus-visible:outline-2 focus-visible:outline-ring disabled:cursor-wait"
        type="button"
        title="서버 연결 다시 확인"
        aria-label="서버 연결 다시 확인"
        disabled={isFetching}
        onClick={() => void refetch()}
      >
        <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
          strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" className={cn(isFetching && 'motion-safe:animate-spin')}>
          <path d="M20 5v5h-5M20 10a8 8 0 1 0-.9 6" />
        </svg>
      </button>
    </div>
  )
}

function Brand() {
  return (
    <div className="flex items-center gap-2 text-2xl font-black tracking-tighter">
      <img src="/hanger.svg" width="36" height="36" alt="" />
      입던
    </div>
  )
}

type SignedIn = Pick<ReturnType<typeof useSession>,
  'endSession' | 'signOut' | 'loggingOut' | 'withdraw' | 'withdrawing' | 'notice' | 'refreshSession' | 'welcome' | 'dismissWelcome'> & Session

function Home({ provider, csrfToken, endSession, signOut, loggingOut, withdraw, withdrawing, notice, refreshSession, welcome, dismissWelcome }: SignedIn) {
  const [managingProduct, setManagingProduct] = useState(false)
  const [wardrobe, setWardrobe] = useState(false)
  const [draft, setDraft] = useState<Draft>({ category: 'TOP', rows: [{ sizeLabel: '', values: {} }] })
  const [selectedId, setSelectedId] = useState<number>()
  const [form, setForm] = useState<'create' | 'edit'>()
  const [message, setMessage] = useState('')
  const clothes = useClothes(endSession)
  const detail = useClothing(selectedId)
  const item = detail.data?.status === 'ready' ? detail.data.item : undefined
  const write = useWriteClothing(csrfToken, wardrobe)
  const discard = useDiscardClothing()

  const openTab = useCallback((showWardrobe: boolean, missing = false) => {
    dismissWelcome()
    if (selectedId !== undefined) discard(selectedId, missing)
    setForm(undefined)
    setSelectedId(undefined)
    setMessage(missing ? '옷을 찾을 수 없어요. 옷장을 다시 확인해 주세요.' : '')
    setWardrobe(showWardrobe)
    window.scrollTo(0, 0)
  }, [discard, selectedId, dismissWelcome])

  useEffect(() => {
    if (detail.data?.status === 'expired') endSession()
    if (detail.data?.status === 'missing') openTab(true, true)
  }, [detail.data, endSession, openTab])

  function startForm(mode: 'create' | 'edit') {
    if (loggingOut) return
    dismissWelcome()
    setForm(mode)
    setMessage('')
    window.scrollTo(0, 0)
  }

  function finishForm(saved?: ClothingDetails) {
    if (wardrobe && saved) {
      setSelectedId(saved.id)
      setMessage(form === 'create' ? '내 옷장에 등록했어요.' : '수정 내용을 저장했어요.')
    }
    setForm(undefined)
    write.reset()
    window.scrollTo(0, 0)
  }

  const actions = {
    write, onExpired: endSession, onMissing: () => openTab(true, true),
    onRefresh: () => refreshSession('로그인 상태를 다시 확인했어요. 변경 사항은 저장되지 않았어요.'),
  }
  const tab = 'flex flex-1 cursor-pointer items-center justify-center gap-2 border-b-3 border-transparent px-2 py-4 font-semibold text-muted-foreground aria-pressed:border-primary aria-pressed:text-primary md:flex-none md:px-5 md:py-6'
  return (
    <div className="mx-auto max-w-6xl px-4 pb-24 sm:px-8">
      <header className="flex min-h-18 items-center justify-between gap-2 border-b border-border">
        <Brand />
        {!form && !managingProduct && <nav aria-label="주 메뉴" className="fixed inset-x-0 bottom-0 z-10 flex border-t border-border bg-white pb-[env(safe-area-inset-bottom)] md:static md:border-0 md:bg-transparent md:pb-0">
          <button type="button" aria-pressed={!wardrobe} className={tab} onClick={() => openTab(false)}>
            <svg aria-hidden="true" viewBox="0 0 24 24" className="size-5 fill-none stroke-current stroke-2">
              <path d="m3 15 12-12 6 6-12 12-6-6Zm3-3 3 3m0-6 2 2m1-5 3 3" />
            </svg>
            사이즈 비교
          </button>
          <button type="button" aria-pressed={wardrobe} className={tab} onClick={() => openTab(true)}>
            <svg aria-hidden="true" viewBox="0 0 24 24" className="size-5 fill-none stroke-current stroke-2">
              <path d="M4 21V3h16v18H4Zm8-18v18M9 11v2m6-2v2" />
            </svg>
            내 옷장
          </button>
        </nav>}
        <Account provider={provider} withdraw={withdraw} withdrawing={withdrawing} loggingOut={loggingOut} signOut={signOut} disabled={write.isPending || managingProduct} />
      </header>
      {notice && <p role="alert" className="mt-4 text-red-800">{notice}</p>}
      <main className="py-8 md:py-12">
        {welcome && <WelcomeBanner onDismiss={dismissWelcome} />}
        {message && !selectedId && <p role="status" className="mb-4 font-semibold text-primary">{message}</p>}
        {form === 'create' || (form === 'edit' && item) ? (
          <ClothingForm {...actions} original={form === 'edit' ? item : undefined}
            onSaved={finishForm} onCancel={() => finishForm()} />
        ) : selectedId !== undefined ? (
          item ? (
            <ClothingDetail {...actions} item={item} message={message} onEdit={() => startForm('edit')}
              onBack={() => openTab(true)} onDeleted={() => { openTab(true); setMessage('옷을 삭제했어요.') }} />
          ) : detail.isError ? (
            <div role="alert" className="py-20 text-center">
              <p>옷 정보를 불러오지 못했어요.</p>
              <button type="button" onClick={() => void detail.refetch()}
                className="mt-4 cursor-pointer rounded-xl bg-primary px-5 py-3 font-semibold text-white">다시 시도</button>
            </div>
          ) : <p role="status" className="py-20 text-center">옷 정보를 불러오고 있어요.</p>
        ) : clothes.isError && (!managingProduct || !clothes.data) ? (
          <div role="alert" className="py-20 text-center">
            <p>옷장을 불러오지 못했어요.</p>
            <button type="button" onClick={() => void clothes.refetch()}
              className="mt-4 cursor-pointer rounded-xl bg-primary px-5 py-3 font-semibold text-white">다시 시도</button>
          </div>
        ) : !clothes.data || (clothes.isFetching && !managingProduct) ? (
          <p role="status" className="py-20 text-center text-muted-foreground">옷장을 불러오고 있어요.</p>
        ) : wardrobe ? (
          <WardrobePage items={clothes.data} onCreate={() => startForm('create')}
            onSelect={id => { setMessage(''); setSelectedId(id); window.scrollTo(0, 0) }} />
        ) : (
          <ComparisonHome onManagingProduct={setManagingProduct} onOpenProducts={dismissWelcome}
            items={clothes.data} openWardrobe={() => openTab(true)} onCreate={() => startForm('create')}
            onPurchased={id => {
              setWardrobe(true)
              setSelectedId(id)
              setMessage('내 옷장에 등록했어요.')
              window.scrollTo(0, 0)
            }}
            draft={draft} setDraft={setDraft} csrfToken={csrfToken} onExpired={endSession}
            onRefresh={() => refreshSession('로그인 상태를 다시 확인했어요. 다시 시도해 주세요.')} />
        )}
      </main>
    </div>
  )
}

export function App() {
  const session = useSession()
  if (session.current) return <Home {...session} {...session.current} />
  return (
    <div className="mx-auto flex min-h-dvh max-w-6xl flex-col px-6 md:px-12">
      <header className="flex items-center justify-between border-b border-border py-5 md:py-7">
        <Brand />
        <ServerStatus />
      </header>
      <main className="grid flex-1 content-center items-center gap-7 py-6 text-center md:grid-cols-2 md:gap-4 md:py-10 md:text-left">
        <img className="mx-auto w-full max-w-52 sm:max-w-64 md:order-last md:max-w-none" src={shirt} alt="가슴 단면과 총장을 표시한 맨투맨 실측 예시" />
        <div>
          <h1 className="text-[clamp(2rem,4.5vw,3.75rem)] leading-[1.24] font-bold tracking-[-0.065em]">
            입던 옷에서 찾는<br />
            <span className="text-primary">나에게 맞는 사이즈</span>
          </h1>
          <p className="mt-5 text-base leading-relaxed text-muted-foreground md:text-lg">
            내 옷과 새 상품의 실측을 비교해<br />평소 즐겨 입는 핏을 찾아보세요.
          </p>
          <div className="mx-auto mt-7 max-w-92 md:mx-0">
            {!session.checking && session.withdrawalMessage && (
              <p role="status" className="mb-4 rounded-xl bg-muted p-4 text-sm leading-6 font-medium break-keep">{session.withdrawalMessage}</p>
            )}
            {session.checking
              ? <p role="status" className="text-muted-foreground">로그인 상태를 확인하고 있어요.</p>
              : <LoginButtons message={session.message} />}
          </div>
        </div>
      </main>
    </div>
  )
}
