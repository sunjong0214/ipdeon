import { useEffect, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { compare, rangeText, selectReference, type Match, type Request, type SizeResult } from './comparison'
import { parts, valueText } from './measurements'
import { fits } from './clothes'
import { SaveProductDialog } from './SaveProductDialog'
import { ClothingPhoto } from './ClothingPhoto'
import type { ContentProps } from './ComparisonHome'

const messages = {
  NO_INPUT: '이 사이즈의 실측을 입력해 주세요.',
  NO_CLOTHES: '같은 대분류의 옷을 등록하면 비교할 수 있어요.',
  NO_COMMON_MEASUREMENTS: '같은 부위에 입력된 실측이 없어요. 내 옷과 상품에 같은 부위를 입력해 주세요.',
  RANGE_ONLY: '허리 범위만 확인할 수 있어요. 다른 부위를 입력하면 평균 차이를 비교할 수 있어요.',
  MATCHED: '',
}

function MatchDetails({ match, size }: { match: Match, size: SizeResult }) {
  const { clothing, differences, waistRange } = match
  return (
    <div className="mt-4 border-t border-border pt-4">
      <div className="flex flex-wrap items-center gap-3">
        <ClothingPhoto url={clothing.imageUrl} category={clothing.category} className="size-14 rounded-xl bg-background" />
        <div className="min-w-0 flex-1">
          <h3 className="font-bold wrap-anywhere">{clothing.name}</h3>
          <p className="text-sm text-muted-foreground">{[clothing.sizeLabel, fits[clothing.fitStatus]].filter(Boolean).join(' · ')}</p>
        </div>
        <p className="text-right text-sm text-muted-foreground">
          <strong className="block text-base text-primary">평균 차이 {match.meanDifferenceCm} cm</strong>
          {match.comparedCount}개 부위
        </p>
      </div>
      <dl className="mt-4 grid gap-3 rounded-xl bg-background p-4 text-sm">
        {Object.entries(parts[clothing.category]).map(([key, label]) => {
          const own = valueText(clothing.measurements, key)
          const product = valueText(size.measurements, key)
          if (own === '미입력' && product === '미입력') return null
          const diff = differences[key]
          const range = key === 'waistWidthCm' ? waistRange : null
          return (
            <div key={key} className="flex flex-wrap items-start justify-between gap-1">
              <dt className="font-semibold">{label}</dt>
              <dd className="text-right">
                <div>{own} → {product}</div>
                {range ? <span className={range.status === 'OUTSIDE' || range.status === 'TOUCHING' ? 'text-amber-800' : 'text-primary'}>
                  {rangeText(range)}{range.waistDifferenceCm != null ? ' · 양 끝 평균 차이 ' + range.waistDifferenceCm + ' cm' : ' · 평균 제외'}
                </span> : <span className="text-muted-foreground">
                  {diff == null ? '비교 제외' : diff === 0 ? '같음' : (diff > 0 ? '+' : '') + diff + ' cm'}
                </span>}
              </dd>
            </div>
          )
        })}
      </dl>
    </div>
  )
}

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
      {options.length > 0 && <label className="mt-6 block font-semibold">기준 옷 선택
        <select value={request.referenceClothingId ?? ''} onChange={e => choose(Number(e.target.value) || undefined)}
          className="mt-2 block h-12 w-full rounded-xl border border-border bg-white px-3 font-normal outline-primary">
          <option value="">자동 비교 · 사이즈마다 가장 비슷한 옷</option>
          {options.map(item => <option key={item.id} value={item.id}>
            {[item.name, item.sizeLabel, fits[item.fitStatus]].filter(Boolean).join(' · ')}
          </option>)}
        </select>
      </label>}
      <div className="mt-5 grid gap-4" aria-live="polite">
        {query.isPending && <p role="status">실측을 비교하고 있어요.</p>}
        {query.isError && <p role="alert">비교 결과를 가져오지 못했어요. <button type="button" className="cursor-pointer font-semibold text-primary"
          onClick={() => void query.refetch()}>다시 시도</button></p>}
        {data?.status === 'invalid' && <p role="alert">{data.message}</p>}
        {data?.status === 'missing' && <p role="alert">기준 옷을 찾을 수 없어요. <button type="button"
          className="cursor-pointer font-semibold text-primary" onClick={() => choose()}>자동 비교로 돌아가기</button></p>}
        {result?.results.map(size => {
          const recommended = result.recommendedIndexes.includes(size.sizeIndex)
          return (
            <article key={size.sizeIndex} className="rounded-2xl border border-border bg-white p-5 data-[recommended=true]:border-primary sm:p-7"
              data-recommended={recommended}>
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="text-xl font-bold wrap-anywhere">{size.sizeLabel || '사이즈 ' + (size.sizeIndex + 1)}</h2>
                {recommended && <span className="rounded-full bg-primary px-3 py-1 text-sm font-semibold text-white">
                  {result.recommendedIndexes.length > 1 ? '공동 추천' : '추천 사이즈'}
                </span>}
                {result.mode === 'AUTO' && size.matches.length > 0 && <span className="text-sm text-primary">
                  {size.matches.length === 1 ? '가장 비슷한 내 옷' : '공동 1위 ' + size.matches.length + '벌'}
                </span>}
              </div>
              {messages[size.status] && <p className="mt-3 text-sm">{messages[size.status]}</p>}
              {size.status === 'NO_COMMON_MEASUREMENTS' && (
                <p className="mt-2 text-sm font-semibold text-primary">
                  내 옷에 추가할 수 있는 부위 · {Object.entries(parts[request.category])
                    .filter(([key]) => valueText(size.measurements, key) !== '미입력')
                    .map(([, label]) => label).join(', ')}
                </p>
              )}
              {size.matches.map(match => <MatchDetails key={match.clothing.id} match={match} size={size} />)}
              {size.rangeNotices.map(({ clothing, waistRange }) => (
                <p key={clothing.id} className="mt-3 rounded-xl bg-background p-3 text-sm wrap-anywhere">
                  <strong>{clothing.name}</strong> · 허리 {valueText(clothing.measurements, 'waistWidthCm')} → {valueText(size.measurements, 'waistWidthCm')}
                  <span className="mt-1 block font-semibold">{rangeText(waistRange)} · {waistRange.waistDifferenceCm == null ? '허리 평균 제외' : '양 끝 평균 차이 ' + waistRange.waistDifferenceCm + ' cm'}</span>
                </p>
              ))}
            </article>
          )
        })}
      </div>
      {result && <button type="button" className="mt-5 cursor-pointer py-3 font-semibold text-primary"
        onClick={options.length ? openWardrobe : onCreate}>{options.length ? '내 옷장 보기' : '내 옷 등록하기'} →</button>}
    </section>
  )
}
