/**
 * The texts could not be downloaded, so the website cannot start (ATC-104). Written here in both
 * languages, because there are no translations yet.
 */
export function showStartProblem(root: HTMLElement) {
  const text = (language: string, words: string) => {
    const element = document.createElement('p')
    element.lang = language
    element.textContent = words
    return element
  }
  const button = document.createElement('button')
  button.type = 'button'
  button.textContent = 'නැවත උත්සාහ කරන්න / Try again'
  button.addEventListener('click', () => globalThis.location.reload())

  const message = document.createElement('main')
  message.setAttribute('role', 'alert')
  message.style.padding = 'var(--space-4)'
  message.append(
    text('si', 'ඔබේ අන්තර්ජාල සම්බන්ධතාවය පරීක්ෂා කර නැවත උත්සාහ කරන්න.'),
    text('en', 'Check your internet connection and try again.'),
    button,
  )
  root.replaceChildren(message)
}
