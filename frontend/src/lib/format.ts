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

function pad(value: number): string {
  return String(value).padStart(2, '0')
}

/**
 * Convert a UTC API timestamp (for example `2026-12-15T12:34:56`) into the
 * browser-local wall-clock value expected by an `<input type="datetime-local">`.
 * The inverse conversion is `localInputToUtc`, so an untouched value keeps the
 * same instant in every timezone.
 */
export function utcToLocalInput(value: string | null | undefined): string {
  if (!value) return ''
  const date = asDate(value)
  if (Number.isNaN(date.getTime())) return ''
  const minutes = `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
  if (date.getSeconds() === 0) return minutes
  return `${minutes}:${pad(date.getSeconds())}`
}

/**
 * Parse a browser-local `datetime-local` value and return the UTC instant in
 * the offset-free `LocalDateTime` format the API expects.
 */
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
    REPORTED: 'Reported',
    DEPOSITED: 'Deposited',
    TRANSFERRED: 'Transferred',
    RELEASED: 'Released',
    COLLECTED: 'Collected',
    VERIFIED: 'Verified',
    UNVERIFIED: 'Unverified',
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

/** Human-readable location; an unknown location never shows a generic placeholder as a place. */
export function locationLabel(
  description: string | null | undefined,
  unknown?: boolean | null,
): string {
  if (unknown) return 'Location not known'
  const text = (description ?? '').trim()
  return text || 'Location not known'
}

export function reportKindLabel(kind: 'LOST' | 'FOUND' | string): string {
  return kind === 'LOST' ? 'Lost' : 'Found'
}
