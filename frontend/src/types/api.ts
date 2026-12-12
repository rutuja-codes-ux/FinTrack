export type AccentColor = 'indigo' | 'emerald' | 'rose' | 'amber' | 'cyan' | 'violet';
export type ThemePreference = 'light' | 'dark' | 'amoled' | 'system';

export type AccountType = 'CASH' | 'BANK' | 'CARD' | 'UPI';
export type CategoryType = 'EXPENSE' | 'INCOME';
export type TransactionType = 'EXPENSE' | 'INCOME' | 'TRANSFER';
export type PaymentMethod = 'CASH' | 'BANK_TRANSFER' | 'CARD' | 'UPI' | 'OTHER';
export type RecurrenceFrequency = 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY';
export type GoalStatus = 'ACTIVE' | 'COMPLETED' | 'PAUSED';
export type NotificationType =
  | 'BUDGET_80'
  | 'BUDGET_100'
  | 'RECURRING_DUE'
  | 'UNUSUAL_SPEND'
  | 'GOAL_MILESTONE'
  | 'SYSTEM';

export interface UserProfile {
  id: string;
  email: string;
  fullName: string;
  defaultCurrency: string;
  themePreference: ThemePreference;
  accentColor: AccentColor;
  onboardingCompleted: boolean;
  monthlyBudgetLimit: number | null;
  isGuest?: boolean;
  guestExpiresAt?: string | null;
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserProfile;
}

export interface Account {
  id: string;
  name: string;
  type: AccountType;
  balance: number;
  convertedBalance: number;
  currency: string;
  color: string;
  icon: string;
  isDefault: boolean;
  archived: boolean;
  createdAt: string;
}

export interface AccountsSummary {
  accounts: Account[];
  totalBalance: number;
  currency: string;
}

export interface Category {
  id: string;
  name: string;
  type: CategoryType;
  icon: string;
  color: string;
  isDefault: boolean;
  createdAt: string;
}

