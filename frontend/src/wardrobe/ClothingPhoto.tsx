import { useEffect, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import type { Category } from './clothes'

type PhotoProps = { url: string | null, category?: Category, className: string, alt?: string }

export function ClothingPhoto({ url, category, className, alt = '옷 사진' }: PhotoProps) {
  const client = useQueryClient()
  const [loaded, setLoaded] = useState<{ url: string, src?: string }>()
  useEffect(() => {
    if (!url || url.startsWith('blob:')) return
    const controller = new AbortController()
    let objectUrl: string | undefined
    // 같은 경로로 교체한 사진을 브라우저가 이전 이미지로 재사용하지 않도록 다시 읽는다.
    async function load(path: string) {
      try {
        const response = await fetch(path, {
          cache: 'no-store', signal: AbortSignal.any([controller.signal, AbortSignal.timeout(10000)]),
        })
        if (controller.signal.aborted) return
        if (response.status === 401) {
          client.setQueryData(['session'], null)
          return
        }
        if (!response.ok) throw new Error('사진 조회 실패')
        const blob = await response.blob()
        if (controller.signal.aborted) return
        objectUrl = URL.createObjectURL(blob)
        setLoaded({ url: path, src: objectUrl })
      } catch {
        if (!controller.signal.aborted) setLoaded({ url: path })
      }
    }
    void load(url)
    return () => {
      controller.abort()
      if (objectUrl) URL.revokeObjectURL(objectUrl)
    }
  }, [client, url])
  const src = loaded?.url === url ? loaded?.src : url?.startsWith('blob:') ? url : undefined
  const top = category !== 'BOTTOM'
  if (url && src) {
    return <img src={src} alt={alt} className={`object-contain ${className}`} onError={() => setLoaded({ url })} />
  }
  return (
    <div className={`grid place-items-center ${top ? 'bg-muted' : 'bg-[#e8edf5]'} ${className}`}
      role="img" aria-label={!url ? '등록한 사진 없음' : loaded?.url === url ? '사진을 불러올 수 없어요.' : '사진 불러오는 중'}>
      <svg aria-hidden="true" viewBox="0 0 64 64" className="size-14" strokeWidth="1.6" strokeLinejoin="round">
        {top ? (
          <g stroke="#426e60" fill="#b7d8c8">
            <path d="M23 9 12 14 3 31l11 6 4-8v25h28V29l4 8 11-6-9-17-11-5c-1 9-17 9-18 0Z" />
            <path fill="none" d="M19 11c3 12 23 12 26 0M18 49h28M6 27l10 6m32 0 10-6" />
          </g>
        ) : (
          <g stroke="#475f7b" fill="#b2c4da">
            <path d="M17 6h30l4 52H36l-4-32-4 32H13Z" />
            <path fill="none" d="M17 12h30M32 12v12m-16-2q10-2 10-10m22 10q-10-2-10-10M14 53h14m8 0h14" />
          </g>
        )}
      </svg>
    </div>
  )
}

export type PhotoChoice = 'keep' | 'remove' | File

type FieldProps = {
  title?: string
  category?: Category
  current: string | null
  choice: PhotoChoice
  onChange: (value: PhotoChoice) => void
  error?: string
}

const formats = ['image/jpeg', 'image/png', 'image/webp']
const action = 'min-h-11 cursor-pointer rounded-xl border border-border bg-white px-3 py-2 text-sm font-semibold'

export function ClothingPhotoField({ title = '옷 사진', category, current, choice, onChange, error }: FieldProps) {
  const [preview, setPreview] = useState<string>()
  const [warning, setWarning] = useState('')
  useEffect(() => {
    if (!(choice instanceof File)) return
    const url = URL.createObjectURL(choice)
    setPreview(url)
    return () => URL.revokeObjectURL(url)
  }, [choice])

  function select(file: File) {
    if (!file.size) return setWarning('비어 있는 파일이에요.')
    if (file.size > 5 * 1024 * 1024) return setWarning('5MB 이하의 사진을 선택해 주세요.')
    if (!formats.includes(file.type)) return setWarning('JPEG, PNG, WebP 사진을 선택해 주세요.')
    change(file)
  }

  function change(value: PhotoChoice) {
    setWarning('')
    onChange(value)
  }

  const url = choice === 'keep' ? current : choice === 'remove' ? null : preview ?? null
  return (
    <section className="rounded-2xl border border-border bg-white p-5 sm:p-7">
      <h2 className="text-lg font-bold">{title} <span className="text-sm font-normal text-muted-foreground">(선택)</span></h2>
      <p className="mt-1 text-sm text-muted-foreground">JPEG, PNG, WebP 한 장 · 최대 5MB</p>
      <div className="mt-4 flex flex-wrap items-center gap-4">
        <ClothingPhoto key={url} url={url} category={category} className="size-28 rounded-xl bg-background" />
        <div className="flex flex-wrap items-center gap-2">
          <label className={`${action} inline-flex items-center text-primary focus-within:ring-2`}>
            {url ? '사진 교체' : '사진 선택'}
            <input type="file" className="sr-only" accept={formats.join(',')} onChange={event => {
              const file = event.target.files?.[0]
              event.target.value = ''
              if (file) select(file)
            }} />
          </label>
          {choice !== 'keep' && (
            <button type="button" className={action} onClick={() => change('keep')}>
              {choice === 'remove' ? '제거 취소' : '선택 취소'}
            </button>
          )}
          {current && choice !== 'remove' && (
            <button type="button" className={`${action} text-red-800`} onClick={() => change('remove')}>기존 사진 제거</button>
          )}
        </div>
      </div>
      {choice === 'remove' && <p role="status" className="mt-3 text-sm">저장하면 기존 사진이 삭제돼요.</p>}
      {(warning || error) && <p role="alert" className="mt-3 text-sm text-red-800">{warning || error}</p>}
    </section>
  )
}
