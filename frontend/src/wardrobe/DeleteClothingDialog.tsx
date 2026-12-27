import { useRef, useState } from 'react'
import type { useWriteClothing } from './useClothes'
import type { ClothingDetails } from './clothes'

export type DeleteProps = {
  item: ClothingDetails
  write: ReturnType<typeof useWriteClothing>
  onDeleted: () => void
  onExpired: () => void
  onMissing: () => void
  onRefresh: () => Promise<void>
}

export function DeleteClothingDialog({ item, write, onDeleted, onExpired, onMissing, onRefresh }: DeleteProps) {
  const dialog = useRef<HTMLDialogElement>(null)
  const deleting = useRef(false)
  const [notice, setNotice] = useState('')

  async function confirm() {
    if (deleting.current) return
    deleting.current = true
    setNotice('')
    try {
      const result = await write.mutateAsync({ method: 'DELETE', id: item.id })
      switch (result.status) {
        case 'deleted': onDeleted(); break
        case 'missing': onMissing(); break
        case 'expired': onExpired(); break
        case 'refresh': await onRefresh(); break
        default: setNotice('삭제할 옷을 확인해 주세요.')
      }
    } catch {
      setNotice('삭제 결과를 확인하지 못했어요. 내 옷장에서 다시 확인해 주세요.')
    } finally {
      deleting.current = false
    }
  }

  return (
    <>
      <button type="button" className="min-h-12 cursor-pointer px-4 font-semibold text-red-800"
        onClick={() => { setNotice(''); dialog.current?.showModal() }}>삭제</button>
      <dialog ref={dialog} aria-labelledby="delete-title" aria-describedby="delete-description"
        className="m-auto w-[calc(100%-2rem)] max-w-sm rounded-2xl bg-white p-6 text-foreground backdrop:bg-black/40"
        onCancel={event => { if (deleting.current) event.preventDefault() }}>
        <h2 id="delete-title" className="text-xl font-bold wrap-anywhere">‘{item.name}’ 삭제할까요?</h2>
        <p id="delete-description" className="mt-3 text-muted-foreground">
          {item.imageUrl ? '사진도 함께 삭제돼요. 삭제한 옷과 사진은 복구할 수 없어요.' : '삭제한 옷은 복구할 수 없어요.'}
        </p>
        {notice && <p role="alert" className="mt-3 text-sm text-red-800">{notice}</p>}
        <div className="mt-6 flex gap-3">
          <button type="button" disabled={write.isPending} onClick={() => dialog.current?.close()}
            className="min-h-12 flex-1 cursor-pointer rounded-xl border border-border font-semibold">취소</button>
          <button type="button" disabled={write.isPending} onClick={confirm}
            className="min-h-12 flex-1 cursor-pointer rounded-xl bg-red-800 font-bold text-white disabled:opacity-60">
            {write.isPending ? '삭제 중…' : '삭제하기'}
          </button>
        </div>
      </dialog>
    </>
  )
}
