import { useEffect, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { compare, selectReference, type Request } from './comparison'
import { ComparisonCards, ReferenceSelect } from './ComparisonView'
import { SaveProductDialog } from './SaveProductDialog'
import type { ContentProps } from './ComparisonHome'

export function ComparisonResults({ draft, setDraft, items, request, csrfToken, onExpired, onRefresh,
  onCreate, openWardrobe, openProducts }: ContentProps & { request: Request }) {
  const client = useQueryClient()
  const { savedProduct } = draft
  const [saving, setSaving] = useState(false)
  const query = useQuery({
    queryKey: ['comparison', request],
    queryFn: ({ signal }) => compare(request, csrfToken, signal),
    retry: false, gcTime: 0, networkMode: 'always', refetchOnWindowFocus: false, refetchOnReconnect: false,
  })
  const data = query.data
  useEffect(() => {
    if (data?.status === 'expired') onExpired()
    if (data?.status === 'refresh') void onRefresh()
  }, [data, onExpired, onRefresh])

  function choose(id?: number) {
    setDraft({ ...draft, request: selectReference(request, id) })
  }

  const options = items.filter(item => item.category === request.category)
  const result = data?.status === 'ready' ? data.result : null
  return (
    <section className="mx-auto max-w-3xl">
      <div className="flex flex-wrap items-center gap-2">
        <h1 className="mr-auto text-3xl font-bold tracking-tight">비교 결과</h1>
        <button type="button" className="cursor-pointer rounded-xl border border-border bg-white px-3 py-3 text-sm font-semibold"
          onClick={() => openProducts()}>저장한 상품</button>
        <button type="button" className="cursor-pointer rounded-xl border border-border bg-white px-4 py-3 text-sm font-semibold"
          onClick={() => setDraft({ ...draft, request: undefined })}>입력 수정</button>
      </div>
      <p className="mt-3 text-sm text-muted-foreground">내 옷 → 새 상품 순서예요. 차이가 양수면 새 상품의 실측이 더 커요.</p>
      {result && (savedProduct ? (
        <div className="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-muted p-4 text-sm font-semibold">
          <p role="status" className="wrap-anywhere">‘{savedProduct.name}’ 상품을 저장했어요.</p>
          <button type="button" className="cursor-pointer py-2 text-primary underline underline-offset-4"
            onClick={() => openProducts(savedProduct.id)}>저장 상품 보기</button>
        </div>
      ) : (
        <button type="button" className="mt-4 w-full cursor-pointer rounded-xl bg-primary px-5 py-3 font-bold text-white"
          onClick={() => setSaving(true)}>상품 저장</button>
      ))}
      {saving && <SaveProductDialog request={request} csrfToken={csrfToken} onExpired={onExpired} onRefresh={onRefresh}
        onClose={saved => {
          if (saved) {
            setDraft({ ...draft, savedProduct: saved })
            void client.invalidateQueries({ queryKey: ['saved-products'] })
          }
          setSaving(false)
        }} />}
      <ReferenceSelect options={options} referenceId={request.referenceClothingId} choose={choose} />
      <div className="grid gap-4 not-empty:mt-5" aria-live="polite">
        {query.isPending && <p role="status">실측을 비교하고 있어요.</p>}
        {query.isError && <p role="alert">비교 결과를 가져오지 못했어요. <button type="button" className="cursor-pointer font-semibold text-primary"
          onClick={() => void query.refetch()}>다시 시도</button></p>}
        {data?.status === 'invalid' && <p role="alert">{data.message}</p>}
        {data?.status === 'missing' && <p role="alert">기준 옷을 찾을 수 없어요. <button type="button"
          className="cursor-pointer font-semibold text-primary" onClick={() => choose()}>자동 비교로 돌아가기</button></p>}
      </div>
      {result && <ComparisonCards result={result} />}
      {result && <button type="button" className="mt-5 cursor-pointer py-3 font-semibold text-primary"
        onClick={options.length ? openWardrobe : onCreate}>{options.length ? '내 옷장 보기' : '내 옷 등록하기'} →</button>}
    </section>
  )
}
