import { useCallback, useEffect } from 'react'
import { skipToken, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import type { Session } from '@/auth'
import { readClothes, readClothing, writeClothing, type ClothingCommand } from './clothes'

const clothesKey = ['clothes'] as const

export function useClothes(onExpired: () => void) {
  const clothes = useQuery({
    queryKey: clothesKey,
    queryFn: ({ signal }) => readClothes(signal),
    retry: false,
    networkMode: 'always',
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
    gcTime: 0,
  })

  useEffect(() => {
    if (clothes.data === null) onExpired()
  }, [clothes.data, onExpired])

  return clothes
}

const detailKey = (id: number | undefined) => [...clothesKey, id] as const

export function useClothing(id: number | undefined) {
  return useQuery({
    queryKey: detailKey(id),
    queryFn: id === undefined ? skipToken : ({ signal }) => readClothing(id, signal),
    staleTime: Infinity,
    gcTime: 0,
    retry: false,
    networkMode: 'always',
  })
}

export function useWriteClothing(csrfToken: string, showDetail: boolean) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (command: ClothingCommand) => writeClothing(command, csrfToken),
    retry: false,
    networkMode: 'always',
    gcTime: 0,
    onSettled(result, error) {
      if (client.getQueryData<Session>(['session'])?.csrfToken !== csrfToken) return
      if (result?.status === 'saved' && showDetail) {
        client.setQueryData(detailKey(result.item.id), { status: 'ready', item: result.item })
      }
      // 타임아웃 뒤에도 변경이 완료됐을 수 있어 목록만 다시 조회한다.
      if (result?.status === 'saved' || result?.status === 'deleted' || error) {
        void client.invalidateQueries({ queryKey: clothesKey, exact: true })
      }
    },
  })
}

export function useDiscardClothing() {
  const client = useQueryClient()
  return useCallback((id: number, missing: boolean) => {
    client.removeQueries({ queryKey: detailKey(id), exact: true })
    if (missing) void client.invalidateQueries({ queryKey: clothesKey, exact: true })
  }, [client])
}
