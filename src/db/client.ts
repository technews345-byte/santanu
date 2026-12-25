import * as SQLite from 'expo-sqlite';

let dbPromise: Promise<SQLite.SQLiteDatabase> | null = null;

const SCHEMA_SQL = `
PRAGMA journal_mode = WAL;

CREATE TABLE IF NOT EXISTS accounts (
  id TEXT PRIMARY KEY NOT NULL,
  name TEXT NOT NULL,
  type TEXT NOT NULL,
  color TEXT NOT NULL,
  icon TEXT NOT NULL,
  initialBalance REAL NOT NULL DEFAULT 0,
  currency TEXT NOT NULL DEFAULT 'INR',
  archived INTEGER NOT NULL DEFAULT 0,
  sortOrder INTEGER NOT NULL DEFAULT 0,
  createdAt TEXT NOT NULL,
  updatedAt TEXT,
  dirty INTEGER NOT NULL DEFAULT 1,
  deletedAt TEXT
);

CREATE TABLE IF NOT EXISTS categories (
  id TEXT PRIMARY KEY NOT NULL,
  name TEXT NOT NULL,
  type TEXT NOT NULL,
  color TEXT NOT NULL,
  icon TEXT NOT NULL,
  archived INTEGER NOT NULL DEFAULT 0,
  sortOrder INTEGER NOT NULL DEFAULT 0,
  createdAt TEXT,
  updatedAt TEXT,
  dirty INTEGER NOT NULL DEFAULT 1,
  deletedAt TEXT
);

CREATE TABLE IF NOT EXISTS transactions (
  id TEXT PRIMARY KEY NOT NULL,
  type TEXT NOT NULL,
  amount REAL NOT NULL,
  currency TEXT NOT NULL DEFAULT 'INR',
  accountId TEXT NOT NULL,
  toAccountId TEXT,
  categoryId TEXT,
  note TEXT NOT NULL DEFAULT '',
  date TEXT NOT NULL,
  attachments TEXT NOT NULL DEFAULT '[]',
  recurrence TEXT NOT NULL DEFAULT 'none',
  nextOccurrence TEXT,
  createdAt TEXT NOT NULL,
  updatedAt TEXT NOT NULL,
  dirty INTEGER NOT NULL DEFAULT 1,
  deletedAt TEXT
);

CREATE INDEX IF NOT EXISTS idx_transactions_date ON transactions(date);
CREATE INDEX IF NOT EXISTS idx_transactions_account ON transactions(accountId);
CREATE INDEX IF NOT EXISTS idx_transactions_category ON transactions(categoryId);

CREATE TABLE IF NOT EXISTS meta (
  key TEXT PRIMARY KEY NOT NULL,
  value TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS budgets (
  id TEXT PRIMARY KEY NOT NULL,
  categoryId TEXT NOT NULL,
  monthKey TEXT NOT NULL,
  amount REAL NOT NULL,
  isRecurring INTEGER NOT NULL DEFAULT 1,
  createdAt TEXT,
  updatedAt TEXT,
  dirty INTEGER NOT NULL DEFAULT 1,
  deletedAt TEXT,
  UNIQUE(categoryId, monthKey)
);
`;

const DEFAULT_ACCOUNTS = [
  { id: 'acc-cash', name: 'Cash', type: 'cash', color: '#10B981', icon: 'cash-outline', initialBalance: 0 },
  { id: 'acc-bank', name: 'Bank', type: 'checking', color: '#6366F1', icon: 'business-outline', initialBalance: 0 },
];

// Added after the first release. Each batch keeps its own migration key so it
// still reaches installs that already applied the earlier ones.
const ADDED_EXPENSE_CATEGORIES = [
  { id: 'cat-loan', name: 'Loan', color: '#0891B2', icon: 'business-outline' },
  { id: 'cat-emi', name: 'EMI', color: '#7E22CE', icon: 'card-outline' },
  { id: 'cat-insurance', name: 'Insurance', color: '#059669', icon: 'shield-checkmark-outline' },
];

const CREDIT_CARD_CATEGORY = [
  { id: 'cat-credit-card', name: 'Credit Card', color: '#E11D48', icon: 'card' },
];

const DEFAULT_EXPENSE_CATEGORIES = [
  { id: 'cat-food', name: 'Food & Dining', color: '#F97316', icon: 'restaurant-outline' },
  { id: 'cat-groceries', name: 'Groceries', color: '#84CC16', icon: 'cart-outline' },
  { id: 'cat-transport', name: 'Transport', color: '#0EA5E9', icon: 'car-outline' },
  { id: 'cat-fuel', name: 'Fuel', color: '#F59E0B', icon: 'flame-outline' },
  { id: 'cat-utilities', name: 'Utilities', color: '#6366F1', icon: 'flash-outline' },
  { id: 'cat-shopping', name: 'Shopping', color: '#EC4899', icon: 'bag-outline' },
  { id: 'cat-health', name: 'Health', color: '#F43F5E', icon: 'heart-outline' },
  { id: 'cat-entertainment', name: 'Entertainment', color: '#A855F7', icon: 'film-outline' },
  { id: 'cat-subscriptions', name: 'Subscriptions', color: '#14B8A6', icon: 'repeat-outline' },
  { id: 'cat-housing', name: 'Housing', color: '#3B82F6', icon: 'home-outline' },
  { id: 'cat-education', name: 'Education', color: '#D946EF', icon: 'school-outline' },
  ...ADDED_EXPENSE_CATEGORIES,
  ...CREDIT_CARD_CATEGORY,
  { id: 'cat-other-expense', name: 'Other', color: '#94A3B8', icon: 'ellipsis-horizontal-outline' },
];

