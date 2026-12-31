import { useEffect, useRef, useState } from 'react'
import type { ComparisonProps } from './ComparisonHome'
import type { DraftSize } from './comparison'
import { canReplace, imageWarning, recognize } from './recognition'

type Props = Pick<ComparisonProps, 'csrfToken' | 'onExpired' | 'onRefresh' | 'draft'> & {
  pending: boolean
  setPending: (pending: boolean) => void
  apply: (rows: DraftSize[], warnings: string[]) => void
}

export function SizeChartInput({ csrfToken, onExpired, onRefresh, draft, pending, setPending, apply }: Props) {
  const [preview, setPreview] = useState<{ file: File, url: string }>()
  const [width, setWidth] = useState(0)
  const [message, setMessage] = useState('')
  const active = useRef<AbortController | null>(null)

  useEffect(() => () => active.current?.abort(), [])
  useEffect(() => () => {
    if (preview) URL.revokeObjectURL(preview.url)
  }, [preview])

  function select(file?: File) {
    setMessage('')
    setWidth(0)
    setPreview(undefined)
    if (!file) return
    if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type) || !file.size || file.size > 5 * 1024 * 1024) {
      setMessage('5MB 이하의 JPG, PNG, WebP 이미지를 선택해 주세요.')
      return
    }
    setPreview({ file, url: URL.createObjectURL(file) })
  }

  async function send() {
    if (!preview || !width || active.current) return
    if (!canReplace(draft.rows, () => window.confirm('인식에 성공하면 지금 입력한 사이즈와 실측을 교체해요. 진행할까요?'))) return
    const controller = new AbortController()
    active.current = controller
    setPending(true)
    setMessage('')
    try {
      const result = await recognize(preview.file, draft.category, csrfToken, controller.signal)
      if (controller.signal.aborted) return
      if (result.status === 'expired') return onExpired()
      if (result.status === 'refresh') {
        await onRefresh()
        setMessage('세션 정보를 갱신했어요. 다시 시도해 주세요.')
      } else if (result.status === 'failed') setMessage(result.message)
      else if (!result.rows.some(row => Object.keys(row.values).length)) {
        setMessage('선택한 대분류에서 채울 수 있는 실측을 찾지 못했어요. ' +
          result.rows.flatMap(row => row.review).slice(0, 4).join(' · '))
      } else {
        apply(result.rows, result.warnings)
      }
    } catch {
      if (!controller.signal.aborted) setMessage('사이즈표를 읽지 못했어요. 연결을 확인해 주세요.')
    } finally {
      active.current = null
      setPending(false)
    }
  }

  return (
    <section className="rounded-2xl border border-border bg-white p-5 sm:p-7" aria-label="사이즈표 인식">
      <h2 className="font-bold">사이즈표로 채우기</h2>
      <p className="mt-1 text-sm leading-6 text-muted-foreground">표 부분만 잘라서 올려 주세요. JPG, PNG, WebP 한 장 · 최대 5MB</p>
      <label className="mt-4 block cursor-pointer rounded-xl border border-dashed border-primary bg-muted px-3 py-4 text-center font-semibold text-primary focus-within:ring-2">
        {preview ? '다른 이미지 선택' : '＋ 사이즈표 이미지 선택'}
        <input type="file" className="sr-only" accept="image/jpeg,image/png,image/webp" disabled={pending}
          onChange={e => {
            const file = e.target.files?.[0]
            e.target.value = ''
            if (file) select(file)
          }} />
      </label>
      {preview && <>
        <img key={preview.url} src={preview.url} alt="선택한 사이즈표 원본" className="mt-4 w-full rounded-lg"
          onLoad={e => setWidth(e.currentTarget.naturalWidth)}
          onError={() => { select(); setMessage('이미지를 열 수 없어요.') }} />
        {width > 0 && width < 800 && <p role="alert" className="mt-3 text-sm text-amber-900">{imageWarning(width)}</p>}
        <p className="mt-4 text-sm leading-6 text-muted-foreground">인식하면 이미지가 Google Gemini로 전송돼요. 개인정보는 가려 주세요. 입던은 원본과 인식 결과를 저장하지 않아요. 하루 최대 20장까지 이용할 수 있어요.</p>
        <div className="mt-3 flex gap-3">
          <button type="button" className="cursor-pointer px-3 text-sm font-semibold" disabled={pending} onClick={() => select()}>선택 취소</button>
          <button type="button" disabled={!width || pending} onClick={send}
            className="flex-1 cursor-pointer rounded-xl bg-primary px-3 py-3 font-bold text-white disabled:opacity-60">
            {pending ? '표를 읽고 있어요…' : '사이즈표 인식하기'}
          </button>
        </div>
      </>}
      {message && <p role="alert" className="mt-3 wrap-anywhere text-sm text-red-800">{message} 아래에서 직접 입력할 수 있어요.</p>}
    </section>
  )
}
