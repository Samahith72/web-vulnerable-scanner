import { describe, expect, it } from 'vitest';
import { formatCompactDateTime, formatDuration, formatRelative, formatSeconds, shortId } from './format';

describe('format', () => {
  it('formats durations at each scale', () => {
    expect(formatDuration(null)).toBe('—');
    expect(formatDuration(850)).toBe('850 ms');
    expect(formatDuration(12_400)).toBe('12.4 s');
    expect(formatDuration(185_000)).toBe('3m 05s');
  });

  it('formats retry-after seconds', () => {
    expect(formatSeconds(45)).toBe('45s');
    expect(formatSeconds(591)).toBe('9m 51s');
    expect(formatSeconds(3725)).toBe('1h 2m');
    expect(formatSeconds(-3)).toBe('0s');
  });

  it('formats relative times', () => {
    const now = Date.parse('2026-12-10T12:00:00Z');
    expect(formatRelative('2026-12-10T11:59:50Z', now)).toBe('just now');
    expect(formatRelative('2026-12-10T11:55:00Z', now)).toBe('5 min ago');
    expect(formatRelative('2026-12-10T10:00:00Z', now)).toBe('2 h ago');
    expect(formatRelative(null, now)).toBe('—');
  });

  it('formats compact date-times without the year', () => {
    expect(formatCompactDateTime('2026-12-10T16:55:43Z', 'en-US', 'UTC')).toBe('Dec 10, 16:55:43');
    expect(formatCompactDateTime('2026-12-10T04:05:06Z', 'en-US', 'UTC')).toBe('Dec 10, 04:05:06');
    expect(formatCompactDateTime(null)).toBe('—');
  });

  it('shortens scan ids', () => {
    expect(shortId('3f2a9c1e-0000-4000-8000-000000000001')).toBe('3f2a9c1e');
  });
});
