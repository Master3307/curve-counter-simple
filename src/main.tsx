import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import '@fontsource/atkinson-hyperlegible-next/400.css';
import '@fontsource/atkinson-hyperlegible-next/700.css';
import '@fontsource/atkinson-hyperlegible-next/800.css';
import './styles.css';
import { App } from './App';
import { Capacitor } from '@capacitor/core';

// platform look (iOS tab bar / Material 3 navigation); ?platform=ios|android previews it in a browser
document.documentElement.dataset.platform = new URLSearchParams(location.search).get('platform') ?? Capacitor.getPlatform();

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
