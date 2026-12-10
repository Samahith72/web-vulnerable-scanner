import { describe, expect, it } from 'vitest';
import { completedScan, runningScan, summaryOf } from '../test/fixtures';
import { dashboardStats } from './stats';

describe('dashboardStats', () => {
  it('is empty for no scans', () => {
    expect(dashboardStats([])).toMatchObject({
      scansRun: 0,
      totalFindings: 0,
      highFindings: 0,
      avgDurationMillis: null,
      latestFinished: null,
      finishedChronological: [],
    });
  });

  it('averages only finished scans and orders the trend oldest first', () => {
    const newest = summaryOf(runningScan({ id: 'c' }));
    const middle = summaryOf(completedScan({ id: 'b', durationMillis: 6000 }));
    const oldest = summaryOf(completedScan({ id: 'a', durationMillis: 2000 }));

    const stats = dashboardStats([newest, middle, oldest]);

    expect(stats.scansRun).toBe(3);
    expect(stats.avgDurationMillis).toBe(4000);
    expect(stats.highFindings).toBe(3);
    expect(stats.latestFinished?.id).toBe('b');
    expect(stats.finishedChronological.map((s) => s.id)).toEqual(['a', 'b']);
  });
});
