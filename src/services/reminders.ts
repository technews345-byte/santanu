import { Platform } from 'react-native';
import * as Notifications from 'expo-notifications';
import { addDays } from 'date-fns/addDays';
import { format } from 'date-fns/format';
import { isSameDay } from 'date-fns/isSameDay';
import { subDays } from 'date-fns/subDays';
import { Category, Transaction } from '../types';
import { ReminderSettings } from '../store/useReminderStore';
import { holidayOn } from '../utils/holidays';
import { reminderFor, reminderPool, SpendingFocus } from '../utils/messages';

/**
 * The evening reminder, scheduled on the phone itself: no server, no account,
 * and it works offline.
 *
 * Rather than one repeating alarm, each of the next two weeks gets its own
 * reminder, so each day can say something different and a day that already
 * has an entry can simply have its reminder taken away. Reopening the app, or
 * saving anything, rolls the fortnight forward.
 *
 * On by default. The phone still has to allow notifications: Spendly asks
 * once, shortly after it first opens, and Settings shows when they are off.
 */

const PREFIX = 'spendly-reminder-';
// Android fixes a channel's importance when it is first created, so raising
// it means a new channel; the old, quieter one is removed.
const CHANNEL = 'daily-reminders';
const OLD_CHANNELS = ['reminders'];
// Its own channel, so greetings can be silenced in the phone's settings alone.
const HOLIDAY_CHANNEL = 'holidays';
const DAYS_AHEAD = 14;
// Greetings don't depend on what was entered, so they are set further ahead:
// a festival still arrives when the app hasn't been opened for weeks.
const HOLIDAY_DAYS_AHEAD = 60;
const HOLIDAY_HOUR = 9;
/** Tapping a reminder opens the expense form. */
export const ADD_EXPENSE_ACTION = 'add-expense';

export const remindersSupported = Platform.OS === 'android' || Platform.OS === 'ios';

let configured = false;

/** How notifications behave while Spendly itself is open, and the channel
 *  Android files them under. Safe to call more than once. */
export async function configureNotifications(): Promise<void> {
  if (!remindersSupported || configured) return;
  configured = true;
  Notifications.setNotificationHandler({
    // With sound off, Android drops the pop-up banner as well, so a reminder
    // arriving while the app was open showed nowhere but the shade.
    handleNotification: async () => ({
      shouldShowBanner: true,
      shouldShowList: true,
      shouldPlaySound: true,
      shouldSetBadge: false,
    }),
  });
  if (Platform.OS === 'android') {
    // High importance: the reminder drops down over whatever is on screen,
    // with the phone's notification sound — a reminder nobody notices
    // reminds no one.
    await Notifications.setNotificationChannelAsync(CHANNEL, {
      name: 'Daily reminders',
      description: 'A nudge to note the day’s spending',
      importance: Notifications.AndroidImportance.HIGH,
      sound: 'default',
      enableVibrate: true,
      vibrationPattern: [0, 180, 120, 180],
      lockscreenVisibility: Notifications.AndroidNotificationVisibility.PUBLIC,
    }).catch(() => {});
    await Notifications.setNotificationChannelAsync(HOLIDAY_CHANNEL, {
      name: 'Holidays and Sundays',
      description: 'A morning greeting on festivals, holidays and Sundays',
      importance: Notifications.AndroidImportance.DEFAULT,
      sound: 'default',
    }).catch(() => {});
    for (const old of OLD_CHANNELS) await Notifications.deleteNotificationChannelAsync(old).catch(() => {});
  }
}

/** Whether notifications are allowed now, without asking. */
export async function notificationsAllowed(): Promise<boolean> {
  if (!remindersSupported) return false;
  return (await Notifications.getPermissionsAsync()).granted;
}

/** Whether notifications may be shown, asking once if the answer isn't known. */
export async function ensurePermission(): Promise<boolean> {
  if (!remindersSupported) return false;
  await configureNotifications();
  const current = await Notifications.getPermissionsAsync();
  if (current.granted) return true;
  if (!current.canAskAgain) return false;
  const asked = await Notifications.requestPermissionsAsync();
  return asked.granted;
}

/** Which kinds of spending this person actually does, from the last weeks. */
function spendingFocus(transactions: Transaction[], categories: Category[], now: Date): SpendingFocus {
  const since = subDays(now, 45).toISOString();
  const recent = transactions.filter((t) => t.type === 'expense' && t.date >= since);
  // Too little history to tell: assume the everyday kinds.
  if (recent.length < 5) return { groceries: true, shopping: true };
  const kind = (id?: string | null) => {
    const c = categories.find((x) => x.id === id);
    const icon = c?.icon.replace(/-outline$/, '');
    const name = c?.name.toLowerCase() ?? '';
    if (icon === 'cart' || name.includes('grocer')) return 'groceries';
    if (icon === 'bag' || name.includes('shopping')) return 'shopping';
    return null;
  };
  const kinds = new Set(recent.map((t) => kind(t.categoryId)));
  return { groceries: kinds.has('groceries'), shopping: kinds.has('shopping') };
}