export interface Transaction {
  id: string;
  accountId: string;
  accountName: string;
  destinationAccountId: string | null;
  destinationAccountName: string | null;
  categoryId: string | null;
  categoryName: string | null;
  categoryIcon: string | null;
  categoryColor: string | null;
  type: TransactionType;
  amount: number;
  currency: string;
  convertedAmount: number;
  paymentMethod: PaymentMethod;
  transactionDate: string;
  merchant: string | null;
  notes: string | null;
  tags: string[];
  receiptUrl: string | null;
  taxTag?: string | null;
  encrypted?: boolean;
  encryptedNote?: string | null;
  deleted: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface SafeToSpend {
  currency: string;
  monthlyIncome: number;
  fixedBillsRemaining: number;
  savingsAllocation: number;
  spentThisMonth: number;
  spentToday: number;
  daysLeftInMonth: number;
  dailySafeToSpend: number;
  dailyRemainingToday: number;
  todaySpendRatio: number;
  status: 'ON_TRACK' | 'WARNING' | 'EXCEEDED';
}

export interface ParsedTransactionDraft {
  type: TransactionType;
  amount: number;
  merchant: string | null;
  person: string | null;
  categoryId: string | null;
  categoryName: string | null;
  accountId: string | null;
  accountName: string | null;
  paymentMethod: PaymentMethod;
  transactionDate: string;
  notes: string | null;
  confidence: number;
  parserSource: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface Budget {
  id: string;
  categoryId: string | null;
  categoryName: string;
  categoryIcon: string;
  categoryColor: string;
  overall: boolean;
  month: number;
  year: number;
  amountLimit: number;
  spentAmount: number;
  remainingAmount: number;
  utilizationPercent: number;
  status: 'ON_TRACK' | 'WARNING' | 'EXCEEDED';
  alert80Sent: boolean;
  alert100Sent: boolean;
}

export interface SmartInsight {
  id: string;
  severity: 'positive' | 'warning' | 'danger';
  title: string;
  description: string;
  metric: string;
}

export interface DashboardSummary {
  currency: string;
  netBalance: number;
  monthlyIncome: number;
  monthlyExpense: number;
  monthlySavings: number;
  savingsRate: number;
  categoryBreakdown: {
    categoryId: string;
    categoryName: string;
    color: string;
    icon: string;
    amount: number;
    percentage: number;
  }[];
  monthlyTrend: {
    label: string;
    year: number;
    month: number;
    income: number;
    expense: number;
    savings: number;
  }[];
  budgetStatus: Budget[];
  recentTransactions: Transaction[];
  insights: SmartInsight[];
}

export interface SpendingAnalytics {
  currency: string;
  month: number;
  year: number;
  monthOverMonth: {
    currentIncome: number;
    previousIncome: number;
    incomeChangePercent: number;
    currentExpense: number;
    previousExpense: number;
    expenseChangePercent: number;
  };
  categoryComparisons: {
    categoryName: string;
    color: string;
    currentAmount: number;
    previousAmount: number;
    changePercent: number;
  }[];
  dailyHeatmap: {
    date: string;
    amount: number;
    transactionCount: number;
  }[];
  weekdayBreakdown: {
    day: string;
    amount: number;
  }[];
  categoryTrends: {
    categoryName: string;
    color: string;
    points: { label: string; amount: number }[];
  }[];
  monthEndForecast: {
    currentSpend: number;
    daysElapsed: number;
    daysInMonth: number;
    dailyAverage: number;
    projectedMonthEndSpend: number;
    overallBudgetLimit: number | null;
    projectedVariance: number | null;
  };
  smartInsights: SmartInsight[];
}

export interface RecurringRule {
  id: string;
  accountId: string;
  accountName: string;
  categoryId: string | null;
  categoryName: string | null;
  categoryColor: string;
  title: string;
  type: TransactionType;
  amount: number;
  currency: string;
  paymentMethod: PaymentMethod;
  frequency: RecurrenceFrequency;
  nextDueDate: string;
  endDate: string | null;
  lastExecutedDate: string | null;
  active: boolean;
  autoCreate: boolean;
  notes: string | null;
}

export interface Goal {
  id: string;
  name: string;
  targetAmount: number;
  currentAmount: number;
  remainingAmount: number;
  progressPercent: number;
  currency: string;
  targetDate: string;
  projectedCompletionDate: string;
  monthlyRequired: number;
  categoryLabel: string | null;
  color: string;
  icon: string;
  status: GoalStatus;
}

export interface AppNotification {
  id: string;
  type: NotificationType;
  title: string;
  message: string;
  read: boolean;
  referenceId: string | null;
  createdAt: string;
}

export interface SplitGroup {
  id: string;
  name: string;
  description: string | null;
  currency: string;
  members: string[];
  balances: { member: string; netBalance: number }[];
  totalSpent: number;
  suggestions?: { fromMember: string; toMember: string; amount: number; upiDeepLink: string }[];
  settlementHistory?: { fromMember: string; toMember: string; amount: number; upiId?: string; settledAt: string }[];
}

export interface SplitExpense {
  id: string;
  groupId: string;
  description: string;
  totalAmount: number;
  paidBy: string;
  expenseDate: string;
  splits: { member: string; amountOwed: number; settled: boolean }[];
  settled: boolean;
}

export interface CategorizationRule {
  id: string;
  keyword: string;
  categoryId: string;
  categoryName: string;
}

export interface CsvPreviewRow {
  rowIndex: number;
  date: string;
  description: string;
  amount: number;
  type: TransactionType;
  suggestedCategoryId: string;
  suggestedCategoryName: string;
}

export interface CurrencyInfo {
  code: string;
  symbol: string;
  name: string;
  rateFromUsd: number;
}

export type GlassPreset = 'subtle' | 'balanced' | 'crystal' | 'frosted' | 'custom';
export type GlassLightSource = 'pointer' | 'tilt' | 'fixed';
export type DynamicBgMode = 'off' | 'static' | 'animated' | 'budget_reactive';
export type WallpaperId = 'aurora' | 'sunset' | 'ocean' | 'forest' | 'midnight' | 'prism';
export type GlassCornerRadius = 'sharp' | 'rounded' | 'pill';
export type MotionMode = 'full' | 'reduced' | 'off';
export type PerformanceMode = 'auto' | 'high' | 'lite';

export interface LiquidGlassPreferences {
  liquidGlassEnabled: boolean;
  preset: GlassPreset;
  blurIntensity: number;
  opacity: number;
  refractionStrength: number;
  saturation: number;
  brightness: number;
  specularIntensity: number;
  lightSourceMode: GlassLightSource;
  fixedLightAngle: number;
  noiseEnabled: boolean;
  dynamicBgMode: DynamicBgMode;
  wallpaper: WallpaperId;
  accentColor: AccentColor;
  cornerRadius: GlassCornerRadius;
  theme: ThemePreference;
  motionMode: MotionMode;
  hapticsEnabled: boolean;
  performanceMode: PerformanceMode;
  reduceTransparency: boolean;
  highContrast: boolean;
  largerText: boolean;
  applyToReports: boolean;
}

export interface ReportMetadata {
  reportId: string;
  reportType: string;
  title: string;
  subtitle: string;
  userName: string;
  currency: string;
  periodLabel: string;
  startDate: string;
  endDate: string;
  generatedAt: string;
  methodology: string;
}

export interface ReportKpiCard {
  id: string;
  label: string;
  numericValue: number;
  formattedValue: string;
  deltaPercent: number | null;
  deltaDirection: 'UP' | 'DOWN' | 'FLAT';
  favorable: boolean;
  subtitle: string;
}

export interface ReportChartPoint {
  label: string;
  value: number;
  secondaryValue: number | null;
  targetValue: number | null;
  color: string;
  categoryId: string | null;
  drillFilter: string | null;
}

export interface ReportChartSeries {
  id: string;
  title: string;
  chartType: 'DONUT' | 'AREA' | 'BAR' | 'STACKED_BAR' | 'HEATMAP' | 'WATERFALL' | 'GAUGE';
  points: ReportChartPoint[];
}

export interface ReportTableRow {
  cells: string[];
  subtotalRow: boolean;
  drillFilter: string | null;
}

export interface ReportTable {
  id: string;
  title: string;
  columns: string[];
  rows: ReportTableRow[];
  totals: string[] | null;
}

export interface ReportTransactionSummary {
  id: string;
  date: string;
  merchant: string;
  categoryName: string;
  accountName: string;
  type: string;
  amount: number;
  currency: string;
}

export interface ReportMerchantSummary {
  merchant: string;
  transactionCount: number;
  totalAmount: number;
  averageTicket: number;
}

export interface ReportSection {
  id: string;
  title: string;
  insights: string[];
  charts: ReportChartSeries[];
  tables: ReportTable[];
}

export interface ReportResponse {
  metadata: ReportMetadata;
  kpis: ReportKpiCard[];
  plainEnglishInsights: string[];
  sections: ReportSection[];
  charts: ReportChartSeries[];
  tables: ReportTable[];
  observations: string[];
  topTransactions: ReportTransactionSummary[];
  topMerchants: ReportMerchantSummary[];
}

export interface ReportTemplateItem {
  id: string;
  name: string;
  description: string | null;
  reportType: string;
  config: Record<string, unknown>;
  favorite: boolean;
  lastGeneratedAt: string | null;
  updatedAt: string;
}

export interface ReportScheduleItem {
  id: string;
  templateId: string | null;
  title: string;
  reportType: string;
  frequency: 'WEEKLY' | 'MONTHLY';
  exportFormat: 'pdf' | 'xlsx' | 'csv';
  recipientEmail: string | null;
  nextRunDate: string;
  active: boolean;
  lastSentAt: string | null;
}

export type ScenarioType = 'BUDGET_CUT' | 'INCOME_BOOST' | 'LOAN_PREPAY';

export interface SimulateScenarioRequest {
  scenarioType: ScenarioType;
  categoryId?: string | null;
  goalId?: string | null;
  loanId?: string | null;
  cutPercent?: number;
  extraMonthlyAmount?: number;
  lumpSumAmount?: number;
  customName?: string;
}

export interface ScenarioSimulationResult {
  scenarioType: ScenarioType | string;
  currency: string;
  insufficientData: boolean;
  historyDays: number;
  missingDataMessage: string | null;
  isProjection: boolean;
  assumptions: string;
  beforeMonthlyValue: number;
  afterMonthlyValue: number;
  monthlyImpact: number;
  annualImpact: number;
  beforeMonths: number | null;
  afterMonths: number | null;
  monthsSaved: number | null;
  totalInterestSaved: number | null;
  plainEnglishSummary: string;
  targetCategoryId: string | null;
  suggestedCategoryBudgetLimit: number | null;
  targetGoalId: string | null;
}

export interface SavedScenarioItem {
  id: string;
  name: string;
  scenarioType: ScenarioType | string;
  config: SimulateScenarioRequest;
  result: ScenarioSimulationResult;
  updatedAt: string;
}
