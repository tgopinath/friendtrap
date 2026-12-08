// Shared behaviour for the marketing site, Explore and legal pages.
import { fillSupportEmail, registerServiceWorker } from './ui.js';

fillSupportEmail();
registerServiceWorker();

const header = document.querySelector('.site-header');
if (header) {
  const onScroll = () => header.classList.toggle('is-scrolled', scrollY > 4);
  addEventListener('scroll', onScroll, { passive: true });
  onScroll();
}
const year = document.querySelector('[data-year]');
if (year) year.textContent = String(new Date().getFullYear());
