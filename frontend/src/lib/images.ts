import type { ReportImage } from '../types/api'

export function publicImageUrl(reportId: number, imageId: number): string {
  return `/api/v1/items/${reportId}/images/${imageId}`
}

export function ownerImageUrl(reportId: number, imageId: number): string {
  return `/api/v1/reports/${reportId}/images/${imageId}`
}

export function firstImage(images: ReportImage[] | undefined): ReportImage | undefined {
  return images && images.length ? images[0] : undefined
}
