import { useEffect, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { CategoryFilters, filters, type Filter } from './CategoryFilters'
import { ClothingForm } from './ClothingForm'
import { PurchaseSizeDialog } from './PurchaseSizeDialog'
import type { PurchaseInput } from './clothes'
import { useWriteClothing } from './useClothes'
import { ClothingPhoto } from './ClothingPhoto'
import { parts, valueText } from './measurements'
import { SavedComparison } from './SavedComparison'
import { ProductEditForm } from './ProductEditForm'
import { changeProduct, type ProductAction, priceText, readProducts, type ProductDetail, type ProductSummary } from './savedProduct'

const secondary = 'cursor-pointer rounded-xl border border-border bg-white px-4 py-3 text-sm font-semibold hover:border-primary'
const panel = 'mt-6 rounded-2xl border border-border bg-white p-5'

type Props = {
  initialId?: number
  csrfToken: string
  onRefresh: () => Promise<void>
  onPurchased: (id: number) => void
  onManaging: (active: boolean) => void
  onChange: (id: number, name?: string) => void
  onExpired: () => void
  onBack: () => void
}

export function SavedProducts({ initialId, onChange, onExpired, onBack, csrfToken, onRefresh, onManaging, onPurchased }: Props) {
  const [id, setId] = useState(initialId)
  const [filter, setFilter] = useState<Filter>('ALL')
  const client = useQueryClient()
  const [notice, setNotice] = useState('')
  const [comparing, setComparing] = useState(false)
  const [picking, setPicking] = useState(false)
  const [purchase, setPurchase] = useState<PurchaseInput>()
  const write = useWriteClothing(csrfToken, true)
  const [editing, setEditing] = useState(false)
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    onManaging(editing || pending || !!purchase)
    return () => onManaging(false)
  }, [editing, pending, purchase, onManaging])

  const query = useQuery({
    queryKey: ['saved-products', id ?? 'list'],
    queryFn: ({ signal }) => readProducts(id, signal),
    retry: false, gcTime: 0, networkMode: 'always', refetchOnWindowFocus: false, refetchOnReconnect: false,
  })
  const { data } = query

  function show(next?: number) {
    setId(next)
    setComparing(false)
    setEditing(false)
    setPicking(false)
    setPurchase(undefined)
    setNotice('')
    setError('')
    window.scrollTo(0, 0)
  }

  useEffect(() => {
    if (data?.status === 'expired') onExpired()
    if (data?.status === 'missing' && id !== undefined) {
      onChange(id)
      show()
      setNotice('대상을 찾을 수 없어요.')
    }
  }, [data, id, onExpired, onChange])

  async function save(action: ProductAction) {
    if (pending || id === undefined || data?.status !== 'detail') return
    if (action === 'delete' && !window.confirm('‘' + data.product.name + '’ 상품을 삭제할까요? 사이즈와 사진은 복구할 수 없어요. 내 옷장에 등록한 옷은 유지돼요.')) return
    setPending(true)
    setError('')
    setNotice('')
    try {
      const result = await changeProduct(id, csrfToken, action)
      if (result.status === 'expired') return onExpired()
      if (result.status === 'refresh') {
        await onRefresh()
        setError('로그인 정보를 다시 확인했어요. 다시 시도해 주세요.')
        return
      }
      if (result.status === 'invalid') {
        setError(Object.values(result.errors)[0] ?? '입력한 정보를 확인해 주세요.')
        return result.errors
      }
      client.removeQueries({ queryKey: ['saved-products', 'list'] })
      if (result.status === 'deleted' || result.status === 'missing') {
        onChange(id)
        show()
        setNotice(result.status === 'deleted' ? '상품을 삭제했어요.' : '대상을 찾을 수 없어요.')
      } else {
        client.setQueryData(['saved-products', id], { status: 'detail', product: result.product })
        onChange(id, result.product.name)
        show(id)
        setNotice('수정 내용을 저장했어요.')
      }
    } catch {
      setError('변경 결과를 확인하지 못했어요. 저장한 상품을 다시 확인해 주세요.')
    } finally {
      setPending(false)
    }
  }

  if (purchase) {
    return <ClothingForm purchase={purchase} write={write} onExpired={onExpired} onRefresh={onRefresh}
      onCancel={() => show(id)} onSaved={item => onPurchased(item.id)}
      onMissing={() => {
        show(id)
        setNotice('선택한 사이즈를 찾을 수 없어요. 상품 정보를 다시 확인해 주세요.')
        void query.refetch()
      }} />
  }

  if (comparing && data?.status === 'detail') {
    return <SavedComparison product={data.product} csrfToken={csrfToken} onExpired={onExpired} onRefresh={onRefresh}
      onBack={() => { show(data.product.id); void query.refetch() }}
      onMissing={() => {
        onChange(data.product.id)
        show()
        setNotice('대상을 찾을 수 없어요.')
      }} />
  }

  if (editing && data?.status === 'detail') {
    return <ProductEditForm product={data.product} pending={pending} message={error}
      onSave={save} onClearError={() => setError('')} onCancel={() => show(id)} />
  }

  return (
    <section className={id === undefined ? '' : 'mx-auto max-w-3xl'}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        {id === undefined ? <h1 className="text-3xl font-bold tracking-tight">저장한 상품</h1> :
          <button type="button" className={secondary} disabled={pending} onClick={() => show()}>목록으로</button>}
        <button type="button" className={secondary} disabled={pending} onClick={onBack}>비교로 돌아가기</button>
      </div>
      {notice && <p role="status" className="mt-4 rounded-xl bg-muted p-4">{notice}</p>}
      {query.isFetching && <p role="status" className={panel}>상품을 불러오고 있어요.</p>}
      {query.isError && <div role="alert" className={panel}>
        <p className="mb-3">저장한 상품을 불러오지 못했어요.</p>
        <button type="button" className={secondary} onClick={() => void query.refetch()}>다시 시도</button>
      </div>}
      {data?.status === 'list' && <ProductList items={data.items} filter={filter} onChange={setFilter} onSelect={show} />}
      {query.isSuccess && !query.isFetching && data?.status === 'detail' && <>
        {data.product.sizes.length > 0 && (
          <div className="mt-5 grid gap-3 sm:grid-cols-2">
            <button type="button" disabled={pending} onClick={() => {
              setComparing(true)
              window.scrollTo(0, 0)
            }} className="cursor-pointer rounded-xl bg-primary px-4 py-3 font-bold text-white">다시 비교하기</button>
            <button type="button" disabled={pending} className={secondary} onClick={() => setPicking(true)}>내 옷장에 등록하기</button>
            {picking && <PurchaseSizeDialog product={data.product} onCancel={() => setPicking(false)}
              onChoose={input => {
                setPicking(false)
                setPurchase(input)
                window.scrollTo(0, 0)
              }} />}
          </div>
        )}
        <Details product={data.product} />
        {error && <p role="alert" className="mt-4 text-red-800">{error}</p>}
        <div className="mt-6 flex gap-3">
          <button type="button" className={secondary + ' text-red-800'} disabled={pending}
            onClick={() => void save('delete')}>{pending ? '삭제 중…' : '상품 삭제'}</button>
          <button type="button" disabled={pending} onClick={() => {
            setEditing(true)
            setError('')
            setNotice('')
            window.scrollTo(0, 0)
          }} className={secondary + ' flex-1'}>
            {data.product.sizes.length ? '상품 수정' : '상품 수정 · 사이즈 추가'}
          </button>
        </div>
      </>}
    </section>
  )
}

