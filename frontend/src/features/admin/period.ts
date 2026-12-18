import type { Series, Unit } from '@/features/admin/api';
import { vietnamDate } from '@/features/admin/labels';

export interface Period {
  from: string;
  to: string;
}

export function defaultPeriod(days = 30): Period {
  return { from: vietnamDate(-(days - 1)), to: vietnamDate() };
}

/** Single-series series split by line, so each unit keeps its own scale. */
export function splitSeries(series: Series, keys: string[], title: string, unit: Unit): Series {
  return { ...series, title, unit, lines: series.lines.filter((line) => keys.includes(line.key)) };
}
