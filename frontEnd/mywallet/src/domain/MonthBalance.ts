export interface MonthBalance {
    monthUuid: string;
    year: number;
    month: number;
    incomeTotal: number;
    receivedIncomeTotal: number;
    debitExpenseTotal: number;
    creditExpenseTotal: number;
    expenseTotal: number;
    investmentTotal: number;
    availableBalance: number;
    nextMonth: { year: number; month: number; projectedBalance: number };
}
