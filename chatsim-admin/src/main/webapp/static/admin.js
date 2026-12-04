// Tiny helpers driven by data attributes (the pages contain no inline scripts).
document.addEventListener('submit', e => {
  const msg = e.target.getAttribute && e.target.getAttribute('data-confirm');
  if (msg && !window.confirm(msg)) e.preventDefault();
});

document.addEventListener('click', e => {
  const el = e.target.closest ? e.target.closest('[data-print],[data-back]') : null;
  if (!el) return;
  e.preventDefault();
  if (el.hasAttribute('data-print')) window.print(); else history.back();
});

document.addEventListener('change', e => {
  const name = e.target.getAttribute && e.target.getAttribute('data-select-all');
  if (!name) return;
  document.querySelectorAll('input[type=checkbox][name="' + name + '"]').forEach(c => { c.checked = e.target.checked; });
});
