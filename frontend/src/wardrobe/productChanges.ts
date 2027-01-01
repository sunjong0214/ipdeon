import type { Category, FieldErrors } from './clothes'
import { measurementChanges } from './clothingChanges'
import { parseMeasurements, type Fields } from './measurements'
import { productInput, type ProductDetail, type ProductFields } from './savedProduct'

export type EditRow = { id?: number, sizeLabel: string, values: Fields }
type SizeChange = {
  id?: number
  sizeLabel?: string | null
  measurements?: Record<string, number | null>
}
type Patch = Partial<Omit<ProductDetail, 'id' | 'imageUrl' | 'sizes'>> & {
  sizes?: SizeChange[]
  deletedSizeIds?: number[]
  removeImage?: boolean
}

export function editRows(product: ProductDetail): EditRow[] {
  return product.sizes.map(size => ({
    id: size.id,
    sizeLabel: size.sizeLabel ?? '',
    values: Object.fromEntries(Object.entries(size.measurements).map(([key, value]) => [key, String(value)])),
  }))
}

export function productChanges(original: ProductDetail, values: ProductFields, category: Category,
                               rows: EditRow[], removeImage: boolean) {
  const { input, errors } = productInput({ category, sizes: [] }, values)
  const patch: Patch = {}
  if (removeImage) patch.removeImage = true
  if (category !== original.category) patch.category = category
  if (values.name !== original.name && input.name !== original.name) patch.name = input.name
  if (values.brand !== (original.brand ?? '') && input.brand !== original.brand) patch.brand = input.brand
  if (input.price !== original.price) patch.price = input.price
  if (values.productUrl !== (original.productUrl ?? '') && input.productUrl !== original.productUrl) patch.productUrl = input.productUrl

  const remaining = new Map(original.sizes.map(size => [size.id, size]))
  const labels = new Set<string>()
  const sizes: SizeChange[] = []
  const indexes: number[] = []
  const rowErrors = rows.map((row, i) => {
    const invalid: FieldErrors = {}
    const old = row.id == null ? undefined : remaining.get(row.id)
    if (old) remaining.delete(old.id)
    const label = row.sizeLabel.trim() || null
    if (label) {
      if ([...label].length > 30) invalid.sizeLabel = '사이즈는 30자 이내로 입력해 주세요.'
      if (labels.has(label.toUpperCase())) invalid.sizeLabel = '같은 표기가 있어요. 기장 등으로 구분해 주세요.'
      labels.add(label.toUpperCase())
    }
    const measurements = parseMeasurements(row.values, invalid)
    const cm = measurementChanges(patch.category ? {} : old?.measurements ?? {}, measurements)
    const size: SizeChange = {}
    if (label !== (old?.sizeLabel ?? null)) size.sizeLabel = label
    if (Object.keys(cm).length) size.measurements = cm
    if (!old || Object.keys(size).length) {
      if (old) size.id = old.id
      sizes.push(size)
      indexes.push(i)
    }
    return invalid
  })
  if (sizes.length) patch.sizes = sizes
  if (remaining.size) patch.deletedSizeIds = [...remaining.keys()]
  return { patch, errors, rowErrors, indexes }
}