const DEFAULT_INCOME_CATEGORIES = [
  { id: 'cat-salary', name: 'Salary', color: '#10B981', icon: 'cash-outline' },
  { id: 'cat-freelance', name: 'Freelance', color: '#0EA5E9', icon: 'laptop-outline' },
  { id: 'cat-investment', name: 'Returns', color: '#6366F1', icon: 'trending-up-outline' },
  { id: 'cat-gift', name: 'Gifts', color: '#EC4899', icon: 'gift-outline' },
  { id: 'cat-other-income', name: 'Other', color: '#94A3B8', icon: 'ellipsis-horizontal-outline' },
];

const DEFAULT_INVESTMENT_CATEGORIES = [
  { id: 'cat-inv-mutual', name: 'Mutual Funds', color: '#8B5CF6', icon: 'pie-chart-outline' },
  { id: 'cat-inv-stocks', name: 'Stocks', color: '#0EA5E9', icon: 'trending-up-outline' },
  { id: 'cat-inv-sip', name: 'SIP', color: '#14B8A6', icon: 'repeat-outline' },
  { id: 'cat-inv-gold', name: 'Gold', color: '#F59E0B', icon: 'diamond-outline' },
  { id: 'cat-inv-fd', name: 'Fixed Deposit', color: '#3B82F6', icon: 'lock-closed-outline' },
  { id: 'cat-inv-ppf', name: 'PPF / EPF', color: '#10B981', icon: 'shield-checkmark-outline' },
  { id: 'cat-inv-crypto', name: 'Crypto', color: '#F97316', icon: 'logo-bitcoin' },
  { id: 'cat-inv-property', name: 'Property', color: '#A855F7', icon: 'business-outline' },
  { id: 'cat-inv-other', name: 'Other', color: '#94A3B8', icon: 'ellipsis-horizontal-outline' },
];

// Defaults carry the oldest possible change time, not the moment they were
// written: sync keeps the newest copy, and a fresh install's untouched "Cash"
// must never win over the one its owner renamed or gave an opening balance.
const DEFAULTS_UPDATED_AT = '1970-01-01T00:00:00.000Z';

/** Fills in whichever defaults are missing. Runs inside the caller's transaction. */
export async function seedIfEmpty(db: SQLite.SQLiteDatabase) {
  await addSyncColumns(db);
  // Versions up to 1.0.4 could leave defaults with no change time, which the
  // cloud rejects, and with them every later backup.
  for (const table of ['accounts', 'categories']) {
    await db.runAsync(`UPDATE ${table} SET updatedAt = ? WHERE updatedAt IS NULL`, [DEFAULTS_UPDATED_AT]);
  }

  const accountCount = await db.getFirstAsync<{ count: number }>('SELECT COUNT(*) as count FROM accounts');
  if ((accountCount?.count ?? 0) === 0) {
    const now = new Date().toISOString();
    for (let i = 0; i < DEFAULT_ACCOUNTS.length; i++) {
      const a = DEFAULT_ACCOUNTS[i];
      await db.runAsync(
        `INSERT INTO accounts (id, name, type, color, icon, initialBalance, currency, archived, sortOrder, createdAt, updatedAt)
         VALUES (?, ?, ?, ?, ?, ?, 'INR', 0, ?, ?, ?)`,
        [a.id, a.name, a.type, a.color, a.icon, a.initialBalance, i, now, DEFAULTS_UPDATED_AT]
      );
    }
  }

  // Seeded per type rather than per table, so a type added in a later version
  // also reaches installs that already have categories.
  await seedCategoryType(db, 'expense', DEFAULT_EXPENSE_CATEGORIES);
  await seedCategoryType(db, 'income', DEFAULT_INCOME_CATEGORIES);
  await seedCategoryType(db, 'investment', DEFAULT_INVESTMENT_CATEGORIES);

  await addExpenseCategories(db, 'add-loan-emi-insurance', ADDED_EXPENSE_CATEGORIES);
  await addExpenseCategories(db, 'add-credit-card', CREDIT_CARD_CATEGORY);
  await moveOtherLast(db);
}

// Categories added after release are appended, which left the catch-all
// "Other" stranded mid-grid. It belongs at the end of its own type.
const OTHER_CATEGORY_IDS: Record<string, string> = {
  expense: 'cat-other-expense',
  income: 'cat-other-income',
  investment: 'cat-inv-other',
};

