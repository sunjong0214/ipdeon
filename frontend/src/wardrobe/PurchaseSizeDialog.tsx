import { useEffect, useRef } from 'react'
import { purchaseInput, type PurchaseInput } from './clothes'
import { parts, valueText } from './measurements'
import type { ProductDetail } from './savedProduct'

type Props = {
  product: ProductDetail
  onChoose: (input: PurchaseInput) => void
  onCancel: () => void
}

export function PurchaseSizeDialog({ product, onChoose, onCancel }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const element = dialog.current!
    element.showModal()
    return () => element.close()
  }, [])

  return (
    <dialog ref={dialog} aria-labelledby="purchase-title" onCancel={onCancel}
      className="m-auto max-h-[90dvh] w-[min(32rem,94vw)] rounded-3xl bg-background p-5 text-foreground shadow-xl backdrop:bg-black/40 sm:p-7">
      <h2 id="purchase-title" className="text-xl font-bold">구매한 사이즈를 선택해 주세요</h2>
      <p className="mt-2 text-sm text-muted-foreground">다음 화면에서 실측을 확인하고 수정할 수 있어요.</p>
      <div className="mt-5 grid gap-3">
        {product.sizes.map((size, index) => {
          const values = Object.entries(parts[product.category]).flatMap(([key, label]) => {
            const value = valueText(size.measurements, key)
            return value === '미입력' ? [] : [label + ' ' + value]
          })
          return (
            <button type="button" key={size.id} onClick={() => onChoose(purchaseInput(product, size))}
              className="cursor-pointer rounded-2xl border border-border bg-white p-4 text-left wrap-anywhere outline-primary hover:border-primary">
              <span className="block font-bold">{size.sizeLabel ?? '사이즈 ' + (index + 1) + ' · 표기 미입력'}</span>
              <span className="mt-1 block text-sm leading-relaxed text-muted-foreground">{values.join(' · ') || '실측 미입력'}</span>
            </button>
          )
        })}
      </div>
      <button type="button" onClick={onCancel} className="mt-4 w-full cursor-pointer rounded-xl py-3 font-semibold hover:bg-muted">취소</button>
    </dialog>
  )
}
