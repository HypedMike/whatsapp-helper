import { useEffect, useState } from 'react'

const REPOSITORY = 'HypedMike/whatsapp-helper'
export const REPOSITORY_URL = `https://github.com/${REPOSITORY}`

export interface Release {
  version: string
  publishedAt: Date
  apkUrl: string
  apkSize: number
}

interface GitHubRelease {
  tag_name: string
  published_at: string
  assets: { name: string; size: number; browser_download_url: string }[]
}

async function fetchLatestRelease(signal: AbortSignal): Promise<Release> {
  const response = await fetch(`https://api.github.com/repos/${REPOSITORY}/releases/latest`, {
    signal,
  })
  if (!response.ok) throw new Error(`GitHub answered with HTTP ${response.status}`)
  const release: GitHubRelease = await response.json()
  const apk = release.assets.find((asset) => asset.name.endsWith('.apk'))
  if (!apk) throw new Error('The latest release has no APK')
  return {
    version: release.tag_name.replace(/^v/, ''),
    publishedAt: new Date(release.published_at),
    apkUrl: apk.browser_download_url,
    apkSize: apk.size,
  }
}

/** The latest release of the app, 'loading', or 'error' if GitHub can't be asked. */
export function useLatestRelease(): Release | 'loading' | 'error' {
  const [release, setRelease] = useState<Release | 'loading' | 'error'>('loading')

  useEffect(() => {
    const controller = new AbortController()
    fetchLatestRelease(controller.signal)
      .then(setRelease)
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        console.warn('Could not find the latest release', error)
        setRelease('error')
      })
    return () => controller.abort()
  }, [])

  return release
}
