import { describe, expect, it } from 'vitest'
import { formatScore, topFactors } from '../lib/matches'
import type { MatchFactor } from '../types/api'

function factor(code: string, points: number): MatchFactor {
  return {
    factorCode: code,
    displayName: code,
    contributionPoints: points,
    explanationCode: `${code}_CODE`,
    explanation: `${code} explanation`,
  }
}

describe('formatScore', () => {
  it('shows whole scores as integers and fractional scores with one decimal', () => {
    expect(formatScore(75)).toBe('75')
    expect(formatScore('62.5')).toBe('62.5')
    expect(formatScore(45.25)).toBe('45.3')
    expect(formatScore(Number.NaN)).toBe('0')
  })
})

describe('topFactors', () => {
  it('returns the strongest factors first instead of the alphabetical first three', () => {
    const factors = [
      factor('CATEGORY', 15),
      factor('CHARACTERISTICS', 10),
      factor('DATE', 5),
      factor('DESCRIPTION', 0),
      factor('IMAGE', 30),
      factor('LOCATION', 5),
      factor('NAME', 15.5),
    ]
    expect(topFactors(factors).map((entry) => entry.factorCode)).toEqual(['IMAGE', 'NAME', 'CATEGORY'])
    expect(topFactors(factors, 2).map((entry) => entry.factorCode)).toEqual(['IMAGE', 'NAME'])
  })

  it('does not mutate the original factor list', () => {
    const factors = [factor('DATE', 5), factor('IMAGE', 30)]
    topFactors(factors)
    expect(factors.map((entry) => entry.factorCode)).toEqual(['DATE', 'IMAGE'])
  })

  it('returns an empty list for no factors', () => {
    expect(topFactors([])).toEqual([])
  })
})
