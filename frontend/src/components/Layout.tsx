import { History, Info, LayoutDashboard, Radar, ShieldCheck } from 'lucide-react';
import { NavLink, Outlet } from 'react-router';
import { ThemeToggle } from './ThemeToggle';

const NAV = [
  { to: '/', label: 'Dashboard', Icon: LayoutDashboard, end: true },
  { to: '/scans/new', label: 'New scan', Icon: Radar, end: false },
  { to: '/history', label: 'History', Icon: History, end: false },
  { to: '/about', label: 'About', Icon: Info, end: false },
] as const;

function navClass({ isActive }: { isActive: boolean }): string {
  const base =
    'flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-emerald-500';
  return isActive
    ? `${base} bg-emerald-500/10 text-emerald-700 dark:text-emerald-300`
    : `${base} text-slate-600 hover:bg-slate-100 hover:text-slate-900 dark:text-slate-400 dark:hover:bg-slate-800 dark:hover:text-white`;
}

/** App shell: a sidebar on wide screens, a top bar on small ones. */
export function Layout() {
  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 dark:bg-slate-950 dark:text-slate-100">
      <a
        href="#main"
        className="sr-only z-50 rounded bg-emerald-700 px-3 py-2 text-white focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      >
        Skip to content
      </a>
      <div className="lg:flex">
        <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/90 backdrop-blur lg:static lg:w-60 lg:shrink-0 lg:border-r lg:border-b-0 dark:border-slate-800 dark:bg-slate-950/90">
          <div className="flex items-center justify-between gap-2 px-4 py-3 lg:sticky lg:top-0 lg:h-screen lg:flex-col lg:items-stretch lg:gap-6 lg:py-6">
            <NavLink
              to="/"
              className="flex items-center gap-2 rounded-lg font-semibold focus-visible:outline-2 focus-visible:outline-emerald-500"
            >
              <ShieldCheck className="size-6 text-emerald-500" aria-hidden="true" />
              <span className="text-sm leading-tight">
                Web Vulnerability
                <br className="hidden lg:block" /> Scanner
              </span>
            </NavLink>
            <nav aria-label="Main" className="order-last w-full lg:order-none">
              <ul className="flex gap-1 overflow-x-auto lg:flex-col">
                {NAV.map(({ to, label, Icon, end }) => (
                  <li key={to}>
                    <NavLink to={to} end={end} className={navClass}>
                      <Icon className="size-4 shrink-0" aria-hidden="true" />
                      <span className="whitespace-nowrap">{label}</span>
                    </NavLink>
                  </li>
                ))}
              </ul>
            </nav>
            <div className="lg:mt-auto lg:flex lg:items-center lg:justify-between">
              <span className="hidden text-xs text-slate-500 dark:text-slate-400 lg:inline">Theme</span>
              <ThemeToggle />
            </div>
          </div>
        </header>
        <main
          id="main"
          tabIndex={-1}
          className="min-w-0 flex-1 px-4 py-6 focus:outline-none sm:px-6 lg:px-10 lg:py-8"
        >
          <div className="mx-auto max-w-7xl">
            <Outlet />
          </div>
        </main>
      </div>
    </div>
  );
}
