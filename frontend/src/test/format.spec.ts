import { afterEach, beforeEach, describe, expect, it } from 'vitest'

const nodeEnv = (globalThis as unknown as { process: { env: Record<string, string | undefined> } }).process.env
import {
  formatDate,
  formatDateTime,
  humanize,
  localInputToUtc,
  locationLabel,
  reportKindLabel,
  truncate,
  utcToLocalInput,
} from '../lib/format'

const originalTz = nodeEnv.TZ

describe('UTC ↔ datetime-local conversion', () => {
  afterEach(() => {
    nodeEnv.TZ = originalTz
  })

  it('round-trips an instant in UTC', () => {
    nodeEnv.TZ = 'UTC'
    expect(utcToLocalInput('2026-12-15T12:34:56')).toBe('2026-12-15T12:34:56')
    expect(localInputToUtc('2026-12-15T12:34:56')).toBe('2026-12-15T12:34:56')
  })

  it('shows UTC+3 wall time in the input and converts it back to the same instant', () => {
    nodeEnv.TZ = 'Europe/Moscow' // UTC+3 in December
    const input = utcToLocalInput('2026-12-15T12:00:00')
    expect(input).toBe('2026-12-15T15:00')
    expect(localInputToUtc(input)).toBe('2026-12-15T12:00:00')
  })

  it('keeps seconds in UTC+3, including across midnight', () => {
    nodeEnv.TZ = 'Europe/Moscow'
    const input = utcToLocalInput('2026-12-15T23:45:10')
    expect(input).toBe('2026-12-16T02:45:10')
    expect(localInputToUtc(input)).toBe('2026-12-15T23:45:10')
  })

  it('drops sub-second digits for display while keeping second precision on round-trip', () => {
    nodeEnv.TZ = 'Europe/Moscow'
    const input = utcToLocalInput('2026-12-15T12:34:56.113372')
    expect(input).toBe('2026-12-15T15:34:56')
    expect(localInputToUtc(input)).toBe('2026-12-15T12:34:56')
  })

  it('handles negative offsets (UTC-5) without drifting', () => {
    nodeEnv.TZ = 'America/New_York' // UTC-5 in December
    const input = utcToLocalInput('2026-12-15T12:00:00')
    expect(input).toBe('2026-12-15T07:00')
    expect(localInputToUtc(input)).toBe('2026-12-15T12:00:00')
  })

  it('accepts timestamps that already carry a Z suffix', () => {
    nodeEnv.TZ = 'Europe/Moscow'
    expect(utcToLocalInput('2026-12-15T12:00:00Z')).toBe('2026-12-15T15:00')
  })

  it('returns an empty string for missing or invalid values', () => {
    expect(utcToLocalInput(null)).toBe('')
    expect(utcToLocalInput(undefined)).toBe('')
    expect(utcToLocalInput('')).toBe('')
    expect(utcToLocalInput('not-a-date')).toBe('')
    expect(localInputToUtc('')).toBe('')
  })
})

describe('display formatting helpers', () => {
  beforeEach(() => {
    nodeEnv.TZ = 'UTC'
  })

  afterEach(() => {
    nodeEnv.TZ = originalTz
  })

  it('formats dates, labels, statuses and long text', () => {
    expect(formatDate(null)).toBe('Date not recorded')
    expect(formatDateTime(null)).toBe('Not recorded')
    expect(formatDate('2026-12-15')).toContain('2026')
    expect(formatDateTime('2026-12-15T12:00:00')).toContain('2026')
    expect(humanize('RESERVED_FOR_COLLECTION')).toBe('Reserved for handover')
    expect(humanize('PENDING')).toBe('Needs review')
    expect(humanize('SOME_NEW_STATE')).toBe('Some New State')
    expect(truncate('abcdef', 4)).toBe('abc…')
    expect(reportKindLabel('LOST')).toBe('Lost')
    expect(reportKindLabel('FOUND')).toBe('Found')
    expect(locationLabel('Main Library', false)).toBe('Main Library')
    expect(locationLabel(null, true)).toBe('Location not known')
    expect(locationLabel('Main Library', true)).toBe('Location not known')
    expect(locationLabel('   ', false)).toBe('Location not known')
    expect(humanize('TRANSFERRED')).toBe('Transferred')
    expect(humanize('COLLECTED')).toBe('Collected')
  })
})