type ListProps = {
  items: ProductSummary[]
  filter: Filter
  onChange: (filter: Filter) => void
  onSelect: (id: number) => void
}

function ProductList({ items, filter, onChange, onSelect }: ListProps) {
  if (!items.length) return (
    <div role="status" className={panel + ' py-16 text-center'}>
      <p className="text-lg font-bold">저장한 상품이 없어요.</p>
      <p className="mt-2 text-muted-foreground">비교 결과에서 상품을 저장하면 여기서 다시 볼 수 있어요.</p>
    </div>
  )
  const visible = filter === 'ALL' ? items : items.filter(item => item.category === filter)
  return (
    <>
      <CategoryFilters label="상품 종류" items={items} filter={filter} onChange={onChange} />
      {visible.length ? (
        <ul className="mt-6 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {visible.map(item => (
            <li key={item.id} className="relative flex items-center gap-4 rounded-2xl border border-border bg-white p-4 hover:border-primary focus-within:ring-2 focus-within:ring-primary">
              <ClothingPhoto url={item.imageUrl} category={item.category} alt="상품 사진" className="size-20 shrink-0 rounded-xl bg-background" />
              <div className="min-w-0 text-sm wrap-anywhere">
                <p className="text-muted-foreground">{filters[item.category]}{item.brand && ' · ' + item.brand}</p>
                <h2 className="my-1 text-lg font-bold leading-snug">
                  <button type="button" className="cursor-pointer text-left outline-none after:absolute after:inset-0"
                    onClick={() => onSelect(item.id)}>{item.name}</button>
                </h2>
                <p className="font-semibold">{priceText(item.price)}</p>
                <p className="mt-1 text-muted-foreground">
                  {item.sizeLabels.length ? '사이즈 ' + item.sizeLabels.map(label => label ?? '미입력').join(' · ') : '사이즈 없음'}
                </p>
              </div>
            </li>
          ))}
        </ul>
      ) : <p role="status" className={panel}>저장한 {filters[filter]}가 없어요.</p>}
    </>
  )
}

