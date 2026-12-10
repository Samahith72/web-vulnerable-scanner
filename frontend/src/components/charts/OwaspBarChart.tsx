import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import type { OwaspCount } from '../../api/types';
import { owaspShortId } from '../../lib/owasp';
import { useChartTheme } from './useChartTheme';

/** Findings per OWASP category, with an equivalent table for screen readers. */
export function OwaspBarChart({ counts }: { counts: OwaspCount[] }) {
  const theme = useChartTheme();
  const data = counts.map((c) => ({ id: owaspShortId(c.id), name: c.name, count: c.count }));
  return (
    <figure>
      <div className="h-56" aria-hidden="true">
        <ResponsiveContainer width="100%" height="100%">
          <BarChart
            accessibilityLayer={false}
            tabIndex={-1}
            data={data}
            layout="vertical"
            margin={{ left: 8, right: 16 }}
          >
            <CartesianGrid horizontal={false} stroke={theme.grid} />
            <XAxis type="number" allowDecimals={false} stroke={theme.axis} fontSize={12} />
            <YAxis type="category" dataKey="id" stroke={theme.axis} fontSize={12} width={40} />
            <Tooltip
              cursor={{ fill: theme.grid }}
              contentStyle={{
                background: theme.tooltipBg,
                borderColor: theme.tooltipBorder,
                borderRadius: 8,
              }}
              labelFormatter={(_, payload) => {
                const first = payload[0]?.payload as { name?: string } | undefined;
                return first?.name ?? '';
              }}
            />
            <Bar
              dataKey="count"
              name="Findings"
              fill={theme.accent}
              radius={[0, 4, 4, 0]}
              isAnimationActive={false}
            />
          </BarChart>
        </ResponsiveContainer>
      </div>
      <table className="sr-only">
        <caption>Findings by OWASP category</caption>
        <thead>
          <tr>
            <th scope="col">Category</th>
            <th scope="col">Findings</th>
          </tr>
        </thead>
        <tbody>
          {counts.map((c) => (
            <tr key={c.id}>
              <td>{`${c.id} ${c.name}`}</td>
              <td>{c.count}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  );
}
