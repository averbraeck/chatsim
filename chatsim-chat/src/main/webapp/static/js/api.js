// Thin fetch wrapper: CSRF header on every call, JSON in/out, redirect to the login page on 401.
export const base = document.body.dataset.base || '';
const csrf = document.body.dataset.csrf || '';

async function parse(response) {
  let data = null;
  try { data = await response.json(); } catch { /* empty or non-JSON body */ }
  if (!response.ok) {
    if (response.status === 401) location.href = base + '/login';
    const error = new Error((data && data.error) || ('HTTP ' + response.status));
    error.status = response.status;
    throw error;
  }
  return data;
}

export const api = path =>
  fetch(base + path, { headers: { 'X-CSRF-Token': csrf }, credentials: 'same-origin' }).then(parse);

export const post = (path, body) =>
  fetch(base + path, {
    method: 'POST', credentials: 'same-origin',
    headers: { 'X-CSRF-Token': csrf, 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }).then(parse);

export const upload = (path, formData) =>
  fetch(base + path, { method: 'POST', credentials: 'same-origin', headers: { 'X-CSRF-Token': csrf }, body: formData }).then(parse);
