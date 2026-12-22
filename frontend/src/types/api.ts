export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export interface AuthUser {
  userId: number
  email: string
  displayName: string
  universityId: string | null
  affiliationType: 'STUDENT' | 'TEACHER' | 'STAFF' | 'OTHER' | string
  department: string | null
  affiliationStatus: 'UNVERIFIED' | 'PENDING' | 'VERIFIED' | 'REJECTED' | string
  verificationNote: string | null
  verifiedBy: number | null
  verifiedAt: string | null
  accountStatus: string
  roles: string[]
}

export type ReportImageOrigin = 'USER_UPLOAD' | 'DEFAULT' | 'NONE'

export interface ReportImage {
  imageId: number
  mediaType: string
  sizeBytes: number
  altText: string | null
  uploadedAt: string
  imageOrigin?: 'USER_UPLOAD' | 'DEFAULT'
}

export interface AdminAccount {
  userId: number
  email: string
  displayName: string
  universityId: string | null
  affiliationType: string
  department: string | null
  affiliationStatus: string
  verificationNote: string | null
  verifiedBy: number | null
  verifiedAt: string | null
  accountStatus: string
  roles: string[]
  createdAt: string
}

export interface CategoryOption {
  categoryId: number
  code: string
  displayName: string
}

export interface LocationOption {
  locationId: number
  code: string
  displayName: string
}

export interface CategoryAdmin extends CategoryOption {
  active: boolean
}

export interface CampusLocationAdmin {
  locationId: number
  code: string
  displayName: string
  buildingName: string | null
  verificationStatus: 'VERIFIED' | 'UNVERIFIED' | 'PENDING' | string
  notes: string | null
  active: boolean
}

export interface StorageLocationAdmin {
  storageLocationId: number
  code: string
  displayName: string
  campusLocationId: number | null
  active: boolean
}

export interface StorageArrangementOption {
  arrangementId: number
  code: string
  displayName: string
  instructions: string | null
  requiresCustodian: boolean
  reporterMayBeCustodian: boolean
  requiresStorageLocation: boolean
}

export interface StorageLocationOption {
  storageLocationId: number
  code: string
  displayName: string
  campusLocationId: number | null
}

export interface PublicItem {
  reportId: number
  reportKind: 'LOST' | 'FOUND'
  categoryCode: string
  categoryName: string
  title: string
  publicDescription: string
  occurredAt: string | null
  eventLocationDescription: string | null
  eventLocationUnknown?: boolean
  publicationStatus: string
  foundItemStatus: string | null
  recoveryStatus: string | null
  valuable: boolean
  images: ReportImage[]
  imageOrigin?: ReportImageOrigin
  defaultImageKey?: string | null
}

export interface OwnedReport {
  reportId: number
  reportKind: 'LOST' | 'FOUND'
  categoryId: number
  categoryCode?: string
  title: string
  publicDescription: string
  occurredAt: string | null
  eventLocationId: number | null
  eventLocationDescription: string | null
  eventLocationUnknown?: boolean
  publicationStatus: string
  privateIdentifiers: string | null
  recoveryStatus: string | null
  foundItemStatus: string | null
  storageArrangementCode: string | null
  storageLocationId?: number | null
  valuable: boolean
  images: ReportImage[]
  imageOrigin?: ReportImageOrigin
  defaultImageKey?: string | null
}

export interface ClaimSummary {
  claimId: number
  foundReportId: number
  reportTitle: string
  status: string
  createdAt: string
  updatedAt: string
}

export interface ClaimStatusHistory {
  historyId: number
  fromStatus: string | null
  toStatus: string
  changedBy: number | null
  decisionReason: string | null
  changedAt: string
}

export interface ClaimantResponseEntry {
  responseId: number
  responseText: string
  createdAt: string
}

export interface ClaimEvidence {
  evidenceId: number
  mediaType: string
  sizeBytes: number
  uploadedAt: string
}

export interface ClaimDeclaration {
  declarationId: number
  claimId: number
  claimantId: number
  claimantDisplayName: string
  declarationVersion: string
  declarationText: string
  typedSignature: string
  acceptedAt: string
}

export interface ClaimDeclarationTemplate {
  version: string
  title: string
  paragraphs: string[]
  text: string
}

export interface ClaimDetails extends ClaimSummary {
  claimantId: number
  claimantDisplayName: string
  privateSubmission: string
  statusHistory: ClaimStatusHistory[]
  claimantResponses: ClaimantResponseEntry[]
  evidence: ClaimEvidence[]
  declaration: ClaimDeclaration | null
}

export interface MatchReportPreview {
  reportId: number
  reportKind: 'LOST' | 'FOUND'
  categoryCode: string
  categoryName: string
  title: string
  publicDescription: string
  occurredAt: string | null
  eventLocationDescription: string | null
  foundItemStatus: string | null
  eventLocationUnknown?: boolean
}

export interface MatchFactor {
  factorCode: string
  displayName: string
  contributionPoints: number
  explanationCode: string
  explanation: string
}

export interface UserMatch {
  suggestionId: number
  ownReportId: number
  otherReport: MatchReportPreview
  score: number
  strength: 'POTENTIAL' | 'STRONG' | string
  reviewStatus: string
  createdAt: string
  factors: MatchFactor[]
}

export interface HandoverSummary {
  handoverId: number
  foundReportId: number
  claimId: number
  reportTitle: string
  outcome: string
  scheduledAt: string
  completedAt: string | null
  collectionInstructions: string | null
  createdAt: string
}

export interface HandoverHistory {
  historyId: number
  fromOutcome: string | null
  toOutcome: string
  changedBy: number
  reason: string
  changedAt: string
}

