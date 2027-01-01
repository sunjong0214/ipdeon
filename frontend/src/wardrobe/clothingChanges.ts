import type { ClothingInput } from './clothes'

export type ClothingPatch = Partial<Omit<ClothingInput, 'measurements'>> & {
  removeImage?: boolean
  measurements?: Record<string, number | null>
}

export function clothingChanges(original: ClothingInput, next: ClothingInput, removeImage = false): ClothingPatch {
  const patch: ClothingPatch = {}
  if (removeImage) patch.removeImage = true
  if (original.name !== next.name) patch.name = next.name
  if (original.brand !== next.brand) patch.brand = next.brand
  if (original.sizeLabel !== next.sizeLabel) patch.sizeLabel = next.sizeLabel
  if (original.productUrl !== next.productUrl) patch.productUrl = next.productUrl
  if (original.fitStatus !== next.fitStatus) patch.fitStatus = next.fitStatus
  if (original.dissatisfactionReason !== next.dissatisfactionReason) {
    patch.dissatisfactionReason = next.dissatisfactionReason
  }

  // 대분류 변경 시 서버가 공통 부위까지 초기화한다. 이전 분류의 키는 보내지 않는다.
  if (original.category !== next.category) patch.category = next.category
  const before: Record<string, number> = patch.category ? {} : original.measurements
  const cm = measurementChanges(before, next.measurements)
  if (Object.keys(cm).length) patch.measurements = cm
  return patch
}

export function measurementChanges(before: Record<string, number>, after: Record<string, number>) {
  const cm: Record<string, number | null> = {}
  for (const key of new Set([...Object.keys(before), ...Object.keys(after)])) {
    if (before[key] !== after[key]) cm[key] = after[key] ?? null
  }
  return cm
}
