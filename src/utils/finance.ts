import { startOfDay } from 'date-fns/startOfDay';
import { endOfDay } from 'date-fns/endOfDay';
import { startOfWeek } from 'date-fns/startOfWeek';
import { endOfWeek } from 'date-fns/endOfWeek';
import { startOfMonth } from 'date-fns/startOfMonth';
import { endOfMonth } from 'date-fns/endOfMonth';
import { startOfYear } from 'date-fns/startOfYear';
import { endOfYear } from 'date-fns/endOfYear';
import { subMonths } from 'date-fns/subMonths';
import { format } from 'date-fns/format';
import { Account, Budget, PeriodKey, Transaction } from '../types';

export const DEFAULT_CURRENCY = 'INR';

const formatters = new Map<string, Intl.NumberFormat>();

/** Building a formatter costs far more than using one, and every amount on screen needs one. */
export function currencyFormatter(currency: string, digits: number): Intl.NumberFormat {
  const key = `${currency}:${digits}`;
  let formatter = formatters.get(key);
  if (!formatter) {
    formatter = new Intl.NumberFormat('en-IN', {
      style: 'currency',
      currency,
      minimumFractionDigits: digits,
      maximumFractionDigits: digits,
    });
    formatters.set(key, formatter);
  }
  return formatter;
}

export function formatCurrency(amount: number, currency: string = DEFAULT_CURRENCY): string {
  try {
    return currencyFormatter(currency, 2).format(amount);
  } catch {
    return `${amount.toFixed(2)} ${currency}`;
  }
}

export function periodInterval(period: PeriodKey, anchor: Date = new Date()) {
  switch (period) {
    case 'day':
      return { start: startOfDay(anchor), end: endOfDay(anchor) };
    case 'week':
      return { start: startOfWeek(anchor, { weekStartsOn: 1 }), end: endOfWeek(anchor, { weekStartsOn: 1 }) };
    case 'year':
      return { start: startOfYear(anchor), end: endOfYear(anchor) };
    case 'month':
    default:
      return { start: startOfMonth(anchor), end: endOfMonth(anchor) };
  }
}

export function transactionsInRange(transactions: Transaction[], start: Date, end: Date): Transaction[] {
  // Dates are stored as UTC ISO strings, which sort as text in time order.
  // Parsing each one instead made every total on Home wait on thousands of dates.
  const from = start.toISOString();
  const to = end.toISOString();
  return transactions.filter((t) => t.date >= from && t.date <= to);
}

export function accountBalance(account: Account, transactions: Transaction[]): number {
  let balance = account.initialBalance;
  for (const t of transactions) {
    if (t.type === 'income' && t.accountId === account.id) balance += t.amount;
    else if ((t.type === 'expense' || t.type === 'investment') && t.accountId === account.id) balance -= t.amount;
    else if (t.type === 'transfer') {
      if (t.accountId === account.id) balance -= t.amount;
      if (t.toAccountId === account.id) balance += t.amount;
    }
  }
  return balance;
}

export function totalBalance(accounts: Account[], transactions: Transaction[]): number {
  return accounts.reduce((sum, a) => sum + accountBalance(a, transactions), 0);
}

export function summarize(transactions: Transaction[]) {
  let income = 0;
  let expense = 0;
  let investment = 0;
  for (const t of transactions) {
    if (t.type === 'income') income += t.amount;
    else if (t.type === 'expense') expense += t.amount;
    else if (t.type === 'investment') investment += t.amount;
  }
  // Investing moves money out of the account without being spending, so it is
  // kept out of `expense` but still leaves the net that stays in the accounts.
  return { income, expense, investment, net: income - expense - investment };
}

export function groupByRelativeDate(transactions: Transaction[]): { title: string; data: Transaction[] }[] {
  const today = startOfDay(new Date());
  const yesterday = new Date(today);
  yesterday.setDate(yesterday.getDate() - 1);

  // Keyed by the start of the day, so each day's title is written once.
  const groups = new Map<number, Transaction[]>();
  for (const t of transactions) {
    const key = new Date(t.date).setHours(0, 0, 0, 0);
    const group = groups.get(key);
    if (group) group.push(t);
    else groups.set(key, [t]);
  }
  return Array.from(groups.entries()).map(([key, data]) => ({
    title: key === today.getTime() ? 'Today' : key === yesterday.getTime() ? 'Yesterday' : format(key, 'MMMM d, yyyy'),
    data,
  }));
}

export function monthKeyFor(date: Date = new Date()): string {
  return format(date, 'yyyy-MM');
}

export function last6MonthKeys(anchor: Date = new Date()): string[] {
  const keys: string[] = [];
  for (let i = 5; i >= 0; i--) {
    keys.push(monthKeyFor(subMonths(anchor, i)));
  }
  return keys;
}

export function daysRemainingInMonth(anchor: Date = new Date()): number {
  const end = endOfMonth(anchor);
  const diff = Math.ceil((end.getTime() - anchor.getTime()) / (1000 * 60 * 60 * 24));
  return Math.max(diff, 1);
}

export const RECURRING_BUDGET_KEY = 'recurring';

export function effectiveBudgetFor(budgets: Budget[], categoryId: string, monthKey: string): Budget | undefined {
  return (
    budgets.find((b) => b.categoryId === categoryId && b.monthKey === monthKey) ??
    budgets.find((b) => b.categoryId === categoryId && b.monthKey === RECURRING_BUDGET_KEY && b.isRecurring)
  );
}