function Details({ product }: { product: ProductDetail }) {
  const { name, imageUrl, category, brand, price, productUrl, sizes } = product
  return (
    <>
      <div className={panel + ' flex items-center gap-4'}>
        <ClothingPhoto url={imageUrl} category={category} alt="상품 사진"
          className="size-24 shrink-0 rounded-xl bg-background sm:size-48" />
        <div className="w-full min-w-0 wrap-anywhere">
          <p className="text-sm text-muted-foreground">{filters[category]} · {brand ?? '브랜드 미입력'}</p>
          <h1 className="my-2 text-xl font-bold tracking-tight sm:text-2xl">{name}</h1>
          <p className="font-semibold">{priceText(price)}</p>
          {productUrl && /^https?:\/\//.test(productUrl) && URL.canParse(productUrl) &&
            <a href={productUrl} target="_blank" rel="noopener noreferrer"
              className="mt-4 inline-block text-sm font-bold text-primary underline underline-offset-4">상품 페이지 열기 ↗</a>}
        </div>
      </div>
      <h2 className="mt-8 text-xl font-bold">사이즈별 실측 <span className="text-primary">{sizes.length}</span></h2>
      {!sizes.length && <p className={panel}>등록한 사이즈가 없어요.</p>}
      {sizes.map(({ id, sizeLabel, measurements }, i) => (
        <div key={id} className="mt-3 rounded-2xl border border-border bg-white p-5">
          <h3 className="text-lg font-bold wrap-anywhere">{sizeLabel ?? '사이즈 ' + (i + 1) + ' · 표기 미입력'}</h3>
          <dl className="mt-3 grid gap-x-6 gap-y-3 border-t border-border pt-4 text-sm sm:grid-cols-2">
            {Object.entries(parts[category]).map(([key, label]) => (
              <div key={key} className="flex flex-wrap justify-between gap-1">
                <dt className="text-muted-foreground">{label}</dt>
                <dd className="font-semibold">{valueText(measurements, key)}</dd>
              </div>
            ))}
          </dl>
        </div>
      ))}
    </>
  )
}
