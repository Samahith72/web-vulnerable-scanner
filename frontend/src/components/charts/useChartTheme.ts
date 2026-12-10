import { useTheme } from '../../hooks/useTheme';

/** Axis and grid colours that suit the current theme. */
export function useChartTheme() {
  const { theme } = useTheme();
  return theme === 'dark'
    ? { axis: '#94a3b8', grid: '#1e293b', accent: '#10b981', tooltipBg: '#0f172a', tooltipBorder: '#334155' }
    : { axis: '#64748b', grid: '#e2e8f0', accent: '#059669', tooltipBg: '#ffffff', tooltipBorder: '#cbd5e1' };
}
