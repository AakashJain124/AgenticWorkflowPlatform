import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import App from './App'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('AWP workspace', () => {
  it('explains how to start when there is no selected conversation', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')))
    render(<App />)
    expect(screen.getByText('No application draft yet')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /new conversation/i })).toBeInTheDocument()
  })

  it('opens the admin portal from the admin workspace identity', async () => {
    vi.stubGlobal('fetch', vi.fn(() => Promise.resolve({
      ok: true,
      text: async () => '[]',
    })))
    render(<App />)
    fireEvent.change(screen.getByLabelText('Demo identity'), { target: { value: 'admin' } })
    fireEvent.click(await screen.findByRole('button', { name: /admin portal/i }))
    expect(await screen.findByRole('heading', { name: 'Admin portal' })).toBeInTheDocument()
  })
})
