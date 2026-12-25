import { addDays } from 'date-fns/addDays';

/**
 * The days worth a greeting: Assamese festivals and observances, national
 * holidays, and Sundays.
 *
 * Everything is on the phone, so the greeting works offline. Festivals that
 * follow the moon or the solar calendar move every year and are listed by
 * year; past the last listed year only the fixed dates and Sundays remain,
 * so a wrong festival is never announced.
 */
export type Holiday = { name: string; title: string; body: string };

const day = (name: string, emoji: string, body: string): Holiday => ({ name, title: `It’s ${name} ${emoji}`, body });

/** The same date every year, by month and day. */
const FIXED: Record<string, Holiday> = {
  '01-01': day('New Year’s Day', '🎉', 'Happy New Year! A fresh page for your budget too.'),
  '01-17': day('Silpi Divas', '🎶', 'Remembering Rupkonwar Jyoti Prasad Agarwala.'),
  '01-23': day('Netaji Jayanti', '🇮🇳', 'Remembering Netaji Subhas Chandra Bose.'),
  '01-26': day('Republic Day', '🇮🇳', 'Happy Republic Day!'),
  '01-31': day('Me-Dam-Me-Phi', '🪔', 'Honouring the ancestors today.'),
  '04-21': day('Sati Sadhani Divas', '🌸', 'Remembering Sati Sadhani.'),
  '05-01': day('May Day', '🛠️', 'Happy May Day!'),
  '06-20': day('Rabha Divas', '🎨', 'Remembering Kalaguru Bishnu Prasad Rabha.'),
  '08-15': day('Independence Day', '🇮🇳', 'Happy Independence Day!'),
  '10-02': day('Gandhi Jayanti', '🕊️', 'Simple living, mindful spending.'),
  '11-24': day('Lachit Divas', '⚔️', 'Remembering Bir Lachit Borphukan.'),
  '12-02': day('Asom Divas', '🌿', 'Remembering Swargadeo Siu-Ka-Pha.'),
  '12-25': day('Christmas', '🎄', 'Merry Christmas! Enjoy the day with your loved ones.'),
};

/**
 * Dates that move, for 2027. Where the Assam government's holiday list and
 * the central one differ, Assam's is used. The two Eids are the expected
 * dates; the moon can shift them by a day.
 */
const MOVING: Record<string, Holiday> = {
  '2027-01-14': day('Uruka', '🔥', 'Bhogali Bihu begins tonight. Enjoy the bhoj!'),
  '2027-01-15': day('Magh Bihu', '🔥', 'Happy Bhogali Bihu! Enjoy the pitha and laru.'),
  '2027-02-11': day('Saraswati Puja', '📚', 'Happy Saraswati Puja!'),
  '2027-02-17': day('Ali-Aye-Ligang', '🌱', 'Happy Ali-Aye-Ligang!'),
  '2027-02-20': day('Bir Chilarai Divas', '⚔️', 'Remembering Bir Chilarai.'),
  '2027-03-06': day('Maha Shivratri', '🔱', 'Happy Maha Shivratri!'),
  '2027-03-10': day('Eid-ul-Fitr', '🌙', 'Eid Mubarak!'),
  '2027-03-22': day('Doul Utsav', '🎨', 'Happy Doul Utsav!'),
  '2027-03-23': day('Holi', '🎨', 'Happy Holi! Have a colourful day.'),
  '2027-03-26': day('Good Friday', '✝️', 'Wishing you a peaceful Good Friday.'),
  '2027-04-14': day('Bohag Bihu', '🥁', 'Happy Rongali Bihu!'),
  '2027-04-15': day('Assamese New Year', '🥁', 'Happy New Year and Rongali Bihu!'),
  '2027-05-17': day('Eid-ul-Adha', '🌙', 'Eid Mubarak!'),
  '2027-05-20': day('Buddha Purnima', '🪷', 'Happy Buddha Purnima!'),
  '2027-08-17': day('Raksha Bandhan', '🎀', 'Happy Raksha Bandhan!'),
  '2027-08-25': day('Janmashtami', '🦚', 'Happy Janmashtami!'),
  '2027-09-02': day('Sankardev Tithi', '🙏', 'The Tirubhav Tithi of Srimanta Sankardev.'),
  '2027-09-04': day('Ganesh Chaturthi', '🐘', 'Happy Ganesh Chaturthi!'),
  '2027-09-11': day('Karam Puja', '🌿', 'Happy Karam Puja!'),
  '2027-10-07': day('Durga Puja', '🌺', 'Happy Durga Puja! Enjoy the pandals.'),
  '2027-10-10': day('Vijaya Dashami', '🌼', 'Happy Vijaya Dashami, and Sankardev’s Janmotsav.'),
  '2027-10-18': day('Kati Bihu', '🪔', 'Happy Kongali Bihu! Light a saki tonight.'),
  '2027-10-28': day('Kali Puja', '🪔', 'Happy Kali Puja and Diwali!'),
  '2027-10-29': day('Diwali', '🪔', 'Happy Diwali! May it be bright and prosperous.'),
  '2027-11-04': day('Chhath Puja', '🌅', 'Happy Chhath Puja!'),
  '2027-11-14': day('Guru Nanak Jayanti', '🙏', 'Happy Gurpurab!'),
};

const SUNDAY = day('Sunday', '☀️', 'Relax, and take a minute to look back at the week’s spending.');

/** A festival or observance on that day, in the phone's own calendar. */
function festivalOn(date: Date): Holiday | null {
  const pad = (n: number) => String(n).padStart(2, '0');
  const monthDay = `${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
  return MOVING[`${date.getFullYear()}-${monthDay}`] ?? FIXED[monthDay] ?? null;
}

/** What a day is. A festival comes before a plain Sunday. */
export function holidayOn(date: Date): Holiday | null {
  return festivalOn(date) ?? (date.getDay() === 0 ? SUNDAY : null);
}

/** The next festival in the coming month; Sundays don't count. */
export function nextFestival(from: Date): { holiday: Holiday; date: Date } | null {
  for (let d = 1; d <= 30; d++) {
    const date = addDays(from, d);
    const holiday = festivalOn(date);
    if (holiday) return { holiday, date };
  }
  return null;
}
