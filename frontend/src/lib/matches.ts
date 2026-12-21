import type { MatchFactor } from '../types/api'

/** Show whole scores as integers and fractional scores with one decimal. */
export function formatScore(value: number | string): string {
  const score = Number(value)
  if (!Number.isFinite(score)) return '0'
  return Number.isInteger(score) ? score.toFixed(0) : score.toFixed(1)
}

/**
 * Pick the factors that contributed the most points, so compact match cards
 * show the strongest evidence (for example photo similarity or category)
 * instead of whichever factors happen to come first alphabetically.
 */
export function topFactors(factors: MatchFactor[], count = 3): MatchFactor[] {
  return [...factors]
    .sort((left, right) => Number(right.contributionPoints) - Number(left.contributionPoints))
    .slice(0, count)
}
