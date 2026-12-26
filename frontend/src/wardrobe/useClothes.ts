import { useEffect } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { createClothing, readClothes, type ClothingInput } from './clothes'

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

export function useCreateClothing(csrfToken: string) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (input: ClothingInput) => createClothing(input, csrfToken),
    retry: false,
    networkMode: 'always',
    gcTime: 0,
    onSettled(result, error) {
      // 응답을 받지 못했어도 저장됐을 수 있다. 등록을 재전송하지 않고 목록만 다시 확인한다.
      if (result?.status === 'created' || error) void client.invalidateQueries({ queryKey: clothesKey })
    },
  })
}
