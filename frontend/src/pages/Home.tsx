import { useEffect, useState } from 'react'
import { checkHealth } from '../services/api'
import Brand from '../components/Brand'
import Icon from '../components/Icon'
import type { IconName } from '../components/Icon'
import './Home.css'

type ConnectionStatus = 'checking' | 'connected' | 'disconnected'

const STATUS_TEXT: Record<ConnectionStatus, string> = {
  checking: 'Checking service',
  connected: 'Service online',
  disconnected: 'Service offline',
}

const STEPS: { number: string; title: string; text: string }[] = [
  {
    number: '01',
    title: 'Ask a clear question',
    text: 'Describe what you are working on. A good title and a few details help others answer well.',
  },
  {
    number: '02',
    title: 'Share what you know',
    text: 'Write an answer, vote on useful posts and mark the answer that solved the problem.',
  },
  {
    number: '03',
    title: 'Keep the discussion going',
    text: 'Add comments and replies, follow the topics you care about and learn together.',
  },
]

const FEATURES: { icon: IconName; title: string; text: string }[] = [
  {
    icon: 'message',
    title: 'Questions and answers',
    text: 'Every question has one clear home, with answers that stay easy to scan and compare.',
  },
  {
    icon: 'check-circle',
    title: 'Accepted answers',
    text: 'The question owner marks the best solution, so the right answer is always easy to find.',
  },
  {
    icon: 'layers',
    title: 'Discussion beside answers',
    text: 'Comments and replies sit next to the answers, so the whole conversation stays in view.',
  },
  {
    icon: 'bookmark',
    title: 'Follow and vote',
    text: 'Follow the questions that matter to you and vote on the posts you find useful.',
  },
]

interface HomeProps {
  onLogin: () => void
  onRegister: () => void
}

/** Landing page of Knowledge Circle: brand, purpose, features and calls to action. */
function Home({ onLogin, onRegister }: HomeProps) {
  const [status, setStatus] = useState<ConnectionStatus>('checking')

  useEffect(() => {
    let active = true

    checkHealth()
      .then(() => {
        if (active) setStatus('connected')
      })
      .catch((error: unknown) => {
        if (!active) return
        console.error('Backend health check failed:', error)
        setStatus('disconnected')
      })

    // Stops state updates if the page closes before the call ends.
    return () => {
      active = false
    }
  }, [])

  return (
    <div className="home">
      <header className="home-header">
        <div className="home-header__inner">
          <Brand />
          <nav className="home-nav" aria-label="Account">
            <button className="home-nav__link" type="button" onClick={onLogin}>
              Log in
            </button>
            <button className="btn btn--primary btn--sm" type="button" onClick={onRegister}>
              Create account
            </button>
          </nav>
        </div>
      </header>

      <main>
        <section className="home-hero">
          <div className="home-hero__inner">
            <div className="home-hero__copy">
              <p className="home-eyebrow">
                <span className="home-eyebrow__line" aria-hidden="true" />
                Collaborative knowledge sharing
              </p>
              <h1 className="home-title">
                Ask well. Answer generously.{' '}
                <em>Grow together.</em>
              </h1>
              <p className="home-lead">
                Knowledge Circle is a calm place for a community to ask questions, share
                what they know and keep good answers in one tidy place. Every question
                brings answers and discussion together.
              </p>
              <div className="home-cta">
                <button className="btn btn--primary btn--lg" type="button" onClick={onRegister}>
                  Create your account
                  <Icon name="arrow-left" size={16} className="home-cta__arrow" />
                </button>
                <button className="btn btn--secondary btn--lg" type="button" onClick={onLogin}>
                  Log in
                </button>
              </div>
              <ul className="home-points">
                <li>
                  <Icon name="check" size={15} />
                  Ask questions
                </li>
                <li>
                  <Icon name="check" size={15} />
                  Share answers
                </li>
                <li>
                  <Icon name="check" size={15} />
                  Discuss together
                </li>
              </ul>
            </div>

            <div className="home-orbit" aria-hidden="true">
              <svg className="home-orbit__rings" viewBox="0 0 420 420" fill="none">
                <circle cx="210" cy="210" r="70" />
                <circle cx="210" cy="210" r="130" />
                <circle cx="210" cy="210" r="190" />
                <circle cx="210" cy="210" r="8" className="home-orbit__core" />
              </svg>
              <span className="home-orbit__node home-orbit__node--ask">
                <Icon name="message" size={15} />
                Ask
              </span>
              <span className="home-orbit__node home-orbit__node--answer">
                <Icon name="check-circle" size={15} />
                Answer
              </span>
              <span className="home-orbit__node home-orbit__node--discuss">
                <Icon name="spark" size={15} />
                Discuss
              </span>
              <span className="home-orbit__node home-orbit__node--follow">
                <Icon name="bookmark" size={15} />
                Follow
              </span>
            </div>
          </div>
        </section>

        <section className="home-steps" aria-labelledby="home-steps-title">
          <div className="home-section__inner">
            <p className="home-kicker">How it works</p>
            <h2 className="home-section__title" id="home-steps-title">
              Three simple moves, one shared circle.
            </h2>
            <ol className="home-steps__list">
              {STEPS.map((step) => (
                <li key={step.number} className="home-step">
                  <span className="home-step__number">{step.number}</span>
                  <h3 className="home-step__title">{step.title}</h3>
                  <p className="home-step__text">{step.text}</p>
                </li>
              ))}
            </ol>
          </div>
        </section>

        <section className="home-features" aria-labelledby="home-features-title">
          <div className="home-section__inner">
            <p className="home-kicker">What you get</p>
            <h2 className="home-section__title" id="home-features-title">
              Built for useful conversation.
            </h2>
            <ul className="home-features__list">
              {FEATURES.map((feature) => (
                <li key={feature.title} className="home-feature">
                  <span className="home-feature__icon">
                    <Icon name={feature.icon} size={19} />
                  </span>
                  <h3 className="home-feature__title">{feature.title}</h3>
                  <p className="home-feature__text">{feature.text}</p>
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section className="home-band">
          <div className="home-band__inner">
            <div>
              <h2 className="home-band__title">Your next good answer starts with a question.</h2>
              <p className="home-band__text">
                Join the circle and help build a knowledge base your community can trust.
              </p>
            </div>
            <div className="home-band__actions">
              <button className="btn btn--accent btn--lg" type="button" onClick={onRegister}>
                Create account
              </button>
              <button className="btn btn--ghost-light btn--lg" type="button" onClick={onLogin}>
                Log in
              </button>
            </div>
          </div>
        </section>
      </main>

      <footer className="home-footer">
        <div className="home-footer__inner">
          <div className="home-footer__brand">
            <Brand tone="dark" showTagline />
          </div>
          <p className="home-footer__note">
            A collaborative knowledge sharing platform for asking, answering and learning
            together.
          </p>
          <div className="home-footer__meta">
            <span className={`home-status home-status--${status}`}>
              <span className="home-status__dot" aria-hidden="true" />
              {STATUS_TEXT[status]}
            </span>
            <span className="home-footer__copy">Knowledge Circle</span>
          </div>
        </div>
      </footer>
    </div>
  )
}

export default Home
