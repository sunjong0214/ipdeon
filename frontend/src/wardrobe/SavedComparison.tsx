import { useEffect, useEffectEvent, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { readClothes } from './clothes'
import { compare } from './comparison'
import { ComparisonCards, ReferenceSelect } from './ComparisonView'
import { readProducts, type ProductDetail } from './savedProduct'

type Props = {
  product: ProductDetail
  csrfToken: string
  onExpired: () => void
  onRefresh: () => Promise<void>
  onMissing: () => void
  onBack: () => void
}

const settings = {
  retry: false, gcTime: 0, networkMode: 'always', refetchOnWindowFocus: false, refetchOnReconnect: false,
} as const

async function recompare(id: number, referenceId: number | undefined, csrfToken: string, signal: AbortSignal) {
  const request = { savedProductId: id, referenceClothingId: referenceId }
  const result = await compare(request, csrfToken, signal)
  if (result.status !== 'missing' || referenceId === undefined) return result

  // 공통 404만으로는 상품과 기준 옷 중 어느 쪽이 사라졌는지 알 수 없다.
  const current = await readProducts(id, signal)
  if (current.status === 'expired' || current.status === 'missing') return current
  if (current.status !== 'detail') throw new Error('상품을 확인하지 못했어요.')
  return { status: 'referenceMissing' } as const
}

export function SavedComparison({ product, csrfToken, onExpired, onRefresh, onMissing, onBack }: Props) {
  const [referenceId, setReferenceId] = useState<number>()
  const [notice, setNotice] = useState('')
  // 새 상품 화면의 옷장 조회 상태를 건드리지 않고 선택 목록을 최신화한다.
  const clothes = useQuery({
    ...settings,
    queryKey: ['saved-comparison', 'clothes', product.id],
    queryFn: ({ signal }) => readClothes(signal),
  })
  const query = useQuery({
    ...settings,
    queryKey: ['saved-comparison', product.id, referenceId],
    queryFn: ({ signal }) => recompare(product.id, referenceId, csrfToken, signal),
  })
  const data = query.data
  const result = data?.status === 'ready' ? data.result : undefined
  const options = clothes.data?.filter(item => item.category === (result?.category ?? product.category)) ?? []

  const handleStatus = useEffectEvent(() => {
    if (clothes.data === null || data?.status === 'expired') return onExpired()
    if (data?.status === 'refresh') return void onRefresh()
    if (data?.status === 'missing') return onMissing()
    if (data?.status === 'referenceMissing') {
      setNotice('기준 옷을 찾을 수 없어 자동 비교로 돌아왔어요.')
      setReferenceId(undefined)
      void clothes.refetch()
    }
  })
  useEffect(() => { handleStatus() }, [data, clothes.data === null])

  return (
    <section className="mx-auto max-w-3xl">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h1 className="text-3xl font-bold tracking-tight">다시 비교하기</h1>
        <button type="button" onClick={onBack}
          className="cursor-pointer rounded-xl border border-border bg-white px-4 py-3 text-sm font-semibold">
          저장 상품 보기
        </button>
      </div>
      <p className="mt-5 text-xl font-bold wrap-anywhere">{product.name}</p>
      <p className="mt-2 text-sm text-muted-foreground">내 옷 → 저장 상품 순서예요. 차이가 양수면 상품의 실측이 더 커요.</p>
      {notice && <p role="status" className="mt-4 rounded-xl bg-muted p-4">{notice}</p>}
      {result?.results.length === 0 ? (
        <p role="status" className="mt-6 rounded-xl bg-white p-5">등록한 사이즈가 없어요. 저장 상품에서 사이즈를 추가해 주세요.</p>
      ) : (
        <>
          {clothes.isError && <p role="alert" className="mt-4">기준 옷 목록을 불러오지 못했어요. <button type="button"
            className="cursor-pointer font-semibold text-primary" onClick={() => void clothes.refetch()}>목록 다시 시도</button></p>}
          <ReferenceSelect options={options} referenceId={referenceId}
            choose={id => { setNotice(''); setReferenceId(id) }} />
          {query.isPending && <p role="status" className="mt-5">실측을 비교하고 있어요.</p>}
          {query.isError && <p role="alert" className="mt-5">비교 결과를 가져오지 못했어요. <button type="button"
            className="cursor-pointer font-semibold text-primary" onClick={() => void query.refetch()}>다시 시도</button></p>}
          {data?.status === 'invalid' && <p role="alert" className="mt-5">{data.message}</p>}
          {result && <ComparisonCards result={result} />}
        </>
      )}
    </section>
  )
}