async function moveOtherLast(db: SQLite.SQLiteDatabase) {
  await runOnce(db, 'move-other-last', async () => {
    const now = new Date().toISOString();
    for (const [type, id] of Object.entries(OTHER_CATEGORY_IDS)) {
      const row = await db.getFirstAsync<{ max: number | null }>(
        'SELECT MAX(sortOrder) as max FROM categories WHERE type = ? AND id != ?',
        [type, id]
      );
      if (row?.max === null || row?.max === undefined) continue;
      // Already last (every fresh install): left alone, so it isn't stamped as an edit.
      await db.runAsync(
        'UPDATE categories SET sortOrder = ?, updatedAt = ?, dirty = 1 WHERE id = ? AND sortOrder <= ?',
        [row.max + 1, now, id, row.max]
      );
    }
  });
}

// Every syncable row carries when it last changed, whether it still needs
// pushing, and a tombstone instead of a hard delete — a removal has to travel
// to other devices, and a row that simply vanished cannot.
const SYNC_COLUMNS: Record<string, string[]> = {
  accounts: ['updatedAt TEXT', 'dirty INTEGER NOT NULL DEFAULT 1', 'deletedAt TEXT'],
  categories: ['createdAt TEXT', 'updatedAt TEXT', 'dirty INTEGER NOT NULL DEFAULT 1', 'deletedAt TEXT'],
  transactions: ['dirty INTEGER NOT NULL DEFAULT 1', 'deletedAt TEXT'],
  budgets: ['createdAt TEXT', 'updatedAt TEXT', 'dirty INTEGER NOT NULL DEFAULT 1', 'deletedAt TEXT'],
};

async function addSyncColumns(db: SQLite.SQLiteDatabase) {
  await runOnce(db, 'add-sync-columns', async () => {
    const now = new Date().toISOString();
    for (const [table, columns] of Object.entries(SYNC_COLUMNS)) {
      const existing = await db.getAllAsync<{ name: string }>(`PRAGMA table_info(${table})`);
      const present = new Set(existing.map((c) => c.name));
      for (const definition of columns) {
        const name = definition.split(' ')[0];
        if (present.has(name)) continue;
        await db.execAsync(`ALTER TABLE ${table} ADD COLUMN ${definition}`);
      }
      await db.runAsync(`UPDATE ${table} SET updatedAt = COALESCE(updatedAt, ?)`, [now]);
      await db.runAsync(`UPDATE ${table} SET createdAt = COALESCE(createdAt, ?)`, [now]);
    }
  });
}

async function addExpenseCategories(
  db: SQLite.SQLiteDatabase,
  key: string,
  categories: { id: string; name: string; color: string; icon: string }[]
) {
  await runOnce(db, key, async () => {
    const row = await db.getFirstAsync<{ max: number | null }>(
      `SELECT MAX(sortOrder) as max FROM categories WHERE type = 'expense'`
    );
    let order = (row?.max ?? -1) + 1;
    for (const c of categories) {
      await db.runAsync(
        `INSERT OR IGNORE INTO categories (id, name, type, color, icon, archived, sortOrder, createdAt, updatedAt)
         VALUES (?, ?, 'expense', ?, ?, 0, ?, ?, ?)`,
        [c.id, c.name, c.color, c.icon, order++, new Date().toISOString(), DEFAULTS_UPDATED_AT]
      );
    }
  });
}

// Recorded so a migration never runs twice — otherwise a category the user
// deleted would reappear on the next launch.
async function runOnce(db: SQLite.SQLiteDatabase, key: string, migrate: () => Promise<void>) {
  const done = await db.getFirstAsync<{ value: string }>('SELECT value FROM meta WHERE key = ?', [key]);
  if (done) return;
  await migrate();
  await db.runAsync('INSERT OR REPLACE INTO meta (key, value) VALUES (?, ?)', [key, new Date().toISOString()]);
}

async function seedCategoryType(
  db: SQLite.SQLiteDatabase,
  type: string,
  defaults: { id: string; name: string; color: string; icon: string }[]
) {
  const existing = await db.getFirstAsync<{ count: number }>('SELECT COUNT(*) as count FROM categories WHERE type = ?', [
    type,
  ]);
  if ((existing?.count ?? 0) > 0) return;

  let order = 0;
  for (const c of defaults) {
    await db.runAsync(
      `INSERT INTO categories (id, name, type, color, icon, archived, sortOrder, createdAt, updatedAt)
       VALUES (?, ?, ?, ?, ?, 0, ?, ?, ?)`,
      [c.id, c.name, type, c.color, c.icon, order++, new Date().toISOString(), DEFAULTS_UPDATED_AT]
    );
  }
}

export function getDb(): Promise<SQLite.SQLiteDatabase> {
  if (!dbPromise) {
    dbPromise = (async () => {
      const db = await SQLite.openDatabaseAsync('expense_budget.db');
      await db.execAsync(SCHEMA_SQL);
      // All or nothing: interrupted halfway, a retry would see a partly
      // seeded table and skip what was missing.
      await db.withTransactionAsync(() => seedIfEmpty(db));
      return db;
    })();
    // A failed open must not be remembered: cached, it would fail every
    // later attempt — the Retry button included — until the app restarted.
    dbPromise.catch(() => {
      dbPromise = null;
    });
  }
  return dbPromise;
}
