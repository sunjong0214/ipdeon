import { useEffect } from 'react'
import { useQuery } from '@tanstack/react-query'
import { readClothes } from './clothes'

export function useClothes(onExpired: () => void) {
  const clothes = useQuery({
    queryKey: ['clothes'],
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
