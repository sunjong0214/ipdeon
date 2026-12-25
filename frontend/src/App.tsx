import { useQuery } from '@tanstack/react-query'
import { Account } from '@/Account'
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

export function App() {
  return (
    <div className="mx-auto flex min-h-dvh max-w-6xl flex-col px-6 md:px-12">
      <header className="flex items-center justify-between border-b border-border py-5 md:py-7">
        <div className="flex items-center gap-2 text-2xl font-black tracking-tighter">
          <img src="/hanger.svg" width="36" height="36" alt="" />
          입던
        </div>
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
            <Account />
          </div>
        </div>
      </main>
    </div>
  )
}