export interface HandoverDetails extends HandoverSummary {
  claimantId: number
  claimantDisplayName: string
  completionNotes: string | null
  recordedBy: number
  history: HandoverHistory[]
}

export interface NotificationItem {
  notificationId: number
  eventType: string
  title: string
  body: string
  reportId: number | null
  claimId: number | null
  suggestionId: number | null
  createdAt: string
  readAt: string | null
}

export interface NotificationUnreadCount {
  unreadCount: number
}

export interface NotificationReadAll {
  updated: number
}

export interface AnalyticsOverview {
  totalUsers: number
  publishedReports: number
  lostReports: number
  foundReports: number
  openClaims: number
  pendingClaims: number
  approvedClaims: number
  rejectedClaims: number
  scheduledHandovers: number
  completedHandovers: number
  availableFoundItems: number
  returnedFoundItems: number
  recoveredLostItems: number
  recoveryRatePercent: number
  averageRecoveryDays: number | null
}

export interface LocationReportCount {
  locationId: number | null
  locationCode: string
  locationName: string
  reportCount: number
}

export interface CategoryReportCount {
  categoryId: number
  categoryCode: string
  categoryName: string
  lostReports: number
  foundReports: number
  totalReports: number
}

export interface StatusCount {
  status: string
  count: number
}

export interface HandoverOutcomeCount {
  outcome: string
  count: number
}

export interface ActivityPoint {
  date: string
  reportsCreated: number
  claimsSubmitted: number
  handoversCompleted: number
  matchesCreated: number
}

export interface AuditLogEntry {
  auditId: number
  actorId: number | null
  actorDisplayName: string | null
  actionCode: string
  resourceType: string
  resourceId: number | null
  eventSummary: string | null
  occurredAt: string
}

export interface AdminClaimSummary {
  claimId: number
  foundReportId: number
  reportTitle: string
  claimantId: number
  claimantDisplayName: string
  status: string
  createdAt: string
  updatedAt: string
}

export interface AdminMatchSummary {
  suggestionId: number
  lostReportId: number
  lostTitle: string
  foundReportId: number
  foundTitle: string
  score: number
  strength: string
  reviewStatus: string
  createdAt: string
}

export interface AdminMatchDetails {
  suggestionId: number
  lostReport: MatchReportPreview
  foundReport: MatchReportPreview
  algorithmVersion: string
  score: number
  strength: string
  reviewStatus: string
  createdAt: string
  factors: MatchFactor[]
  reviewHistory: {
    historyId: number
    fromStatus: string | null
    toStatus: string
    changedBy: number
    reason: string
    changedAt: string
  }[]
}

export interface SafekeepingSettings {
  valuableGuidance: string
  contactInstructions: string
}

export interface SafekeepingDetails {
  foundReportId: number
  reportTitle: string
  publicationStatus: string
  foundItemStatus: string
  currentCustody: CustodyEvent | null
  custodyHistory: CustodyEvent[]
  availabilityHistory: {
    historyId: number
    fromState: string | null
    toState: string
    changedBy: number | null
    reason: string | null
    changedAt: string
  }[]
  activeClaimExists?: boolean
}

export interface CustodyEvent {
  custodyEventId: number
  eventType: string
  arrangementCode: string
  arrangementName: string
  storageLocationId: number | null
  storageLocationCode: string | null
  storageLocationName: string | null
  custodianUserId: number | null
  custodianDisplayName: string | null
  recordedBy: number
  notes: string | null
  occurredAt: string
  recordedAt: string
  arrangementId?: number
  previousArrangementId?: number | null
  previousArrangementCode?: string | null
  previousArrangementName?: string | null
  previousStorageLocationId?: number | null
  previousStorageLocationCode?: string | null
  previousStorageLocationName?: string | null
  previousCustodianUserId?: number | null
  previousCustodianDisplayName?: string | null
  recordedByName?: string | null
}

export interface ReviewCheck {
  code: string
  label: string
  severity: 'BLOCKER' | 'WARNING' | 'INFO' | string
  passed: boolean
  message: string
}

export interface ReviewUserSummary {
  userId: number
  displayName: string
  email: string
  universityId: string | null
  affiliationType: string
  department: string | null
  affiliationStatus: string
  accountStatus: string
  roles: string[]
}

export interface ReportStatusHistoryEntry {
  historyId: number
  fromStatus: string | null
  toStatus: string
  changedBy: number | null
  changedByName: string | null
  reason: string | null
  changedAt: string
}

export interface ReviewMatch {
  suggestionId: number
  lostReportId: number
  lostTitle: string
  foundReportId: number
  foundTitle: string
  score: number
  strength: string
  reviewStatus: string
  currentSnapshot: boolean
  createdAt: string
}

export interface ReportReviewContext {
  report: OwnedReport
  reporter: ReviewUserSummary | null
  categoryName: string | null
  locationName: string | null
  statusHistory: ReportStatusHistoryEntry[]
  safekeeping: SafekeepingDetails | null
  claims: AdminClaimSummary[]
  matches: ReviewMatch[]
  publishAllowed: boolean
  publishChecks: ReviewCheck[]
  blockers: string[]
  warnings: string[]
}

export interface ClaimReviewContext {
  claim: ClaimDetails
  claimant: ReviewUserSummary | null
  report: ReportReviewContext
  otherClaims: AdminClaimSummary[]
  decisionOpen: boolean
  approvalAllowed: boolean
  decisionChecks: ReviewCheck[]
  approvalBlockers: string[]
  warnings: string[]
}