let queue: Promise<void> = Promise.resolve();
// What is scheduled now, so an edit that changes nothing costs nothing.
let lastPlan: string | null = null;

/**
 * Brings the scheduled reminders in line with the settings and the data.
 * Calls are queued, so a burst of saves never leaves two fortnights behind.
 */
export function rescheduleReminders(
  settings: Pick<ReminderSettings, 'enabled' | 'hour' | 'minute' | 'language'>,
  transactions: Transaction[],
  categories: Category[]
): Promise<void> {
  if (!remindersSupported) return Promise.resolve();
  queue = queue.then(() => reschedule(settings, transactions, categories)).catch(() => {});
  return queue;
}

async function reschedule(
  settings: Pick<ReminderSettings, 'enabled' | 'hour' | 'minute' | 'language'>,
  transactions: Transaction[],
  categories: Category[]
): Promise<void> {
  const allowed = settings.enabled && (await Notifications.getPermissionsAsync()).granted;
  const plan = allowed ? planNotifications(settings, transactions, categories, new Date()) : [];
  const signature = JSON.stringify(plan);
  if (signature === lastPlan) return;
  // Unknown until every step below has finished.
  lastPlan = null;
  try {
    const scheduled = await Notifications.getAllScheduledNotificationsAsync();
    await Promise.all(
      scheduled
        .filter((n) => n.identifier.startsWith(PREFIX))
        .map((n) => Notifications.cancelScheduledNotificationAsync(n.identifier))
    );
  } catch {
    // A schedule that can't be read (left by an older version) is cleared
    // outright rather than blocking every future one. Spendly schedules
    // nothing else.
    await Notifications.cancelAllScheduledNotificationsAsync().catch(() => {});
  }
  if (plan.length > 0) await configureNotifications();
  for (const { identifier, channelId, at, title, body, action } of plan) {
    await Notifications.scheduleNotificationAsync({
      identifier,
      content: { title, body, data: action ? { action } : {} },
      trigger: { type: Notifications.SchedulableTriggerInputTypes.DATE, date: at, channelId },
    });
  }
  lastPlan = signature;
}

type Planned = { identifier: string; channelId: string; at: Date; title: string; body: string; action?: string };

/** Every notification that should be waiting on the phone, as of `now`. */
export function planNotifications(
  settings: Pick<ReminderSettings, 'hour' | 'minute' | 'language'>,
  transactions: Transaction[],
  categories: Category[],
  now: Date
): Planned[] {
  const plan: Planned[] = [];
  const pool = reminderPool(settings.language, spendingFocus(transactions, categories, now));
  // Anything entered today counts: the point is the habit, not the kind.
  const trackedToday = transactions.some((t) => isSameDay(new Date(t.date), now));

  for (let d = 0; d < DAYS_AHEAD; d++) {
    const day = addDays(now, d);
    const at = new Date(day.getFullYear(), day.getMonth(), day.getDate(), settings.hour, settings.minute, 0, 0);
    if (at <= now) continue;
    if (d === 0 && trackedToday) continue;
    const dayNumber = Math.floor((at.getTime() - at.getTimezoneOffset() * 60000) / 86400000);
    plan.push({
      identifier: PREFIX + format(at, 'yyyy-MM-dd'),
      channelId: CHANNEL,
      at,
      title: 'Raahi',
      body: reminderFor(dayNumber, pool),
      action: ADD_EXPENSE_ACTION,
    });
  }

  for (let d = 0; d < HOLIDAY_DAYS_AHEAD; d++) {
    const day = addDays(now, d);
    const at = new Date(day.getFullYear(), day.getMonth(), day.getDate(), HOLIDAY_HOUR, 0, 0, 0);
    const holiday = holidayOn(day);
    if (!holiday || at <= now) continue;
    plan.push({ identifier: `${PREFIX}holiday-${format(at, 'yyyy-MM-dd')}`, channelId: HOLIDAY_CHANNEL, at, title: holiday.title, body: holiday.body });
  }
  return plan;
}

/** Calls back when a reminder is tapped, including the one that opened the app. */
export function onReminderTapped(handler: () => void): () => void {
  if (!remindersSupported) return () => {};
  const handle = (response: Notifications.NotificationResponse | null) => {
    if (response?.notification.request.content.data?.action !== ADD_EXPENSE_ACTION) return;
    // Handled once: without clearing, every later launch would reopen it.
    Notifications.clearLastNotificationResponse();
    handler();
  };
  handle(Notifications.getLastNotificationResponse());
  const sub = Notifications.addNotificationResponseReceivedListener(handle);
  return () => sub.remove();
}
