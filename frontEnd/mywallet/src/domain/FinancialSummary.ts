export interface FinancialTotals {
    grossIncome: number;
    expenses: number;
    investments: number;
    netIncome: number;
}

export interface FinancialSummary {
    monthUuid: string | null;
    year: number;
    month: number;
    completed: boolean;
    planned: FinancialTotals;
    actual: FinancialTotals;
    effective: FinancialTotals;
    categories: Record<string, { planned: FinancialTotals; actual: FinancialTotals }>;
}

export interface YearBalance {
    walletYearUuid: string;
    year: number;
    referenceMonth: string;
    months: FinancialSummary[];
    planned: FinancialTotals;
    estimated: FinancialTotals;
    completedActual: FinancialTotals;
}

export interface FinancialAnalysis {
    summary: string;
    alerts: { severity: 'INFO' | 'WARNING' | 'CRITICAL'; message: string }[];
    recommendations: { title: string; description: string }[];
    generatedAt: string;
    sourceFingerprint: string;
    cached: boolean;
}
