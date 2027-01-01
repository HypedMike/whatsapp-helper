import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

export default defineConfig({
  // GitHub Pages serves the site from a folder with the name of the repository.
  base: '/whatsapp-helper/',
  plugins: [react()],
})
