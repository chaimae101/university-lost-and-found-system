import type { ReportImage, ReportImageOrigin } from '../types/api'

export function publicImageUrl(reportId: number, imageId: number): string {
  return `/api/v1/items/${reportId}/images/${imageId}`
}

export function ownerImageUrl(reportId: number, imageId: number): string {
  return `/api/v1/reports/${reportId}/images/${imageId}`
}

/**
 * Only real user uploads may be displayed as the item's photo. Older API
 * responses without imageOrigin are treated as uploads unless marked DEFAULT.
 */
export function uploadedImages(images: ReportImage[] | undefined): ReportImage[] {
  return (images ?? []).filter((image) => image.imageOrigin !== 'DEFAULT')
}

export function firstImage(images: ReportImage[] | undefined): ReportImage | undefined {
  return uploadedImages(images)[0]
}

export function hasUploadedImage(item: { images?: ReportImage[] }): boolean {
  return uploadedImages(item.images).length > 0
}

/**
 * True when the report has no uploaded photo but should show a system
 * illustration. A report explicitly marked NONE has no display image.
 */
export function usesDefaultImage(item: {
  images?: ReportImage[]
  imageOrigin?: ReportImageOrigin
}): boolean {
  if (hasUploadedImage(item)) return false
  return item.imageOrigin !== 'NONE'
}

export function imageOriginAfterChange(
  images: ReportImage[],
  defaultImageKey?: string | null,
): ReportImageOrigin {
  if (images.length) return 'USER_UPLOAD'
  return defaultImageKey ? 'DEFAULT' : 'NONE'
}
