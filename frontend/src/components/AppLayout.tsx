import { useEffect, useRef, useState } from 'react'
import { Link, NavLink, Outlet } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'

const sections = [
  { to: '/chart', label: 'Carta' },
  { to: '/transits', label: 'Tránsitos' },
  { to: '/readings', label: 'Lecturas' },
]

export function AppLayout() {
  const { session, logout } = useAuth()
  const [menuOpen, setMenuOpen] = useState(false)
  const menuButtonRef = useRef<HTMLButtonElement>(null)
  const mobileMenuRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!menuOpen) {
      return
    }

    function closeOnEscape(event: KeyboardEvent) {
      if (event.key !== 'Escape') {
        return
      }
      setMenuOpen(false)
      menuButtonRef.current?.focus()
    }

    function closeOnOutsidePointer(event: PointerEvent) {
      const target = event.target
      if (!(target instanceof Node)) {
        return
      }
      if (
        mobileMenuRef.current?.contains(target) ||
        menuButtonRef.current?.contains(target)
      ) {
        return
      }
      setMenuOpen(false)
    }

    document.addEventListener('keydown', closeOnEscape)
    document.addEventListener('pointerdown', closeOnOutsidePointer)
    return () => {
      document.removeEventListener('keydown', closeOnEscape)
      document.removeEventListener('pointerdown', closeOnOutsidePointer)
    }
  }, [menuOpen])

  return (
    <div className="app">
      <header className="topbar">
        <Link className="wordmark" to="/dashboard" viewTransition>
          Astro Natal AI
        </Link>

        <button
          ref={menuButtonRef}
          type="button"
          className="topbar__menu-button"
          aria-expanded={menuOpen}
          aria-controls="mobile-nav"
          aria-label={menuOpen ? 'Cerrar menú' : 'Abrir menú'}
          onClick={() => setMenuOpen((open) => !open)}
        >
          <svg
            className="topbar__menu-icon"
            viewBox="0 0 20 20"
            aria-hidden="true"
            focusable="false"
          >
            {menuOpen ? (
              <path d="M4 4l12 12M16 4 4 16" />
            ) : (
              <path d="M3 5h14M3 10h14M3 15h14" />
            )}
          </svg>
        </button>

        <nav className="topnav topbar__desktop" aria-label="Secciones">
          {sections.map((section) => (
            <NavLink
              key={section.to}
              to={section.to}
              viewTransition
              className={({ isActive }) =>
                isActive ? 'topnav__link topnav__link--active' : 'topnav__link'
              }
            >
              {section.label}
            </NavLink>
          ))}
        </nav>

        <div className="topbar__session topbar__desktop">
          <Link className="topbar__profile" to="/profile" viewTransition>
            {session?.user.nombre}
          </Link>
          <button type="button" className="text-button" onClick={logout}>
            Salir
          </button>
        </div>

        <div
          id="mobile-nav"
          ref={mobileMenuRef}
          className="topbar__mobile"
          data-open={menuOpen ? 'true' : undefined}
        >
          <nav className="topnav topnav--mobile" aria-label="Secciones móvil">
            {sections.map((section) => (
              <NavLink
                key={section.to}
                to={section.to}
                viewTransition
                className={({ isActive }) =>
                  isActive ? 'topnav__link topnav__link--active' : 'topnav__link'
                }
                onClick={() => setMenuOpen(false)}
              >
                {section.label}
              </NavLink>
            ))}
          </nav>

          <div className="topbar__mobile-session">
            <Link
              className="topbar__profile"
              to="/profile"
              viewTransition
              onClick={() => setMenuOpen(false)}
            >
              {session?.user.nombre}
            </Link>
            <button
              type="button"
              className="text-button"
              onClick={() => {
                setMenuOpen(false)
                logout()
              }}
            >
              Salir
            </button>
          </div>
        </div>
      </header>
      <main className="page">
        <Outlet />
      </main>
    </div>
  )
}
