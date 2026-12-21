const dateFormatter = new Intl.DateTimeFormat(undefined, {
  year: 'numeric',
  month: 'short',
  day: 'numeric',
})

const dateTimeFormatter = new Intl.DateTimeFormat(undefined, {
  year: 'numeric',
  month: 'short',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

function asDate(value: string): Date {
  if (/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return new Date(`${value}T00:00:00`)
  }
  if (/^\d{4}-\d{2}-\d{2}T/.test(value) && !/[zZ]|[+-]\d{2}:\d{2}$/.test(value)) {
    return new Date(`${value}Z`)
  }
  return new Date(value)
}

export function formatDate(value: string | null | undefined): string {
  if (!value) return 'Date not recorded'
  const date = asDate(value)
  return Number.isNaN(date.getTime()) ? value : dateFormatter.format(date)
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return 'Not recorded'
  const date = asDate(value)
  return Number.isNaN(date.getTime()) ? value : dateTimeFormatter.format(date)
}

export function toUtcLocalInput(value: string | null | undefined): string {
  if (!value) return ''
  const date = asDate(value)
  if (Number.isNaN(date.getTime())) return ''
  return date.toISOString().slice(0, 16)
}

export function localInputToUtc(value: string): string {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toISOString().slice(0, 19)
}

export function humanize(value: string | null | undefined): string {
  if (!value) return '—'
  const labels: Record<string, string> = {
    RESERVED_FOR_COLLECTION: 'Reserved for handover',
    AWAITING_STORAGE: 'Awaiting storage',
    ADDITIONAL_INFO_REQUESTED: 'More information required',
    PENDING: 'Needs review',
    UNDER_REVIEW: 'Under review',
    CONFIRMED: 'Confirmed',
    CANCELLED: 'Canceled',
    DISMISSED: 'Dismissed',
    STRONG: 'Strong match',
    POTENTIAL: 'Possible match',
    OPEN: 'Open',
    AVAILABLE: 'Available',
    RECOVERED: 'Recovered',
    RETURNED: 'Returned',
    ARCHIVED: 'Archived',
  }
  if (labels[value.toUpperCase()]) return labels[value.toUpperCase()]
  return value
    .toLowerCase()
    .split('_')
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join(' ')
}

export function truncate(value: string, length = 150): string {
  if (value.length <= length) return value
  return `${value.slice(0, length - 1).trimEnd()}…`
}

export function reportKindLabel(kind: 'LOST' | 'FOUND' | string): string {
  return kind === 'LOST' ? 'Lost' : 'Found'
}
