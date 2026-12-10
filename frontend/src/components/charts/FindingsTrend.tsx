import { CartesianGrid, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import type { ScanSummary } from '../../api/types';
import { formatTime } from '../../lib/format';
import { SEVERITY_COLORS } from '../../lib/severity';
import { useChartTheme } from './useChartTheme';

/** Findings per finished scan, oldest to newest. */
export function FindingsTrend({ scans }: { scans: ScanSummary[] }) {
  const theme = useChartTheme();
  const data = scans.map((s, i) => ({
    label: `#${i + 1}`,
    time: formatTime(s.finishedAt),
    target: s.targetName,
    total: s.totalFindings,
    high: s.severityCounts.high,
  }));
  return (
    <figure>
      <div className="h-56" aria-hidden="true">
        <ResponsiveContainer width="100%" height="100%">
          <LineChart
            accessibilityLayer={false}
            tabIndex={-1}
            data={data}
            margin={{ left: -16, right: 16, top: 8 }}
          >
            <CartesianGrid stroke={theme.grid} vertical={false} />
            <XAxis dataKey="label" stroke={theme.axis} fontSize={12} />
            <YAxis allowDecimals={false} stroke={theme.axis} fontSize={12} />
            <Tooltip
              contentStyle={{
                background: theme.tooltipBg,
                borderColor: theme.tooltipBorder,
                borderRadius: 8,
              }}
              labelFormatter={(_, payload) => {
                const first = payload[0]?.payload as { target?: string; time?: string } | undefined;
                return first ? `${first.target ?? ''} at ${first.time ?? ''}` : '';
              }}
            />
            <Line
              type="monotone"
              dataKey="total"
              name="All findings"
              stroke={theme.accent}
              strokeWidth={2}
              dot
              isAnimationActive={false}
            />
            <Line
              type="monotone"
              dataKey="high"
              name="High"
              stroke={SEVERITY_COLORS.High}
              strokeWidth={2}
              dot
              isAnimationActive={false}
            />
          </LineChart>
        </ResponsiveContainer>
      </div>
      <table className="sr-only">
        <caption>Findings per scan since last restart</caption>
        <thead>
          <tr>
            <th scope="col">Scan</th>
            <th scope="col">Target</th>
            <th scope="col">Findings</th>
            <th scope="col">High</th>
          </tr>
        </thead>
        <tbody>
          {data.map((d) => (
            <tr key={d.label}>
              <td>{`${d.label} (${d.time})`}</td>
              <td>{d.target}</td>
              <td>{d.total}</td>
              <td>{d.high}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  );
}
