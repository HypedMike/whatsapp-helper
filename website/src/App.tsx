import { REPOSITORY_URL, useLatestRelease } from './useLatestRelease'

const FEATURES = [
  {
    name: 'Messages graveyard',
    description: 'Keeps WhatsApp messages and voice messages that are later deleted.',
  },
  {
    name: 'Media Visualizer',
    description: 'Browse your audio, images and videos by day, and read what is said in voice notes.',
  },
  {
    name: 'Media Cleaner',
    description: 'Finds photos you don’t need with AI, and lets you check them before deleting.',
  },
  {
    name: 'AI chat',
    description: 'Chat with the AI you set up.',
  },
]

export function App() {
  return (
    <main>
      <header>
        <img src={`${import.meta.env.BASE_URL}icon.svg`} alt="" width="112" height="112" />
        <h1>Dead utils</h1>
        <p>
          Keeps WhatsApp messages you might otherwise lose, and makes your WhatsApp media easier to
          browse.
        </p>
        <Download />
      </header>

      <section>
        <h2>What it does</h2>
        <dl>
          {FEATURES.map(({ name, description }) => (
            <div key={name}>
              <dt>{name}</dt>
              <dd>{description}</dd>
            </div>
          ))}
        </dl>
      </section>

      <section>
        <h2>Install it</h2>
        <ol>
          <li>Open this page on your phone and download the app.</li>
          <li>Open the downloaded file, and allow installing apps from your browser if asked.</li>
          <li>Open Dead utils. It tells you when there is a newer version.</li>
        </ol>
      </section>

      <footer>
        <a href={REPOSITORY_URL}>Source code and setup guide</a>
        <a href={`${REPOSITORY_URL}/releases`}>All versions</a>
        <p>Not affiliated with WhatsApp.</p>
      </footer>
    </main>
  )
}

function Download() {
  const release = useLatestRelease()
  const isKnown = typeof release === 'object'

  return (
    <div className="download">
      {/* Until the release is known, this leads to GitHub's page of the latest one. */}
      <a className="button" href={isKnown ? release.apkUrl : `${REPOSITORY_URL}/releases/latest`}>
        {release === 'error' ? 'Download from GitHub' : 'Download for Android'}
      </a>
      <p aria-live="polite">
        {release === 'loading' && 'Looking for the latest version…'}
        {release === 'error' && 'The latest version couldn’t be looked up here.'}
        {isKnown && (
          <>
            Version {release.version}, {Math.round(release.apkSize / 1e6)} MB, released{' '}
            {release.publishedAt.toLocaleDateString('en', { dateStyle: 'long' })}
          </>
        )}
      </p>
      <p>Requires Android 15 or later.</p>
    </div>
  )
}
