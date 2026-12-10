document.querySelectorAll('form[data-confirm]').forEach(form => {
  form.addEventListener('submit', event => { if (!window.confirm(form.dataset.confirm)) event.preventDefault(); });
});
document.querySelectorAll('.header-search').forEach(form => {
  const query = form.querySelector('input[type="search"]');
  const clear = form.querySelector('.search-clear');
  if (!query || !clear) return;
  const updateClear = () => { clear.hidden = query.value.length === 0; };
  const clearQuery = () => {
    query.value = '';
    query.dispatchEvent(new Event('input', { bubbles: true }));
    query.focus();
  };
  form.dataset.clearReady = 'true';
  query.addEventListener('input', updateClear);
  query.addEventListener('search', updateClear);
  query.addEventListener('keydown', event => {
    if (event.key === 'Escape' && query.value) { event.preventDefault(); clearQuery(); }
  });
  clear.addEventListener('click', clearQuery);
  updateClear();
});
const periodSelect = document.querySelector('[data-period-select]');
const periodDate = document.querySelector('[data-period-date]');
if (periodSelect && periodDate) {
  const updatePeriodDate = () => { periodDate.disabled = periodSelect.value === 'all'; };
  periodSelect.addEventListener('change', updatePeriodDate);
  updatePeriodDate();
}
const picker = document.getElementById('slot-picker');
if (picker) picker.addEventListener('change', () => {
  const option = picker.selectedOptions[0];
  if (option.dataset.start) {
    document.getElementById('startTime').value = option.dataset.start.substring(0, 5);
    document.getElementById('endTime').value = option.dataset.end.substring(0, 5);
  }
});
document.querySelectorAll('.app-nav a, .guest-links a').forEach(link => {
  if (location.pathname.startsWith(new URL(link.href).pathname)) { link.classList.add('current'); link.setAttribute('aria-current', 'page'); }
});
const themeToggle = document.querySelector('[data-theme-toggle]');
if (themeToggle) {
  const updateThemeButton = () => {
    const dark = document.documentElement.dataset.theme === 'dark';
    themeToggle.setAttribute('aria-pressed', String(dark));
    themeToggle.setAttribute('aria-label', dark ? 'Включить светлую тему' : 'Включить тёмную тему');
    themeToggle.title = dark ? 'Светлая тема' : 'Тёмная тема';
  };
  updateThemeButton();
  themeToggle.addEventListener('click', () => {
    const theme = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark';
    document.documentElement.dataset.theme = theme;
    document.documentElement.style.colorScheme = theme;
    try { localStorage.setItem('school-schedule-theme', theme); } catch (_) { /* Theme still works on this page. */ }
    updateThemeButton();
  });
}
