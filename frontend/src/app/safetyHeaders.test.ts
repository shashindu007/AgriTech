import { describe, expect, it } from 'vitest'
import nginx from '../../nginx.conf?raw'
import cloudflare from '../../public/_headers?raw'
import { OSM_TILE_URL } from '../components/map/mapSettings'

// Name and value of every header, from both files
const onCloudflare = new Map(
  [...cloudflare.matchAll(/^ {2}([\w-]+): (.+)$/gm)].map(([, name, value]) => [name, value]),
)
const onNginx = new Map(
  [...nginx.matchAll(/^\s*add_header ([\w-]+) "(.+)" always;$/gm)].map(([, name, value]) => [
    name,
    value,
  ]),
)

describe('safety headers of the website (ATC-100)', () => {
  it('are the same on Cloudflare and in our container', () => {
    expect(onNginx.size).toBeGreaterThan(5)
    expect(Object.fromEntries(onNginx)).toEqual(Object.fromEntries(onCloudflare))
  })

  it('let the browser run only our own scripts and styles', () => {
    const policy = onCloudflare.get('Content-Security-Policy') ?? ''
    expect(policy).toContain("default-src 'none'")
    expect(policy).toContain("script-src 'self';")
    expect(policy).toContain("style-src 'self';")
    expect(policy).toContain("frame-ancestors 'none'")
    expect(policy).not.toContain('unsafe')
  })

  it('allow the map pictures', () => {
    expect(onCloudflare.get('Content-Security-Policy')).toContain(new URL(OSM_TILE_URL).origin)
  })
})
