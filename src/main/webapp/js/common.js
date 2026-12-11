// 공통 AJAX 도우미. AuthFilter가 AJAX 요청을 구분하도록 X-Requested-With 헤더를 붙인다.
const ctx = document.body.dataset.ctx;

async function api(method, path, params) {
  const opts = { method, headers: { 'X-Requested-With': 'XMLHttpRequest' } };
  let url = ctx + path;
  if (params && method === 'GET') {
    url += '?' + new URLSearchParams(params);
  } else if (params) {
    opts.body = new URLSearchParams(params);
  }
  const res = await fetch(url, opts);
  if (res.status === 401) {
    location.href = ctx + '/login';
    throw new Error('로그인이 필요합니다.');
  }
  const data = await res.json();
  if (!res.ok) {
    throw new Error(data.error || '요청에 실패했습니다.');
  }
  return data;
}

// 사용자 입력이 섞인 값은 textContent로만 넣는다 (innerHTML 금지)
function el(tag, text, attrs) {
  const node = document.createElement(tag);
  if (text !== undefined && text !== null) node.textContent = text;
  if (attrs) Object.entries(attrs).forEach(([k, v]) => node.setAttribute(k, v));
  return node;
}
