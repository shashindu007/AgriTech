import { act, renderHook, render, screen } from '@testing-library/react'
import { useForm } from 'react-hook-form'
import { expect, it } from 'vitest'
import { markRefusedFields } from './refusedFields'

it('marks every refused field and moves to the first one on the screen', () => {
  const { result } = renderHook(() => {
    const form = useForm({ defaultValues: { name: '', village: '', phone: '' } })
    // Read here, or the form library does not tell the test about new errors
    return { ...form, errors: form.formState.errors }
  })
  render(
    <>
      <input aria-label="Name" {...result.current.register('name')} />
      <input aria-label="Village" {...result.current.register('village')} />
      <input aria-label="Phone" {...result.current.register('phone')} />
    </>,
  )

  act(() =>
    markRefusedFields(result.current.setError, ['phone', 'village'], (name) => `wrong ${name}`),
  )

  expect(result.current.errors.name).toBeUndefined()
  expect(result.current.errors.village?.message).toBe('wrong village')
  expect(result.current.errors.phone?.message).toBe('wrong phone')
  expect(screen.getByRole('textbox', { name: 'Village' })).toHaveFocus()
})
