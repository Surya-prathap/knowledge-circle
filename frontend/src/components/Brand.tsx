interface BrandProps {
  tone?: 'light' | 'dark'
  showTagline?: boolean
}

/** Brand mark and name, used in the app header, the home page and the auth screens. */
function Brand({ tone = 'light', showTagline = false }: BrandProps) {
  return (
    <div className={`brand brand--${tone}`}>
      <span className="brand__mark" aria-hidden="true">
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none">
          <circle cx="12" cy="12" r="8.4" stroke="currentColor" strokeWidth="1.7" />
          <circle cx="12" cy="12" r="3.1" fill="var(--accent-500)" />
          <circle cx="19.4" cy="5.4" r="1.5" fill="currentColor" />
        </svg>
      </span>
      <span className="brand__text">
        <span className="brand__name">Knowledge Circle</span>
        {showTagline && (
          <span className="brand__tag">Collaborative Knowledge Sharing Platform</span>
        )}
      </span>
    </div>
  )
}

export default Brand
