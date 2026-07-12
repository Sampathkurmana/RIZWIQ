import { useApp } from '../contexts/AppContext'

// Theme-aware colors for Recharts (axes, grid, tooltip) so charts adapt to dark mode.
export function useChartTheme() {
  const { theme } = useApp()
  const isHacker = theme === 'hacker'
  const isDark = theme === 'dark' || theme === 'cyber' || theme === 'hacker'
  
  return {
    dark: isDark,
    grid: isHacker ? 'rgba(0, 255, 102, 0.08)' : (isDark ? '#27314a' : '#e2e8f0'),
    axis: isHacker ? '#00cc52' : (isDark ? '#64748b' : '#94a3b8'),
    text: isHacker ? '#00ff66' : (isDark ? '#cbd5e1' : '#475569'),
    tooltip: {
      backgroundColor: isHacker ? '#000000' : (isDark ? '#1e2433' : '#ffffff'),
      border: `1px solid ${isHacker ? 'rgba(0, 255, 102, 0.3)' : (isDark ? '#374053' : '#e2e8f0')}`,
      borderRadius: 12,
      fontSize: 12,
      boxShadow: '0 4px 16px -4px rgba(16,24,40,0.12)',
      color: isHacker ? '#00ff66' : (isDark ? '#e2e8f0' : '#0f172a'),
    },
    tickStyle: { fill: isHacker ? '#00cc52' : (isDark ? '#94a3b8' : '#64748b'), fontSize: 12 },
  }
}

export default useChartTheme
