import { createElement, type ComponentType } from 'react'

/** The code of a page could not be downloaded: no internet, or a new version of the website. */
export class PageLoadError extends Error {
  constructor(cause: unknown) {
    super('A page could not be downloaded.', { cause })
    this.name = 'PageLoadError'
  }
}

type PageNames<Module> = {
  [Name in keyof Module]: Module[Name] extends ComponentType<never> ? Name : never
}[keyof Module]

type PropsOf<Page> = Page extends ComponentType<infer Props> ? Props : never

/**
 * For `lazy` of a route: downloads a page when somebody opens it, not with the first page (ATC-104).
 * The old page stays on the screen until the new one is ready. When the download fails, the error
 * page says so.
 *
 * `{ path: 'farm', lazy: lazyPage(() => import('./pages/MyFarmPage'), 'MyFarmPage') }`
 */
export function lazyPage<Module, Name extends PageNames<Module>>(
  download: () => Promise<Module>,
  name: Name,
  props?: PropsOf<Module[Name]>,
) {
  return async () => {
    const module = await download().catch((cause: unknown) => {
      throw new PageLoadError(cause)
    })
    return { element: createElement(module[name] as ComponentType<object>, props as object) }
  }
}
